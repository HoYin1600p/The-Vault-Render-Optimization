package dev.hoyin1600p.vault_render_optimization.mixin;

import com.simibubi.create.content.kinetics.mechanicalArm.ArmBlock;
import com.simibubi.create.content.kinetics.mechanicalArm.ArmBlockEntity;
import com.simibubi.create.foundation.blockEntity.CachedRenderBBBlockEntity;
import dev.hoyin1600p.vault_render_optimization.client.create.CreateBoundsInvalidator;
import dev.hoyin1600p.vault_render_optimization.config.ClientOptimizationConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ArmBlockEntity.class, remap = false)
public abstract class CreateArmBoundsMixin extends CachedRenderBBBlockEntity {
    @Unique private BlockState vro$cachedState;
    @Unique private int vro$cachedBoundsGeneration = Integer.MIN_VALUE;

    protected CreateArmBoundsMixin(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public AABB getRenderBoundingBox() {
        BlockState state = getBlockState();
        int generation = CreateBoundsInvalidator.generation();
        if (vro$cachedState != state || vro$cachedBoundsGeneration != generation) {
            vro$cachedState = state;
            vro$cachedBoundsGeneration = generation;
            invalidateRenderBoundingBox();
        }
        return super.getRenderBoundingBox();
    }

    @Inject(method = "createRenderBoundingBox", at = @At("HEAD"), cancellable = true, remap = false)
    private void vro$createArmBounds(CallbackInfoReturnable<AABB> cir) {
        if (!ClientOptimizationConfig.optimizationsEnabled()
                || !ClientOptimizationConfig.createSmartRenderBounds) {
            return;
        }
        boolean ceiling = getBlockState().getOptionalValue(ArmBlock.CEILING).orElse(false);
        cir.setReturnValue(new AABB(getBlockPos()).inflate(2).expandTowards(0, ceiling ? -1 : 1, 0));
    }
}
