package dev.hoyin1600p.vault_render_optimization.client.config;

import com.mojang.blaze3d.platform.InputConstants;
import dev.hoyin1600p.vault_render_optimization.client.config.ui.VroVaultSettingsScreen;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.ClientRegistry;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;

/**
 * Unbound keybind in Controls under VRO's category that opens VRO's native Vault-styled settings screen.
 */
public final class ConfigScreenKey {
    public static final KeyMapping OPEN_CONFIG = new KeyMapping(
            "key.vault_render_optimization.open_config",
            KeyConflictContext.IN_GAME,
            InputConstants.UNKNOWN,
            "key.categories.vault_render_optimization"
    );

    private ConfigScreenKey() {
    }

    public static void register() {
        ClientRegistry.registerKeyBinding(OPEN_CONFIG);
    }

    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        while (OPEN_CONFIG.consumeClick()) {
            open();
        }
    }

    private static void open() {
        Minecraft minecraft = Minecraft.getInstance();
        VroVaultSettingsScreen.open(minecraft.screen);
    }
}
