package dev.hoyin1600p.vault_render_optimization.renderertransfer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AsyncArenaGrowthPolicyTest {
    @Test
    void reservesOneSixthHeadroomForOrdinaryGrowth() {
        int increment = AsyncArenaGrowthPolicy.fixedGrowthIncrement(600, 6, 64);
        assertEquals(100, increment);
        assertEquals(700, AsyncArenaGrowthPolicy.nextCapacity(600, 500, 50, increment));
    }

    @Test
    void repeatedGrowthUsesTheFixedInitialIncrementInsteadOfCompounding() {
        int increment = AsyncArenaGrowthPolicy.fixedGrowthIncrement(600, 6, 64);
        assertEquals(800, AsyncArenaGrowthPolicy.nextCapacity(700, 650, 100, increment));
    }

    @Test
    void largeUploadAlwaysFitsEvenWhenItExceedsHeadroom() {
        assertEquals(1500, AsyncArenaGrowthPolicy.nextCapacity(600, 500, 1000, 100));
    }

    @Test
    void configuredCeilingBoundsSpeculativeVramOnly() {
        int mib = 1024 * 1024;
        int increment = AsyncArenaGrowthPolicy.fixedGrowthIncrement(600 * mib, 2, 1);
        assertEquals(mib, increment);
        assertEquals(601 * mib, AsyncArenaGrowthPolicy.nextCapacity(
                600 * mib, 600 * mib, 1, increment
        ));
    }

    @Test
    void preservesVertexStrideAlignmentAcrossAllDivisorsAndStrides() {
        int[] strides = {20, 32, 36, 40, 48, 64};
        int verticesPerRegion = 193_536;
        for (int stride : strides) {
            int initialCapacity = verticesPerRegion * stride;
            int alignment = AsyncArenaGrowthPolicy.inferAlignment(initialCapacity);
            assertEquals(0, alignment % stride, "Inferred alignment must divide stride=" + stride);
            for (int divisor = 2; divisor <= 64; divisor++) {
                int increment = AsyncArenaGrowthPolicy.fixedGrowthIncrement(
                        initialCapacity, divisor, 64, alignment);
                assertEquals(0, increment % stride,
                        "Increment must preserve stride=" + stride + " divisor=" + divisor);
                assertTrue(increment > 0);

                int capacity = initialCapacity;
                for (int step = 0; step < 3; step++) {
                    int used = capacity - stride;
                    int next = AsyncArenaGrowthPolicy.nextCapacity(
                            capacity, used, stride * 4, increment, alignment);
                    assertEquals(0, next % stride,
                            "Capacity must preserve stride=" + stride + " divisor=" + divisor);
                    assertEquals(0, (next - capacity) % stride,
                            "Growth delta must preserve stride=" + stride + " divisor=" + divisor);
                    assertTrue(next >= capacity + stride * 3);
                    capacity = next;
                }
            }
        }
    }

    @Test
    void alignsMaxHeadroomCapAndIndexArenasAndLargeOverflowCap() {
        int indexInitial = (193_536 / 4) * 6 * 4;
        int indexAlignment = AsyncArenaGrowthPolicy.inferAlignment(indexInitial);
        assertEquals(24, indexAlignment);
        for (int divisor = 2; divisor <= 64; divisor++) {
            int inc = AsyncArenaGrowthPolicy.fixedGrowthIncrement(indexInitial, divisor, 1, indexAlignment);
            assertEquals(0, inc % 4);
            assertEquals(0, inc % 24);
        }

        int mib = 1024 * 1024;
        int stride = 36;
        int cappedInc = AsyncArenaGrowthPolicy.fixedGrowthIncrement(193_536 * stride, 2, 1, stride);
        assertTrue(cappedInc <= mib);
        assertEquals(0, cappedInc % stride);

        int overflowCapacity = Integer.MAX_VALUE - 100;
        int capped = AsyncArenaGrowthPolicy.nextCapacity(
                overflowCapacity - (overflowCapacity % 20),
                overflowCapacity - (overflowCapacity % 20),
                20, 400, 20);
        assertEquals(0, capped % 20);
    }
}
