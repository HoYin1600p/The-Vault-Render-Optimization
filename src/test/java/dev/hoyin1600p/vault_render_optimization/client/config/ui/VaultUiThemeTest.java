package dev.hoyin1600p.vault_render_optimization.client.config.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class VaultUiThemeTest {
    @Test
    void fallsBackCleanlyWhenVaultIsAbsent() {
        assertFalse(VaultUiTheme.hasDrawWithOwnColoursHook());
        assertEquals(VaultUiTheme.FALLBACK_DARK, VaultUiTheme.currentPalette());

        AtomicInteger draws = new AtomicInteger();
        VaultUiTheme.drawWithOwnColours(draws::incrementAndGet);
        assertEquals(1, draws.get());
    }

    @Test
    void paletteColourHelpersProduceOpaqueAndReadableValues() {
        VaultUiTheme.Palette dark = VaultUiTheme.FALLBACK_DARK;
        VaultUiTheme.Palette light = VaultUiTheme.VANILLA_LIGHT;

        assertFalse(dark.light());
        assertTrue(light.light());
        assertEquals(0xFF000000, dark.panelArgb() & 0xFF000000);
        assertEquals(0xFF000000, light.panelArgb() & 0xFF000000);
        assertEquals(0xFF000000, dark.buttonFillArgb(true, false) & 0xFF000000);
        assertEquals(0xFF000000, light.buttonFillArgb(false, true) & 0xFF000000);
        assertEquals(0xFF000000, VaultUiTheme.blend(0x102030, 0x405060, 0.5f) & 0xFF000000);
    }

    @Test
    void resolvesVaultStylePaletteAndDrawWithOwnColoursReflectively(@TempDir Path tempDir) throws Exception {
        Path srcDir = tempDir.resolve("src");
        Path classesDir = tempDir.resolve("classes");
        Files.createDirectories(classesDir);

        Path coloursSrc = writeSource(srcDir, "iskallia/vault/client/gui/style/GuiStyleColours.java", """
                package iskallia.vault.client.gui.style;
                public final class GuiStyleColours {
                    public static int calls;
                    public static void drawWithOwnColours(Runnable action) {
                        calls++;
                        action.run();
                    }
                }
                """);
        Path paletteSrc = writeSource(srcDir, "iskallia/vault/client/gui/style/GuiStylePalette.java", """
                package iskallia.vault.client.gui.style;
                public final class GuiStylePalette {
                    private final int panel;
                    private final boolean light;
                    public GuiStylePalette(int panel, boolean light) {
                        this.panel = panel;
                        this.light = light;
                    }
                    public int panel() { return panel; }
                    public int slot() { return 0x222222; }
                    public int lightEdge() { return 0x666666; }
                    public int shadow() { return 0x111111; }
                    public int slotShadow() { return 0x090909; }
                    public int outline() { return 0x000000; }
                    public int titleText() { return 0xF0F0F0; }
                    public int darkGreyText() { return 0xB0B0B0; }
                    public boolean isLight() { return light; }
                }
                """);
        Path styleSrc = writeSource(srcDir, "iskallia/vault/client/gui/style/GuiStyle.java", """
                package iskallia.vault.client.gui.style;
                public enum GuiStyle {
                    NORMAL(null),
                    DARK(new GuiStylePalette(0x333333, false)),
                    ROSE(new GuiStylePalette(0x553344, false));
                    private final GuiStylePalette palette;
                    GuiStyle(GuiStylePalette palette) { this.palette = palette; }
                    public GuiStylePalette getPalette() { return palette; }
                }
                """);
        Path optionSrc = writeSource(srcDir, "iskallia/vault/options/VaultOption.java", """
                package iskallia.vault.options;
                public final class VaultOption {
                    public Object current;
                    public Object getValue() { return current; }
                }
                """);
        Path modOptionsSrc = writeSource(srcDir, "iskallia/vault/init/ModOptions.java", """
                package iskallia.vault.init;
                import iskallia.vault.client.gui.style.GuiStyle;
                import iskallia.vault.options.VaultOption;
                public final class ModOptions {
                    public static final VaultOption GUI_STYLE = new VaultOption();
                    static { GUI_STYLE.current = GuiStyle.ROSE; }
                }
                """);

        compile(classesDir, List.of(coloursSrc, paletteSrc, styleSrc, optionSrc, modOptionsSrc));

        try (URLClassLoader loader = new URLClassLoader(
                new URL[] {classesDir.toUri().toURL()}, ClassLoader.getPlatformClassLoader())) {
            VaultUiTheme.Hooks hooks = VaultUiTheme.resolveHooks(loader);
            assertNotNull(hooks.drawWithOwnColours());

            AtomicInteger drew = new AtomicInteger();
            hooks.invokeDrawWithOwnColours(drew::incrementAndGet);
            assertEquals(1, drew.get());
            Class<?> coloursCls = Class.forName("iskallia.vault.client.gui.style.GuiStyleColours", false, loader);
            assertEquals(1, coloursCls.getField("calls").getInt(null));

            // ROSE custom palette.
            VaultUiTheme.Palette rose = hooks.readCurrentPalette();
            assertEquals(0x553344, rose.panel());
            assertFalse(rose.light());

            // NORMAL -> null palette -> VANILLA_LIGHT.
            Class<?> modOptionsCls = Class.forName("iskallia.vault.init.ModOptions", false, loader);
            Class<?> guiStyleCls = Class.forName("iskallia.vault.client.gui.style.GuiStyle", false, loader);
            Object guiStyleOpt = modOptionsCls.getField("GUI_STYLE").get(null);
            guiStyleOpt.getClass().getField("current").set(guiStyleOpt, guiStyleCls.getField("NORMAL").get(null));
            assertEquals(VaultUiTheme.VANILLA_LIGHT, hooks.readCurrentPalette());

            // null style -> falls back to GuiStyle.DARK.getPalette() (Opus NIT).
            guiStyleOpt.getClass().getField("current").set(guiStyleOpt, null);
            assertEquals(0x333333, hooks.readCurrentPalette().panel());

            // Exceptions thrown by drawAction must propagate and never re-run drawAction.
            AtomicInteger throwingCalls = new AtomicInteger();
            IllegalStateException thrown = assertThrows(IllegalStateException.class, () ->
                    hooks.invokeDrawWithOwnColours(() -> {
                        throwingCalls.incrementAndGet();
                        throw new IllegalStateException("boom");
                    }));
            assertEquals("boom", thrown.getMessage());
            assertEquals(1, throwingCalls.get());
        }
    }

    private static Path writeSource(Path root, String relative, String content) throws Exception {
        Path file = root.resolve(relative);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
        return file;
    }

    private static void compile(Path outDir, List<Path> sources) {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        assertNotNull(compiler, "JDK JavaCompiler required for reflective classloader test");
        String[] args = new String[sources.size() + 2];
        args[0] = "-d";
        args[1] = outDir.toString();
        for (int i = 0; i < sources.size(); i++) {
            args[i + 2] = sources.get(i).toString();
        }
        int exit = compiler.run(null, null, null, args);
        assertEquals(0, exit, "Stub compilation failed");
    }
}
