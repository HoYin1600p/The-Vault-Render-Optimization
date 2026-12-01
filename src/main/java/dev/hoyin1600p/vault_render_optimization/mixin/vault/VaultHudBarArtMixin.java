package dev.hoyin1600p.vault_render_optimization.mixin.vault;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.hoyin1600p.vault_render_optimization.client.hud.VaultHudBatchingHelper;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Batches {@code HudBarArt.blit} calls made during {@code HudEntries.renderPlay} into a single
 * {@code POSITION_COLOR_TEX} draw call on {@code HudBarArt.ATLAS}.
 */
@Pseudo
@Mixin(targets = "iskallia.vault.client.render.hud.modern.HudBarArt", remap = false)
public abstract class VaultHudBarArtMixin {
    @Shadow
    private static ResourceLocation ATLAS;

    @Shadow
    private static void ensureBuilt() {
        throw new AssertionError();
    }

    @Inject(
            method = "blit(Lcom/mojang/blaze3d/vertex/PoseStack;FFIIIIF)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 0
    )
    private static void vro$batchBarArtBlit(
            PoseStack poseStack, float x, float y, int w, int h, int u, int v, float alpha, CallbackInfo ci) {
        if (!VaultHudBatchingHelper.isActive()) {
            return;
        }
        ci.cancel();
        if (alpha <= 0.003F) {
            return;
        }
        ensureBuilt();
        VaultHudBatchingHelper.addBarArtQuad(ATLAS, poseStack.last().pose(), x, y, w, h, u, v, alpha);
    }
}
