package dev.hoyin1600p.vault_render_optimization.mixin;

import dev.hoyin1600p.vault_render_optimization.client.xaero.XaeroMapCacheWriteTarget;
import java.io.File;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets = "xaero.map.file.MapSaveLoad", remap = false)
public abstract class XaeroMapCacheWriteGuardThreeArgMixin {
    @Redirect(
            method = "run",
            at = @At(
                    value = "INVOKE",
                    target = "Lxaero/map/region/LeveledRegion;saveCacheTextures(Ljava/io/File;ZI)Z"
            )
    )
    private boolean vaultRenderOptimization$writeOnlyWhilePreparedThreeArg(
            @Coerce Object regionObject,
            File tempFile,
            boolean debug,
            int extraAttempts
    ) {
        XaeroLeveledRegionThreeArgAccess region = (XaeroLeveledRegionThreeArgAccess) regionObject;

        synchronized (regionObject) {
            if (!region.vaultRenderOptimization$isAllCachePrepared()) {
                region.vaultRenderOptimization$deleteBuffers();
                XaeroMapCacheWriteTarget.logStaleWriteSkipped();
                return false;
            }

            return region.vaultRenderOptimization$saveCacheTextures(tempFile, debug, extraAttempts);
        }
    }
}
