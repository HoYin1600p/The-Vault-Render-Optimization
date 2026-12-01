package dev.hoyin1600p.vault_render_optimization.client.benchmark;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mockStatic;
import dev.hoyin1600p.vault_render_optimization.client.entitygpu.GpuEntityModels;
import dev.hoyin1600p.vault_render_optimization.client.staticvbo.StaticVboRegistry;
import dev.hoyin1600p.vault_render_optimization.config.ClientOptimizationConfig;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class GpuBenchmarkTogglesTest {
    private static final Set<String> STANDALONE_STATIC_VBOS = Set.of(
            "gpu_static_armor_vbos",
            "gpu_static_geckolib_vbos"
    );

    @Test void uninitializedAndActiveAreAvailableButFailuresAndCompareModeAreNot() {
        try (var gpu = mockStatic(GpuEntityModels.class);
             var config = mockStatic(ClientOptimizationConfig.class);
             var registry = mockStatic(StaticVboRegistry.class)) {
            config.when(ClientOptimizationConfig::optimizationsEnabled).thenReturn(true);
            registry.when(StaticVboRegistry::isGeckoLibAvailable).thenReturn(true);
            for (GpuEntityModels.State state : GpuEntityModels.State.values()) {
                gpu.when(GpuEntityModels::state).thenReturn(state);
                for (BenchmarkToggle toggle : GpuBenchmarkToggles.create(true)) {
                    boolean expected = STANDALONE_STATIC_VBOS.contains(toggle.id())
                            || state == GpuEntityModels.State.ACTIVE
                            || state == GpuEntityModels.State.UNINITIALIZED;
                    assertEquals(expected, toggle.available(), state + " " + toggle.id());
                    assertEquals(expected, toggle.unavailableReason().isEmpty());
                }
            }
            registry.when(StaticVboRegistry::isGeckoLibAvailable).thenReturn(false);
            gpu.when(GpuEntityModels::state).thenReturn(GpuEntityModels.State.ACTIVE);
            for (BenchmarkToggle toggle : GpuBenchmarkToggles.create(false)) {
                assertEquals(!toggle.id().equals("gpu_static_geckolib_vbos"), toggle.available(), toggle.id());
            }

            config.when(ClientOptimizationConfig::optimizationsEnabled).thenReturn(false);
            assertTrue(GpuBenchmarkToggles.create(false).stream().noneMatch(BenchmarkToggle::available));
        }
    }

    @Test void dependenciesStayEnabledAcrossAllRoundsAndRestoreFromDefaultOff() {
        boolean base = ClientOptimizationConfig.gpuEntityModels;
        boolean items = ClientOptimizationConfig.gpuItems;
        boolean particles = ClientOptimizationConfig.gpuParticles;
        boolean shaderEntities = ClientOptimizationConfig.gpuEntityModelsWithShaders;
        boolean shaderParticles = ClientOptimizationConfig.gpuParticlesWithShaders;
        boolean staticArmor = ClientOptimizationConfig.gpuStaticArmorVbos;
        boolean staticGecko = ClientOptimizationConfig.gpuStaticGeckolibVbos;
        try {
            for (boolean shaders : new boolean[] {false, true}) {
                ClientOptimizationConfig.gpuEntityModels = false;
                ClientOptimizationConfig.gpuItems = false;
                ClientOptimizationConfig.gpuParticles = false;
                ClientOptimizationConfig.gpuEntityModelsWithShaders = false;
                ClientOptimizationConfig.gpuParticlesWithShaders = false;
                ClientOptimizationConfig.gpuStaticArmorVbos = false;
                ClientOptimizationConfig.gpuStaticGeckolibVbos = false;
                List<BenchmarkToggle> toggles = GpuBenchmarkToggles.create(shaders);
                for (BenchmarkToggle toggle : toggles) {
                    if (toggle.id().equals("gpu_entity_models")) continue;
                    boolean standalone = STANDALONE_STATIC_VBOS.contains(toggle.id());
                    if (standalone) {
                        ClientOptimizationConfig.gpuEntityModels = true;
                    }
                    toggle.beginMeasure();
                    for (int round = 0; round < 4; round++) {
                        toggle.applySession(BenchmarkPlan.enabled(round));
                        if (standalone) {
                            assertFalse(ClientOptimizationConfig.gpuEntityModels, toggle.id());
                        } else {
                            assertTrue(ClientOptimizationConfig.gpuEntityModels, toggle.id());
                        }
                        if (shaders && toggle.id().equals("gpu_items")) {
                            assertTrue(ClientOptimizationConfig.gpuEntityModelsWithShaders);
                        }
                        if (shaders && toggle.id().equals("gpu_particles_with_shaders")) {
                            assertTrue(ClientOptimizationConfig.gpuParticles);
                            assertFalse(ClientOptimizationConfig.gpuEntityModelsWithShaders);
                        }
                    }
                    toggle.applySession(false);
                    toggle.endMeasure();
                    if (standalone) {
                        assertTrue(ClientOptimizationConfig.gpuEntityModels, toggle.id());
                        ClientOptimizationConfig.gpuEntityModels = false;
                    } else {
                        assertFalse(ClientOptimizationConfig.gpuEntityModels, toggle.id());
                    }
                    assertFalse(ClientOptimizationConfig.gpuItems);
                    assertFalse(ClientOptimizationConfig.gpuParticles);
                    assertFalse(ClientOptimizationConfig.gpuEntityModelsWithShaders);
                    assertFalse(ClientOptimizationConfig.gpuParticlesWithShaders);
                    assertFalse(ClientOptimizationConfig.gpuStaticArmorVbos);
                    assertFalse(ClientOptimizationConfig.gpuStaticGeckolibVbos);
                }
            }
        } finally {
            ClientOptimizationConfig.gpuEntityModels = base;
            ClientOptimizationConfig.gpuItems = items;
            ClientOptimizationConfig.gpuParticles = particles;
            ClientOptimizationConfig.gpuEntityModelsWithShaders = shaderEntities;
            ClientOptimizationConfig.gpuParticlesWithShaders = shaderParticles;
            ClientOptimizationConfig.gpuStaticArmorVbos = staticArmor;
            ClientOptimizationConfig.gpuStaticGeckolibVbos = staticGecko;
        }
    }
}
