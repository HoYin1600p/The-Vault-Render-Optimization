package dev.hoyin1600p.vault_render_optimization.client.chunk.terrain;

/** Duck interface mixed onto Embeddium's {@code RenderRegion} for cached draw batches. */
public interface VroRenderRegionCacheAccess {
    RegionDrawBatchCache vro$getDrawBatchCache();

    RegionDrawBatchCache vro$getOrCreateDrawBatchCache();

    int vro$getUploadGeneration();

    void vro$invalidateDrawBatches();

    void vro$deleteDrawBatches();
}
