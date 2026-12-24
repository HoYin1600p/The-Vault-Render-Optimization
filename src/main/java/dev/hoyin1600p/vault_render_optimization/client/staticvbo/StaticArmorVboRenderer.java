package dev.hoyin1600p.vault_render_optimization.client.staticvbo;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Matrix3f;
import com.mojang.math.Matrix4f;
import com.mojang.math.Vector3f;
import dev.hoyin1600p.vault_render_optimization.client.entitygpu.GpuEntityAudit;
import dev.hoyin1600p.vault_render_optimization.config.ClientOptimizationConfig;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Opt-in static GPU-VBO channel for {@code HumanoidArmorLayer} models (vanilla armor, Vault Hunters
 * 3D transmog {@code ArmorLayers}, and modded {@code ModelPart}-based armor, including enchanted
 * glint overlays).
 *
 * <p>100% standalone on plain Forge 1.18.2 (no GL 4.3 compute shader, no Embeddium, no Oculus
 * required) while automatically supporting standard upstream Oculus/Iris shader packs (handling
 * {@code EntityRenderDispatcher$$Lambda} + {@code EntityRenderStateShard.INSTANCE} and skipping
 * shadow passes and {@code OutlineBufferSource} cleanly).</p>
 */
public final class StaticArmorVboRenderer {
    static final int MIN_CUBES_SHADERS = 12;
    static final int MIN_CUBES_VANILLA = 6;

    private static final String[] SAMPLER_NAMES = {
            "Sampler0", "Sampler1", "Sampler2", "Sampler3", "Sampler4", "Sampler5",
            "Sampler6", "Sampler7", "Sampler8", "Sampler9", "Sampler10", "Sampler11"
    };

    private static final StaticModelPartVboCache CACHE = new StaticModelPartVboCache();
    private static boolean vboUnavailable;
    private static boolean xaeroChecked;
    private static MethodHandle xaeroTracingHandle;

    // Active scope state on the render thread (zero allocation per armor piece).
    private static boolean scopeActive;
    private static boolean scopeBaseRenderStateActive;
    private static boolean scopeIrisEntityWrapped;
    private static MultiBufferSource scopeBuffer;
    private static RenderType scopeBaseRenderType;
    private static boolean scopeGlint;
    private static ShaderInstance scopeShader;
    private static VertexFormat scopeFormat;
    private static boolean scopeExtendedShader;
    private static boolean scopeVanillaApplied;
    private static boolean scopeEntityShardActive;
    private static Matrix4f scopeBaseModelView;
    private static Vector3f scopeOrigLight0;
    private static Vector3f scopeOrigLight1;
    private static final List<PendingGlint> PENDING_GLINTS = new ArrayList<>(8);

    // Marker consumer passed into model.renderToBuffer so any non-ModelPart fallback still routes cleanly.
    private static final VertexConsumer LAZY_FALLBACK_MARKER = new LazyFallbackConsumer();
    private static VertexConsumer lazyFallbackReal;

    private StaticArmorVboRenderer() {
    }

    static int minCubes(boolean extendedShader) {
        return extendedShader ? MIN_CUBES_SHADERS : MIN_CUBES_VANILLA;
    }

    public static boolean isAvailable() {
        return !vboUnavailable;
    }

    public static boolean isBaking() {
        return CACHE.isBaking();
    }

    public static boolean isScopeActive() {
        return scopeActive && !CACHE.isBaking();
    }

    public static void resetScope() {
        if (!scopeActive && !scopeBaseRenderStateActive && !scopeEntityShardActive && PENDING_GLINTS.isEmpty()) {
            return;
        }
        teardownBasePass(true);
        PENDING_GLINTS.clear();
    }

    public static void onResourceManagerReload() {
        vboUnavailable = false;
        resetScope();
        CACHE.closeAll();
    }

    public static void onConfigDisabled() {
        if (CACHE.size() == 0 && !scopeActive && !scopeBaseRenderStateActive) {
            return;
        }
        if (RenderSystem.isOnRenderThread()) {
            resetScope();
            CACHE.closeAll();
        } else {
            RenderSystem.recordRenderCall(() -> {
                resetScope();
                CACHE.closeAll();
            });
        }
    }

    public static int cachedVboCount() {
        return CACHE.size();
    }

    /**
     * Attempts to render an armor model via static GPU VBOs. Returns {@code true} when handled so
     * {@code HumanoidArmorLayer.renderModel} can cancel vanilla CPU emission.
     */
    public static boolean renderArmorModel(
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight,
            boolean glint,
            Model model,
            float red,
            float green,
            float blue,
            ResourceLocation armorTexture
    ) {
        if (vboUnavailable
                || scopeActive
                || !ClientOptimizationConfig.optimizationsEnabled()
                || !ClientOptimizationConfig.gpuStaticArmorVbos
                || !RenderSystem.isOnRenderThread()) {
            return false;
        }
        if (model == null || armorTexture == null || buffer == null
                || buffer instanceof OutlineBufferSource
                || StaticVboIrisCompat.isShadowPass()
                || isXaeroTracing()) {
            return false;
        }

        boolean irisEntityWrapped = !(buffer instanceof MultiBufferSource.BufferSource)
                && StaticVboIrisCompat.isExtendedFormatActive();
        RenderType baseType = RenderType.armorCutoutNoCull(armorTexture);

        scopeActive = true;
        scopeBaseRenderStateActive = false;
        scopeIrisEntityWrapped = irisEntityWrapped;
        scopeBuffer = buffer;
        scopeBaseRenderType = baseType;
        scopeGlint = glint;
        scopeShader = null;
        scopeFormat = null;
        scopeExtendedShader = false;
        scopeVanillaApplied = false;
        scopeEntityShardActive = false;
        scopeBaseModelView = null;
        scopeOrigLight0 = null;
        scopeOrigLight1 = null;
        lazyFallbackReal = null;
        PENDING_GLINTS.clear();

        try {
            if (!enterBaseRenderState(baseType, irisEntityWrapped, true)) {
                return false;
            }
            model.renderToBuffer(poseStack, LAZY_FALLBACK_MARKER, packedLight, OverlayTexture.NO_OVERLAY, red, green, blue, 1.0F);
        } finally {
            teardownBasePass(true);
        }

        if (glint && !PENDING_GLINTS.isEmpty()) {
            renderPendingGlints(irisEntityWrapped);
        }
        PENDING_GLINTS.clear();
        return true;
    }

    private static boolean enterBaseRenderState(RenderType baseType, boolean irisEntityWrapped, boolean initial) {
        boolean alreadyWrapped = StaticVboIrisCompat.isIrisWrappedRenderType(baseType);
        if (alreadyWrapped && StaticVboIrisCompat.isGbufferPhaseActive()) {
            return false;
        }
        boolean entityShard = !alreadyWrapped && irisEntityWrapped && StaticVboIrisCompat.setupEntityRenderState();
        scopeEntityShardActive = entityShard;
        try {
            baseType.setupRenderState();
        } catch (RuntimeException | LinkageError failure) {
            if (entityShard) {
                StaticVboIrisCompat.clearEntityRenderState();
                scopeEntityShardActive = false;
            }
            return false;
        }
        scopeBaseRenderStateActive = true;
        ShaderInstance shader = RenderSystem.getShader();
        if (shader == null || !StaticVboIrisCompat.canBuildVboForFormat(shader.getVertexFormat())) {
            clearBaseRenderState();
            return false;
        }
        VertexFormat format = shader.getVertexFormat();
        if (!initial && format != scopeFormat) {
            clearBaseRenderState();
            return false;
        }
        boolean extended = StaticVboIrisCompat.isExtendedShader(shader, format);
        scopeShader = shader;
        scopeFormat = format;
        scopeExtendedShader = extended;
        if (initial) {
            scopeBaseModelView = RenderSystem.getModelViewMatrix().copy();
        }
        scopeOrigLight0 = null;
        scopeOrigLight1 = null;
        if (!extended) {
            RenderSystem.setupShaderLights(shader);
            if (shader.LIGHT0_DIRECTION != null && shader.LIGHT1_DIRECTION != null) {
                scopeOrigLight0 = readVec3(shader.LIGHT0_DIRECTION.getFloatBuffer());
                scopeOrigLight1 = readVec3(shader.LIGHT1_DIRECTION.getFloatBuffer());
            }
            prepareAndApplyVanillaShaderOnce(shader);
            scopeVanillaApplied = true;
        }
        return true;
    }

    /**
     * Called from {@code ModelPartGpuMixin} when {@link #isScopeActive()} is true. Intercepts each
     * top-level armor bone drawn inside {@code model.renderToBuffer} and renders it from its cached
     * GPU VBO instead of emitting CPU quads.
     */
    public static boolean tryRenderPart(
            ModelPart part,
            PoseStack poseStack,
            VertexConsumer consumer,
            int packedLight,
            int packedOverlay,
            float red,
            float green,
            float blue,
            float alpha
    ) {
        if (!scopeActive || CACHE.isBaking() || consumer != LAZY_FALLBACK_MARKER) {
            return false;
        }
        if (!part.visible) {
            return true;
        }

        StaticModelPartVboCache.SubtreeCheck check = CACHE.inspectSubtree(part);
        // Only route high-poly armor bones (e.g. detailed 3D Vault Hunters transmogs) through per-bone
        // VBOs; 1-cube vanilla armor is faster when batched into the entity buffer / compute path.
        if (!check.eligible() || check.visibleCubes() < minCubes(scopeExtendedShader)) {
            return false;
        }

        VertexBuffer vbo;
        try {
            vbo = CACHE.getOrBakeBase(
                    part,
                    check.childPoseHash(),
                    check.visibleCubes(),
                    scopeFormat,
                    packedLight,
                    packedOverlay,
                    red,
                    green,
                    blue,
                    alpha
            );
        } catch (RuntimeException | LinkageError error) {
            CACHE.closeAll();
            vboUnavailable = true;
            return false;
        }
        if (vbo == null) {
            return false;
        }

        // A fallback getBuffer() call clears base render state because vanilla BufferSource.getBuffer()
        // may flush another render type and mutate bound textures/culling. Re-run full setup before drawing.
        if (!scopeBaseRenderStateActive || (!scopeExtendedShader && !scopeVanillaApplied)) {
            if (scopeBaseRenderType == null || !enterBaseRenderState(scopeBaseRenderType, scopeIrisEntityWrapped, false)) {
                return false;
            }
        }

        poseStack.pushPose();
        try {
            part.translateAndRotate(poseStack);

            Matrix4f modelView = scopeBaseModelView.copy();
            modelView.multiply(poseStack.last().pose());

            if (!scopeExtendedShader) {
                if (scopeShader.MODEL_VIEW_MATRIX != null) {
                    scopeShader.MODEL_VIEW_MATRIX.set(modelView);
                    scopeShader.MODEL_VIEW_MATRIX.upload();
                }
                if (scopeOrigLight0 != null && scopeOrigLight1 != null
                        && scopeShader.LIGHT0_DIRECTION != null && scopeShader.LIGHT1_DIRECTION != null) {
                    Matrix3f invNormal = poseStack.last().normal().copy();
                    invNormal.transpose();
                    Vector3f l0 = scopeOrigLight0.copy();
                    l0.transform(invNormal);
                    l0.normalize();
                    Vector3f l1 = scopeOrigLight1.copy();
                    l1.transform(invNormal);
                    l1.normalize();
                    scopeShader.LIGHT0_DIRECTION.set(l0);
                    scopeShader.LIGHT0_DIRECTION.upload();
                    scopeShader.LIGHT1_DIRECTION.set(l1);
                    scopeShader.LIGHT1_DIRECTION.upload();
                }
                vbo.drawChunkLayer();
            } else {
                vbo.drawWithShader(modelView, RenderSystem.getProjectionMatrix(), scopeShader);
            }

            if (scopeGlint) {
                PENDING_GLINTS.add(new PendingGlint(part, check.childPoseHash(), check.visibleCubes(), modelView));
            }
        } finally {
            poseStack.popPose();
        }
        return true;
    }

    private static void renderPendingGlints(boolean irisEntityWrapped) {
        RenderType glintType = RenderType.armorEntityGlint();
        boolean alreadyWrapped = StaticVboIrisCompat.isIrisWrappedRenderType(glintType);
        if (alreadyWrapped && StaticVboIrisCompat.isGbufferPhaseActive()) {
            return;
        }
        boolean entityShard = !alreadyWrapped && irisEntityWrapped && StaticVboIrisCompat.setupEntityRenderState();
        try {
            glintType.setupRenderState();
        } catch (RuntimeException | LinkageError failure) {
            if (entityShard) {
                StaticVboIrisCompat.clearEntityRenderState();
            }
            return;
        }
        try {
            ShaderInstance glintShader = RenderSystem.getShader();
            if (glintShader == null || !StaticVboIrisCompat.canBuildVboForFormat(glintShader.getVertexFormat())) {
                return;
            }
            VertexFormat glintFormat = glintShader.getVertexFormat();
            boolean extended = StaticVboIrisCompat.isExtendedShader(glintShader, glintFormat);
            Matrix4f projection = RenderSystem.getProjectionMatrix();

            if (!extended) {
                prepareAndApplyVanillaShaderOnce(glintShader);
                try {
                    for (int i = 0; i < PENDING_GLINTS.size(); i++) {
                        PendingGlint pg = PENDING_GLINTS.get(i);
                        VertexBuffer glintVbo = CACHE.getOrBakeGlint(pg.part, pg.childPoseHash, pg.visibleCubes, glintFormat);
                        if (glintVbo == null) {
                            continue;
                        }
                        if (glintShader.MODEL_VIEW_MATRIX != null) {
                            glintShader.MODEL_VIEW_MATRIX.set(pg.modelView);
                            glintShader.MODEL_VIEW_MATRIX.upload();
                        }
                        glintVbo.drawChunkLayer();
                    }
                } finally {
                    glintShader.clear();
                    glintFormat.clearBufferState();
                    VertexBuffer.unbind();
                    VertexBuffer.unbindVertexArray();
                }
            } else {
                for (int i = 0; i < PENDING_GLINTS.size(); i++) {
                    PendingGlint pg = PENDING_GLINTS.get(i);
                    VertexBuffer glintVbo = CACHE.getOrBakeGlint(pg.part, pg.childPoseHash, pg.visibleCubes, glintFormat);
                    if (glintVbo != null) {
                        glintVbo.drawWithShader(pg.modelView, projection, glintShader);
                    }
                }
            }
        } catch (RuntimeException | LinkageError ignored) {
            // Leave base armor rendered cleanly if glint VBO fails on an unusual driver.
        } finally {
            glintType.clearRenderState();
            if (entityShard) {
                StaticVboIrisCompat.clearEntityRenderState();
            }
        }
    }

    private static void prepareAndApplyVanillaShaderOnce(ShaderInstance shader) {
        BufferUploader.reset();
        for (int i = 0; i < SAMPLER_NAMES.length; i++) {
            shader.setSampler(SAMPLER_NAMES[i], RenderSystem.getShaderTexture(i));
        }
        if (shader.PROJECTION_MATRIX != null) {
            shader.PROJECTION_MATRIX.set(RenderSystem.getProjectionMatrix());
        }
        if (shader.INVERSE_VIEW_ROTATION_MATRIX != null) {
            shader.INVERSE_VIEW_ROTATION_MATRIX.set(RenderSystem.getInverseViewRotationMatrix());
        }
        if (shader.COLOR_MODULATOR != null) {
            shader.COLOR_MODULATOR.set(RenderSystem.getShaderColor());
        }
        if (shader.FOG_START != null) {
            shader.FOG_START.set(RenderSystem.getShaderFogStart());
        }
        if (shader.FOG_END != null) {
            shader.FOG_END.set(RenderSystem.getShaderFogEnd());
        }
        if (shader.FOG_COLOR != null) {
            shader.FOG_COLOR.set(RenderSystem.getShaderFogColor());
        }
        if (shader.FOG_SHAPE != null) {
            shader.FOG_SHAPE.set(RenderSystem.getShaderFogShape().getIndex());
        }
        if (shader.TEXTURE_MATRIX != null) {
            shader.TEXTURE_MATRIX.set(RenderSystem.getTextureMatrix());
        }
        if (shader.GAME_TIME != null) {
            shader.GAME_TIME.set(RenderSystem.getShaderGameTime());
        }
        if (shader.SCREEN_SIZE != null) {
            var window = Minecraft.getInstance().getWindow();
            shader.SCREEN_SIZE.set((float) window.getWidth(), (float) window.getHeight());
        }
        shader.apply();
    }

    private static void clearBaseRenderState() {
        if (scopeVanillaApplied && scopeShader != null) {
            if (scopeOrigLight0 != null && scopeOrigLight1 != null) {
                if (scopeShader.LIGHT0_DIRECTION != null) {
                    scopeShader.LIGHT0_DIRECTION.set(scopeOrigLight0);
                }
                if (scopeShader.LIGHT1_DIRECTION != null) {
                    scopeShader.LIGHT1_DIRECTION.set(scopeOrigLight1);
                }
            }
            scopeShader.clear();
            if (scopeFormat != null) {
                scopeFormat.clearBufferState();
            }
            VertexBuffer.unbind();
            VertexBuffer.unbindVertexArray();
            scopeVanillaApplied = false;
        }
        if (scopeBaseRenderStateActive && scopeBaseRenderType != null) {
            scopeBaseRenderType.clearRenderState();
            scopeBaseRenderStateActive = false;
        }
        if (scopeEntityShardActive) {
            StaticVboIrisCompat.clearEntityRenderState();
            scopeEntityShardActive = false;
        }
    }

    private static void teardownBasePass(boolean boundRenderState) {
        if (boundRenderState) {
            clearBaseRenderState();
        } else {
            scopeVanillaApplied = false;
            scopeBaseRenderStateActive = false;
            scopeEntityShardActive = false;
        }
        scopeActive = false;
        scopeIrisEntityWrapped = false;
        scopeBuffer = null;
        scopeBaseRenderType = null;
        scopeShader = null;
        scopeFormat = null;
        scopeExtendedShader = false;
        scopeBaseModelView = null;
        scopeOrigLight0 = null;
        scopeOrigLight1 = null;
        lazyFallbackReal = null;
    }

    private static VertexConsumer ensureFallbackConsumer() {
        if (lazyFallbackReal == null && scopeBuffer != null && scopeBaseRenderType != null) {
            clearBaseRenderState();
            lazyFallbackReal = ItemRenderer.getArmorFoilBuffer(scopeBuffer, scopeBaseRenderType, false, scopeGlint);
        }
        return lazyFallbackReal;
    }

    private static Vector3f readVec3(FloatBuffer buf) {
        return new Vector3f(buf.get(0), buf.get(1), buf.get(2));
    }

    private static boolean isXaeroTracing() {
        if (!GpuEntityAudit.xaeroTraceHookPresent()) {
            return false;
        }
        if (!xaeroChecked) {
            xaeroChecked = true;
            try {
                Class<?> tracer = Class.forName(
                        "xaero.hud.minimap.radar.icon.creator.render.trace.EntityRenderTracer",
                        false,
                        StaticArmorVboRenderer.class.getClassLoader()
                );
                xaeroTracingHandle = MethodHandles.publicLookup()
                        .findStaticGetter(tracer, "TRACING_MODEL_RENDERS", boolean.class);
            } catch (Throwable ignored) {
                xaeroTracingHandle = null;
            }
        }
        MethodHandle handle = xaeroTracingHandle;
        if (handle == null) {
            return true;
        }
        try {
            return (boolean) handle.invokeExact();
        } catch (Throwable ignored) {
            return true;
        }
    }

    private record PendingGlint(ModelPart part, long childPoseHash, int visibleCubes, Matrix4f modelView) {
    }

    /**
     * Lazy pass-through {@link VertexConsumer}: never touches {@code MultiBufferSource} when all
     * armor bones hit the GPU VBO cache, and transparently delegates to the real vanilla armor
     * consumer if any single bone falls back to CPU (e.g. dynamic child bone animation).
     */
    private static final class LazyFallbackConsumer implements VertexConsumer {
        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            VertexConsumer real = ensureFallbackConsumer();
            return real != null ? real.vertex(x, y, z) : this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            VertexConsumer real = ensureFallbackConsumer();
            return real != null ? real.color(r, g, b, a) : this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            VertexConsumer real = ensureFallbackConsumer();
            return real != null ? real.uv(u, v) : this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            VertexConsumer real = ensureFallbackConsumer();
            return real != null ? real.overlayCoords(u, v) : this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            VertexConsumer real = ensureFallbackConsumer();
            return real != null ? real.uv2(u, v) : this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            VertexConsumer real = ensureFallbackConsumer();
            return real != null ? real.normal(x, y, z) : this;
        }

        @Override
        public void endVertex() {
            VertexConsumer real = ensureFallbackConsumer();
            if (real != null) {
                real.endVertex();
            }
        }

        @Override
        public void defaultColor(int r, int g, int b, int a) {
            VertexConsumer real = ensureFallbackConsumer();
            if (real != null) {
                real.defaultColor(r, g, b, a);
            }
        }

        @Override
        public void unsetDefaultColor() {
            VertexConsumer real = ensureFallbackConsumer();
            if (real != null) {
                real.unsetDefaultColor();
            }
        }
    }
}
