package dev.hoyin1600p.vault_render_optimization.client.create;

import com.jozufozu.flywheel.backend.instancing.InstanceWorld;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.hoyin1600p.vault_render_optimization.VaultRenderOptimization;
import dev.hoyin1600p.vault_render_optimization.config.ClientOptimizationConfig;
import dev.hoyin1600p.vault_render_optimization.util.ModIds;
import net.minecraftforge.fml.ModList;

/**
 * Coordinates safe OpenGL teardown for Flywheel and Create world-attached rendering state.
 * Keeps Create class references behind a separate helper so Flywheel-only setups never classload Create.
 */
public final class FlywheelGpuCleanup {
    private FlywheelGpuCleanup() {
    }

    /** Leak/correctness fix: controlled by its own config switch so Compare Mode does not re-enable VRAM leaks. */
    public static boolean shouldFixFlywheelLeaks() {
        return ClientOptimizationConfig.createFlywheelGpuLeakFixes;
    }

    /** Performance/stall fix for animated instance VBOs; yields to Compare Mode. */
    public static boolean shouldUseDynamicBufferUpdates() {
        return ClientOptimizationConfig.optimizationsEnabled()
                && ClientOptimizationConfig.createFlywheelDynamicBufferUpdates;
    }

    /**
     * Deletes OpenGL resources owned by a value removed from Flywheel's {@code WorldAttached} maps on
     * client world unload. Executes immediately on the render thread or defers via {@code RenderSystem}.
     */
    public static void deleteWorldAttachedValue(Object value) {
        if (value == null) {
            return;
        }
        if (value instanceof InstanceWorld instanceWorld) {
            runOnRenderThread(() -> deleteInstanceWorldSafely(instanceWorld));
            return;
        }
        if (isCreateLoaded()) {
            CreateContraptionWorldCleanup.tryDeleteOnRenderThread(value);
        }
    }

    static void runOnRenderThread(Runnable action) {
        if (RenderSystem.isOnRenderThread()) {
            action.run();
        } else {
            RenderSystem.recordRenderCall(action::run);
        }
    }

    private static void deleteInstanceWorldSafely(InstanceWorld instanceWorld) {
        try {
            instanceWorld.delete();
        } catch (RuntimeException failure) {
            VaultRenderOptimization.LOGGER.warn("Failed to delete unloaded Flywheel InstanceWorld", failure);
        }
    }

    private static boolean isCreateLoaded() {
        ModList modList = ModList.get();
        return modList != null && modList.isLoaded(ModIds.CREATE);
    }
}
