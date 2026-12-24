package dev.hoyin1600p.vault_render_optimization.client.staticvbo.geckolib;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Matrix3f;
import com.mojang.math.Matrix4f;
import com.mojang.math.Vector3f;
import com.mojang.math.Vector4f;
import dev.hoyin1600p.vault_render_optimization.VaultRenderOptimization;
import dev.hoyin1600p.vault_render_optimization.client.entitygpu.GpuEntityModels;
import dev.hoyin1600p.vault_render_optimization.client.entitygpu.OculusExtendedEntity;
import dev.hoyin1600p.vault_render_optimization.client.staticvbo.StaticVboDrawSession;
import dev.hoyin1600p.vault_render_optimization.client.staticvbo.StaticVboIrisCompat;
import dev.hoyin1600p.vault_render_optimization.client.staticvbo.StaticVboRenderTypeHolder;
import dev.hoyin1600p.vault_render_optimization.config.ClientOptimizationConfig;
import java.lang.reflect.Method;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import software.bernie.geckolib3.geo.render.built.GeoBone;
import software.bernie.geckolib3.geo.render.built.GeoCube;
import software.bernie.geckolib3.geo.render.built.GeoQuad;
import software.bernie.geckolib3.geo.render.built.GeoVertex;
import software.bernie.geckolib3.renderers.geo.IGeoRenderer;
import software.bernie.geckolib3.util.RenderUtils;

/**
 * Opt-in static GPU-VBO channel for GeckoLib 3 entities (Vault Hunters mobs/bosses/champions,
 * modded GeckoLib mobs) and GeckoLib 3 block entities.
 *
 * <p>Uploads each rigid {@link GeoBone}'s {@code childCubes} once to a bounded LRU
 * {@link VertexBuffer} in bone-local space and draws via {@link StaticVboDrawSession} (or queues
 * into {@link StaticInstancedQueue} when instanced batching is enabled). Works standalone without
 * OpenGL 4.3 compute shaders and supports both vanilla and upstream Oculus/Iris shader packs.</p>
 */
public final class StaticGeckoLibVboRenderer {
    static final int MAX_VBOS = 512;
    private static final int MIN_CUBES_SHADERS = 2;
    private static final int MIN_CUBES_VANILLA = 1;
    // BufferBuilder multiplies its capacity argument by 6 internally (16384 -> 96 KiB reused across all bakes).
    private static final int INITIAL_BAKE_CAPACITY = 16384;

    private static final LinkedHashMap<BoneKey, VertexBuffer> CACHE = new LinkedHashMap<>(128, 0.75F, true);
    private static final StaticVboDrawSession SESSION = new StaticVboDrawSession();
    private static final PoseStack BAKE_POSE = new PoseStack();
    private static final int[] IRIS_ID_SCRATCH = new int[2];

    /** Renderer classes declaring custom cube or quad rendering stay on GeckoLib's CPU path. */
    private static final ClassValue<Boolean> OVERRIDES = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && !c.getName().startsWith("software.bernie.geckolib3."); c = c.getSuperclass()) {
                for (Method method : c.getDeclaredMethods()) {
                    String name = method.getName();
                    if (name.equals("renderCube") || name.equals("createVerticesOfQuad")) {
                        VaultRenderOptimization.LOGGER.info(
                                "Static GeckoLib VBOs: {} declares {}; its cubes stay on the CPU",
                                type.getName(), name);
                        return true;
                    }
                }
            }
            return false;
        }
    };

    private static BufferBuilder bakeBuilder;
    private static boolean baking;
    private static boolean unavailable;
    private static int scopeDepth;
    private static int callDepth;
    private static boolean[] enteredStack = new boolean[16];
    private static MultiBufferSource scopeBuffer;
    private static boolean scopeIrisWrapped;

    private StaticGeckoLibVboRenderer() {
    }

    public static boolean isAvailable() {
        return !unavailable;
    }

    public static int cachedVboCount() {
        return CACHE.size();
    }

    public static void resetScope() {
        if (SESSION.isActive()) {
            SESSION.close();
        }
        scopeDepth = 0;
        callDepth = 0;
        scopeBuffer = null;
        scopeIrisWrapped = false;
        baking = false;
    }

    public static void onResourceManagerReload() {
        unavailable = false;
        resetScope();
        closeAll();
    }

    public static void onConfigDisabled() {
        if (CACHE.isEmpty() && scopeDepth == 0 && callDepth == 0 && !SESSION.isActive()) {
            return;
        }
        if (RenderSystem.isOnRenderThread()) {
            resetScope();
            closeAll();
        } else {
            RenderSystem.recordRenderCall(() -> {
                resetScope();
                closeAll();
            });
        }
    }

    static BufferBuilder acquireBakeBuilder(Supplier<BufferBuilder> factory) {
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

    private static void closeAll() {
        for (VertexBuffer vbo : CACHE.values()) {
            vbo.close();
        }
        CACHE.clear();
    }

    public static void beginRender(MultiBufferSource buffer) {
        if (!RenderSystem.isOnRenderThread()) {
            return;
        }
        // Yield whenever VRO's single-batch GL 4.3 compute path is active: compute preserves
        // Oculus's single batched draw call and beats per-bone static VBOs on supported GPUs.
        boolean entered = !unavailable
                && ClientOptimizationConfig.optimizationsEnabled()
                && ClientOptimizationConfig.gpuStaticGeckolibVbos
                && !GpuEntityModels.frameActive()
                && StaticVboDrawSession.isEnvironmentEligible(buffer);
        if (callDepth == enteredStack.length) {
            enteredStack = java.util.Arrays.copyOf(enteredStack, enteredStack.length * 2);
        }
        enteredStack[callDepth++] = entered;
        if (!entered) {
            return;
        }
        if (scopeDepth == 0) {
            scopeBuffer = buffer;
            scopeIrisWrapped = StaticVboDrawSession.isIrisEntityWrapped(buffer);
        }
        scopeDepth++;
    }

    public static void endRender() {
        if (!RenderSystem.isOnRenderThread() || callDepth <= 0) {
            return;
        }
        boolean entered = enteredStack[--callDepth];
        if (!entered || scopeDepth <= 0) {
            return;
        }
        scopeDepth--;
        if (scopeDepth == 0) {
            SESSION.close();
            scopeBuffer = null;
            scopeIrisWrapped = false;
        }
    }

    /**
     * Attempts to draw {@code bone}'s cubes from a cached GPU VBO and recurse into its child bones.
     *
     * @return {@code true} when handled so GeckoLib's CPU {@code renderRecursively} can cancel
     */
    public static boolean tryRenderBone(
            IGeoRenderer<?> renderer,
            GeoBone bone,
            PoseStack poseStack,
            VertexConsumer consumer,
            int packedLight,
            int packedOverlay,
            float red,
            float green,
            float blue,
            float alpha
    ) {
        if (callDepth <= 0 || !enteredStack[callDepth - 1] || scopeDepth <= 0 || unavailable
                || bone == null || consumer == null) {
            return false;
        }
        if (bone.isHidden()) {
            return false;
        }
        if (bone.cubesAreHidden() || bone.childCubes == null || bone.childCubes.isEmpty()) {
            return false;
        }
        // Matrix-driven bones, tracked xforms, and renderers overriding cube/quad emission must run GeckoLib's path.
        if (bone.rotMat != null || bone.isTrackingXform() || (renderer != null && OVERRIDES.get(renderer.getClass()))) {
            SESSION.close();
            return false;
        }
        if (!(consumer instanceof StaticVboRenderTypeHolder holder)) {
            SESSION.close();
            return false;
        }
        RenderType renderType = holder.vro$getRenderType();
        if (renderType == null || renderType.sortOnUpload) {
            SESSION.close();
            return false;
        }
        boolean shadersActive = StaticVboIrisCompat.isExtendedFormatActive();
        int minCubes = shadersActive ? MIN_CUBES_SHADERS : MIN_CUBES_VANILLA;
        if (bone.childCubes.size() < minCubes) {
            SESSION.close();
            return false;
        }

        boolean irisWrappedType = StaticVboIrisCompat.isIrisWrappedRenderType(renderType);
        if (!SESSION.ensureRenderType(renderType, scopeIrisWrapped)) {
            return false;
        }

        VertexFormat targetFormat = SESSION.format();
        if (targetFormat == null || !StaticVboIrisCompat.canBuildVboForFormat(targetFormat)) {
            SESSION.close();
            return false;
        }

        VertexBuffer vbo;
        try {
            vbo = getOrBakeBone(bone, targetFormat, packedLight, packedOverlay, red, green, blue, alpha);
        } catch (RuntimeException | LinkageError error) {
            SESSION.close();
            closeAll();
            unavailable = true;
            return false;
        }
        if (vbo == null) {
            SESSION.close();
            return false;
        }

        poseStack.pushPose();
        try {
            RenderUtils.prepMatrixForBone(poseStack, bone);
            try {
                SESSION.draw(vbo, poseStack.last());
            } finally {
                // Close Iris-wrapped render types before recursing into child bones/layers so GbufferPrograms never nests.
                if (irisWrappedType) {
                    SESSION.close();
                }
            }

            if (!bone.childBonesAreHiddenToo() && bone.childBones != null) {
                for (GeoBone child : bone.childBones) {
                    renderer.renderRecursively(child, poseStack, consumer, packedLight, packedOverlay, red, green, blue, alpha);
                }
            }
        } finally {
            poseStack.popPose();
        }
        return true;
    }

    private static VertexBuffer getOrBakeBone(
            GeoBone bone,
            VertexFormat targetFormat,
            int packedLight,
            int packedOverlay,
            float red,
            float green,
            float blue,
            float alpha
    ) {
        if (!readIrisIds(targetFormat, IRIS_ID_SCRATCH)) {
            return null;
        }
        int packedColor = packRgba(red, green, blue, alpha);
        BoneKey key = new BoneKey(System.identityHashCode(bone), bone, targetFormat, packedLight, packedOverlay,
                packedColor, IRIS_ID_SCRATCH[0], IRIS_ID_SCRATCH[1]);
        VertexBuffer existing = CACHE.get(key);
        if (existing != null) {
            return existing;
        }
        VertexBuffer uploaded = bakeBone(bone.childCubes, targetFormat, packedLight, packedOverlay, red, green, blue, alpha);
        if (uploaded == null) {
            return null;
        }
        CACHE.put(key, uploaded);
        while (CACHE.size() > MAX_VBOS) {
            Iterator<Map.Entry<BoneKey, VertexBuffer>> it = CACHE.entrySet().iterator();
            Map.Entry<BoneKey, VertexBuffer> eldest = it.next();
            eldest.getValue().close();
            it.remove();
        }
        return uploaded;
    }

    private static VertexBuffer bakeBone(
            List<GeoCube> cubes,
            VertexFormat targetFormat,
            int packedLight,
            int packedOverlay,
            float red,
            float green,
            float blue,
            float alpha
    ) {
        int quadCount = 0;
        for (GeoCube cube : cubes) {
            if (cube == null || cube.quads == null) continue;
            for (GeoQuad quad : cube.quads) {
                if (quad != null && quad.vertices != null && quad.vertices.length == 4 && quad.normal != null) {
                    quadCount++;
                }
            }
        }
        if (quadCount == 0) {
            return null;
        }

        BufferBuilder builder = acquireBakeBuilder(() -> new BufferBuilder(INITIAL_BAKE_CAPACITY));
        if (builder == null) {
            return null;
        }

        baking = true;
        boolean uploaded = false;
        try {
            StaticVboIrisCompat.beginBufferForFormat(builder, VertexFormat.Mode.QUADS, targetFormat);
            for (GeoCube cube : cubes) {
                if (cube == null || cube.quads == null) continue;
                BAKE_POSE.pushPose();
                try {
                    RenderUtils.translateToPivotPoint(BAKE_POSE, cube);
                    RenderUtils.rotateMatrixAroundCube(BAKE_POSE, cube);
                    RenderUtils.translateAwayFromPivotPoint(BAKE_POSE, cube);
                    Matrix4f poseMat = BAKE_POSE.last().pose();
                    Matrix3f normMat = BAKE_POSE.last().normal();

                    boolean flipX = cube.size != null && (cube.size.y() == 0.0F || cube.size.z() == 0.0F);
                    boolean flipY = cube.size != null && (cube.size.x() == 0.0F || cube.size.z() == 0.0F);
                    boolean flipZ = cube.size != null && (cube.size.x() == 0.0F || cube.size.y() == 0.0F);

                    for (GeoQuad quad : cube.quads) {
                        if (quad == null || quad.vertices == null || quad.vertices.length != 4 || quad.normal == null) {
                            continue;
                        }
                        Vector3f normal = quad.normal.copy();
                        normal.transform(normMat);
                        if (flipX && normal.x() < 0.0F) normal.mul(-1.0F, 1.0F, 1.0F);
                        if (flipY && normal.y() < 0.0F) normal.mul(1.0F, -1.0F, 1.0F);
                        if (flipZ && normal.z() < 0.0F) normal.mul(1.0F, 1.0F, -1.0F);

                        for (GeoVertex vertex : quad.vertices) {
                            if (vertex == null || vertex.position == null) continue;
                            Vector4f pos = new Vector4f(vertex.position.x(), vertex.position.y(), vertex.position.z(), 1.0F);
                            pos.transform(poseMat);
                            builder.vertex(pos.x(), pos.y(), pos.z(), red, green, blue, alpha,
                                    vertex.textureU, vertex.textureV, packedOverlay, packedLight,
                                    normal.x(), normal.y(), normal.z());
                        }
                    }
                } finally {
                    BAKE_POSE.popPose();
                }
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
            baking = false;
        }
    }

    private static void resetFailedBakeBuilder(BufferBuilder builder) {
        if (builder.building()) {
            try {
                builder.end();
            } catch (RuntimeException endFailure) {
                VaultRenderOptimization.LOGGER.debug(
                        "Failed to end static GeckoLib bake buffer during cleanup", endFailure);
            }
        }
        try {
            builder.discard();
        } catch (RuntimeException discardFailure) {
            VaultRenderOptimization.LOGGER.debug(
                    "Failed to discard static GeckoLib bake buffer during cleanup", discardFailure);
        }
        if (builder.building() && bakeBuilder == builder) {
            // BufferBuilder.discard() does not clear the building flag in 1.18.2.
            bakeBuilder = null;
        }
    }

    static int packRgba(float r, float g, float b, float a) {
        int ri = Math.max(0, Math.min(255, Math.round(r * 255.0F)));
        int gi = Math.max(0, Math.min(255, Math.round(g * 255.0F)));
        int bi = Math.max(0, Math.min(255, Math.round(b * 255.0F)));
        int ai = Math.max(0, Math.min(255, Math.round(a * 255.0F)));
        return (ai << 24) | (ri << 16) | (gi << 8) | bi;
    }

    static final class BoneKey {
        final int identityHash;
        final GeoBone bone;
        final VertexFormat format;
        final int packedLight;
        final int packedOverlay;
        final int packedColor;
        final int irisIds;
        final int irisItem;
        final int hashCode;

        BoneKey(int identityHash, GeoBone bone, VertexFormat format, int packedLight, int packedOverlay,
                int packedColor, int irisIds, int irisItem) {
            this.identityHash = identityHash;
            this.bone = bone;
            this.format = format;
            this.packedLight = packedLight;
            this.packedOverlay = packedOverlay;
            this.packedColor = packedColor;
            this.irisIds = irisIds;
            this.irisItem = irisItem;
            int h = identityHash;
            h = 31 * h + System.identityHashCode(format);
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
            if (!(obj instanceof BoneKey other)) return false;
            return this.bone == other.bone
                    && this.format == other.format
                    && this.packedLight == other.packedLight
                    && this.packedOverlay == other.packedOverlay
                    && this.packedColor == other.packedColor
                    && this.irisIds == other.irisIds
                    && this.irisItem == other.irisItem;
        }
    }
}
