package dev.hoyin1600p.vault_render_optimization.mixin.chunk.terrain;

import dev.hoyin1600p.vault_render_optimization.client.chunk.terrain.VroRenderSectionManagerAccess;
import it.unimi.dsi.fastutil.objects.ObjectList;
import java.util.List;
import me.jellysquid.mods.sodium.client.render.chunk.RenderSectionManager;
import me.jellysquid.mods.sodium.client.render.chunk.data.ChunkRenderData;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Tracks a pass-independent terrain mutation generation on Embeddium's {@link RenderSectionManager}
 * so the shadow chunk graph cache immediately sees chunk loads, unloads, rebuilds, and uploads
 * that occurred during the main pass.
 */
@Pseudo
@Mixin(value = RenderSectionManager.class, remap = false)
public abstract class EmbeddiumRenderSectionManagerTerrainGenMixin implements VroRenderSectionManagerAccess {
    @Shadow
    private boolean needsUpdate;

    @Shadow
    private ObjectList<BlockEntity> visibleBlockEntities;

    @Unique
    private int vro$terrainMutationGen = 1;

    @Inject(method = "onChunkAdded", at = @At("HEAD"), require = 1)
    private void vro$onChunkAdded(int x, int z, CallbackInfo ci) {
        this.vro$terrainMutationGen++;
    }

    @Inject(method = "onChunkRemoved", at = @At("HEAD"), require = 1)
    private void vro$onChunkRemoved(int x, int z, CallbackInfo ci) {
        this.vro$terrainMutationGen++;
    }

    @Inject(method = "scheduleRebuild", at = @At("HEAD"), require = 1)
    private void vro$onScheduleRebuild(int x, int y, int z, boolean important, CallbackInfo ci) {
        this.vro$terrainMutationGen++;
    }

    @Inject(method = "onChunkRenderUpdates", at = @At("HEAD"), require = 1)
    private void vro$onChunkRenderUpdates(int x, int y, int z, ChunkRenderData data, CallbackInfo ci) {
        this.vro$terrainMutationGen++;
    }

    @Inject(method = "performPendingUploads", at = @At("RETURN"), require = 1)
    private void vro$onPerformPendingUploads(CallbackInfoReturnable<Boolean> cir) {
        if (Boolean.TRUE.equals(cir.getReturnValue())) {
            this.vro$terrainMutationGen++;
        }
    }

    @Inject(method = "destroy", at = @At("HEAD"), require = 1)
    private void vro$onDestroy(CallbackInfo ci) {
        this.vro$terrainMutationGen++;
    }

    @Override
    public int vro$getTerrainMutationGeneration() {
        return this.vro$terrainMutationGen;
    }

    @Override
    public void vro$clearNeedsUpdate() {
        this.needsUpdate = false;
    }

    @Override
    public List<BlockEntity> vro$getVisibleBlockEntities() {
        return this.visibleBlockEntities;
    }
}
