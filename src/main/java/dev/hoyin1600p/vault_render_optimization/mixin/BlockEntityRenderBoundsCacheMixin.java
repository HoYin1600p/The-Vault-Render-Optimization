package dev.hoyin1600p.vault_render_optimization.mixin;

import dev.hoyin1600p.vault_render_optimization.config.ClientOptimizationConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.extensions.IForgeBlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/**
 * Caches Forge's default {@link IForgeBlockEntity#getRenderBoundingBox()} result per
 * {@link BlockEntity} instance keyed on {@code (blockState, level)}, avoiding per-frame
 * {@code getCollisionShape() -> bounds() -> AABB.move()} allocations across every visible block
 * entity in both main and shadow passes.
 *
 * <p>Subclasses that declare their own {@code getRenderBoundingBox()} (Beacons, Create contraptions,
 * modded dynamic render bounds) win via normal virtual dispatch and are completely unaffected.
 * Moving/opening vanilla block entities ({@link ShulkerBoxBlockEntity},
 * {@link PistonMovingBlockEntity}) bypass the cache.</p>
 */
@Mixin(BlockEntity.class)
public abstract class BlockEntityRenderBoundsCacheMixin implements IForgeBlockEntity {
    @Shadow
    @Final
    protected BlockPos worldPosition;

    @Shadow
    private BlockState blockState;

    @Shadow
    protected Level level;

    @Unique
    private AABB vro$cachedRenderBounds;

    @Unique
    private BlockState vro$cachedBoundsState;

    @Unique
    private Level vro$cachedBoundsLevel;

    @Override
    public AABB getRenderBoundingBox() {
        Object self = this;
        BlockState state = this.blockState;
        Level lvl = this.level;
        Block block = state.getBlock();
        if (!ClientOptimizationConfig.optimizationsEnabled()
                || !ClientOptimizationConfig.blockEntityRenderBoundsCache
                || self instanceof ShulkerBoxBlockEntity
                || self instanceof PistonMovingBlockEntity
                || (block != null && block.hasDynamicShape())) {
            return vro$computeForgeDefaultRenderBounds(state, lvl, this.worldPosition);
        }
        AABB cached = this.vro$cachedRenderBounds;
        if (cached != null && state == this.vro$cachedBoundsState && lvl == this.vro$cachedBoundsLevel) {
            return cached;
        }
        return vro$computeAndCache(state, lvl, this.worldPosition);
    }

    /**
     * Computes Forge's default render bounds and caches the result only when collision-shape
     * lookup succeeded without falling back to the exception box.
     */
    @Unique
    private AABB vro$computeAndCache(BlockState state, Level lvl, BlockPos pos) {
        AABB bb = IForgeBlockEntity.INFINITE_EXTENT_AABB;
        Block block = state.getBlock();
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        if (block == Blocks.ENCHANTING_TABLE) {
            bb = new AABB(x, y, z, x + 1, y + 1, z + 1);
        } else if (block == Blocks.CHEST || block == Blocks.TRAPPED_CHEST) {
            bb = new AABB(x - 1, y, z - 1, x + 2, y + 2, z + 2);
        } else if (block == Blocks.STRUCTURE_BLOCK) {
            bb = IForgeBlockEntity.INFINITE_EXTENT_AABB;
        } else if (block != null && block != Blocks.BEACON) {
            AABB cbb = null;
            try {
                VoxelShape collisionShape = state.getCollisionShape(lvl, pos);
                if (!collisionShape.isEmpty()) {
                    cbb = collisionShape.bounds().move(pos);
                }
            } catch (Exception e) {
                return new AABB(x - 1, y, z - 1, x + 1, y + 1, z + 1);
            }
            if (cbb != null) {
                bb = cbb;
            }
        }
        this.vro$cachedRenderBounds = bb;
        this.vro$cachedBoundsState = state;
        this.vro$cachedBoundsLevel = lvl;
        return bb;
    }

    /**
     * Exact equivalent of Forge 1.18.2's default {@link IForgeBlockEntity#getRenderBoundingBox()},
     * avoiding {@code IForgeBlockEntity.super.getRenderBoundingBox()} which Mixin cannot rewrite
     * safely from an interface {@code invokespecial} into a class methodref on {@link BlockEntity}.
     */
    @Unique
    private static AABB vro$computeForgeDefaultRenderBounds(BlockState state, Level lvl, BlockPos pos) {
        AABB bb = IForgeBlockEntity.INFINITE_EXTENT_AABB;
        Block block = state.getBlock();
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        if (block == Blocks.ENCHANTING_TABLE) {
            bb = new AABB(x, y, z, x + 1, y + 1, z + 1);
        } else if (block == Blocks.CHEST || block == Blocks.TRAPPED_CHEST) {
            bb = new AABB(x - 1, y, z - 1, x + 2, y + 2, z + 2);
        } else if (block == Blocks.STRUCTURE_BLOCK) {
            bb = IForgeBlockEntity.INFINITE_EXTENT_AABB;
        } else if (block != null && block != Blocks.BEACON) {
            AABB cbb = null;
            try {
                VoxelShape collisionShape = state.getCollisionShape(lvl, pos);
                if (!collisionShape.isEmpty()) {
                    cbb = collisionShape.bounds().move(pos);
                }
            } catch (Exception e) {
                cbb = new AABB(x - 1, y, z - 1, x + 1, y + 1, z + 1);
            }
            if (cbb != null) {
                bb = cbb;
            }
        }
        return bb;
    }
}
