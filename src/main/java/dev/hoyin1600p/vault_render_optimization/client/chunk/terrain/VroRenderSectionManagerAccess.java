package dev.hoyin1600p.vault_render_optimization.client.chunk.terrain;

import java.util.List;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Duck interface mixed onto Embeddium's {@code RenderSectionManager} for shadow graph caching. */
public interface VroRenderSectionManagerAccess {
    int vro$getTerrainMutationGeneration();

    void vro$clearNeedsUpdate();

    List<BlockEntity> vro$getVisibleBlockEntities();
}
