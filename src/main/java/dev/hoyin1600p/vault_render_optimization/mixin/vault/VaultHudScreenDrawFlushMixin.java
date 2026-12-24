package dev.hoyin1600p.vault_render_optimization.mixin.vault;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.hoyin1600p.vault_render_optimization.client.hud.VaultHudBatchingHelper;
import java.util.function.Consumer;
import java.util.function.Function;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Flushes pending Vault HUD batches before direct {@code ScreenDrawHelper.draw} submissions
 * so immediate quads/sweeps do not end up underneath deferred bar art or items.
 */
@Pseudo
@Mixin(targets = "iskallia.vault.client.gui.helper.ScreenDrawHelper", remap = false)
public abstract class VaultHudScreenDrawFlushMixin {
    @Inject(
            method = "draw(Lcom/mojang/blaze3d/vertex/VertexFormat$Mode;Lcom/mojang/blaze3d/vertex/VertexFormat;Ljava/util/function/Consumer;)V",
            at = @At("HEAD"),
            require = 0
    )
    private static void vro$flushBeforeDrawConsumer(
            VertexFormat.Mode mode,
            VertexFormat format,
            Consumer<BufferBuilder> consumer,
            CallbackInfo ci) {
        if (VaultHudBatchingHelper.isActive()) {
            VaultHudBatchingHelper.flushPending();
        }
    }

    @Inject(
            method = "draw(Lcom/mojang/blaze3d/vertex/VertexFormat$Mode;Lcom/mojang/blaze3d/vertex/VertexFormat;Ljava/util/function/Function;)Ljava/lang/Object;",
            at = @At("HEAD"),
            require = 0
    )
    private static void vro$flushBeforeDrawFunction(
            VertexFormat.Mode mode,
            VertexFormat format,
            Function<BufferBuilder, ?> function,
            CallbackInfoReturnable<Object> cir) {
        if (VaultHudBatchingHelper.isActive()) {
            VaultHudBatchingHelper.flushPending();
        }
    }
}
