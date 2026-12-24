package dev.hoyin1600p.vault_render_optimization.client.chunk.terrain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import org.junit.jupiter.api.Test;

class RegionDrawBatchCacheRegistryTest {
    @Test
    void registryAndTerrainInvalidatorLoadAndRunWithoutSodiumClasses() throws Exception {
        URL mainClasses = RegionDrawBatchCacheRegistry.class
                .getProtectionDomain().getCodeSource().getLocation();
        try (URLClassLoader sodiumFreeLoader = new URLClassLoader(new URL[]{mainClasses}, null) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (name.startsWith("me.jellysquid.")) {
                    throw new ClassNotFoundException("Blocked optional renderer class: " + name);
                }
                if (name.startsWith("dev.hoyin1600p.vault_render_optimization.client.chunk.terrain.RegionDrawBatchCacheRegistry")
                        || name.startsWith("dev.hoyin1600p.vault_render_optimization.client.render.TerrainGraphInvalidator")) {
                    Class<?> found = findLoadedClass(name);
                    if (found == null) {
                        found = findClass(name);
                    }
                    if (resolve) {
                        resolveClass(found);
                    }
                    return found;
                }
                return super.loadClass(name, resolve);
            }
        }) {
            Class<?> registry = sodiumFreeLoader.loadClass(
                    "dev.hoyin1600p.vault_render_optimization.client.chunk.terrain.RegionDrawBatchCacheRegistry");
            Method clearAll = registry.getMethod("clearAll");
            clearAll.invoke(null);

            Class<?> invalidator = sodiumFreeLoader.loadClass(
                    "dev.hoyin1600p.vault_render_optimization.client.render.TerrainGraphInvalidator");
            Method generation = invalidator.getMethod("generation");
            Method markDirty = invalidator.getMethod("markDirty");
            int before = (int) generation.invoke(null);
            markDirty.invoke(null);
            int after = (int) generation.invoke(null);
            assertTrue(after > before);
        }
    }

    @Test
    void registerAndUnregisterTrackEntriesWithoutDuplicates() {
        int baseline = RegionDrawBatchCacheRegistry.registeredCountForTest();
        Runnable entry = () -> { };
        try {
            RegionDrawBatchCacheRegistry.register(entry);
            RegionDrawBatchCacheRegistry.register(entry);
            RegionDrawBatchCacheRegistry.register(null);
            assertEquals(baseline + 1, RegionDrawBatchCacheRegistry.registeredCountForTest());

            RegionDrawBatchCacheRegistry.unregister(entry);
            RegionDrawBatchCacheRegistry.unregister(null);
            assertEquals(baseline, RegionDrawBatchCacheRegistry.registeredCountForTest());
        } finally {
            RegionDrawBatchCacheRegistry.unregister(entry);
        }
    }
}
