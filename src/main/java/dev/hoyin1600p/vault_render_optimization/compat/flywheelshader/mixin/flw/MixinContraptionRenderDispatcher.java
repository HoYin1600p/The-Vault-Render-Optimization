package dev.hoyin1600p.vault_render_optimization.compat.flywheelshader.mixin.flw;

import com.jozufozu.flywheel.event.RenderLayerEvent;
import com.simibubi.create.content.contraptions.render.ContraptionRenderDispatcher;
import dev.hoyin1600p.vault_render_optimization.compat.flywheelshader.FlywheelShaderCompatState;
import dev.hoyin1600p.vault_render_optimization.compat.flywheelshader.flywheel.RenderLayerEventStateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps Create contraptions from rendering during the deferred main-pass layer replay. */
@Mixin(value = ContraptionRenderDispatcher.class, remap = false)
public class MixinContraptionRenderDispatcher {
    @Inject(method = "renderLayer", at = @At("HEAD"), cancellable = true, remap = false)
    private static void vroFlywheel$renderLayer(RenderLayerEvent event, CallbackInfo ci) {
        if (RenderLayerEventStateManager.isSkip()
                || (RenderLayerEventStateManager.isRenderingShadow() && FlywheelShaderCompatState.hasFailed())) {
            ci.cancel();
        }
    }
}
