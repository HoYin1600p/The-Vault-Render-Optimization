package dev.hoyin1600p.vault_render_optimization.compat.flywheelshader.flywheel;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Matrix4f;
import dev.hoyin1600p.vault_render_optimization.compat.flywheelshader.iris.GlUniformMcMatrix3f;
import dev.hoyin1600p.vault_render_optimization.compat.flywheelshader.iris.GlUniformMcMatrix4f;
import dev.hoyin1600p.vault_render_optimization.compat.flywheelshader.iris.InverseMatrix4fCache;
import dev.hoyin1600p.vault_render_optimization.compat.flywheelshader.iris.NormalMatrixCache;
import net.coderbot.iris.pipeline.ShadowRenderer;
import net.coderbot.iris.uniforms.CapturedRenderingState;
import net.irisshaders.iris.api.v0.IrisApi;
import net.minecraft.client.renderer.ShaderInstance;
import org.lwjgl.opengl.GL20;

public class IrisFlwCompatShaderWarp {
    private final NormalMatrixCache normalMatrices = new NormalMatrixCache();
    private final InverseMatrix4fCache projInverseMatrices = new InverseMatrix4fCache();
    private final InverseMatrix4fCache modelViewInverseMatrices = new InverseMatrix4fCache();
    public ShaderInstance shader;
    protected GlUniformMcMatrix4f uniformIrisProjMat;
    protected GlUniformMcMatrix4f uniformIrisProjInverseMat;
    protected GlUniformMcMatrix4f iris_uniformModelViewMat;
    protected GlUniformMcMatrix4f uniformIrisModelViewInverseMat;
    protected GlUniformMcMatrix3f uniformNormalMatrix;
    protected GlUniformMcMatrix4f uniformModelViewProjMat;

    public IrisFlwCompatShaderWarp(ShaderInstance shader) {
        this.shader = shader;
        int progId = shader.getId();

        uniformIrisProjMat = new GlUniformMcMatrix4f(GL20.glGetUniformLocation(progId, "iris_ProjMat"));
        int projInverseLocation = GL20.glGetUniformLocation(progId, "iris_ProjMatInverse");
        uniformIrisProjInverseMat = projInverseLocation < 0 ? null : new GlUniformMcMatrix4f(projInverseLocation);
        iris_uniformModelViewMat = new GlUniformMcMatrix4f(GL20.glGetUniformLocation(progId, "iris_ModelViewMat"));
        int modelViewInverseLocation = GL20.glGetUniformLocation(progId, "iris_ModelViewMatInverse");
        uniformIrisModelViewInverseMat =
                modelViewInverseLocation < 0 ? null : new GlUniformMcMatrix4f(modelViewInverseLocation);
        int normalLocation = GL20.glGetUniformLocation(progId, "iris_NormalMat");
        uniformNormalMatrix = normalLocation < 0 ? null : new GlUniformMcMatrix3f(normalLocation);
        uniformModelViewProjMat = new GlUniformMcMatrix4f(GL20.glGetUniformLocation(progId, "flw_ModelViewProjMat"));
    }

    public void bind() {
        boolean shadow = IrisApi.getInstance().isRenderingShadowPass();
        Matrix4f projection = shadow
                ? RenderSystem.getProjectionMatrix()
                : CapturedRenderingState.INSTANCE.getGbufferProjection();
        Matrix4f modelView = shadow
                ? (ShadowRenderer.MODELVIEW != null ? ShadowRenderer.MODELVIEW : RenderSystem.getModelViewMatrix())
                : CapturedRenderingState.INSTANCE.getGbufferModelView();

        // Populate forward matrices before apply() so ExtendedShader derives matching inverses and normal matrix.
        if (projection != null && shader.PROJECTION_MATRIX != null) {
            shader.PROJECTION_MATRIX.set(projection);
        }
        if (modelView != null && shader.MODEL_VIEW_MATRIX != null) {
            shader.MODEL_VIEW_MATRIX.set(modelView);
        }

        shader.apply();

        if (projection != null) {
            setProjectionMatrix(projection);
            if (shader.PROJECTION_MATRIX == null && uniformIrisProjInverseMat != null) {
                uniformIrisProjInverseMat.set(projInverseMatrices.get(projection));
            }
        }
        if (modelView != null) {
            setModelViewMatrix(modelView);
            if (shader.MODEL_VIEW_MATRIX == null && uniformIrisModelViewInverseMat != null) {
                uniformIrisModelViewInverseMat.set(modelViewInverseMatrices.get(modelView));
            }
        }
    }

    public void unbind() {
        shader.clear();
    }

    public int getProgramHandle() {
        return shader.getId();
    }

    public void setProjectionMatrix(Matrix4f projectionMatrix) {
        uniformIrisProjMat.set(projectionMatrix);
    }

    public void setModelViewMatrix(Matrix4f modelView) {
        iris_uniformModelViewMat.set(modelView);

        if (this.uniformNormalMatrix != null) {
            this.uniformNormalMatrix.set(normalMatrices.get(modelView));
        }
    }
}
