package dev.hoyin1600p.vault_render_optimization.mixin.vault;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.hoyin1600p.vault_render_optimization.client.hud.VaultHudBatchingHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Wraps Vault Hunters' reworked HUD pass ({@code HudEntries.renderPlay}) in VRO's privately
 * buffered HUD batcher (bar art, scaled items, uses bars, and text), flushing before
 * {@code HudPixelShards.draw} and on return.
 */
@Pseudo
@Mixin(targets = "iskallia.vault.client.hud.HudEntries", remap = false)
public abstract class VaultHudEntriesBatchingMixin {
    @Inject(method = "renderPlay", at = @At("HEAD"), require = 0)
    private static void vro$beginVaultHudBatching(
            PoseStack poseStack, float partialTicks, int width, int height, boolean inVault, CallbackInfo ci) {
        VaultHudBatchingHelper.beginFrame();
    }

    @Inject(
            method = "renderPlay",
            at = @At(
                    value = "INVOKE",
                    target = "Liskallia/vault/client/render/hud/modern/HudPixelShards;draw(Lcom/mojang/blaze3d/vertex/PoseStack;F)V"
            ),
            require = 0
    )
    private static void vro$flushBeforePixelShards(
            PoseStack poseStack, float partialTicks, int width, int height, boolean inVault, CallbackInfo ci) {
        VaultHudBatchingHelper.endFrame();
    }

    @Inject(method = "renderPlay", at = @At("RETURN"), require = 0)
    private static void vro$endVaultHudBatching(
            PoseStack poseStack, float partialTicks, int width, int height, boolean inVault, CallbackInfo ci) {
        VaultHudBatchingHelper.endFrame();
    }
}
