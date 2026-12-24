package dev.hoyin1600p.vault_render_optimization.client.hud;

import dev.hoyin1600p.vault_render_optimization.VaultRenderOptimization;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Lifecycle registry for Vault HUD client caches. Intentionally avoids any
 * {@code iskallia.vault.*} references so world-unload hooks can invoke it safely
 * regardless of whether Vault Hunters is installed.
 */
public final class VaultHudCacheCleanup {
    private static final CopyOnWriteArrayList<Runnable> CLEARERS = new CopyOnWriteArrayList<>();

    private VaultHudCacheCleanup() {
    }

    public static void register(Runnable clearer) {
        if (clearer != null) {
            CLEARERS.addIfAbsent(clearer);
        }
    }

    public static void onWorldUnload() {
        VaultHudBatchingHelper.abortFrame();
        for (Runnable clearer : CLEARERS) {
            try {
                clearer.run();
            } catch (RuntimeException | LinkageError failure) {
                VaultRenderOptimization.LOGGER.warn("Failed to clear a Vault HUD cache on world unload", failure);
            }
        }
    }

    static void clearRegistrationsForTest() {
        CLEARERS.clear();
    }
}
