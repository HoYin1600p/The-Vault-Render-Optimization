package dev.hoyin1600p.vault_render_optimization.mixin;

import dev.hoyin1600p.vault_render_optimization.client.entity.ClientPushPolicy;
import dev.hoyin1600p.vault_render_optimization.config.ClientOptimizationConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class ClientLivingEntityCollisionMixin {
    @Inject(method = "isInWall", at = @At("HEAD"), cancellable = true)
    private void vaultRenderOptimization$skipClientWallCheck(CallbackInfoReturnable<Boolean> cir) {
        LivingEntity entity = (LivingEntity) (Object) this;
        if (ClientOptimizationConfig.optimizationsEnabled() && entity.level.isClientSide) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "pushEntities", at = @At("HEAD"), cancellable = true)
    private void vaultRenderOptimization$skipClientEntityPushes(CallbackInfo ci) {
        LivingEntity entity = (LivingEntity) (Object) this;
        if (!ClientOptimizationConfig.optimizationsEnabled()
                || !entity.level.isClientSide
                || entity instanceof LocalPlayer) {
            return;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        AABB playerBox = player == null ? null : player.getBoundingBox();
        if (ClientPushPolicy.shouldSkipClientPush(true, true, false, entity.getBoundingBox(), playerBox)) {
            ci.cancel();
        }
    }
}
