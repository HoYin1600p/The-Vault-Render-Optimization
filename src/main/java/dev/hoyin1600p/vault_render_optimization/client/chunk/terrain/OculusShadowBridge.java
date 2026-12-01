package dev.hoyin1600p.vault_render_optimization.client.chunk.terrain;

import dev.hoyin1600p.vault_render_optimization.util.ModIds;
import java.util.List;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.fml.ModList;

/**
 * Optional zero-reflection bridge to Oculus's shadow-pass state. Loads Oculus classes only when
 * Oculus is installed; degrades cleanly to no-ops otherwise.
 */
public final class OculusShadowBridge {
    private static final boolean OCULUS = isLoaded();
    private static volatile boolean broken;

    private OculusShadowBridge() {
    }

    private static boolean isLoaded() {
        try {
            ModList mods = ModList.get();
            return mods != null && mods.isLoaded(ModIds.OCULUS);
        } catch (Throwable failure) {
            return false;
        }
    }

    public static boolean isAvailable() {
        return OCULUS && !broken;
    }

    public static boolean areShadowsRendering() {
        if (!OCULUS || broken) {
            return false;
        }
        try {
            return Holder.areShadowsRendering();
        } catch (Throwable failure) {
            broken = true;
            return false;
        }
    }

    /**
     * Publishes the cached shadow-pass visible block entities list into Oculus's
     * {@code ShadowRenderer.visibleBlockEntities}, matching Oculus's
     * {@code MixinRenderSectionManager#iris$captureVisibleBlockEntities}.
     */
    public static void publishVisibleBlockEntities(List<BlockEntity> blockEntities) {
        if (!OCULUS || broken || blockEntities == null) {
            return;
        }
        try {
            Holder.publishVisibleBlockEntities(blockEntities);
        } catch (Throwable failure) {
            broken = true;
        }
    }

    private static final class Holder {
        static boolean areShadowsRendering() {
            return net.coderbot.iris.shadows.ShadowRenderingState.areShadowsCurrentlyBeingRendered();
        }

        static void publishVisibleBlockEntities(List<BlockEntity> blockEntities) {
            net.coderbot.iris.pipeline.ShadowRenderer.visibleBlockEntities = blockEntities;
        }
    }
}
