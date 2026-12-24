package dev.hoyin1600p.vault_render_optimization.mixin.vault;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.hoyin1600p.vault_render_optimization.client.hud.VaultHudBatchingHelper;
import dev.hoyin1600p.vault_render_optimization.client.hud.VaultInventoryHudHelperTarget;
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
 * Vault Hunters 22.0.1-remastered.7271+ counterpart to {@link VaultInventoryHudHelperMixin},
 * targeting the 10-argument {@code renderScaledGuiItem(..., int tintRgb)} implementation while
 * bypassing batching whenever {@code tintRgb} is non-white so custom RGB shader tints render
 * identically to stock Vault Hunters.
 */
@Pseudo
@Mixin(targets = "iskallia.vault.client.render.hud.InventoryHudHelper", remap = false)
public abstract class VaultInventoryHudHelperTintMixin {
    private static final String RENDER_SCALED_GUI_ITEM = VaultInventoryHudHelperTarget.TEN_ARG_SELECTOR;

    @Inject(method = RENDER_SCALED_GUI_ITEM, at = @At("HEAD"), require = 0)
    private static void vro$beginScaledItem(
            PoseStack poseStack, ItemStack stack, int x, int y, boolean drawDecorations,
            float alpha, String countOverride, boolean grayscale, float grayscaleBrightness, int tintRgb,
            CallbackInfo ci) {
        VaultHudBatchingHelper.beginScaledItem();
        if (VaultHudBatchingHelper.isActive()
                && !VaultHudBatchingHelper.canBatchScaledItem(stack, grayscale, alpha, tintRgb)) {
            VaultHudBatchingHelper.flushPending();
        }
    }

    @Inject(method = RENDER_SCALED_GUI_ITEM, at = @At("RETURN"), require = 0)
    private static void vro$endScaledItem(
            PoseStack poseStack, ItemStack stack, int x, int y, boolean drawDecorations,
            float alpha, String countOverride, boolean grayscale, float grayscaleBrightness, int tintRgb,
            CallbackInfo ci) {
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
            float alpha, String countOverride, boolean grayscale, float grayscaleBrightness, int tintRgb) {
        if (VaultHudBatchingHelper.canBatchScaledItem(stack, grayscale, alpha, tintRgb)) {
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
            float alpha, String countOverride, boolean grayscale, float grayscaleBrightness, int tintRgb) {
        if (VaultHudBatchingHelper.canBatchScaledItem(stack, grayscale, alpha, tintRgb)) {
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
            float alpha, String countOverride, boolean grayscale, float grayscaleBrightness, int tintRgb) {
        if (VaultHudBatchingHelper.canBatchScaledItem(stack, grayscale, alpha, tintRgb)) {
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
            float grayscaleBrightness,
            int tintRgb) {
        if (VaultHudBatchingHelper.canBatchScaledItem(renderStack, grayscale, alpha, tintRgb)) {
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
        VaultHudBatchingHelper.batchUsesBar(poseStack, stack, x, y, scale);
    }
}
