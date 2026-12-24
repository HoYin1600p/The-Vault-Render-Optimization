package dev.hoyin1600p.vault_render_optimization.client.chunk.terrain;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ShadowChunkGraphCacheTest {
    @Test
    void reusesWhenStationaryAndInvalidatesOnMovementRotationTerrainOrTime() {
        ShadowChunkGraphCache cache = new ShadowChunkGraphCache();
        long t0 = 1_000_000_000L;

        // Cold cache misses.
        assertFalse(cache.canReuse(1, 10.0, 64.0, -20.0, 45.0f, 10.0f, 256.0f, 1.0f, 1.8f,
                false, 12, true, 100L, t0, 0.25f, 4));

        cache.record(1, 10.0, 64.0, -20.0, 45.0f, 10.0f, 256.0f, 1.0f, 1.8f,
                false, 12, true, 100L, t0, 0.25f);

        // Stationary hit within refresh ticks & wall time.
        assertTrue(cache.canReuse(1, 10.0, 64.0, -20.0, 45.0f, 10.0f, 256.0f, 1.0f, 1.8f,
                false, 12, true, 103L, t0 + 150_000_000L, 0.2501f, 4));

        // Subtle movement <= 0.25 blocks still hits; > 0.25 blocks misses immediately.
        assertTrue(cache.canReuse(1, 10.2, 64.0, -20.0, 45.0f, 10.0f, 256.0f, 1.0f, 1.8f,
                false, 12, true, 101L, t0 + 50_000_000L, 0.25f, 4));
        assertFalse(cache.canReuse(1, 10.3, 64.0, -20.0, 45.0f, 10.0f, 256.0f, 1.0f, 1.8f,
                false, 12, true, 101L, t0 + 50_000_000L, 0.25f, 4));

        // Camera rotation > 0.5 degrees misses; wrapped 360-degree yaw equivalence hits.
        assertFalse(cache.canReuse(1, 10.0, 64.0, -20.0, 45.6f, 10.0f, 256.0f, 1.0f, 1.8f,
                false, 12, true, 101L, t0 + 50_000_000L, 0.25f, 4));
        assertTrue(cache.canReuse(1, 10.0, 64.0, -20.0, 405.2f, 10.2f, 256.0f, 1.0f, 1.8f,
                false, 12, true, 101L, t0 + 50_000_000L, 0.25f, 4));

        // Terrain mutation generation bump misses immediately.
        assertFalse(cache.canReuse(2, 10.0, 64.0, -20.0, 45.0f, 10.0f, 256.0f, 1.0f, 1.8f,
                false, 12, true, 100L, t0 + 10_000_000L, 0.25f, 4));

        // /time set jump misses immediately even on same game tick.
        assertFalse(cache.canReuse(1, 10.0, 64.0, -20.0, 45.0f, 10.0f, 256.0f, 1.0f, 1.8f,
                false, 12, true, 100L, t0 + 10_000_000L, 0.50f, 4));

        // Elapsed game ticks >= refreshTicks misses.
        assertFalse(cache.canReuse(1, 10.0, 64.0, -20.0, 45.0f, 10.0f, 256.0f, 1.0f, 1.8f,
                false, 12, true, 104L, t0 + 100_000_000L, 0.25f, 4));

        // Elapsed wall time >= refreshTicks * 50ms misses (paused/frozen tick rate).
        assertFalse(cache.canReuse(1, 10.0, 64.0, -20.0, 45.0f, 10.0f, 256.0f, 1.0f, 1.8f,
                false, 12, true, 100L, t0 + 200_000_000L, 0.25f, 4));

        // Fog, projection FOV/aspect, spectator, render distance, or smartCull change misses.
        assertFalse(cache.canReuse(1, 10.0, 64.0, -20.0, 45.0f, 10.0f, 128.0f, 1.0f, 1.8f,
                false, 12, true, 100L, t0 + 10_000_000L, 0.25f, 4));
        assertFalse(cache.canReuse(1, 10.0, 64.0, -20.0, 45.0f, 10.0f, 256.0f, 1.5f, 1.8f,
                false, 12, true, 100L, t0 + 10_000_000L, 0.25f, 4));
        assertFalse(cache.canReuse(1, 10.0, 64.0, -20.0, 45.0f, 10.0f, 256.0f, 1.0f, 2.4f,
                false, 12, true, 100L, t0 + 10_000_000L, 0.25f, 4));
        assertFalse(cache.canReuse(1, 10.0, 64.0, -20.0, 45.0f, 10.0f, 256.0f, 1.0f, 1.8f,
                true, 12, true, 100L, t0 + 10_000_000L, 0.25f, 4));
        assertFalse(cache.canReuse(1, 10.0, 64.0, -20.0, 45.0f, 10.0f, 256.0f, 1.0f, 1.8f,
                false, 16, true, 100L, t0 + 10_000_000L, 0.25f, 4));
        assertFalse(cache.canReuse(1, 10.0, 64.0, -20.0, 45.0f, 10.0f, 256.0f, 1.0f, 1.8f,
                false, 12, false, 100L, t0 + 10_000_000L, 0.25f, 4));

        // Global invalidation (config change) misses immediately.
        ShadowChunkGraphCache.invalidateAll();
        assertFalse(cache.canReuse(1, 10.0, 64.0, -20.0, 45.0f, 10.0f, 256.0f, 1.0f, 1.8f,
                false, 12, true, 100L, t0 + 10_000_000L, 0.25f, 4));
    }

    @Test
    void handlesTimeOfDayWrapAcrossZeroAndOne() {
        ShadowChunkGraphCache cache = new ShadowChunkGraphCache();
        long t0 = 5_000_000_000L;
        cache.record(1, 0.0, 64.0, 0.0, -179.9f, 0.0f, 256.0f, 1.0f, 1.8f,
                false, 12, true, 23999L, t0, 0.9999f);

        // Wrapping across yaw -180/+180 and timeOfDay 1.0->0.0 stays valid.
        assertTrue(cache.canReuse(1, 0.0, 64.0, 0.0, 179.9f, 0.0f, 256.0f, 1.0f, 1.8f,
                false, 12, true, 24000L, t0 + 50_000_000L, 0.0001f, 4));
    }
}
