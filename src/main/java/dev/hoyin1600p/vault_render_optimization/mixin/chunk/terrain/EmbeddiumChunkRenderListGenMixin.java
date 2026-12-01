package dev.hoyin1600p.vault_render_optimization.mixin.chunk.terrain;

import dev.hoyin1600p.vault_render_optimization.client.chunk.terrain.VroChunkRenderListAccess;
import me.jellysquid.mods.sodium.client.render.chunk.ChunkRenderList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tracks rebuild generations on each Embeddium {@link ChunkRenderList} instance (both the main
 * list and Oculus's swapped shadow list independently).
 */
@Pseudo
@Mixin(value = ChunkRenderList.class, remap = false)
public abstract class EmbeddiumChunkRenderListGenMixin implements VroChunkRenderListAccess {
    @Unique
    private int vro$generation = 1;

    @Inject(method = "clear", at = @At("HEAD"), require = 1)
    private void vro$bumpListGeneration(CallbackInfo ci) {
        this.vro$generation++;
    }

    @Override
    public int vro$getGeneration() {
        return this.vro$generation;
    }
}
