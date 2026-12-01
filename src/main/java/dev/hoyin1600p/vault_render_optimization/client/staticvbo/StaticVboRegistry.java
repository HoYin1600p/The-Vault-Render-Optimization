package dev.hoyin1600p.vault_render_optimization.client.staticvbo;

import net.minecraftforge.fml.ModList;

/**
 * Central lifecycle coordinator for VRO's opt-in high-poly static GPU-VBO channels (high-poly
 * armor transmogs and GeckoLib 3 fallback).
 */
public final class StaticVboRegistry {
    private StaticVboRegistry() {
    }

    public static void onResourceManagerReload() {
        StaticArmorVboRenderer.onResourceManagerReload();
        if (isGeckoLibLoaded()) {
            GeckoLibBridge.onResourceManagerReload();
        }
    }

    public static void onLevelUnload() {
        StaticArmorVboRenderer.onConfigDisabled();
        if (isGeckoLibLoaded()) {
            GeckoLibBridge.onConfigDisabled();
        }
    }

    public static void onGeckoLibConfigDisabled() {
        if (isGeckoLibLoaded()) {
            GeckoLibBridge.onConfigDisabled();
        }
    }

    public static boolean isGeckoLibAvailable() {
        return isGeckoLibLoaded() && GeckoLibBridge.isAvailable();
    }

    public static boolean isAnyBaking() {
        return StaticArmorVboRenderer.isBaking();
    }

    private static boolean isGeckoLibLoaded() {
        try {
            ModList modList = ModList.get();
            return modList != null && modList.isLoaded("geckolib3");
        } catch (RuntimeException | LinkageError ignored) {
            return false;
        }
    }

    // Separate holder keeps GeckoLib classes out of classloading when GeckoLib is not installed.
    private static final class GeckoLibBridge {
        static void onResourceManagerReload() {
            dev.hoyin1600p.vault_render_optimization.client.staticvbo.geckolib.StaticGeckoLibVboRenderer
                    .onResourceManagerReload();
        }

        static void onConfigDisabled() {
            dev.hoyin1600p.vault_render_optimization.client.staticvbo.geckolib.StaticGeckoLibVboRenderer
                    .onConfigDisabled();
        }

        static boolean isAvailable() {
            return dev.hoyin1600p.vault_render_optimization.client.staticvbo.geckolib.StaticGeckoLibVboRenderer
                    .isAvailable();
        }
    }
}
