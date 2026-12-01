package dev.hoyin1600p.vault_render_optimization.mixin;

import com.jozufozu.flywheel.backend.gl.GlVertexArray;
import com.jozufozu.flywheel.backend.model.ArrayModelRenderer;
import dev.hoyin1600p.vault_render_optimization.client.create.FlywheelGpuCleanup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Flywheel 0.6.11's {@code ArrayModelRenderer.delete()} deletes its VBO but leaves its VAO allocated.
 */
@Mixin(value = ArrayModelRenderer.class, remap = false)
public abstract class FlywheelArrayModelRendererCleanupMixin {
    @Shadow
    protected GlVertexArray vao;

    @Shadow
    protected boolean initialized;

    @Inject(method = "delete", at = @At("TAIL"), remap = false)
    private void vro$deleteVao(CallbackInfo ci) {
        if (!FlywheelGpuCleanup.shouldFixFlywheelLeaks()) {
            return;
        }
        if (this.vao != null) {
            this.vao.delete();
            this.vao = null;
            this.initialized = false;
        }
    }
}
