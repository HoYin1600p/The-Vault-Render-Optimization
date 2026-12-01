package dev.hoyin1600p.vault_render_optimization.mixin.chunk.terrain;

import dev.hoyin1600p.vault_render_optimization.client.chunk.terrain.RegionDrawBatchCache;
import me.jellysquid.mods.sodium.client.render.chunk.ChunkGraphicsState;
import me.jellysquid.mods.sodium.client.render.chunk.RenderSection;
import me.jellysquid.mods.sodium.client.render.chunk.data.ChunkRenderData;
import me.jellysquid.mods.sodium.client.render.chunk.passes.BlockRenderPass;
import me.jellysquid.mods.sodium.client.render.chunk.region.RenderRegion;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Invalidates the owning {@link RenderRegion}'s draw-batch cache whenever a section's graphics
 * state, render bounds ({@link ChunkRenderData}), or lifecycle changes.
 */
@Pseudo
@Mixin(value = RenderSection.class, remap = false)
public abstract class EmbeddiumRenderSectionInvalidateMixin {
    @Shadow
    @Final
    private RenderRegion region;

    @Inject(method = "setGraphicsState", at = @At("HEAD"), require = 1)
    private void vro$onSetGraphicsState(BlockRenderPass pass, ChunkGraphicsState state,
                                        CallbackInfoReturnable<ChunkGraphicsState> cir) {
        RegionDrawBatchCache.invalidateRegion(this.region);
    }

    @Inject(method = "setData", at = @At("HEAD"), require = 1)
    private void vro$onSetData(ChunkRenderData info, CallbackInfo ci) {
        RegionDrawBatchCache.invalidateRegion(this.region);
    }

    @Inject(method = "delete", at = @At("HEAD"), require = 1)
    private void vro$onDelete(CallbackInfo ci) {
        RegionDrawBatchCache.invalidateRegion(this.region);
    }
}
