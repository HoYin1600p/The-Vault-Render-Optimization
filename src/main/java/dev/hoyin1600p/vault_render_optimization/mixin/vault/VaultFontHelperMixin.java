package dev.hoyin1600p.vault_render_optimization.mixin.vault;

import com.mojang.blaze3d.vertex.BufferBuilder;
import dev.hoyin1600p.vault_render_optimization.client.hud.VaultHudBatchingHelper;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Routes {@code FontHelper.drawStringWithBorder}'s 5-pass bordered HUD labels into VRO's private
 * Vault HUD text batch during {@code HudEntries.renderPlay}, and reuses a zero-allocation scratch
 * {@code BatchableImmediate} everywhere else.
 */
@Pseudo
@Mixin(targets = "iskallia.vault.client.gui.helper.FontHelper", remap = false)
public abstract class VaultFontHelperMixin {
    private static final String DRAW_WITH_BORDER =
            "drawStringWithBorder(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/network/chat/Component;FFII)F";

    @Redirect(
            method = DRAW_WITH_BORDER,
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/MultiBufferSource;immediate(Lcom/mojang/blaze3d/vertex/BufferBuilder;)Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;",
                    remap = true
            ),
            require = 0
    )
    private static MultiBufferSource.BufferSource vro$reuseBatchedTextBuffer(BufferBuilder builder) {
        if (VaultHudBatchingHelper.isActive()) {
            return VaultHudBatchingHelper.textBatch();
        }
        return VaultHudBatchingHelper.acquireScratchImmediate(builder);
    }

    @Redirect(
            method = DRAW_WITH_BORDER,
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;endBatch()V",
                    remap = true
            ),
            require = 0
    )
    private static void vro$skipOrFinishBatchedEndBatch(MultiBufferSource.BufferSource bufferSource) {
        if (VaultHudBatchingHelper.isTextBatch(bufferSource)) {
            return;
        }
        VaultHudBatchingHelper.finishScratchImmediate(bufferSource);
    }
}
