package dev.hoyin1600p.vault_render_optimization.mixin.chunk.terrain;

import dev.hoyin1600p.vault_render_optimization.client.chunk.terrain.RegionDrawBatchCache;
import dev.hoyin1600p.vault_render_optimization.client.chunk.terrain.VroRenderRegionCacheAccess;
import me.jellysquid.mods.sodium.client.gl.device.CommandList;
import me.jellysquid.mods.sodium.client.render.chunk.RenderSection;
import me.jellysquid.mods.sodium.client.render.chunk.region.RenderRegion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Attaches an upload generation counter and lazy {@link RegionDrawBatchCache} to each
 * {@link RenderRegion}, invalidating on chunk removal and freeing native buffers on resource delete.
 */
@Pseudo
@Mixin(value = RenderRegion.class, remap = false)
public abstract class EmbeddiumRenderRegionCacheMixin implements VroRenderRegionCacheAccess {
    @Unique
    private int vro$uploadGeneration = 1;

    @Unique
    private RegionDrawBatchCache vro$drawBatchCache;

    @Inject(method = "removeChunk", at = @At("HEAD"), require = 1)
    private void vro$onRemoveChunk(RenderSection chunk, CallbackInfo ci) {
        this.vro$invalidateDrawBatches();
    }

    @Inject(method = "deleteResources", at = @At("HEAD"), require = 1)
    private void vro$onDeleteResources(CommandList commandList, CallbackInfo ci) {
        this.vro$deleteDrawBatches();
    }

    @Override
    public RegionDrawBatchCache vro$getDrawBatchCache() {
        return this.vro$drawBatchCache;
    }

    @Override
    public RegionDrawBatchCache vro$getOrCreateDrawBatchCache() {
        RegionDrawBatchCache cache = this.vro$drawBatchCache;
        if (cache == null) {
            cache = new RegionDrawBatchCache();
            this.vro$drawBatchCache = cache;
        }
        return cache;
    }

    @Override
    public int vro$getUploadGeneration() {
        return this.vro$uploadGeneration;
    }

    @Override
    public void vro$invalidateDrawBatches() {
        this.vro$uploadGeneration++;
        RegionDrawBatchCache cache = this.vro$drawBatchCache;
        if (cache != null) {
            cache.invalidateAll();
        }
    }

    @Override
    public void vro$deleteDrawBatches() {
        this.vro$uploadGeneration++;
        RegionDrawBatchCache cache = this.vro$drawBatchCache;
        if (cache != null) {
            cache.delete();
            this.vro$drawBatchCache = null;
        }
    }
}
