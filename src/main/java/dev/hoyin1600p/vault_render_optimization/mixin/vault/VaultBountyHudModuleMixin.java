package dev.hoyin1600p.vault_render_optimization.mixin.vault;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.hoyin1600p.vault_render_optimization.config.ClientOptimizationConfig;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Caches {@code BountyHudModule.collectLines} per player game tick (and GUI dimensions) instead of
 * re-splitting bounty text and allocating Streams 5 times per render frame across {@code baseWidth},
 * {@code baseHeight}, and {@code renderModule}.
 */
@Pseudo
@Mixin(targets = "iskallia.vault.client.render.hud.module.BountyHudModule", remap = false)
public abstract class VaultBountyHudModuleMixin {
    @Unique
    private List<?> vro$cachedLines;

    @Unique
    private int vro$cachedTick = Integer.MIN_VALUE;

    @Unique
    private int vro$cachedGuiWidth;

    @Unique
    private int vro$cachedGuiHeight;

    @Unique
    private Player vro$cachedPlayer;

    @Inject(method = "collectLines", at = @At("HEAD"), cancellable = true, require = 0)
    private void vro$reuseCollectedLines(@Coerce Object context, CallbackInfoReturnable<List<?>> cir) {
        if (!ClientOptimizationConfig.optimizationsEnabled()
                || !ClientOptimizationConfig.vaultHudDataCaches
                || !RenderSystem.isOnRenderThread()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null) {
            return;
        }
        int tick = player.tickCount;
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();
        if (vro$cachedLines != null
                && tick == vro$cachedTick
                && player == vro$cachedPlayer
                && w == vro$cachedGuiWidth
                && h == vro$cachedGuiHeight) {
            cir.setReturnValue(vro$cachedLines);
        }
    }

    @Inject(method = "collectLines", at = @At("RETURN"), require = 0)
    private void vro$storeCollectedLines(@Coerce Object context, CallbackInfoReturnable<List<?>> cir) {
        if (!ClientOptimizationConfig.optimizationsEnabled()
                || !ClientOptimizationConfig.vaultHudDataCaches
                || !RenderSystem.isOnRenderThread()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null) {
            return;
        }
        vro$cachedLines = cir.getReturnValue();
        vro$cachedTick = player.tickCount;
        vro$cachedPlayer = player;
        vro$cachedGuiWidth = mc.getWindow().getGuiScaledWidth();
        vro$cachedGuiHeight = mc.getWindow().getGuiScaledHeight();
    }
}
