package dev.hoyin1600p.vault_render_optimization.mixin;

import com.google.common.collect.ImmutableList;
import dev.hoyin1600p.vault_render_optimization.config.ClientOptimizationConfig;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Eliminates vanilla's per-entity per-frame {@code Stream} ({@code ReferencePipeline$Head})
 * allocation in {@link Entity#hasIndirectPassenger(Entity)}, which {@code LevelRenderer.renderLevel}
 * calls for every entity even when {@code passengers} is empty.
 */
@Mixin(Entity.class)
public abstract class EntityPassengerFastPathMixin {
    @Shadow
    private ImmutableList<Entity> passengers;

    @Inject(
            method = "hasIndirectPassenger(Lnet/minecraft/world/entity/Entity;)Z",
            at = @At("HEAD"),
            cancellable = true
    )
    private void vro$hasIndirectPassengerNoStream(Entity target, CallbackInfoReturnable<Boolean> cir) {
        if (!ClientOptimizationConfig.optimizationsEnabled()
                || !ClientOptimizationConfig.entityPassengerFastPath) {
            return;
        }
        ImmutableList<Entity> list = this.passengers;
        int size = list.size();
        if (size == 0) {
            cir.setReturnValue(false);
            return;
        }
        for (int i = 0; i < size; i++) {
            Entity passenger = list.get(i);
            if (passenger == target || passenger.hasIndirectPassenger(target)) {
                cir.setReturnValue(true);
                return;
            }
        }
        cir.setReturnValue(false);
    }
}
