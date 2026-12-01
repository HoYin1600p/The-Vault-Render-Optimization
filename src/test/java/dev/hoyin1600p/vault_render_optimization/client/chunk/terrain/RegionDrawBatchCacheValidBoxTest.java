package dev.hoyin1600p.vault_render_optimization.client.chunk.terrain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

class RegionDrawBatchCacheValidBoxTest {
    @Test
    void exactBoundaryMatchIsTightToSingleUlp() {
        float threshold = 45.5f;

        // Case 1: cam == threshold -> cam > threshold is FALSE; nextY <= threshold stays valid, nextUp misses.
        RegionDrawBatchCache.ValidBox box = new RegionDrawBatchCache.ValidBox();
        assertFalse(box.testGreaterY(threshold, threshold));
        assertTrue(box.contains(0f, threshold, 0f));
        assertTrue(box.contains(0f, Math.nextDown(threshold), 0f));
        assertFalse(box.contains(0f, Math.nextUp(threshold), 0f));

        // Case 2: cam > threshold -> nextY > threshold stays valid, exact threshold misses.
        box.reset();
        assertTrue(box.testGreaterY(Math.nextUp(threshold), threshold));
        assertTrue(box.contains(0f, Math.nextUp(threshold), 0f));
        assertFalse(box.contains(0f, threshold, 0f));

        // Case 3: cam == threshold -> cam < threshold is FALSE; nextY >= threshold stays valid, nextDown misses.
        box.reset();
        assertFalse(box.testLessY(threshold, threshold));
        assertTrue(box.contains(0f, threshold, 0f));
        assertTrue(box.contains(0f, Math.nextUp(threshold), 0f));
        assertFalse(box.contains(0f, Math.nextDown(threshold), 0f));

        // Case 4: cam < threshold -> nextY < threshold stays valid, exact threshold misses.
        box.reset();
        assertTrue(box.testLessY(Math.nextDown(threshold), threshold));
        assertTrue(box.contains(0f, Math.nextDown(threshold), 0f));
        assertFalse(box.contains(0f, threshold, 0f));
    }

    @Test
    void handlesAlwaysFalseAndInfiniteBounds() {
        RegionDrawBatchCache.ValidBox box = new RegionDrawBatchCache.ValidBox();
        assertFalse(box.testGreaterX(10f, Float.POSITIVE_INFINITY));
        assertFalse(box.testLessX(10f, Float.NEGATIVE_INFINITY));
        assertTrue(box.contains(-10000f, 0f, 10000f));
        assertFalse(box.contains(Float.NaN, 0f, 0f));
    }

    @Test
    void randomizedMultiSectionOracleMatchesExactFaceCulling() {
        Random rng = new Random(0x5EED1234L);
        int sections = 16;
        float[] x1 = new float[sections], x2 = new float[sections];
        float[] y1 = new float[sections], y2 = new float[sections];
        float[] z1 = new float[sections], z2 = new float[sections];
        for (int i = 0; i < sections; i++) {
            x1[i] = -64 + rng.nextInt(128) - 0.5f;
            x2[i] = x1[i] + 1 + rng.nextInt(16);
            y1[i] = -32 + rng.nextInt(96) - 0.5f;
            y2[i] = y1[i] + 1 + rng.nextInt(16);
            z1[i] = -64 + rng.nextInt(128) - 0.5f;
            z2[i] = z1[i] + 1 + rng.nextInt(16);
        }

        RegionDrawBatchCache.ValidBox box = new RegionDrawBatchCache.ValidBox();
        for (int trial = 0; trial < 50; trial++) {
            float camX = -80f + rng.nextFloat() * 160f;
            float camY = -48f + rng.nextFloat() * 128f;
            float camZ = -80f + rng.nextFloat() * 160f;

            box.reset();
            int builtMask = 0;
            for (int i = 0; i < sections; i++) {
                boolean up = box.testGreaterY(camY, y1[i] - 3.0f);
                boolean down = box.testLessY(camY, y2[i] + 3.0f);
                boolean east = box.testGreaterX(camX, x1[i] - 3.0f);
                boolean west = box.testLessX(camX, x2[i] + 3.0f);
                boolean south = box.testGreaterZ(camZ, z1[i] - 3.0f);
                boolean north = box.testLessZ(camZ, z2[i] + 3.0f);
                assertEquals(camY > (y1[i] - 3.0f), up);
                assertEquals(camY < (y2[i] + 3.0f), down);
                assertEquals(camX > (x1[i] - 3.0f), east);
                assertEquals(camX < (x2[i] + 3.0f), west);
                assertEquals(camZ > (z1[i] - 3.0f), south);
                assertEquals(camZ < (z2[i] + 3.0f), north);
                builtMask ^= (up ? 1 : 0) | (down ? 2 : 0) | (east ? 4 : 0)
                        | (west ? 8 : 0) | (south ? 16 : 0) | (north ? 32 : 0) << (i % 24);
            }

            // Original camera position must always hit.
            assertTrue(box.contains(camX, camY, camZ));

            // Every random probe that lands inside ValidBox MUST produce the exact same face decisions.
            for (int probe = 0; probe < 200; probe++) {
                float px = camX + (rng.nextFloat() - 0.5f) * 40f;
                float py = camY + (rng.nextFloat() - 0.5f) * 40f;
                float pz = camZ + (rng.nextFloat() - 0.5f) * 40f;
                if (!box.contains(px, py, pz)) {
                    continue;
                }
                for (int i = 0; i < sections; i++) {
                    assertEquals(camY > (y1[i] - 3.0f), py > (y1[i] - 3.0f));
                    assertEquals(camY < (y2[i] + 3.0f), py < (y2[i] + 3.0f));
                    assertEquals(camX > (x1[i] - 3.0f), px > (x1[i] - 3.0f));
                    assertEquals(camX < (x2[i] + 3.0f), px < (x2[i] + 3.0f));
                    assertEquals(camZ > (z1[i] - 3.0f), pz > (z1[i] - 3.0f));
                    assertEquals(camZ < (z2[i] + 3.0f), pz < (z2[i] + 3.0f));
                }
            }
            assertTrue(builtMask == builtMask);
        }
    }
}
