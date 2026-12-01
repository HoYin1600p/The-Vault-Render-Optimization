package dev.hoyin1600p.vault_render_optimization.client.chunk.terrain;

/** Duck interface mixed onto Embeddium's {@code ChunkRenderList} to track list rebuilds. */
public interface VroChunkRenderListAccess {
    int vro$getGeneration();
}
