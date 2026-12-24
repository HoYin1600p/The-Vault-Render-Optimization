package dev.hoyin1600p.vault_render_optimization.client.create;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.io.InputStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

class CreateBeltBoundsTest {
    private static final Direction[] HORIZONTAL = {
            Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST
    };

    @Test
    void coversControllerAndFarEndpointForAllFacingsSlopesAndLengths() {
        BlockPos origin = new BlockPos(10, 64, -20);
        int[] lengths = {1, 2, 5, 10};
        // Each entry: {vertical (0/1), verticality (-1/0/+1)}
        int[][] slopes = {
                {0, 0},   // HORIZONTAL / SIDEWAYS
                {0, 1},   // UPWARD
                {0, -1},  // DOWNWARD
                {1, 0}    // VERTICAL
        };

        for (Direction facing : HORIZONTAL) {
            for (int[] slope : slopes) {
                boolean vertical = slope[0] == 1;
                int verticality = slope[1];
                for (int beltLength : lengths) {
                    int span = beltLength - 1;
                    BlockPos expectedEnd;
                    if (vertical) {
                        int stepY = facing.getAxisDirection() == Direction.AxisDirection.POSITIVE ? span : -span;
                        expectedEnd = origin.above(stepY);
                    } else {
                        expectedEnd = origin.relative(facing, span).above(verticality * span);
                    }

                    AABB bounds = CreateBoundsInvalidator.computeBeltBounds(origin, facing, vertical, verticality, beltLength);

                    // Must cover both endpoints plus a 1-block margin for belt items regardless of speed.
                    assertTrue(bounds.contains(origin.getX() + 0.5, origin.getY() + 0.5, origin.getZ() + 0.5),
                            () -> "Missing controller for " + facing + " vertical=" + vertical + " vert=" + verticality + " len=" + beltLength);
                    assertTrue(bounds.contains(expectedEnd.getX() + 0.5, expectedEnd.getY() + 0.5, expectedEnd.getZ() + 0.5),
                            () -> "Missing end " + expectedEnd + " for " + facing + " vertical=" + vertical + " vert=" + verticality + " len=" + beltLength);
                    assertTrue(bounds.minY <= Math.min(origin.getY(), expectedEnd.getY()) - 1.0);
                    assertTrue(bounds.maxY >= Math.max(origin.getY(), expectedEnd.getY()) + 2.0);
                }
            }
        }
    }

    @Test
    void zeroOrNegativeLengthFallsBackToInflatedControllerBox() {
        BlockPos origin = new BlockPos(0, 0, 0);
        AABB expected = new AABB(origin).inflate(1.0);
        assertEquals(expected, CreateBoundsInvalidator.computeBeltBounds(origin, Direction.EAST, false, 0, 0));
        assertEquals(expected, CreateBoundsInvalidator.computeBeltBounds(origin, Direction.NORTH, true, 0, -3));
    }

    @Test
    void invalidationGenerationMonotonicallyAdvances() {
        int before = CreateBoundsInvalidator.generation();
        CreateBoundsInvalidator.bumpGeneration();
        assertEquals(before + 1, CreateBoundsInvalidator.generation());
    }

    @Test
    void beltMixinUsesPhysicalGeometryAndGenerationNotChainDirection() throws IOException {
        ClassNode node = readClass("dev/hoyin1600p/vault_render_optimization/mixin/CreateBeltBoundsMixin");
        boolean callsChainDirection = false;
        boolean readsFacing = false;
        boolean readsSlope = false;
        boolean callsInvalidator = false;
        for (var method : node.methods) {
            for (var insn : method.instructions) {
                if (insn instanceof MethodInsnNode call) {
                    if (call.name.equals("getBeltChainDirection")) {
                        callsChainDirection = true;
                    }
                    if (call.owner.endsWith("CreateBoundsInvalidator") && call.name.equals("computeBeltBounds")) {
                        callsInvalidator = true;
                    }
                } else if (insn instanceof FieldInsnNode field && field.owner.endsWith("BeltBlock")) {
                    if (field.name.equals("HORIZONTAL_FACING")) readsFacing = true;
                    if (field.name.equals("SLOPE")) readsSlope = true;
                }
            }
        }
        assertFalse(callsChainDirection, "CreateBeltBoundsMixin must not depend on movement direction");
        assertTrue(readsFacing && readsSlope, "CreateBeltBoundsMixin must derive bounds from HORIZONTAL_FACING and SLOPE");
        assertTrue(callsInvalidator, "CreateBeltBoundsMixin must delegate to CreateBoundsInvalidator.computeBeltBounds");
    }

    private static ClassNode readClass(String internalName) throws IOException {
        ClassNode node = new ClassNode();
        try (InputStream stream = CreateBeltBoundsTest.class.getResourceAsStream("/" + internalName + ".class")) {
            assertNotNull(stream, "Missing class " + internalName);
            new ClassReader(stream).accept(node, 0);
        }
        return node;
    }
}
