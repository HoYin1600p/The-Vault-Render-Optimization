package dev.hoyin1600p.vault_render_optimization.mixin.vault;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.hoyin1600p.vault_render_optimization.client.hud.VaultHudBatchingHelper;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Batches opaque non-grayscale HUD item renders ({@code renderScaledGuiItem}) and uses/durability
 * bars ({@code renderUsesBar}) during {@code HudEntries.renderPlay} into VRO's private HUD
 * batches instead of flushing OpenGL once per item and twice per uses bar.
 */
@Pseudo
@Mixin(targets = "iskallia.vault.client.render.hud.InventoryHudHelper", remap = false)
public abstract class VaultInventoryHudHelperMixin {
    private static final String RENDER_SCALED_GUI_ITEM =
            "renderScaledGuiItem(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/item/ItemStack;IIZFLjava/lang/String;ZF)V";

    @Inject(method = RENDER_SCALED_GUI_ITEM, at = @At("HEAD"), require = 0)
    private static void vro$beginScaledItem(
            PoseStack poseStack, ItemStack stack, int x, int y, boolean drawDecorations,
            float alpha, String countOverride, boolean grayscale, float grayscaleBrightness, CallbackInfo ci) {
        VaultHudBatchingHelper.beginScaledItem();
    }

    @Inject(method = RENDER_SCALED_GUI_ITEM, at = @At("RETURN"), require = 0)
    private static void vro$endScaledItem(
            PoseStack poseStack, ItemStack stack, int x, int y, boolean drawDecorations,
            float alpha, String countOverride, boolean grayscale, float grayscaleBrightness, CallbackInfo ci) {
        VaultHudBatchingHelper.endScaledItem();
    }

    @Redirect(
            method = RENDER_SCALED_GUI_ITEM,
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/texture/AbstractTexture;setFilter(ZZ)V",
                    remap = true
            ),
            require = 0
    )
    private static void vro$skipPerItemAtlasFilter(
            AbstractTexture texture, boolean blur, boolean mipmap,
            PoseStack poseStack, ItemStack stack, int x, int y, boolean drawDecorations,
            float alpha, String countOverride, boolean grayscale, float grayscaleBrightness) {
        if (VaultHudBatchingHelper.isActive() && !grayscale && alpha >= 0.999F) {
            return;
        }
        texture.setFilter(blur, mipmap);
    }

    @Redirect(
            method = RENDER_SCALED_GUI_ITEM,
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/platform/Lighting;setupForFlatItems()V",
                    remap = true
            ),
            require = 0
    )
    private static void vro$skipPerItemFlatLighting(
            PoseStack poseStack, ItemStack stack, int x, int y, boolean drawDecorations,
            float alpha, String countOverride, boolean grayscale, float grayscaleBrightness) {
        if (VaultHudBatchingHelper.isActive() && !grayscale && alpha >= 0.999F) {
            return;
        }
        Lighting.setupForFlatItems();
    }

    @Redirect(
            method = RENDER_SCALED_GUI_ITEM,
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/platform/Lighting;setupFor3DItems()V",
                    remap = true
            ),
            require = 0
    )
    private static void vro$skipPerItem3DLighting(
            PoseStack poseStack, ItemStack stack, int x, int y, boolean drawDecorations,
            float alpha, String countOverride, boolean grayscale, float grayscaleBrightness) {
        if (VaultHudBatchingHelper.isActive() && !grayscale && alpha >= 0.999F) {
            return;
        }
        Lighting.setupFor3DItems();
    }

    @Redirect(
            method = RENDER_SCALED_GUI_ITEM,
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/ItemRenderer;render(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/client/renderer/block/model/ItemTransforms$TransformType;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IILnet/minecraft/client/resources/model/BakedModel;)V",
                    remap = true
            ),
            require = 0
    )
    private static void vro$batchScaledGuiItem(
            ItemRenderer itemRenderer,
            ItemStack renderStack,
            ItemTransforms.TransformType transformType,
            boolean leftHand,
            PoseStack matrices,
            MultiBufferSource bufferSource,
            int combinedLight,
            int combinedOverlay,
            BakedModel model,
            PoseStack poseStack,
            ItemStack stack,
            int x,
            int y,
            boolean drawDecorations,
            float alpha,
            String countOverride,
            boolean grayscale,
            float grayscaleBrightness) {
        if (VaultHudBatchingHelper.isActive() && !grayscale && alpha >= 0.999F) {
            matrices.last().pose().load(RenderSystem.getModelViewMatrix());
            MultiBufferSource target = VaultHudBatchingHelper.itemBatch(model.usesBlockLight());
            itemRenderer.render(renderStack, transformType, leftHand, matrices, target,
                    combinedLight, combinedOverlay, model);
            VaultHudBatchingHelper.markItemBatched();
            return;
        }
        itemRenderer.render(renderStack, transformType, leftHand, matrices, bufferSource,
                combinedLight, combinedOverlay, model);
    }

    @Redirect(
            method = RENDER_SCALED_GUI_ITEM,
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;endBatch()V",
                    remap = true
            ),
            require = 0
    )
    private static void vro$skipBatchedEndBatch(MultiBufferSource.BufferSource bufferSource) {
        if (VaultHudBatchingHelper.isCurrentItemBatched()) {
            return;
        }
        bufferSource.endBatch();
    }

    @Redirect(
            method = RENDER_SCALED_GUI_ITEM,
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/ItemRenderer;renderGuiItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V",
                    remap = true
            ),
            require = 0
    )
    private static void vro$deferBatchedDecorations(
            ItemRenderer itemRenderer, Font font, ItemStack stack, int x, int y, String text) {
        if (VaultHudBatchingHelper.deferDecoration(font, stack, x, y, text)) {
            return;
        }
        itemRenderer.renderGuiItemDecorations(font, stack, x, y, text);
    }

    @Inject(
            method = "renderUsesBar(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/item/ItemStack;IIF)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 0
    )
    private static void vro$batchUsesBar(
            PoseStack poseStack, ItemStack stack, int x, int y, float scale, CallbackInfo ci) {
        if (!VaultHudBatchingHelper.isActive()) {
            return;
        }
        ci.cancel();
        int barWidth = stack.getBarWidth();
        if (stack.getDamageValue() >= stack.getMaxDamage()) {
            return;
        }
        int barColor = stack.getBarColor();
        int barX = (int) (x + 2.0F * scale);
        int barY = (int) (y + 13.0F * scale);
        int bgW = (int) (13.0F * scale);
        int bgH = (int) (2.0F * scale);
        int fillW = (int) (barWidth * scale);
        int fillH = (int) (1.0F * scale);
        VaultHudBatchingHelper.addUsesBarQuads(
                poseStack.last().pose(),
                barX,
                barY,
                bgW,
                bgH,
                fillW,
                fillH,
                (barColor >> 16) & 255,
                (barColor >> 8) & 255,
                barColor & 255
        );
    }
}
