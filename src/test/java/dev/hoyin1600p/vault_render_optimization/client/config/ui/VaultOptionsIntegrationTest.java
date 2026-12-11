package dev.hoyin1600p.vault_render_optimization.client.config.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class VaultOptionsIntegrationTest {
    @BeforeEach
    @AfterEach
    void reset() {
        VaultOptionsIntegration.resetForTesting();
    }

    @Test
    void failsSoftWhenVaultIsNotPresent() {
        assertFalse(VaultOptionsIntegration.registerWithClassLoader(
                ClassLoader.getPlatformClassLoader(), () -> {}));
    }

    @Test
    void failsSoftOnVault3220WithoutOptionsCatalogueRegister(@TempDir Path tempDir) throws Exception {
        Path srcDir = tempDir.resolve("src");
        Path classesDir = tempDir.resolve("classes");
        Files.createDirectories(classesDir);

        Path catalogueSrc = writeSource(srcDir, "iskallia/vault/client/gui/screen/options/entry/OptionsCatalogue.java",
                """
                package iskallia.vault.client.gui.screen.options.entry;
                public final class OptionsCatalogue {
                    // Vault 3.22.0 has no register(Consumer) method.
                }
                """);
        compile(classesDir, List.of(catalogueSrc));

        try (URLClassLoader loader = new URLClassLoader(
                new URL[] {classesDir.toUri().toURL()}, ClassLoader.getPlatformClassLoader())) {
            assertFalse(VaultOptionsIntegration.registerWithClassLoader(loader, () -> {}));
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void registersSingleConsumerAndCreatesFresh8ArgButtonEntryPerInvocation(@TempDir Path tempDir) throws Exception {
        Path srcDir = tempDir.resolve("src");
        Path classesDir = tempDir.resolve("classes");
        Files.createDirectories(classesDir);

        Path menuTabSrc = writeSource(srcDir, "iskallia/vault/client/gui/screen/options/MenuTab.java", """
                package iskallia.vault.client.gui.screen.options;
                public interface MenuTab {}
                """);
        Path optionsMenuTabSrc = writeSource(srcDir, "iskallia/vault/client/gui/screen/options/OptionsMenuTab.java",
                """
                package iskallia.vault.client.gui.screen.options;
                public enum OptionsMenuTab implements MenuTab {
                    VAULT
                }
                """);
        Path buttonEntrySrc = writeSource(srcDir, "iskallia/vault/client/gui/screen/options/entry/ButtonEntry.java",
                """
                package iskallia.vault.client.gui.screen.options.entry;
                import iskallia.vault.client.gui.screen.options.MenuTab;
                import java.util.function.Supplier;
                public final class ButtonEntry {
                    public final String id;
                    public final MenuTab tab;
                    public final String section;
                    public final String label;
                    public final String description;
                    public final String buttonLabel;
                    public final Runnable onClick;
                    public final Supplier<String> disabledReason;
                    public final boolean usedStringOverload;

                    public ButtonEntry(
                            String id,
                            MenuTab tab,
                            String section,
                            String label,
                            String description,
                            String buttonLabel,
                            Runnable onClick,
                            Supplier<String> disabledReason
                    ) {
                        this.id = id;
                        this.tab = tab;
                        this.section = section;
                        this.label = label;
                        this.description = description;
                        this.buttonLabel = buttonLabel;
                        this.onClick = onClick;
                        this.disabledReason = disabledReason;
                        this.usedStringOverload = true;
                    }

                    // Second overload present in the_vault 3.22.2+ (arg 6 is Supplier<String>).
                    public ButtonEntry(
                            String id,
                            MenuTab tab,
                            String section,
                            String label,
                            String description,
                            Supplier<String> buttonLabelSupplier,
                            Runnable onClick,
                            Supplier<String> disabledReason
                    ) {
                        this.id = id;
                        this.tab = tab;
                        this.section = section;
                        this.label = label;
                        this.description = description;
                        this.buttonLabel = buttonLabelSupplier.get();
                        this.onClick = onClick;
                        this.disabledReason = disabledReason;
                        this.usedStringOverload = false;
                    }
                }
                """);
        Path catalogueSrc = writeSource(srcDir, "iskallia/vault/client/gui/screen/options/entry/OptionsCatalogue.java",
                """
                package iskallia.vault.client.gui.screen.options.entry;
                import java.util.List;
                import java.util.concurrent.CopyOnWriteArrayList;
                import java.util.function.Consumer;
                public final class OptionsCatalogue {
                    public static final CopyOnWriteArrayList<Consumer<List<Object>>> PROVIDERS =
                            new CopyOnWriteArrayList<>();
                    public static void register(Consumer<List<Object>> provider) {
                        PROVIDERS.addIfAbsent(provider);
                    }
                }
                """);
        compile(classesDir, List.of(menuTabSrc, optionsMenuTabSrc, buttonEntrySrc, catalogueSrc));

        try (URLClassLoader loader = new URLClassLoader(
                new URL[] {classesDir.toUri().toURL()}, ClassLoader.getPlatformClassLoader())) {
            AtomicInteger clicks = new AtomicInteger();
            assertTrue(VaultOptionsIntegration.registerWithClassLoader(loader, clicks::incrementAndGet));
            assertTrue(VaultOptionsIntegration.registerWithClassLoader(loader, clicks::incrementAndGet));

            Class<?> catalogueCls = Class.forName(
                    "iskallia.vault.client.gui.screen.options.entry.OptionsCatalogue", false, loader);
            List<Consumer<List<Object>>> providers =
                    (List<Consumer<List<Object>>>) catalogueCls.getField("PROVIDERS").get(null);
            // Single stored Consumer ensures addIfAbsent prevents duplicates.
            assertEquals(1, providers.size());

            List<Object> firstOpen = new ArrayList<>();
            List<Object> secondOpen = new ArrayList<>();
            providers.get(0).accept(firstOpen);
            providers.get(0).accept(secondOpen);
            assertEquals(1, firstOpen.size());
            assertEquals(1, secondOpen.size());
            // Fresh ButtonEntry per clientEntries() call.
            assertNotSame(firstOpen.get(0), secondOpen.get(0));

            Object entry = firstOpen.get(0);
            Class<?> entryCls = entry.getClass();
            assertTrue((Boolean) entryCls.getField("usedStringOverload").get(entry));
            assertEquals("vro_settings", entryCls.getField("id").get(entry));
            assertEquals("Optimization Mods", entryCls.getField("section").get(entry));
            assertEquals("Vault Render Optimization", entryCls.getField("label").get(entry));
            assertEquals("Settings...", entryCls.getField("buttonLabel").get(entry));

            Class<?> tabCls = Class.forName(
                    "iskallia.vault.client.gui.screen.options.OptionsMenuTab", false, loader);
            assertSame(tabCls.getField("VAULT").get(null), entryCls.getField("tab").get(entry));

            Supplier<String> disabledReason = (Supplier<String>) entryCls.getField("disabledReason").get(entry);
            assertNull(disabledReason.get());

            Runnable onClick = (Runnable) entryCls.getField("onClick").get(entry);
            onClick.run();
            assertEquals(1, clicks.get());
        }
    }

    @Test
    void entryLabelAndDescriptionIncludeColoredUpdateSeverityWhenAvailable() {
        assertEquals("Vault Render Optimization", VaultOptionsIntegration.formatEntryLabel(null));
        assertFalse(VaultOptionsIntegration.formatEntryDescription(null).contains("Update Available"));

        var normal = new dev.hoyin1600p.vault_render_optimization.config.model.UpdateNotice(
                "vault_render_optimization",
                "Vault Render Optimization",
                "2.1.1",
                dev.hoyin1600p.vault_render_optimization.config.model.UpdateNotice.Severity.NORMAL,
                "New GPU tweaks",
                "https://www.curseforge.com/minecraft/mc-mods/the-vault-render-optimization"
        );
        assertEquals("Vault Render Optimization \u00A76(Update)", VaultOptionsIntegration.formatEntryLabel(normal));
        assertTrue(VaultOptionsIntegration.formatEntryDescription(normal)
                .endsWith("\n\u00A76Update Available (v2.1.1): New GPU tweaks"));

        var critical = new dev.hoyin1600p.vault_render_optimization.config.model.UpdateNotice(
                "vault_render_optimization",
                "Vault Render Optimization",
                "2.1.2",
                dev.hoyin1600p.vault_render_optimization.config.model.UpdateNotice.Severity.CRITICAL,
                "HUD batching fix",
                "https://www.curseforge.com/minecraft/mc-mods/the-vault-render-optimization"
        );
        assertEquals("Vault Render Optimization \u00A7c(Critical Update)",
                VaultOptionsIntegration.formatEntryLabel(critical));
        assertTrue(VaultOptionsIntegration.formatEntryDescription(critical)
                .endsWith("\n\u00A7cCritical Update Available (v2.1.2): HUD batching fix"));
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
