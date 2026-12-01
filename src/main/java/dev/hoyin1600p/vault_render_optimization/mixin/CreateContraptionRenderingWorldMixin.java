package dev.hoyin1600p.vault_render_optimization.mixin;

import com.simibubi.create.content.contraptions.render.ContraptionRenderInfo;
import com.simibubi.create.content.contraptions.render.ContraptionRenderingWorld;
import dev.hoyin1600p.vault_render_optimization.client.create.FlywheelGpuCleanup;
import dev.hoyin1600p.vault_render_optimization.client.create.SectionedContraptionRenderer;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ContraptionRenderingWorld.class, remap = false)
public abstract class CreateContraptionRenderingWorldMixin<C extends ContraptionRenderInfo> {
    @Shadow
    @Final
    protected Int2ObjectMap<C> renderInfos;

    @Inject(method = "removeDeadRenderers", at = @At("HEAD"), remap = false)
    private void vro$invalidateDeadRenderInfos(CallbackInfo ci) {
        if (!FlywheelGpuCleanup.shouldFixFlywheelLeaks() || this.renderInfos == null || this.renderInfos.isEmpty()) {
            return;
        }
        for (C info : this.renderInfos.values()) {
            if (info != null && info.isDead()) {
                info.invalidate();
            }
        }
    }

    @Inject(method = "removeDeadRenderers", at = @At("TAIL"), remap = false)
    private void vro$removeDeadSectionedFallbacks(CallbackInfo ci) {
        SectionedContraptionRenderer.removeDeadFallbacks();
    }
}
