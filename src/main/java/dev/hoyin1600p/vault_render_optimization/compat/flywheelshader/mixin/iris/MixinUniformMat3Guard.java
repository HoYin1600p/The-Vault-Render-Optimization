package dev.hoyin1600p.vault_render_optimization.compat.flywheelshader.mixin.iris;

import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.math.Matrix4f;
import dev.hoyin1600p.vault_render_optimization.compat.flywheelshader.iris.UniformMat3Guard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Guards {@link Uniform#set(Matrix4f)} against Oculus 1.6.4 passing a 4x4 identity matrix into
 * a 3x3 {@code iris_NormalMat} uniform buffer when {@code MODEL_VIEW_MATRIX} is absent.
 */
@Mixin(Uniform.class)
public abstract class MixinUniformMat3Guard {
    @Inject(method = "set(Lcom/mojang/math/Matrix4f;)V", at = @At("HEAD"), cancellable = true)
    private void vroFlywheel$guardMat3FromMatrix4f(Matrix4f matrix, CallbackInfo ci) {
        if (UniformMat3Guard.applyMat3Fallback((Uniform) (Object) this, matrix)) {
            ci.cancel();
        }
    }
}
