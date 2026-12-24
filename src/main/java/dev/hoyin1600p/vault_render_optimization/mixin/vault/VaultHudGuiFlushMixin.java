package dev.hoyin1600p.vault_render_optimization.mixin.vault;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Matrix4f;
import dev.hoyin1600p.vault_render_optimization.client.hud.VaultHudBatchingHelper;
import net.minecraft.client.gui.GuiComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Flushes pending Vault HUD batches before direct {@link GuiComponent} fills or blits
 * so overlays (damage flashes, low-health heartbeat, XP highlights) composite in original order.
 */
@Mixin(value = GuiComponent.class, remap = true)
public abstract class VaultHudGuiFlushMixin {
    @Inject(
            method = "innerFill(Lcom/mojang/math/Matrix4f;IIIII)V",
            at = @At("HEAD"),
            require = 1
    )
    private static void vro$flushBeforeInnerFill(
            Matrix4f matrix, int minX, int minY, int maxX, int maxY, int color, CallbackInfo ci) {
        if (VaultHudBatchingHelper.isActive()) {
            VaultHudBatchingHelper.flushPending();
        }
    }

    @Inject(
            method = "innerBlit(Lcom/mojang/math/Matrix4f;IIIIIFFFF)V",
            at = @At("HEAD"),
            require = 1
    )
    private static void vro$flushBeforeInnerBlit(
            Matrix4f matrix,
            int minX,
            int maxX,
            int minY,
            int maxY,
            int blitOffset,
            float minU,
            float maxU,
            float minV,
            float maxV,
            CallbackInfo ci) {
        if (VaultHudBatchingHelper.isActive()) {
            VaultHudBatchingHelper.flushPending();
        }
    }

    @Inject(
            method = "fillGradient(Lcom/mojang/blaze3d/vertex/PoseStack;IIIIIII)V",
            at = @At("HEAD"),
            require = 0
    )
    private static void vro$flushBeforeFillGradient(
            PoseStack poseStack,
            int minX,
            int minY,
            int maxX,
            int maxY,
            int colorFrom,
            int colorTo,
            int blitOffset,
            CallbackInfo ci) {
        if (VaultHudBatchingHelper.isActive()) {
            VaultHudBatchingHelper.flushPending();
        }
    }
}
