package dev.hoyin1600p.vault_render_optimization.mixin;

import dev.hoyin1600p.vault_render_optimization.client.chunk.terrain.OculusShadowBridge;
import dev.hoyin1600p.vault_render_optimization.client.render.TerrainGraphInvalidator;
import dev.hoyin1600p.vault_render_optimization.config.ClientOptimizationConfig;
import me.jellysquid.mods.sodium.client.render.chunk.RenderSection;
import me.jellysquid.mods.sodium.client.render.chunk.RenderSectionManager;
import me.jellysquid.mods.sodium.client.util.frustum.Frustum;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = RenderSectionManager.class, remap = false)
public abstract class SodiumRenderSectionManagerCullingMixin {
    @Shadow
    private float cameraX;

    @Shadow
    private float cameraY;

    @Shadow
    private float cameraZ;

    @Unique
    private boolean vro$cullVertical;

    @Unique
    private boolean vro$cullHorizontal;

    @Unique
    private double vro$verticalLimit;

    @Unique
    private double vro$horizontalLimitSq;

    @Unique
    private int vro$lastInvalidationGen;

    @Inject(method = "isGraphDirty()Z", at = @At("RETURN"), cancellable = true, remap = false)
    private void vro$dirtyOnTerrainInvalidation(CallbackInfoReturnable<Boolean> cir) {
        if (OculusShadowBridge.areShadowsRendering()) {
            return;
        }
        int currentGen = TerrainGraphInvalidator.generation();
        if (currentGen != this.vro$lastInvalidationGen) {
            this.vro$lastInvalidationGen = currentGen;
            cir.setReturnValue(true);
        }
    }

    @Inject(
            method = "update(Lnet/minecraft/client/Camera;Lme/jellysquid/mods/sodium/client/util/frustum/Frustum;IZ)V",
            at = @At("HEAD"),
            remap = false
    )
    private void vro$snapshotSectionCulling(Camera camera, Frustum frustum, int frame, boolean spectator,
                                            CallbackInfo ci) {
        if (!ClientOptimizationConfig.optimizationsEnabled()) {
            this.vro$cullVertical = false;
            this.vro$cullHorizontal = false;
            return;
        }
        this.vro$cullVertical = ClientOptimizationConfig.verticalSectionCulling;
        this.vro$verticalLimit = ClientOptimizationConfig.verticalSectionDistance * 16.0D;
        this.vro$cullHorizontal = ClientOptimizationConfig.horizontalSectionCulling;
        if (this.vro$cullHorizontal) {
            double hLimit = ClientOptimizationConfig.horizontalSectionDistance * 16.0D;
            this.vro$horizontalLimitSq = hLimit * hLimit;
        }
    }

    @Inject(
            method = {
                    "addChunkToVisible(Lme/jellysquid/mods/sodium/client/render/chunk/RenderSection;)V",
                    "addEntitiesToRenderLists(Lme/jellysquid/mods/sodium/client/render/chunk/RenderSection;)V"
            },
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private void vault_render_optimization$hideDistantSection(
            RenderSection renderSection, CallbackInfo callbackInfo) {
        if (!this.vro$cullVertical && !this.vro$cullHorizontal) {
            return;
        }
        SodiumRenderSectionAccessor section = (SodiumRenderSectionAccessor) renderSection;
        if (this.vro$cullVertical) {
            double camY = this.cameraY;
            int originY = section.vault_render_optimization$getChunkY() << 4;
            double vLimit = this.vro$verticalLimit;
            if (originY > camY + vLimit || originY + 16 < camY - vLimit) {
                callbackInfo.cancel();
                return;
            }
        }
        if (this.vro$cullHorizontal) {
            double camX = this.cameraX;
            double camZ = this.cameraZ;
            int originX = section.vault_render_optimization$getChunkX() << 4;
            int originZ = section.vault_render_optimization$getChunkZ() << 4;
            double dx = camX < originX ? originX - camX : (camX > originX + 16 ? camX - (originX + 16) : 0.0D);
            double dz = camZ < originZ ? originZ - camZ : (camZ > originZ + 16 ? camZ - (originZ + 16) : 0.0D);
            if (dx * dx + dz * dz > this.vro$horizontalLimitSq) {
                callbackInfo.cancel();
            }
        }
    }
}
