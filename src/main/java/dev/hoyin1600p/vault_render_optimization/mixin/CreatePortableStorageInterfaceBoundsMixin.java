package dev.hoyin1600p.vault_render_optimization.mixin;

import com.simibubi.create.content.contraptions.actors.psi.PortableStorageInterfaceBlockEntity;
import com.simibubi.create.foundation.blockEntity.CachedRenderBBBlockEntity;
import dev.hoyin1600p.vault_render_optimization.client.create.CreateBoundsInvalidator;
import dev.hoyin1600p.vault_render_optimization.config.ClientOptimizationConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PortableStorageInterfaceBlockEntity.class, remap = false)
public abstract class CreatePortableStorageInterfaceBoundsMixin extends CachedRenderBBBlockEntity {
    @Unique private BlockState vro$cachedState;
    @Unique private int vro$cachedBoundsGeneration = Integer.MIN_VALUE;

    protected CreatePortableStorageInterfaceBoundsMixin(BlockEntityType<?> type, BlockPos pos, BlockState state) {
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
    private void vro$createDirectionalInterfaceBounds(CallbackInfoReturnable<AABB> cir) {
        if (!ClientOptimizationConfig.optimizationsEnabled()
                || !ClientOptimizationConfig.createSmartRenderBounds) {
            return;
        }
        Direction facing = getBlockState().getOptionalValue(BlockStateProperties.FACING).orElse(null);
        if (facing == null) {
            return;
        }
        cir.setReturnValue(new AABB(getBlockPos())
                .expandTowards(facing.getStepX() * 2, facing.getStepY() * 2, facing.getStepZ() * 2)
                .inflate(0.25));
    }
}
