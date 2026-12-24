package dev.hoyin1600p.vault_render_optimization.client.staticvbo;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Matrix3f;
import com.mojang.math.Matrix4f;
import com.mojang.math.Vector3f;
import dev.hoyin1600p.vault_render_optimization.client.entitygpu.GpuEntityAudit;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.nio.FloatBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;

/**
 * Shared render-state session for static GPU-VBO draws across armor, GeckoLib, block entities,
 * items, and mobs.
 *
 * <p>Handles both vanilla shaders (binding and uploading static uniforms once per session, then
 * updating only {@code ModelViewMat} and rotated {@code Light0/1_Direction} per draw) and standard
 * upstream Oculus/Iris {@code ExtendedShader}s (applying {@code EntityRenderStateShard.INSTANCE}
 * when needed and drawing via {@link VertexBuffer#drawWithShader}).</p>
 */
public final class StaticVboDrawSession {
    private static final String[] SAMPLER_NAMES = {
            "Sampler0", "Sampler1", "Sampler2", "Sampler3", "Sampler4", "Sampler5",
            "Sampler6", "Sampler7", "Sampler8", "Sampler9", "Sampler10", "Sampler11"
    };

    private static boolean xaeroChecked;
    private static MethodHandle xaeroTracingHandle;

    private boolean active;
    private RenderType renderType;
    private ShaderInstance shader;
    private VertexFormat format;
    private boolean extended;
    private boolean vanillaApplied;
    private boolean entityShardActive;
    private int boundTexture0;
    private Matrix4f baseModelView;
    private Vector3f origLight0;
    private Vector3f origLight1;

    public boolean isActive() {
        return active;
    }

    public RenderType renderType() {
        return renderType;
    }

    public ShaderInstance shader() {
        return shader;
    }

    public VertexFormat format() {
        return format;
    }

    public boolean isExtendedShader() {
        return extended;
    }

    public Matrix4f baseModelView() {
        return baseModelView;
    }

    /**
     * Checks common buffer/environment preconditions shared by every static GPU-VBO channel.
     */
    public static boolean isEnvironmentEligible(MultiBufferSource buffer) {
        return buffer != null
                && !(buffer instanceof OutlineBufferSource)
                && RenderSystem.isOnRenderThread()
                && !StaticVboIrisCompat.isShadowPass()
                && !isXaeroTracing();
    }

    public static boolean isIrisEntityWrapped(MultiBufferSource buffer) {
        return !(buffer instanceof MultiBufferSource.BufferSource)
                && StaticVboIrisCompat.isExtendedFormatActive();
    }

    /**
     * Begins a GPU-VBO draw session for {@code type}. Returns {@code false} if the render type is
     * translucent/sorted or the active shader format is unsupported.
     */
    public boolean begin(RenderType type, boolean irisEntityWrapped) {
        if (active || type == null || type.sortOnUpload) {
            return false;
        }
        // Oculus/Iris wraps RenderTypes from FullyBufferedMultiBufferSource in OuterWrappedRenderType
        // (which calls GbufferPrograms.beginEntities/beginBlockEntities itself). Never double-enter!
        boolean alreadyWrapped = StaticVboIrisCompat.isIrisWrappedRenderType(type);
        if (alreadyWrapped && StaticVboIrisCompat.isGbufferPhaseActive()) {
            return false;
        }
        boolean entityShard = !alreadyWrapped && irisEntityWrapped && StaticVboIrisCompat.setupEntityRenderState();
        try {
            type.setupRenderState();
        } catch (RuntimeException | LinkageError failure) {
            if (entityShard) {
                StaticVboIrisCompat.clearEntityRenderState();
            }
            return false;
        }
        ShaderInstance activeShader = RenderSystem.getShader();
        if (activeShader == null || !StaticVboIrisCompat.canBuildVboForFormat(activeShader.getVertexFormat())) {
            type.clearRenderState();
            if (entityShard) {
                StaticVboIrisCompat.clearEntityRenderState();
            }
            return false;
        }

        VertexFormat shaderFormat = activeShader.getVertexFormat();
        boolean ext = StaticVboIrisCompat.isExtendedShader(activeShader, shaderFormat);

        this.active = true;
        this.renderType = type;
        this.shader = activeShader;
        this.format = shaderFormat;
        this.extended = ext;
        this.vanillaApplied = false;
        this.entityShardActive = entityShard;
        this.baseModelView = RenderSystem.getModelViewMatrix().copy();
        this.origLight0 = null;
        this.origLight1 = null;

        if (!ext) {
            RenderSystem.setupShaderLights(activeShader);
            if (activeShader.LIGHT0_DIRECTION != null && activeShader.LIGHT1_DIRECTION != null) {
                this.origLight0 = readVec3(activeShader.LIGHT0_DIRECTION.getFloatBuffer());
                this.origLight1 = readVec3(activeShader.LIGHT1_DIRECTION.getFloatBuffer());
            }
            prepareAndApplyVanillaShaderOnce(activeShader);
            this.boundTexture0 = RenderSystem.getShaderTexture(0);
            this.vanillaApplied = true;
        }
        return true;
    }

    /**
     * Switches to {@code nextType} if it differs from the currently active render type or if the
     * bound shader / primary texture changed due to an intervening draw or flush.
     */
    public boolean ensureRenderType(RenderType nextType, boolean irisEntityWrapped) {
        if (active && renderType == nextType
                && RenderSystem.getShader() == shader
                && (extended || RenderSystem.getShaderTexture(0) == boundTexture0)) {
            return true;
        }
        if (active) {
            close();
        }
        return begin(nextType, irisEntityWrapped);
    }

    /**
     * Draws {@code vbo} using the supplied pose relative to {@link #baseModelView}.
     */
    public Matrix4f draw(VertexBuffer vbo, PoseStack.Pose pose) {
        Matrix4f modelView = baseModelView.copy();
        modelView.multiply(pose.pose());
        drawWithModelView(vbo, modelView, pose.normal());
        return modelView;
    }

    /**
     * Draws {@code vbo} with a precomputed {@code modelView} and {@code normalMatrix} (may be null
     * when lighting rotation is not required, e.g. glint or ExtendedShader).
     */
    public void drawWithModelView(VertexBuffer vbo, Matrix4f modelView, Matrix3f normalMatrix) {
        if (!extended && vanillaApplied) {
            if (shader.MODEL_VIEW_MATRIX != null) {
                shader.MODEL_VIEW_MATRIX.set(modelView);
                shader.MODEL_VIEW_MATRIX.upload();
            }
            if (normalMatrix != null && origLight0 != null && origLight1 != null
                    && shader.LIGHT0_DIRECTION != null && shader.LIGHT1_DIRECTION != null) {
                Matrix3f invNormal = normalMatrix.copy();
                invNormal.transpose();
                Vector3f l0 = origLight0.copy();
                l0.transform(invNormal);
                l0.normalize();
                Vector3f l1 = origLight1.copy();
                l1.transform(invNormal);
                l1.normalize();
                shader.LIGHT0_DIRECTION.set(l0);
                shader.LIGHT0_DIRECTION.upload();
                shader.LIGHT1_DIRECTION.set(l1);
                shader.LIGHT1_DIRECTION.upload();
            }
            vbo.drawChunkLayer();
        } else {
            vbo.drawWithShader(modelView, RenderSystem.getProjectionMatrix(), shader);
        }
    }

    public void close() {
        if (!active) {
            return;
        }
        if (vanillaApplied && shader != null) {
            if (origLight0 != null && origLight1 != null) {
                if (shader.LIGHT0_DIRECTION != null) {
                    shader.LIGHT0_DIRECTION.set(origLight0);
                }
                if (shader.LIGHT1_DIRECTION != null) {
                    shader.LIGHT1_DIRECTION.set(origLight1);
                }
            }
            shader.clear();
            if (format != null) {
                format.clearBufferState();
            }
            VertexBuffer.unbind();
            VertexBuffer.unbindVertexArray();
            vanillaApplied = false;
        }
        if (renderType != null) {
            renderType.clearRenderState();
        }
        if (entityShardActive) {
            StaticVboIrisCompat.clearEntityRenderState();
            entityShardActive = false;
        }
        active = false;
        renderType = null;
        shader = null;
        format = null;
        extended = false;
        boundTexture0 = 0;
        baseModelView = null;
        origLight0 = null;
        origLight1 = null;
    }

    public static void prepareAndApplyVanillaShaderOnce(ShaderInstance shader) {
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

    public static boolean isXaeroTracing() {
        if (!GpuEntityAudit.xaeroTraceHookPresent()) {
            return false;
        }
        if (!xaeroChecked) {
            xaeroChecked = true;
            try {
                Class<?> tracer = Class.forName(
                        "xaero.hud.minimap.radar.icon.creator.render.trace.EntityRenderTracer",
                        false,
                        StaticVboDrawSession.class.getClassLoader()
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

    public static Vector3f readVec3(FloatBuffer buf) {
        return new Vector3f(buf.get(0), buf.get(1), buf.get(2));
    }
}
