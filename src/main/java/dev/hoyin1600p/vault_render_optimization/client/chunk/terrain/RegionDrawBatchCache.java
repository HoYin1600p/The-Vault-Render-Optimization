package dev.hoyin1600p.vault_render_optimization.client.chunk.terrain;

import java.nio.IntBuffer;
import me.jellysquid.mods.sodium.client.gl.device.CommandList;
import me.jellysquid.mods.sodium.client.gl.device.DrawCommandList;
import me.jellysquid.mods.sodium.client.gl.tessellation.GlIndexType;
import me.jellysquid.mods.sodium.client.gl.tessellation.GlTessellation;
import me.jellysquid.mods.sodium.client.gl.util.MultiDrawBatch;
import me.jellysquid.mods.sodium.client.render.chunk.passes.BlockRenderPass;
import me.jellysquid.mods.sodium.client.render.chunk.region.RenderRegion;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.Pointer;

/**
 * Per-{@link RenderRegion} cache of compact {@code glMultiDrawElementsBaseVertex} batches, keyed
 * per {@code (BlockRenderPass, shadow/main)} and guarded by:
 * <ul>
 *   <li>exact {@code ChunkRenderList} identity and rebuild generation,</li>
 *   <li>the region's upload/invalidation generation (bumped on every upload, index-only sort,
 *       section state/bounds mutation, chunk removal, or resource delete),</li>
 *   <li>{@code useFaceCulling} and vertex stride, and</li>
 *   <li>an exact IEEE-754 camera validity box ({@link ValidBox}) tightened to every face-culling
 *       threshold evaluated during the build.</li>
 * </ul>
 *
 * <p>When the camera stays inside {@link ValidBox} (or unconditionally when face culling is off,
 * such as during shadow passes or translucent sorted passes), the cached draw calls are
 * mathematically bit-for-bit identical to rebuilding from scratch.</p>
 */
public final class RegionDrawBatchCache {
    /**
     * Lazy holder so {@code RegionDrawBatchCache.<clinit>} never touches {@code me.jellysquid.*}
     * classes when no Sodium-family renderer is installed.
     */
    private static final class Sizes {
        static final int INDEX_TYPE_COUNT = GlIndexType.VALUES.length;
        static final int SLOT_COUNT = BlockRenderPass.COUNT * 2;

        private Sizes() {
        }
    }

    private final Runnable registryEntry = this::delete;
    private Entry[] slots;
    private boolean registered;

    public Entry getOrCreateSlot(int passOrdinal, boolean isShadowPass) {
        if (this.slots == null) {
            this.slots = new Entry[Sizes.SLOT_COUNT];
            if (!this.registered) {
                this.registered = true;
                RegionDrawBatchCacheRegistry.register(this.registryEntry);
            }
        }
        int idx = (passOrdinal << 1) | (isShadowPass ? 1 : 0);
        Entry entry = this.slots[idx];
        if (entry == null) {
            entry = new Entry();
            this.slots[idx] = entry;
        }
        return entry;
    }

    /** Clears validity metadata without freeing compact reusable native buffers. */
    public void invalidateAll() {
        Entry[] arr = this.slots;
        if (arr == null) {
            return;
        }
        for (Entry entry : arr) {
            if (entry != null) {
                entry.invalidate();
            }
        }
    }

    /** Frees all native off-heap buffers owned by this region cache. */
    public void delete() {
        Entry[] arr = this.slots;
        if (arr != null) {
            for (int i = 0; i < arr.length; i++) {
                Entry entry = arr[i];
                if (entry != null) {
                    entry.delete();
                    arr[i] = null;
                }
            }
            this.slots = null;
        }
        if (this.registered) {
            this.registered = false;
            RegionDrawBatchCacheRegistry.unregister(this.registryEntry);
        }
    }

    public static void invalidateRegion(RenderRegion region) {
        if (region instanceof VroRenderRegionCacheAccess access) {
            access.vro$invalidateDrawBatches();
        }
    }

    /** Frees all cached native draw-batch buffers across all regions (render thread only). */
    public static void clearAll() {
        RegionDrawBatchCacheRegistry.clearAll();
    }

    /**
     * Exact IEEE-754 float validity box for Embeddium's 6 face-culling comparisons:
     * <ul>
     *   <li>{@code camY > bounds.y1 - 3} (UP)</li>
     *   <li>{@code camY < bounds.y2 + 3} (DOWN)</li>
     *   <li>{@code camX > bounds.x1 - 3} (EAST)</li>
     *   <li>{@code camX < bounds.x2 + 3} (WEST)</li>
     *   <li>{@code camZ > bounds.z1 - 3} (SOUTH)</li>
     *   <li>{@code camZ < bounds.z2 + 3} (NORTH)</li>
     * </ul>
     * For any next camera position strictly inside {@code (min, max)} on all 3 axes, every
     * comparison is guaranteed to produce the exact same boolean outcome to the last float ULP.
     */
    public static final class ValidBox {
        public float minX, maxX;
        public float minY, maxY;
        public float minZ, maxZ;

        public ValidBox() {
            reset();
        }

        public void reset() {
            this.minX = Float.NEGATIVE_INFINITY;
            this.maxX = Float.POSITIVE_INFINITY;
            this.minY = Float.NEGATIVE_INFINITY;
            this.maxY = Float.POSITIVE_INFINITY;
            this.minZ = Float.NEGATIVE_INFINITY;
            this.maxZ = Float.POSITIVE_INFINITY;
        }

        public boolean testGreaterX(float camX, float threshold) {
            if (camX > threshold) {
                if (threshold > this.minX) this.minX = threshold;
                return true;
            }
            float upper = Math.nextUp(threshold);
            if (upper < this.maxX) this.maxX = upper;
            return false;
        }

        public boolean testLessX(float camX, float threshold) {
            if (camX < threshold) {
                if (threshold < this.maxX) this.maxX = threshold;
                return true;
            }
            float lower = Math.nextDown(threshold);
            if (lower > this.minX) this.minX = lower;
            return false;
        }

        public boolean testGreaterY(float camY, float threshold) {
            if (camY > threshold) {
                if (threshold > this.minY) this.minY = threshold;
                return true;
            }
            float upper = Math.nextUp(threshold);
            if (upper < this.maxY) this.maxY = upper;
            return false;
        }

        public boolean testLessY(float camY, float threshold) {
            if (camY < threshold) {
                if (threshold < this.maxY) this.maxY = threshold;
                return true;
            }
            float lower = Math.nextDown(threshold);
            if (lower > this.minY) this.minY = lower;
            return false;
        }

        public boolean testGreaterZ(float camZ, float threshold) {
            if (camZ > threshold) {
                if (threshold > this.minZ) this.minZ = threshold;
                return true;
            }
            float upper = Math.nextUp(threshold);
            if (upper < this.maxZ) this.maxZ = upper;
            return false;
        }

        public boolean testLessZ(float camZ, float threshold) {
            if (camZ < threshold) {
                if (threshold < this.maxZ) this.maxZ = threshold;
                return true;
            }
            float lower = Math.nextDown(threshold);
            if (lower > this.minZ) this.minZ = lower;
            return false;
        }

        public boolean contains(float x, float y, float z) {
            return x > this.minX && x < this.maxX
                    && y > this.minY && y < this.maxY
                    && z > this.minZ && z < this.maxZ;
        }
    }

    public static final class Entry {
        private Object listIdentity;
        private int listGeneration;
        private int regionUploadGeneration;
        private boolean useFaceCulling;
        private int stride;
        private boolean valid;
        private boolean empty;

        public final ValidBox validBox = new ValidBox();
        private CompactIndexBatch[] indexBatches;

        public boolean matches(Object list, int listGen, int regionUploadGen,
                               boolean faceCulling, int vertexStride,
                               float camX, float camY, float camZ) {
            if (!this.valid
                    || this.listIdentity != list
                    || this.listGeneration != listGen
                    || this.regionUploadGeneration != regionUploadGen
                    || this.useFaceCulling != faceCulling
                    || this.stride != vertexStride) {
                return false;
            }
            return !faceCulling || this.validBox.contains(camX, camY, camZ);
        }

        public boolean isEmpty() {
            return this.empty;
        }

        public void invalidate() {
            this.valid = false;
            this.listIdentity = null;
        }

        public void capture(Object list, int listGen, int regionUploadGen,
                            boolean faceCulling, int vertexStride,
                            MultiDrawBatch[] sourceBatches, boolean nonEmpty) {
            this.valid = false;
            this.listIdentity = list;
            this.listGeneration = listGen;
            this.regionUploadGeneration = regionUploadGen;
            this.useFaceCulling = faceCulling;
            this.stride = vertexStride;
            this.empty = !nonEmpty;

            if (!nonEmpty) {
                if (this.indexBatches != null) {
                    for (CompactIndexBatch b : this.indexBatches) {
                        if (b != null) {
                            b.clear();
                        }
                    }
                }
                this.valid = true;
                return;
            }

            int indexTypeCount = Sizes.INDEX_TYPE_COUNT;
            if (this.indexBatches == null) {
                this.indexBatches = new CompactIndexBatch[indexTypeCount];
            }
            for (int i = 0; i < indexTypeCount; i++) {
                MultiDrawBatch src = sourceBatches[i];
                if (src.isEmpty()) {
                    CompactIndexBatch existing = this.indexBatches[i];
                    if (existing != null) {
                        existing.clear();
                    }
                    continue;
                }
                CompactIndexBatch dst = this.indexBatches[i];
                if (dst == null) {
                    dst = new CompactIndexBatch();
                    this.indexBatches[i] = dst;
                }
                dst.copyFrom(src);
            }
            this.valid = true;
        }

        public void execute(CommandList commandList, GlTessellation tessellation) {
            CompactIndexBatch[] arr = this.indexBatches;
            if (arr == null) {
                return;
            }
            for (int i = 0; i < arr.length; i++) {
                CompactIndexBatch batch = arr[i];
                if (batch != null && batch.count > 0) {
                    try (DrawCommandList drawCommandList = commandList.beginTessellating(tessellation)) {
                        drawCommandList.multiDrawElementsBaseVertex(
                                batch.bufPointer, batch.bufCount, batch.bufBaseVertex, GlIndexType.VALUES[i]);
                    }
                }
            }
        }

        public void delete() {
            this.valid = false;
            this.listIdentity = null;
            this.empty = true;
            CompactIndexBatch[] arr = this.indexBatches;
            if (arr != null) {
                for (int i = 0; i < arr.length; i++) {
                    if (arr[i] != null) {
                        arr[i].delete();
                        arr[i] = null;
                    }
                }
                this.indexBatches = null;
            }
        }
    }

    private static final class CompactIndexBatch {
        private PointerBuffer bufPointer;
        private IntBuffer bufCount;
        private IntBuffer bufBaseVertex;
        private int capacity;
        int count;

        void clear() {
            this.count = 0;
        }

        void copyFrom(MultiDrawBatch src) {
            PointerBuffer srcPtr = src.getPointerBuffer();
            IntBuffer srcCnt = src.getCountBuffer();
            IntBuffer srcBase = src.getBaseVertexBuffer();
            int n = srcCnt.remaining();
            if (n <= 0) {
                this.count = 0;
                return;
            }
            ensureCapacity(n);
            this.bufPointer.position(0).limit(n);
            this.bufCount.position(0).limit(n);
            this.bufBaseVertex.position(0).limit(n);
            MemoryUtil.memCopy(MemoryUtil.memAddress(srcPtr), MemoryUtil.memAddress(this.bufPointer),
                    (long) n * Pointer.POINTER_SIZE);
            MemoryUtil.memCopy(MemoryUtil.memAddress(srcCnt), MemoryUtil.memAddress(this.bufCount),
                    (long) n * Integer.BYTES);
            MemoryUtil.memCopy(MemoryUtil.memAddress(srcBase), MemoryUtil.memAddress(this.bufBaseVertex),
                    (long) n * Integer.BYTES);
            this.count = n;
        }

        private void ensureCapacity(int required) {
            if (this.capacity >= required && !(this.capacity > 64 && required * 4 < this.capacity)) {
                return;
            }
            delete();
            int newCap = (required + 15) & ~15;
            PointerBuffer ptr = null;
            IntBuffer cnt = null;
            IntBuffer base = null;
            try {
                ptr = MemoryUtil.memAllocPointer(newCap);
                cnt = MemoryUtil.memAllocInt(newCap);
                base = MemoryUtil.memAllocInt(newCap);
            } catch (Throwable t) {
                if (base != null) {
                    MemoryUtil.memFree(base);
                }
                if (cnt != null) {
                    MemoryUtil.memFree(cnt);
                }
                if (ptr != null) {
                    // Use CustomBuffer.free() instead of MemoryUtil.memFree(PointerBuffer)
                    // for LWJGL 3.2.2 / 3.3.x binary compatibility.
                    ptr.free();
                }
                throw t;
            }
            this.bufPointer = ptr;
            this.bufCount = cnt;
            this.bufBaseVertex = base;
            this.capacity = newCap;
        }

        void delete() {
            if (this.bufPointer != null) {
                // Use CustomBuffer.free() instead of MemoryUtil.memFree(PointerBuffer):
                // LWJGL 3.2.3+ replaced memFree(PointerBuffer) with memFree(CustomBuffer),
                // breaking jars compiled against Forge 1.18.2's LWJGL 3.2.2 on LWJGL 3.3.x.
                this.bufPointer.free();
                this.bufPointer = null;
            }
            if (this.bufCount != null) {
                MemoryUtil.memFree(this.bufCount);
                this.bufCount = null;
            }
            if (this.bufBaseVertex != null) {
                MemoryUtil.memFree(this.bufBaseVertex);
                this.bufBaseVertex = null;
            }
            this.capacity = 0;
            this.count = 0;
        }
    }
}
