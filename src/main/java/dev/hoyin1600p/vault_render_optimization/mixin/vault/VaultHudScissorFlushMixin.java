package dev.hoyin1600p.vault_render_optimization.mixin.vault;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.hoyin1600p.vault_render_optimization.client.hud.VaultHudBatchingHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Flushes pending Vault HUD batches before scissor state changes so scissored draws
 * (such as scrap crumble animations) clip the exact geometry emitted inside the scissor box.
 */
@Mixin(value = RenderSystem.class, remap = true)
public abstract class VaultHudScissorFlushMixin {
    @Inject(method = "enableScissor(IIII)V", at = @At("HEAD"), require = 1)
    private static void vro$flushBeforeEnableScissor(int x, int y, int width, int height, CallbackInfo ci) {
        if (VaultHudBatchingHelper.isActive()) {
            VaultHudBatchingHelper.flushPending();
        }
    }

    @Inject(method = "disableScissor()V", at = @At("HEAD"), require = 1)
    private static void vro$flushBeforeDisableScissor(CallbackInfo ci) {
        if (VaultHudBatchingHelper.isActive()) {
            VaultHudBatchingHelper.flushPending();
        }
    }
}
