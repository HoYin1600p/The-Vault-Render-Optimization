package dev.hoyin1600p.vault_render_optimization.mixin.staticvbo;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.hoyin1600p.vault_render_optimization.client.staticvbo.StaticArmorVboRenderer;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Routes {@code HumanoidArmorLayer.renderModel} (vanilla armor, Vault Hunters 3D armor layers, and
 * modded {@code ModelPart}-based armor) through VRO's opt-in static GPU-VBO channel when enabled.
 * Priority 1100 lets custom armor-replacement mixins at default priority run first.
 */
@Mixin(value = HumanoidArmorLayer.class, priority = 1100)
public abstract class StaticArmorVboMixin {
    @Inject(
            method = "renderModel(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IZLnet/minecraft/client/model/Model;FFFLnet/minecraft/resources/ResourceLocation;)V",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private void vro$renderArmorStaticVbo(
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight,
            boolean glint,
            Model model,
            float red,
            float green,
            float blue,
            ResourceLocation armorResource,
            CallbackInfo ci
    ) {
        if (StaticArmorVboRenderer.renderArmorModel(
                poseStack, buffer, packedLight, glint, model, red, green, blue, armorResource)) {
            ci.cancel();
        }
    }
}
