package dev.hoyin1600p.vault_render_optimization.client.entitygpu;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class GpuBlockModelsSameQuadsTest {
    @Test
    void matchesFreshWrapperListsHoldingIdenticalQuadInstances() {
        Object q1 = new Object();
        Object q2 = new Object();
        List<Object> first = new ArrayList<>(List.of(q1, q2));
        List<Object> second = new ArrayList<>(List.of(q1, q2));
        List<Object> different = new ArrayList<>(List.of(q1, new Object()));

        assertTrue(GpuBlockModels.sameQuads(first, first));
        assertTrue(GpuBlockModels.sameQuads(first, second));
        assertFalse(GpuBlockModels.sameQuads(first, different));
        assertFalse(GpuBlockModels.sameQuads(first, List.of(q1)));
        assertFalse(GpuBlockModels.sameQuads(first, null));
    }
}
