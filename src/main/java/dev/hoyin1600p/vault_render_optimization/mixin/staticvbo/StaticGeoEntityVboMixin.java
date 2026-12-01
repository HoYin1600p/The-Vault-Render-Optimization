package dev.hoyin1600p.vault_render_optimization.mixin.staticvbo;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.hoyin1600p.vault_render_optimization.client.staticvbo.geckolib.StaticGeckoLibVboRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import software.bernie.geckolib3.geo.render.built.GeoBone;
import software.bernie.geckolib3.renderers.geo.IGeoRenderer;

/**
 * Opt-in static GPU-VBO channel for GeckoLib 3 entities (Vault Hunters custom mobs, bosses,
 * champions, and modded GeckoLib entities). Does not apply when GeckoLib 3 is absent.
 */
@Pseudo
@Mixin(targets = "software.bernie.geckolib3.renderers.geo.GeoEntityRenderer", remap = false)
public abstract class StaticGeoEntityVboMixin {
    @Inject(
            method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"),
            require = 0,
            remap = false
    )
    private void vro$beginGeoEntityStaticVbo(
            LivingEntity entity,
            float entityYaw,
            float partialTicks,
            PoseStack stack,
            MultiBufferSource bufferIn,
            int packedLightIn,
            CallbackInfo ci
    ) {
        StaticGeckoLibVboRenderer.beginRender(bufferIn);
    }

    @Inject(
            method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("RETURN"),
            require = 0,
            remap = false
    )
    private void vro$endGeoEntityStaticVbo(
            LivingEntity entity,
            float entityYaw,
            float partialTicks,
            PoseStack stack,
            MultiBufferSource bufferIn,
            int packedLightIn,
            CallbackInfo ci
    ) {
        StaticGeckoLibVboRenderer.endRender();
    }

    @Inject(
            method = "renderRecursively(Lsoftware/bernie/geckolib3/geo/render/built/GeoBone;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 0,
            remap = false
    )
    private void vro$renderGeoEntityBoneStaticVbo(
            GeoBone bone,
            PoseStack poseStack,
            VertexConsumer consumer,
            int packedLight,
            int packedOverlay,
            float red,
            float green,
            float blue,
            float alpha,
            CallbackInfo ci
    ) {
        if (StaticGeckoLibVboRenderer.tryRenderBone(
                (IGeoRenderer<?>) this, bone, poseStack, consumer, packedLight, packedOverlay, red, green, blue, alpha)) {
            ci.cancel();
        }
    }
}
