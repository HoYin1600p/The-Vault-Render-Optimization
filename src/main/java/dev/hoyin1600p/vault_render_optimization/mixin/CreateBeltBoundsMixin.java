package dev.hoyin1600p.vault_render_optimization.mixin;

import com.simibubi.create.content.kinetics.belt.BeltBlock;
import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.kinetics.belt.BeltSlope;
import dev.hoyin1600p.vault_render_optimization.client.create.CreateBoundsInvalidator;
import dev.hoyin1600p.vault_render_optimization.config.ClientOptimizationConfig;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = BeltBlockEntity.class, remap = false)
public abstract class CreateBeltBoundsMixin {
    @Shadow public int beltLength;

    @Unique private int vro$cachedBeltLength = Integer.MIN_VALUE;
    @Unique private BlockState vro$cachedBeltState;
    @Unique private boolean vro$cachedController;
    @Unique private int vro$cachedBoundsGeneration = Integer.MIN_VALUE;

    @Inject(method = "createRenderBoundingBox", at = @At("HEAD"), cancellable = true, remap = false)
    private void vro$createDirectionalBeltBounds(CallbackInfoReturnable<AABB> cir) {
        if (!ClientOptimizationConfig.optimizationsEnabled()
                || !ClientOptimizationConfig.createSmartRenderBounds) {
            return;
        }

        BeltBlockEntity belt = (BeltBlockEntity) (Object) this;
        if (!belt.isController() || beltLength <= 0) {
            return;
        }

        BlockState state = belt.getBlockState();
        if (!state.hasProperty(BeltBlock.HORIZONTAL_FACING) || !state.hasProperty(BeltBlock.SLOPE)) {
            return;
        }

        Direction facing = state.getValue(BeltBlock.HORIZONTAL_FACING);
        BeltSlope slope = state.getValue(BeltBlock.SLOPE);
        boolean vertical = slope == BeltSlope.VERTICAL;
        int verticality = slope == BeltSlope.UPWARD ? 1 : slope == BeltSlope.DOWNWARD ? -1 : 0;
        cir.setReturnValue(CreateBoundsInvalidator.computeBeltBounds(
                belt.getBlockPos(), facing, vertical, verticality, beltLength));
    }

    @Redirect(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/simibubi/create/content/kinetics/belt/BeltBlockEntity;invalidateRenderBoundingBox()V"
            ),
            remap = false
    )
    private void vro$invalidateBoundsOnlyWhenShapeChanges(BeltBlockEntity belt) {
        if (!ClientOptimizationConfig.optimizationsEnabled()
                || !ClientOptimizationConfig.createSmartRenderBounds) {
            vro$cachedBoundsGeneration = Integer.MIN_VALUE;
            ((CreateCachedRenderBoundsAccessor) (Object) belt).vro$invalidateRenderBoundingBox();
            return;
        }

        BlockState state = belt.getBlockState();
        boolean controller = belt.isController();
        int generation = CreateBoundsInvalidator.generation();
        if (vro$cachedBeltLength != beltLength
                || vro$cachedBeltState != state
                || vro$cachedController != controller
                || vro$cachedBoundsGeneration != generation) {
            vro$cachedBeltLength = beltLength;
            vro$cachedBeltState = state;
            vro$cachedController = controller;
            vro$cachedBoundsGeneration = generation;
            ((CreateCachedRenderBoundsAccessor) (Object) belt).vro$invalidateRenderBoundingBox();
        }
    }
}
