package dev.hoyin1600p.vault_render_optimization.client.staticvbo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.model.geom.ModelPart;
import org.junit.jupiter.api.Test;

class StaticModelPartVboCacheTest {
    private static ModelPart.Cube unitCube() {
        return new ModelPart.Cube(0, 0, 0.0F, 0.0F, 0.0F, 4.0F, 4.0F, 4.0F, 0.0F, 0.0F, 0.0F, false, 64.0F, 64.0F);
    }

    @Test
    void rejectsNullInvisibleAndEmptyParts() {
        StaticModelPartVboCache cache = new StaticModelPartVboCache();
        assertFalse(cache.inspectSubtree(null).eligible());

        ModelPart empty = new ModelPart(List.of(), Map.of());
        assertFalse(cache.inspectSubtree(empty).eligible());

        ModelPart invisible = new ModelPart(List.of(unitCube()), Map.of());
        invisible.visible = false;
        assertFalse(cache.inspectSubtree(invisible).eligible());
    }

    @Test
    void acceptsRigidHierarchyAndHashesChildTransformsDeterministically() {
        StaticModelPartVboCache cache = new StaticModelPartVboCache();
        ModelPart child = new ModelPart(List.of(unitCube()), Map.of());
        child.x = 2.0F;
        child.yRot = 0.5F;
        ModelPart root = new ModelPart(List.of(unitCube()), Map.of("child", child));

        StaticModelPartVboCache.SubtreeCheck first = cache.inspectSubtree(root);
        StaticModelPartVboCache.SubtreeCheck second = cache.inspectSubtree(root);
        assertTrue(first.eligible());
        assertEquals(2, first.visibleCubes());
        assertEquals(first.childPoseHash(), second.childPoseHash());

        // Root bone transforms do not affect childPoseHash (root pose is applied as a uniform matrix).
        root.x = 12.0F;
        root.yRot = 1.25F;
        StaticModelPartVboCache.SubtreeCheck rootMoved = cache.inspectSubtree(root);
        assertTrue(rootMoved.eligible());
        assertEquals(first.childPoseHash(), rootMoved.childPoseHash());
    }

    @Test
    void marksPartIneligibleWhenChildBoneAnimatesRepeatedly() {
        StaticModelPartVboCache cache = new StaticModelPartVboCache();
        ModelPart child = new ModelPart(List.of(unitCube()), Map.of());
        ModelPart root = new ModelPart(List.of(unitCube()), Map.of("wing", child));

        StaticModelPartVboCache.SubtreeCheck initial = cache.inspectSubtree(root);
        assertTrue(initial.eligible());

        child.xRot = 0.1F;
        StaticModelPartVboCache.SubtreeCheck change1 = cache.inspectSubtree(root);
        assertTrue(change1.eligible());
        assertNotEquals(initial.childPoseHash(), change1.childPoseHash());

        child.xRot = 0.2F;
        assertTrue(cache.inspectSubtree(root).eligible());

        // Third distinct child pose marks the subtree dynamic so it stays on CPU without VBO churn.
        child.xRot = 0.3F;
        assertFalse(cache.inspectSubtree(root).eligible());
        assertFalse(cache.inspectSubtree(root).eligible());
    }

    @Test
    void packRgbaClampsOutOfRangeChannels() {
        assertEquals(0xFFFFFFFF, StaticModelPartVboCache.packRgba(2.0F, 1.0F, 1.5F, 3.0F));
        assertEquals(0x00000000, StaticModelPartVboCache.packRgba(-1.0F, 0.0F, -0.5F, -2.0F));
        assertEquals(0xFF804020, StaticModelPartVboCache.packRgba(128.0F / 255.0F, 64.0F / 255.0F, 32.0F / 255.0F, 1.0F));
    }

    @Test
    void reusesSingleBakeBuilderAcrossCalls() {
        StaticModelPartVboCache cache = new StaticModelPartVboCache();
        AtomicInteger allocations = new AtomicInteger();
        BufferBuilder first = cache.acquireBakeBuilder(() -> {
            allocations.incrementAndGet();
            return new BufferBuilder(16);
        });
        BufferBuilder second = cache.acquireBakeBuilder(() -> {
            allocations.incrementAndGet();
            return new BufferBuilder(16);
        });
        assertSame(first, second);
        assertEquals(1, allocations.get());
    }

    @Test
    void cacheKeysIncludeOculusMaterialIds() {
        ModelPart part = new ModelPart(List.of(unitCube()), Map.of());
        int idHash = System.identityHashCode(part);

        StaticModelPartVboCache.BaseKey baseA = new StaticModelPartVboCache.BaseKey(
                idHash, part, 123L, DefaultVertexFormat.NEW_ENTITY, null, 0, 0, 0xFFFFFFFF, 1, 2);
        StaticModelPartVboCache.BaseKey baseSame = new StaticModelPartVboCache.BaseKey(
                idHash, part, 123L, DefaultVertexFormat.NEW_ENTITY, null, 0, 0, 0xFFFFFFFF, 1, 2);
        StaticModelPartVboCache.BaseKey baseDiffIds = new StaticModelPartVboCache.BaseKey(
                idHash, part, 123L, DefaultVertexFormat.NEW_ENTITY, null, 0, 0, 0xFFFFFFFF, 9, 2);
        StaticModelPartVboCache.BaseKey baseDiffItem = new StaticModelPartVboCache.BaseKey(
                idHash, part, 123L, DefaultVertexFormat.NEW_ENTITY, null, 0, 0, 0xFFFFFFFF, 1, 7);

        assertEquals(baseA, baseSame);
        assertEquals(baseA.hashCode(), baseSame.hashCode());
        assertNotEquals(baseA, baseDiffIds);
        assertNotEquals(baseA, baseDiffItem);

        StaticModelPartVboCache.GlintKey glintA = new StaticModelPartVboCache.GlintKey(
                idHash, part, 123L, DefaultVertexFormat.NEW_ENTITY, 3, 4);
        StaticModelPartVboCache.GlintKey glintDiff = new StaticModelPartVboCache.GlintKey(
                idHash, part, 123L, DefaultVertexFormat.NEW_ENTITY, 3, 5);
        assertNotEquals(glintA, glintDiff);
    }
}
