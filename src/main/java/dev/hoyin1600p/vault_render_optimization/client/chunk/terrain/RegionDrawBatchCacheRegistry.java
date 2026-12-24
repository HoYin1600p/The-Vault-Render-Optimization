package dev.hoyin1600p.vault_render_optimization.client.chunk.terrain;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * Renderer-independent registry for live {@link RegionDrawBatchCache} instances.
 *
 * <p>Deliberately avoids importing or referencing any {@code me.jellysquid.*} classes so world
 * unload and config cleanup work safely when neither Embeddium nor Rubidium is installed.</p>
 */
public final class RegionDrawBatchCacheRegistry {
    private static final Set<Runnable> CLEARERS =
            Collections.newSetFromMap(new IdentityHashMap<>());

    private RegionDrawBatchCacheRegistry() {
    }

    public static void register(Runnable clearer) {
        if (clearer == null) {
            return;
        }
        synchronized (CLEARERS) {
            CLEARERS.add(clearer);
        }
    }

    public static void unregister(Runnable clearer) {
        if (clearer == null) {
            return;
        }
        synchronized (CLEARERS) {
            CLEARERS.remove(clearer);
        }
    }

    /** Clears all registered terrain draw-batch caches on the render thread. */
    public static void clearAll() {
        synchronized (CLEARERS) {
            if (CLEARERS.isEmpty()) {
                return;
            }
        }
        if (!RenderSystem.isOnRenderThread()) {
            RenderSystem.recordRenderCall(RegionDrawBatchCacheRegistry::clearAll);
            return;
        }
        Runnable[] snapshot;
        synchronized (CLEARERS) {
            if (CLEARERS.isEmpty()) {
                return;
            }
            snapshot = CLEARERS.toArray(new Runnable[0]);
            CLEARERS.clear();
        }
        for (Runnable clearer : snapshot) {
            clearer.run();
        }
    }

    /** Package-private test hook for verifying registration state without renderer classes. */
    static int registeredCountForTest() {
        synchronized (CLEARERS) {
            return CLEARERS.size();
        }
    }
}
