package dev.hoyin1600p.vault_render_optimization.mixin;

import dev.hoyin1600p.vault_render_optimization.client.dh.DistantHorizonsUnloadCleanup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hooks Distant Horizons 3.x {@code ClientLevelModule.close()} without any compile-time dependency on DH,
 * releasing generic render box-group VBOs (clouds/beacons) and accelerating render-thread buffer deletion
 * when unloading into dimensions where DH rendering is disabled.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.level.ClientLevelModule", remap = false)
public abstract class DistantHorizonsClientLevelModuleCleanupMixin {
    @Inject(method = "close()V", at = @At("HEAD"), remap = false, require = 0)
    private void vro$closeGenericRenderContainers(CallbackInfo ci) {
        DistantHorizonsUnloadCleanup.onClientLevelModuleCloseHead(this);
    }

    @Inject(method = "close()V", at = @At("TAIL"), remap = false, require = 0)
    private void vro$accelerateBufferDeletionDrain(CallbackInfo ci) {
        DistantHorizonsUnloadCleanup.onClientLevelModuleCloseTail();
    }
}
