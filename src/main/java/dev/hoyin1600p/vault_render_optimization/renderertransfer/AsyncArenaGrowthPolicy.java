package dev.hoyin1600p.vault_render_optimization.renderertransfer;

public final class AsyncArenaGrowthPolicy {
    /**
     * Sodium/Embeddium/Rubidium allocate region vertex arenas as {@code 193536 * vertexStride}
     * bytes and index arenas as {@code (193536 / 4) * 6 * 4 = 48384 * 24} bytes. Both are exact
     * multiples of {@value #REGION_QUAD_COUNT}, so dividing by it yields a quad-aligned byte unit
     * ({@code 4 * stride} for vertex arenas, {@code 24} for index arenas) for any vertex format.
     */
    private static final long REGION_QUAD_COUNT = 48_384L;

    /**
     * Fallback alignment when an arena's initial capacity does not match the standard region quad
     * count. {@code 2880 = lcm(4, 20, 32, 36, 40, 48, 64)} preserves offset alignment for all
     * common index and terrain vertex strides.
     */
    public static final int DEFAULT_STRIDE_ALIGNMENT = 2880;

    private AsyncArenaGrowthPolicy() {
    }

    public static int inferAlignment(int initialCapacity) {
        if (initialCapacity >= REGION_QUAD_COUNT * 4L && initialCapacity % REGION_QUAD_COUNT == 0L) {
            long unit = initialCapacity / REGION_QUAD_COUNT;
            if (unit % 4L == 0L && unit <= Integer.MAX_VALUE) {
                return (int) unit;
            }
        }
        return DEFAULT_STRIDE_ALIGNMENT;
    }

    public static int fixedGrowthIncrement(int initialCapacity, int divisor, int maxHeadroomMib) {
        long configuredHeadroom = Math.max(1L, initialCapacity / Math.max(1, divisor));
        long maxHeadroom = Math.max(1, maxHeadroomMib) * 1024L * 1024L;
        return (int) Math.min(configuredHeadroom, Math.min(maxHeadroom, Integer.MAX_VALUE));
    }

    public static int fixedGrowthIncrement(
            int initialCapacity, int divisor, int maxHeadroomMib, int alignment
    ) {
        long configuredHeadroom = Math.max(1L, initialCapacity / Math.max(1, divisor));
        long maxHeadroom = Math.max(1, maxHeadroomMib) * 1024L * 1024L;
        long cappedMax = Math.min(maxHeadroom, Integer.MAX_VALUE);
        long raw = Math.min(configuredHeadroom, cappedMax);
        if (alignment <= 1) {
            return (int) raw;
        }
        long aligned = (raw / alignment) * alignment;
        if (aligned > 0L) {
            return (int) aligned;
        }
        return (int) Math.min(alignment, cappedMax);
    }

    public static int nextCapacity(int capacity, int used, int requestedElements, int growthIncrement) {
        return nextCapacity(capacity, used, requestedElements, growthIncrement, 1);
    }

    public static int nextCapacity(
            int capacity, int used, int requestedElements, int growthIncrement, int alignment
    ) {
        long free = (long) capacity - used;
        long missing = Math.max(0L, (long) requestedElements - free);
        long required = (long) capacity + missing;
        long increment = Math.max(1L, growthIncrement);
        if (alignment > 1) {
            increment = alignUp(increment, alignment);
        }
        long next = Math.max(required, (long) capacity + increment);
        if (next > Integer.MAX_VALUE) {
            if (required > Integer.MAX_VALUE) {
                throw new IllegalArgumentException("Arena request exceeds the 32-bit renderer limit");
            }
            if (alignment > 1) {
                long maxAligned = (Integer.MAX_VALUE / alignment) * (long) alignment;
                next = maxAligned >= required ? maxAligned : required;
            } else {
                next = Integer.MAX_VALUE;
            }
        }
        return (int) next;
    }

    private static long alignUp(long value, int alignment) {
        long rem = value % alignment;
        return rem == 0L ? value : value + (alignment - rem);
    }
}
