package dev.hoyin1600p.vault_render_optimization.client.config.ui;

import dev.hoyin1600p.vault_render_optimization.VaultRenderOptimization;
import dev.hoyin1600p.vault_render_optimization.util.ModIds;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.fml.ModList;

/**
 * Registers a native "Vault Render Optimization" button inside Vault Hunters' Options screen
 * ({@code OptionsCatalogue.register}, available in {@code the_vault 3.22.2+}).
 *
 * <p>Uses pure reflection with exact constructor resolution and a single stored {@link Consumer}
 * instance so {@code CopyOnWriteArrayList.addIfAbsent} prevents duplicates, while creating a fresh
 * {@code ButtonEntry} on each {@code clientEntries()} call. Fails soft silently on Vault builds
 * older than 3.22.2 or when Vault Hunters is not installed.</p>
 */
public final class VaultOptionsIntegration {
    private static final String OPTIONS_CATALOGUE_CLASS =
            "iskallia.vault.client.gui.screen.options.entry.OptionsCatalogue";
    private static final String BUTTON_ENTRY_CLASS =
            "iskallia.vault.client.gui.screen.options.entry.ButtonEntry";
    private static final String MENU_TAB_CLASS =
            "iskallia.vault.client.gui.screen.options.MenuTab";
    private static final String OPTIONS_MENU_TAB_CLASS =
            "iskallia.vault.client.gui.screen.options.OptionsMenuTab";

    // Fixed English strings match Vault Hunters' own OptionsCatalogue entries, which are unlocalized.
    static final String ENTRY_ID = "vro_settings";
    static final String SECTION_NAME = "Optimization Mods";
    static final String ENTRY_LABEL = "Vault Render Optimization";
    static final String ENTRY_DESCRIPTION =
            "Open VRO's settings screen to configure GPU, chunk, entity, HUD, compatibility, and benchmark options.";
    static final String BUTTON_LABEL = "Settings...";

    private static final AtomicBoolean ATTEMPTED = new AtomicBoolean();
    private static volatile Consumer<List<Object>> registeredConsumer;

    private VaultOptionsIntegration() {
    }

    /** Safe to call during {@code FMLClientSetupEvent}; no-ops when Vault 3.22.2+ is unavailable. */
    public static void registerIfAvailable() {
        if (!ATTEMPTED.compareAndSet(false, true)) {
            return;
        }
        if (!ModList.get().isLoaded(ModIds.THE_VAULT)) {
            return;
        }
        boolean ok = registerWithClassLoader(VaultOptionsIntegration.class.getClassLoader(), () -> {
            Minecraft minecraft = Minecraft.getInstance();
            Screen parent = minecraft.screen;
            minecraft.tell(() -> VroVaultSettingsScreen.open(parent));
        });
        if (ok) {
            VaultRenderOptimization.LOGGER.info(
                    "Registered Vault Render Optimization settings button in Vault Hunters Options (3.22.2+)");
        }
    }

    /** Testable core registration routine taking an explicit {@link ClassLoader} and click action. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static boolean registerWithClassLoader(ClassLoader loader, Runnable onOpenClick) {
        try {
            Class<?> catalogueClass = Class.forName(OPTIONS_CATALOGUE_CLASS, false, loader);
            Method registerMethod = catalogueClass.getMethod("register", Consumer.class);

            Class<?> menuTabClass = Class.forName(MENU_TAB_CLASS, false, loader);
            Class<?> optionsMenuTabClass = Class.forName(OPTIONS_MENU_TAB_CLASS, false, loader);
            Object vaultTab = Enum.valueOf((Class<? extends Enum>) optionsMenuTabClass, "VAULT");

            Class<?> buttonEntryClass = Class.forName(BUTTON_ENTRY_CLASS, false, loader);
            Constructor<?> buttonCtor = buttonEntryClass.getConstructor(
                    String.class,
                    menuTabClass,
                    String.class,
                    String.class,
                    String.class,
                    String.class,
                    Runnable.class,
                    Supplier.class
            );

            Supplier<String> alwaysEnabled = () -> null;
            Consumer<List<Object>> consumer = registeredConsumer;
            if (consumer == null) {
                consumer = entries -> {
                    try {
                        Object entry = buttonCtor.newInstance(
                                ENTRY_ID,
                                vaultTab,
                                SECTION_NAME,
                                ENTRY_LABEL,
                                ENTRY_DESCRIPTION,
                                BUTTON_LABEL,
                                onOpenClick,
                                alwaysEnabled
                        );
                        entries.add(entry);
                    } catch (Throwable failure) {
                        VaultRenderOptimization.LOGGER.debug(
                                "Could not construct Vault Options ButtonEntry for VRO", failure);
                    }
                };
                registeredConsumer = consumer;
            }
            registerMethod.invoke(null, consumer);
            return true;
        } catch (ClassNotFoundException | NoSuchMethodException | IllegalArgumentException unavailable) {
            // Expected on Vault < 3.22.2 (OptionsCatalogue.register was added in 3.22.2).
            VaultRenderOptimization.LOGGER.debug(
                    "Vault Hunters OptionsCatalogue.register unavailable; skipping button registration");
            return false;
        } catch (Throwable failure) {
            VaultRenderOptimization.LOGGER.debug(
                    "Could not register VRO button in Vault Hunters Options", failure);
            return false;
        }
    }

    static void resetForTesting() {
        ATTEMPTED.set(false);
        registeredConsumer = null;
    }
}
