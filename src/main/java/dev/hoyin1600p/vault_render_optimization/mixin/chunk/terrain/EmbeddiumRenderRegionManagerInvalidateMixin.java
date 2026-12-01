package dev.hoyin1600p.vault_render_optimization.mixin.chunk.terrain;

import dev.hoyin1600p.vault_render_optimization.client.chunk.terrain.RegionDrawBatchCache;
import java.util.List;
import me.jellysquid.mods.sodium.client.gl.device.CommandList;
import me.jellysquid.mods.sodium.client.render.chunk.compile.ChunkBuildResult;
import me.jellysquid.mods.sodium.client.render.chunk.region.RenderRegion;
import me.jellysquid.mods.sodium.client.render.chunk.region.RenderRegionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Invalidates a {@link RenderRegion}'s cached draw batches whenever chunk meshes are uploaded into
 * that region (covering both replaced sections and arena resize/compaction segment shifts).
 */
@Pseudo
@Mixin(value = RenderRegionManager.class, remap = false)
public abstract class EmbeddiumRenderRegionManagerInvalidateMixin {
    @Inject(
            method = "upload(Lme/jellysquid/mods/sodium/client/gl/device/CommandList;Lme/jellysquid/mods/sodium/client/render/chunk/region/RenderRegion;Ljava/util/List;)V",
            at = @At("HEAD"),
            require = 1
    )
    private void vro$invalidateOnRegionUpload(CommandList commandList, RenderRegion region,
                                              List<ChunkBuildResult> results, CallbackInfo ci) {
        RegionDrawBatchCache.invalidateRegion(region);
    }
}
