package dev.hoyin1600p.vault_render_optimization.mixin;

import dev.hoyin1600p.vault_render_optimization.client.dh.DistantHorizonsUnloadCleanup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Optional workaround for NVIDIA WDDM drivers retaining Dedicated VRAM slabs after destroying large
 * Distant Horizons {@code glBufferStorage} pools: returns {@code EDhApiGpuUploadMethod.DATA} when
 * {@code distant_horizons_mutable_buffer_upload} is enabled.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.common.render.openGl.glObject.GLProxy", remap = false)
public abstract class DistantHorizonsBufferUploadMixin {
    @Inject(
            method = "getGpuUploadMethod()Lcom/seibel/distanthorizons/api/enums/config/EDhApiGpuUploadMethod;",
            at = @At("RETURN"),
            cancellable = true,
            remap = false,
            require = 0
    )
    private void vro$overrideBufferStorageWithMutableData(CallbackInfoReturnable<Object> cir) {
        Object override = DistantHorizonsUnloadCleanup.resolveMutableUploadMethodOverride(cir.getReturnValue());
        if (override != null) {
            cir.setReturnValue(override);
        }
    }
}
