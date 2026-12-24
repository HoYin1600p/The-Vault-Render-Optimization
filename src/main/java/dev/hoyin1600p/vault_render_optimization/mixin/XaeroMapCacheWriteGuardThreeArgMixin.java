package dev.hoyin1600p.vault_render_optimization.mixin;

import dev.hoyin1600p.vault_render_optimization.client.xaero.XaeroMapCacheWriteTarget;
import java.io.File;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets = "xaero.map.file.MapSaveLoad", remap = false)
public abstract class XaeroMapCacheWriteGuardThreeArgMixin {
    @Unique
    private static boolean vro$isNotPreparedFailure(RuntimeException failure) {
        String message = failure.getMessage();
        return message != null
                && message.startsWith("Trying to save cache but ")
                && message.endsWith(" is not prepared.");
    }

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
            try {
                return region.vaultRenderOptimization$saveCacheTextures(tempFile, debug, extraAttempts);
            } catch (RuntimeException failure) {
                if (!vro$isNotPreparedFailure(failure)) {
                    throw failure;
                }
                region.vaultRenderOptimization$deleteBuffers();
                XaeroMapCacheWriteTarget.logStaleWriteSkipped();
                return false;
            }
        }
    }
}
