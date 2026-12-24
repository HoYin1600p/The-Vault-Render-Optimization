package dev.hoyin1600p.vault_render_optimization.client.staticvbo;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.hoyin1600p.vault_render_optimization.client.entitygpu.OculusExtendedEntity;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Bounded LRU cache of GPU-resident {@link VertexBuffer}s baked from rigid Minecraft
 * {@link ModelPart} subtrees in root-bone-local space.
 *
 * <p>Supports both standard entity shaders ({@code DefaultVertexFormat.NEW_ENTITY} or Oculus
 * {@code IrisVertexFormats.ENTITY}) and enchanted glint overlays ({@code POSITION_TEX} or shader
 * equivalent). Parts whose child sub-bones animate dynamically are automatically detected and
 * left on vanilla's CPU path to avoid VBO churn or visual mismatch.</p>
 */
public final class StaticModelPartVboCache {
    private static final Logger LOGGER = LogManager.getLogger(StaticModelPartVboCache.class);
    static final int MAX_TOTAL_VBOS = 512;
    private static final int DYNAMIC_CHILD_THRESHOLD = 3;
    // BufferBuilder multiplies its capacity argument by 6 internally (16384 -> 96 KiB reused across all bakes).
    private static final int INITIAL_BAKE_CAPACITY = 16384;

    private final LinkedHashMap<BaseKey, VertexBuffer> baseCache = new LinkedHashMap<>(128, 0.75F, true);
    private final LinkedHashMap<GlintKey, VertexBuffer> glintCache = new LinkedHashMap<>(64, 0.75F, true);
    private final Map<ModelPart, ChildMotionState> childMotion = Collections.synchronizedMap(new WeakHashMap<>());
    private final PoseStack bakePose = new PoseStack();
    private final int[] irisIdScratch = new int[2];

    private BufferBuilder bakeBuilder;
    private boolean baking;
    private int totalVbos;

    public boolean isBaking() {
        return baking;
    }

    public int size() {
        return totalVbos;
    }

    public void closeAll() {
        for (VertexBuffer vbo : baseCache.values()) {
            vbo.close();
        }
        baseCache.clear();
        for (VertexBuffer vbo : glintCache.values()) {
            vbo.close();
        }
        glintCache.clear();
        childMotion.clear();
        totalVbos = 0;
    }

    BufferBuilder acquireBakeBuilder(Supplier<BufferBuilder> factory) {
        if (baking) {
            return null;
        }
        if (bakeBuilder == null) {
            bakeBuilder = factory.get();
        }
        return bakeBuilder;
    }

    private static boolean isExtendedFormat(VertexFormat format) {
        return format != DefaultVertexFormat.NEW_ENTITY && format != DefaultVertexFormat.POSITION_TEX;
    }

    private static boolean readIrisIds(VertexFormat format, int[] out) {
        if (!isExtendedFormat(format)) {
            out[0] = 0;
            out[1] = 0;
            return true;
        }
        if (!OculusExtendedEntity.installed()) {
            return false;
        }
        try {
            out[0] = OculusExtendedEntity.idsWord();
            out[1] = OculusExtendedEntity.itemWord();
            return true;
        } catch (RuntimeException | LinkageError ignored) {
            return false;
        }
    }

    /**
     * Evaluates a root {@link ModelPart}'s child subtree for static-VBO eligibility.
     *
     * @return a {@link SubtreeCheck} with {@code eligible = true} and the child pose hash, or
     *         {@code eligible = false} if the part has no visible cubes or animates child bones.
     */
    public SubtreeCheck inspectSubtree(ModelPart root) {
        if (root == null || !root.visible) {
            return SubtreeCheck.INELIGIBLE;
        }
        int visibleCubes = root.cubes.size();
        long hash = 1469598103934665603L;
        if (!root.children.isEmpty()) {
            HashCursor cursor = new HashCursor(hash, visibleCubes);
            hashChildren(root, cursor);
            hash = cursor.hash;
            visibleCubes = cursor.visibleCubes;
        }
        if (visibleCubes == 0) {
            return SubtreeCheck.INELIGIBLE;
        }

        // Detect armor/entity parts that mutate child bone transforms every frame so we never churn VBOs.
        ChildMotionState state = childMotion.get(root);
        if (state == null) {
            childMotion.put(root, new ChildMotionState(hash));
        } else {
            if (state.dynamic) {
                return SubtreeCheck.INELIGIBLE;
            }
            if (state.lastHash != hash) {
                state.lastHash = hash;
                state.changes++;
                if (state.changes >= DYNAMIC_CHILD_THRESHOLD) {
                    state.dynamic = true;
                    evictPart(root);
                    return SubtreeCheck.INELIGIBLE;
                }
            }
        }
        return new SubtreeCheck(true, hash, visibleCubes);
    }

    public VertexBuffer getOrBakeBase(
            ModelPart root,
            long childPoseHash,
            int estimatedCubes,
            VertexFormat targetFormat,
            int packedLight,
            int packedOverlay,
            float red,
            float green,
            float blue,
            float alpha
    ) {
        return getOrBakeBase(root, childPoseHash, estimatedCubes, targetFormat, null,
                packedLight, packedOverlay, red, green, blue, alpha);
    }

    public VertexBuffer getOrBakeBase(
            ModelPart root,
            long childPoseHash,
            int estimatedCubes,
            VertexFormat targetFormat,
            TextureAtlasSprite sprite,
            int packedLight,
            int packedOverlay,
            float red,
            float green,
            float blue,
            float alpha
    ) {
        if (!readIrisIds(targetFormat, irisIdScratch)) {
            return null;
        }
        int packedColor = packRgba(red, green, blue, alpha);
        BaseKey key = new BaseKey(System.identityHashCode(root), root, childPoseHash, targetFormat, sprite,
                packedLight, packedOverlay, packedColor, irisIdScratch[0], irisIdScratch[1]);
        VertexBuffer existing = baseCache.get(key);
        if (existing != null) {
            return existing;
        }
        VertexBuffer uploaded = bakePart(root, targetFormat, sprite,
                packedLight, packedOverlay, red, green, blue, alpha);
        if (uploaded == null) {
            return null;
        }
        baseCache.put(key, uploaded);
        totalVbos++;
        enforceBudget();
        return uploaded;
    }

    public VertexBuffer getOrBakeGlint(
            ModelPart root,
            long childPoseHash,
            int estimatedCubes,
            VertexFormat targetFormat
    ) {
        if (!readIrisIds(targetFormat, irisIdScratch)) {
            return null;
        }
        GlintKey key = new GlintKey(System.identityHashCode(root), root, childPoseHash, targetFormat,
                irisIdScratch[0], irisIdScratch[1]);
        VertexBuffer existing = glintCache.get(key);
        if (existing != null) {
            return existing;
        }
        VertexBuffer uploaded = bakePart(root, targetFormat, null, 0, 0, 1.0F, 1.0F, 1.0F, 1.0F);
        if (uploaded == null) {
            return null;
        }
        glintCache.put(key, uploaded);
        totalVbos++;
        enforceBudget();
        return uploaded;
    }

    private VertexBuffer bakePart(
            ModelPart root,
            VertexFormat targetFormat,
            TextureAtlasSprite sprite,
            int packedLight,
            int packedOverlay,
            float red,
            float green,
            float blue,
            float alpha
    ) {
        RenderSystem.assertOnRenderThread();
        BufferBuilder builder = acquireBakeBuilder(() -> new BufferBuilder(INITIAL_BAKE_CAPACITY));
        if (builder == null) {
            return null;
        }

        float origX = root.x;
        float origY = root.y;
        float origZ = root.z;
        float origXRot = root.xRot;
        float origYRot = root.yRot;
        float origZRot = root.zRot;

        baking = true;
        boolean uploaded = false;
        try {
            root.x = 0.0F;
            root.y = 0.0F;
            root.z = 0.0F;
            root.xRot = 0.0F;
            root.yRot = 0.0F;
            root.zRot = 0.0F;

            StaticVboIrisCompat.beginBufferForFormat(builder, VertexFormat.Mode.QUADS, targetFormat);
            VertexConsumer target = sprite != null ? sprite.wrap(builder) : builder;
            bakePose.pushPose();
            try {
                root.render(bakePose, target, packedLight, packedOverlay, red, green, blue, alpha);
            } finally {
                bakePose.popPose();
            }
            builder.end();

            VertexBuffer vbo = new VertexBuffer();
            try {
                vbo.upload(builder);
                uploaded = true;
                return vbo;
            } catch (RuntimeException | LinkageError error) {
                vbo.close();
                throw error;
            }
        } finally {
            if (!uploaded) {
                resetFailedBakeBuilder(builder);
            }
            root.x = origX;
            root.y = origY;
            root.z = origZ;
            root.xRot = origXRot;
            root.yRot = origYRot;
            root.zRot = origZRot;
            baking = false;
        }
    }

    private void resetFailedBakeBuilder(BufferBuilder builder) {
        if (builder.building()) {
            try {
                builder.end();
            } catch (RuntimeException endFailure) {
                LOGGER.debug("Failed to end static model-part bake buffer during cleanup", endFailure);
            }
        }
        try {
            builder.discard();
        } catch (RuntimeException discardFailure) {
            LOGGER.debug("Failed to discard static model-part bake buffer during cleanup", discardFailure);
        }
        if (builder.building() && bakeBuilder == builder) {
            // BufferBuilder.discard() does not clear the building flag in 1.18.2.
            bakeBuilder = null;
        }
    }

    private void evictPart(ModelPart part) {
        Iterator<Map.Entry<BaseKey, VertexBuffer>> bit = baseCache.entrySet().iterator();
        while (bit.hasNext()) {
            Map.Entry<BaseKey, VertexBuffer> entry = bit.next();
            if (entry.getKey().part == part) {
                entry.getValue().close();
                bit.remove();
                totalVbos--;
            }
        }
        Iterator<Map.Entry<GlintKey, VertexBuffer>> git = glintCache.entrySet().iterator();
        while (git.hasNext()) {
            Map.Entry<GlintKey, VertexBuffer> entry = git.next();
            if (entry.getKey().part == part) {
                entry.getValue().close();
                git.remove();
                totalVbos--;
            }
        }
    }

    private void enforceBudget() {
        while (totalVbos > MAX_TOTAL_VBOS) {
            if (baseCache.size() >= glintCache.size() && !baseCache.isEmpty()) {
                Iterator<Map.Entry<BaseKey, VertexBuffer>> it = baseCache.entrySet().iterator();
                Map.Entry<BaseKey, VertexBuffer> eldest = it.next();
                eldest.getValue().close();
                it.remove();
                totalVbos--;
            } else if (!glintCache.isEmpty()) {
                Iterator<Map.Entry<GlintKey, VertexBuffer>> it = glintCache.entrySet().iterator();
                Map.Entry<GlintKey, VertexBuffer> eldest = it.next();
                eldest.getValue().close();
                it.remove();
                totalVbos--;
            } else {
                break;
            }
        }
    }

    private static void hashChildren(ModelPart parent, HashCursor cursor) {
        for (ModelPart child : parent.children.values()) {
            cursor.mix(child.visible ? 1 : 0);
            if (!child.visible) {
                continue;
            }
            cursor.mix(Float.floatToIntBits(child.x));
            cursor.mix(Float.floatToIntBits(child.y));
            cursor.mix(Float.floatToIntBits(child.z));
            cursor.mix(Float.floatToIntBits(child.xRot));
            cursor.mix(Float.floatToIntBits(child.yRot));
            cursor.mix(Float.floatToIntBits(child.zRot));
            cursor.visibleCubes += child.cubes.size();
            if (!child.children.isEmpty()) {
                hashChildren(child, cursor);
            }
        }
    }

    static int packRgba(float r, float g, float b, float a) {
        int ri = Math.max(0, Math.min(255, Math.round(r * 255.0F)));
        int gi = Math.max(0, Math.min(255, Math.round(g * 255.0F)));
        int bi = Math.max(0, Math.min(255, Math.round(b * 255.0F)));
        int ai = Math.max(0, Math.min(255, Math.round(a * 255.0F)));
        return (ai << 24) | (ri << 16) | (gi << 8) | bi;
    }

    public record SubtreeCheck(boolean eligible, long childPoseHash, int visibleCubes) {
        static final SubtreeCheck INELIGIBLE = new SubtreeCheck(false, 0L, 0);
    }

    private static final class HashCursor {
        long hash;
        int visibleCubes;

        HashCursor(long hash, int visibleCubes) {
            this.hash = hash;
            this.visibleCubes = visibleCubes;
        }

        void mix(int value) {
            hash ^= value;
            hash *= 1099511628211L;
        }
    }

    private static final class ChildMotionState {
        long lastHash;
        int changes;
        boolean dynamic;

        ChildMotionState(long initialHash) {
            this.lastHash = initialHash;
        }
    }

    static final class BaseKey {
        final int identityHash;
        final ModelPart part;
        final long childPoseHash;
        final VertexFormat format;
        final TextureAtlasSprite sprite;
        final int packedLight;
        final int packedOverlay;
        final int packedColor;
        final int irisIds;
        final int irisItem;
        final int hashCode;

        BaseKey(int identityHash, ModelPart part, long childPoseHash, VertexFormat format, TextureAtlasSprite sprite,
                int packedLight, int packedOverlay, int packedColor, int irisIds, int irisItem) {
            this.identityHash = identityHash;
            this.part = part;
            this.childPoseHash = childPoseHash;
            this.format = format;
            this.sprite = sprite;
            this.packedLight = packedLight;
            this.packedOverlay = packedOverlay;
            this.packedColor = packedColor;
            this.irisIds = irisIds;
            this.irisItem = irisItem;
            int h = identityHash;
            h = 31 * h + Long.hashCode(childPoseHash);
            h = 31 * h + System.identityHashCode(format);
            h = 31 * h + System.identityHashCode(sprite);
            h = 31 * h + packedLight;
            h = 31 * h + packedOverlay;
            h = 31 * h + packedColor;
            h = 31 * h + irisIds;
            h = 31 * h + irisItem;
            this.hashCode = h;
        }

        @Override
        public int hashCode() {
            return hashCode;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof BaseKey other)) return false;
            return this.part == other.part
                    && this.childPoseHash == other.childPoseHash
                    && this.format == other.format
                    && this.sprite == other.sprite
                    && this.packedLight == other.packedLight
                    && this.packedOverlay == other.packedOverlay
                    && this.packedColor == other.packedColor
                    && this.irisIds == other.irisIds
                    && this.irisItem == other.irisItem;
        }
    }

    static final class GlintKey {
        final int identityHash;
        final ModelPart part;
        final long childPoseHash;
        final VertexFormat format;
        final int irisIds;
        final int irisItem;
        final int hashCode;

        GlintKey(int identityHash, ModelPart part, long childPoseHash, VertexFormat format, int irisIds, int irisItem) {
            this.identityHash = identityHash;
            this.part = part;
            this.childPoseHash = childPoseHash;
            this.format = format;
            this.irisIds = irisIds;
            this.irisItem = irisItem;
            int h = identityHash;
            h = 31 * h + Long.hashCode(childPoseHash);
            h = 31 * h + System.identityHashCode(format);
            h = 31 * h + irisIds;
            h = 31 * h + irisItem;
            this.hashCode = h;
        }

        @Override
        public int hashCode() {
            return hashCode;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof GlintKey other)) return false;
            return this.part == other.part
                    && this.childPoseHash == other.childPoseHash
                    && this.format == other.format
                    && this.irisIds == other.irisIds
                    && this.irisItem == other.irisItem;
        }
    }
}
