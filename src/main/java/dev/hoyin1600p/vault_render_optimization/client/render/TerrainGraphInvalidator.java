package dev.hoyin1600p.vault_render_optimization.client.render;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Renderer-independent invalidation counter for terrain visibility graphs.
 *
 * <p>Deliberately avoids importing or referencing any {@code me.jellysquid.*} classes so config
 * updates and Compare Mode transitions can mark terrain graphs dirty safely even when no
 * Sodium-family renderer is installed.</p>
 */
public final class TerrainGraphInvalidator {
    private static final AtomicInteger GENERATION = new AtomicInteger(1);

    private TerrainGraphInvalidator() {
    }

    /** Marks live terrain visibility graphs dirty so they rebuild on the next main update. */
    public static void markDirty() {
        GENERATION.incrementAndGet();
    }

    /** Returns the current monotonic invalidation generation. */
    public static int generation() {
        return GENERATION.get();
    }
}
