package dev.hoyin1600p.vault_render_optimization.client.create;

import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

/**
 * Dependency-free invalidation counter and pure geometry helpers for cached Create block-entity
 * render bounds. Bump when config options or Compare Mode change so cached boxes recompute.
 */
public final class CreateBoundsInvalidator {
    private static final AtomicInteger GENERATION = new AtomicInteger();

    private CreateBoundsInvalidator() {
    }

    public static void bumpGeneration() {
        GENERATION.incrementAndGet();
    }

    public static int generation() {
        return GENERATION.get();
    }

    /**
     * Computes physical belt render bounds from controller position, horizontal facing, slope,
     * and belt length. Matches Create's belt placement geometry rather than movement direction.
     *
     * @param vertical    true when slope is VERTICAL
     * @param verticality +1 for UPWARD, -1 for DOWNWARD, 0 for HORIZONTAL/SIDEWAYS
     */
    public static AABB computeBeltBounds(BlockPos pos, Direction facing, boolean vertical, int verticality, int beltLength) {
        int length = Math.max(0, beltLength - 1);
        int dx = 0;
        int dy = 0;
        int dz = 0;
        if (vertical) {
            dy = (facing.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : -1) * length;
        } else {
            dx = facing.getStepX() * length;
            dz = facing.getStepZ() * length;
            dy = verticality * length;
        }
        return new AABB(pos).expandTowards(dx, dy, dz).inflate(1.0);
    }
}
