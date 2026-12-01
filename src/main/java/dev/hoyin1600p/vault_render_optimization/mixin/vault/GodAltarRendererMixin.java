package dev.hoyin1600p.vault_render_optimization.mixin.vault;

import dev.hoyin1600p.vault_render_optimization.config.ClientOptimizationConfig;
import iskallia.vault.block.base.GodAltarTileEntity;
import java.util.WeakHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Caches the unactivated God Altar title extracted from NBT instead of serializing the entire
 * {@link GodAltarTileEntity} via {@code saveWithoutMetadata()} on every rendered frame.
 */
@Pseudo
@Mixin(targets = "iskallia.vault.block.render.GodAltarRenderer", remap = false)
public abstract class GodAltarRendererMixin {
    @Unique
    private static final long VRO$REFRESH_TICKS = 20L;

    @Unique
    private final WeakHashMap<GodAltarTileEntity, String> vro$titleCache = new WeakHashMap<>(4);

    @Unique
    private final WeakHashMap<GodAltarTileEntity, Long> vro$tickCache = new WeakHashMap<>(4);

    @Inject(method = "extractTitleFromNBT", at = @At("HEAD"), cancellable = true, require = 0)
    private void vro$cacheExtractedTitle(GodAltarTileEntity altar, CallbackInfoReturnable<String> cir) {
        if (!ClientOptimizationConfig.optimizationsEnabled()
                || !ClientOptimizationConfig.vaultBlockEntityCaches
                || altar == null) {
            return;
        }
        Level level = altar.getLevel();
        long now = level != null ? level.getGameTime() : 0L;
        String cached = vro$titleCache.get(altar);
        Long lastTick = vro$tickCache.get(altar);
        if (cached != null && lastTick != null && (now - lastTick) < VRO$REFRESH_TICKS && now >= lastTick) {
            cir.setReturnValue(cached);
            return;
        }

        String title = "Unknown Task";
        CompoundTag tag = altar.saveWithoutMetadata();
        if (tag.contains("taskPool")) {
            CompoundTag taskPool = tag.getCompound("taskPool");
            if (taskPool.contains("renderer")) {
                CompoundTag renderer = taskPool.getCompound("renderer");
                if (renderer.contains("title")) {
                    title = renderer.getString("title");
                }
            }
        }
        vro$titleCache.put(altar, title);
        vro$tickCache.put(altar, now);
        cir.setReturnValue(title);
    }
}
