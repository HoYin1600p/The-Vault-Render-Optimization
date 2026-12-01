package dev.hoyin1600p.vault_render_optimization.mixin.vault;

import dev.hoyin1600p.vault_render_optimization.config.ClientOptimizationConfig;
import net.minecraft.network.chat.TextComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Eliminates per-frame constant {@code double[3]} and {@code TextComponent("Complete")} allocations
 * in Vault Altar rendering.
 */
@Pseudo
@Mixin(targets = "iskallia.vault.block.render.VaultAltarRenderer", remap = false)
public abstract class VaultAltarRendererMixin {
    @Unique
    private static final double[] VRO$SLOT_0 = {0.95D, 1.35D, 0.05D};
    @Unique
    private static final double[] VRO$SLOT_1 = {0.95D, 1.35D, 0.95D};
    @Unique
    private static final double[] VRO$SLOT_2 = {0.05D, 1.35D, 0.95D};
    @Unique
    private static final double[] VRO$SLOT_DEFAULT = {0.05D, 1.35D, 0.05D};
    @Unique
    private static final TextComponent VRO$COMPLETE_COMPONENT = new TextComponent("Complete");

    @Inject(method = "getTranslation", at = @At("HEAD"), cancellable = true, require = 0)
    private void vro$reuseTranslationArray(int index, CallbackInfoReturnable<double[]> cir) {
        if (!ClientOptimizationConfig.optimizationsEnabled()
                || !ClientOptimizationConfig.vaultBlockEntityCaches) {
            return;
        }
        double[] slot = switch (index) {
            case 0 -> VRO$SLOT_0;
            case 1 -> VRO$SLOT_1;
            case 2 -> VRO$SLOT_2;
            default -> VRO$SLOT_DEFAULT;
        };
        cir.setReturnValue(slot);
    }

    @Redirect(
            method = "render(Liskallia/vault/block/entity/VaultAltarTileEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
            at = @At(value = "NEW", target = "(Ljava/lang/String;)Lnet/minecraft/network/chat/TextComponent;"),
            require = 0
    )
    private TextComponent vro$reuseCompleteComponent(String text) {
        if (ClientOptimizationConfig.optimizationsEnabled()
                && ClientOptimizationConfig.vaultBlockEntityCaches
                && "Complete".equals(text)) {
            return VRO$COMPLETE_COMPONENT;
        }
        return new TextComponent(text);
    }
}
