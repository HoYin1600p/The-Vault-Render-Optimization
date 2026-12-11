package dev.hoyin1600p.vault_render_optimization.client.config.ui;

import dev.hoyin1600p.vault_render_optimization.client.config.VroScreenScale;
import net.minecraftforge.client.ConfigGuiHandler;
import net.minecraftforge.fml.ModLoadingContext;

/**
 * Client-only config UI integration helpers.
 *
 * <p>Only invoked behind {@code FMLEnvironment.dist.isClient()} so dedicated servers never load
 * {@link ConfigGuiHandler}.</p>
 */
public final class VroClientConfigHooks {
    private VroClientConfigHooks() {
    }

    public static void registerConfigScreenExtensionPoint() {
        ModLoadingContext.get().registerExtensionPoint(
                ConfigGuiHandler.ConfigGuiFactory.class,
                () -> new ConfigGuiHandler.ConfigGuiFactory(
                        (minecraft, parent) -> VroScreenScale.own(VroVaultSettingsScreen.create(parent)))
        );
    }

    public static void registerVaultOptionsButton() {
        VaultOptionsIntegration.registerIfAvailable();
    }
}
