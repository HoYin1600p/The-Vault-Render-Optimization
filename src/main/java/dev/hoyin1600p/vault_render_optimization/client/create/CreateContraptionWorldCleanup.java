package dev.hoyin1600p.vault_render_optimization.client.create;

import com.simibubi.create.content.contraptions.render.ContraptionRenderingWorld;
import dev.hoyin1600p.vault_render_optimization.VaultRenderOptimization;

/** Create-only helper loaded strictly after checking {@code ModList.get().isLoaded(ModIds.CREATE)}. */
public final class CreateContraptionWorldCleanup {
    private CreateContraptionWorldCleanup() {
    }

    public static void tryDeleteOnRenderThread(Object value) {
        if (value instanceof ContraptionRenderingWorld<?> renderingWorld) {
            FlywheelGpuCleanup.runOnRenderThread(() -> deleteRenderingWorldSafely(renderingWorld));
        }
    }

    public static void clearFallbackMeshesOnUnload() {
        FlywheelGpuCleanup.runOnRenderThread(SectionedContraptionRenderer::clearFallbackMeshes);
    }

    private static void deleteRenderingWorldSafely(ContraptionRenderingWorld<?> renderingWorld) {
        try {
            renderingWorld.delete();
        } catch (RuntimeException failure) {
            VaultRenderOptimization.LOGGER.warn("Failed to delete unloaded Create ContraptionRenderingWorld", failure);
        }
    }
}
