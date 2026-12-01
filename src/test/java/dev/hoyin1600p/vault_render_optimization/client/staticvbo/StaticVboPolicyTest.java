package dev.hoyin1600p.vault_render_optimization.client.staticvbo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class StaticVboPolicyTest {
    @Test
    void armorVboUsesHighPolyCubeThresholdSoLowPolyVanillaArmorStaysBatched() {
        assertEquals(6, StaticArmorVboRenderer.minCubes(false));
        assertEquals(12, StaticArmorVboRenderer.minCubes(true));
        assertTrue(StaticArmorVboRenderer.minCubes(true) > StaticArmorVboRenderer.minCubes(false));
    }

    @Test
    void irisCompatHandlesNullAndNonIrisRenderTypesSafely() {
        assertFalse(StaticVboIrisCompat.isIrisWrappedRenderType(null));
        assertFalse(StaticVboIrisCompat.isGbufferPhaseActive());
    }
}
