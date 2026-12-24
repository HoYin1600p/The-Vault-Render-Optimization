package dev.hoyin1600p.vault_render_optimization.client.chunk.terrain;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;
import me.jellysquid.mods.sodium.client.gl.device.CommandList;
import me.jellysquid.mods.sodium.client.gl.device.DrawCommandList;
import me.jellysquid.mods.sodium.client.gl.tessellation.GlIndexType;
import me.jellysquid.mods.sodium.client.gl.tessellation.GlTessellation;
import me.jellysquid.mods.sodium.client.gl.util.MultiDrawBatch;
import org.junit.jupiter.api.Test;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryUtil;

class RegionDrawBatchCacheBatchTest {
    @Test
    void captureAndExecutePreserveAllDrawCallsAcrossAllocReuseGrowShrinkAndDelete() {
        RegionDrawBatchCache.Entry entry = new RegionDrawBatchCache.Entry();
        Object listIdentity = new Object();
        RecordingDrawHarness harness = new RecordingDrawHarness();
        TestMultiDrawBatch[] batches = new TestMultiDrawBatch[GlIndexType.VALUES.length];
        for (int i = 0; i < batches.length; i++) {
            batches[i] = new TestMultiDrawBatch(128);
        }

        try {
            // 1. Initial allocation (capacity 0 -> 16, n = 5): directly reproduces the flash.mp4 bug.
            assertCaptureExecutesExact(entry, harness, listIdentity, 1, 1, batches, 5, 1000L);

            // 2. Same-bucket reuse (n = 12 within capacity 16).
            assertCaptureExecutesExact(entry, harness, listIdentity, 1, 2, batches, 12, 2000L);

            // 3. Growth across a 16-entry boundary (n = 17: capacity 16 -> 32; then n = 80: capacity 32 -> 80).
            assertCaptureExecutesExact(entry, harness, listIdentity, 1, 3, batches, 17, 3000L);
            assertCaptureExecutesExact(entry, harness, listIdentity, 1, 4, batches, 80, 4000L);

            // 4. 4x shrink (capacity 80 > 64, required 8 -> 8 * 4 < 80 triggers delete() + reallocation).
            assertCaptureExecutesExact(entry, harness, listIdentity, 1, 5, batches, 8, 5000L);

            // 5. Empty capture followed by non-empty capture again.
            batches[0].begin();
            batches[0].end();
            entry.capture(listIdentity, 1, 6, true, 20, batches, false);
            assertTrue(entry.isEmpty());
            harness.calls.clear();
            entry.execute(harness.commandList, harness.tessellation);
            assertTrue(harness.calls.isEmpty(), "Empty capture must emit no draw calls");

            assertCaptureExecutesExact(entry, harness, listIdentity, 1, 7, batches, 6, 7000L);

            // 6. delete() clears state and makes subsequent execute() a no-op.
            entry.delete();
            entry.delete();
            assertFalse(entry.matches(listIdentity, 1, 7, true, 20, 0f, 0f, 0f));
            harness.calls.clear();
            entry.execute(harness.commandList, harness.tessellation);
            assertTrue(harness.calls.isEmpty(), "Deleted entry must emit no draw calls");
        } finally {
            entry.delete();
            for (TestMultiDrawBatch batch : batches) {
                batch.delete();
            }
        }
    }

    @Test
    void captureWithNonEmptyFlagButZeroRemainingClearsBatchCount() {
        RegionDrawBatchCache.Entry entry = new RegionDrawBatchCache.Entry();
        Object listIdentity = new Object();
        RecordingDrawHarness harness = new RecordingDrawHarness();
        TestMultiDrawBatch[] batches = new TestMultiDrawBatch[GlIndexType.VALUES.length];
        for (int i = 0; i < batches.length; i++) {
            batches[i] = new TestMultiDrawBatch(16);
        }

        try {
            assertCaptureExecutesExact(entry, harness, listIdentity, 1, 1, batches, 5, 100L);

            // Force isEmpty() == false while countBuffer.remaining() == 0 so copyFrom()'s n <= 0 branch runs.
            batches[0].begin();
            batches[0].end();
            batches[0].reportNonEmpty = true;
            entry.capture(listIdentity, 1, 2, true, 20, batches, true);
            assertTrue(entry.matches(listIdentity, 1, 2, true, 20, 0f, 0f, 0f));
            harness.calls.clear();
            entry.execute(harness.commandList, harness.tessellation);
            assertTrue(harness.calls.isEmpty(), "Zero-remaining batch must emit no draw calls");
        } finally {
            entry.delete();
            for (TestMultiDrawBatch batch : batches) {
                batch.delete();
            }
        }
    }

    @Test
    void failedCaptureInvalidatesEntryAndAllowsCleanRecovery() {
        RegionDrawBatchCache.Entry entry = new RegionDrawBatchCache.Entry();
        Object listIdentity = new Object();
        RecordingDrawHarness harness = new RecordingDrawHarness();
        TestMultiDrawBatch[] batches = new TestMultiDrawBatch[GlIndexType.VALUES.length];
        for (int i = 0; i < batches.length; i++) {
            batches[i] = new TestMultiDrawBatch(32);
        }

        try {
            assertCaptureExecutesExact(entry, harness, listIdentity, 1, 1, batches, 5, 100L);
            assertTrue(entry.matches(listIdentity, 1, 1, true, 20, 0f, 0f, 0f));

            batches[0].throwOnGetPointer = true;
            batches[0].reportNonEmpty = true;
            assertThrows(IllegalStateException.class,
                    () -> entry.capture(listIdentity, 1, 2, true, 20, batches, true));

            assertFalse(entry.matches(listIdentity, 1, 1, true, 20, 0f, 0f, 0f),
                    "Failed capture must not leave previous key valid");
            assertFalse(entry.matches(listIdentity, 1, 2, true, 20, 0f, 0f, 0f),
                    "Failed capture must not publish the new key as valid");

            batches[0].throwOnGetPointer = false;
            batches[0].reportNonEmpty = false;
            assertCaptureExecutesExact(entry, harness, listIdentity, 1, 2, batches, 7, 500L);
            assertTrue(entry.matches(listIdentity, 1, 2, true, 20, 0f, 0f, 0f));
        } finally {
            entry.delete();
            for (TestMultiDrawBatch batch : batches) {
                batch.delete();
            }
        }
    }

    private static void assertCaptureExecutesExact(
            RegionDrawBatchCache.Entry entry,
            RecordingDrawHarness harness,
            Object listIdentity,
            int listGen,
            int uploadGen,
            TestMultiDrawBatch[] batches,
            int drawCount,
            long pointerBase
    ) {
        long[] expectedPtrs = new long[drawCount];
        int[] expectedCounts = new int[drawCount];
        int[] expectedBaseVertices = new int[drawCount];

        TestMultiDrawBatch batch = batches[0];
        batch.begin();
        for (int i = 0; i < drawCount; i++) {
            expectedPtrs[i] = pointerBase + i * 24L;
            expectedCounts[i] = 6 + (i * 6);
            expectedBaseVertices[i] = 4 * (i + 1);
            batch.add(expectedPtrs[i], expectedCounts[i], expectedBaseVertices[i]);
        }
        batch.end();

        entry.capture(listIdentity, listGen, uploadGen, true, 20, batches, true);
        assertFalse(entry.isEmpty());

        harness.calls.clear();
        entry.execute(harness.commandList, harness.tessellation);
        assertEquals(1, harness.calls.size(), "Expected exactly 1 multi-draw call for drawCount=" + drawCount);
        RecordedDraw draw = harness.calls.get(0);
        assertEquals(GlIndexType.VALUES[0], draw.indexType);
        assertArrayEquals(expectedPtrs, draw.pointers);
        assertArrayEquals(expectedCounts, draw.counts);
        assertArrayEquals(expectedBaseVertices, draw.baseVertices);
    }

    private record RecordedDraw(GlIndexType indexType, long[] pointers, int[] counts, int[] baseVertices) { }

    private static final class RecordingDrawHarness {
        final List<RecordedDraw> calls = new ArrayList<>();
        final GlTessellation tessellation = (GlTessellation) Proxy.newProxyInstance(
                GlTessellation.class.getClassLoader(),
                new Class<?>[]{GlTessellation.class},
                (proxy, method, args) -> null
        );
        final DrawCommandList drawCommandList = (DrawCommandList) Proxy.newProxyInstance(
                DrawCommandList.class.getClassLoader(),
                new Class<?>[]{DrawCommandList.class},
                (proxy, method, args) -> {
                    if ("multiDrawElementsBaseVertex".equals(method.getName())) {
                        PointerBuffer ptrs = (PointerBuffer) args[0];
                        IntBuffer cnts = (IntBuffer) args[1];
                        IntBuffer bases = (IntBuffer) args[2];
                        GlIndexType indexType = (GlIndexType) args[3];
                        int n = cnts.remaining();
                        assertEquals(n, ptrs.remaining());
                        assertEquals(n, bases.remaining());
                        long[] pArr = new long[n];
                        int[] cArr = new int[n];
                        int[] bArr = new int[n];
                        for (int i = 0; i < n; i++) {
                            pArr[i] = ptrs.get(ptrs.position() + i);
                            cArr[i] = cnts.get(cnts.position() + i);
                            bArr[i] = bases.get(bases.position() + i);
                        }
                        calls.add(new RecordedDraw(indexType, pArr, cArr, bArr));
                    }
                    return null;
                }
        );
        final CommandList commandList = (CommandList) Proxy.newProxyInstance(
                CommandList.class.getClassLoader(),
                new Class<?>[]{CommandList.class},
                (proxy, method, args) -> {
                    if ("beginTessellating".equals(method.getName())) {
                        return drawCommandList;
                    }
                    return null;
                }
        );
    }

    private static final class TestMultiDrawBatch implements MultiDrawBatch {
        private final PointerBuffer bufPointer;
        private final IntBuffer bufCount;
        private final IntBuffer bufBaseVertex;
        private int count;
        boolean reportNonEmpty;
        boolean throwOnGetPointer;

        TestMultiDrawBatch(int capacity) {
            this.bufPointer = MemoryUtil.memAllocPointer(capacity);
            this.bufCount = MemoryUtil.memAllocInt(capacity);
            this.bufBaseVertex = MemoryUtil.memAllocInt(capacity);
        }

        @Override
        public PointerBuffer getPointerBuffer() {
            if (this.throwOnGetPointer) {
                throw new IllegalStateException("simulated capture failure");
            }
            return this.bufPointer;
        }

        @Override
        public IntBuffer getCountBuffer() {
            return this.bufCount;
        }

        @Override
        public IntBuffer getBaseVertexBuffer() {
            return this.bufBaseVertex;
        }

        @Override
        public void begin() {
            this.bufPointer.clear();
            this.bufCount.clear();
            this.bufBaseVertex.clear();
            this.count = 0;
        }

        @Override
        public void add(long pointer, int count, int baseVertex) {
            int idx = this.count++;
            this.bufPointer.put(idx, pointer);
            this.bufCount.put(idx, count);
            this.bufBaseVertex.put(idx, baseVertex);
        }

        @Override
        public void end() {
            this.bufPointer.limit(this.count);
            this.bufCount.limit(this.count);
            this.bufBaseVertex.limit(this.count);
        }

        @Override
        public void delete() {
            this.bufPointer.free();
            MemoryUtil.memFree(this.bufCount);
            MemoryUtil.memFree(this.bufBaseVertex);
        }

        @Override
        public boolean isEmpty() {
            return !this.reportNonEmpty && this.count <= 0;
        }
    }
}
