/*
 * This file is part of ImmediatelyFast Reforged - https://github.com/CCr4ft3r/ImmediatelyFastReforged
 * Copyright (C) 2023 RK_01/RaphiMC and contributors
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 3 of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 *
 * Modified by HoYin1600p for The Vault Render Optimization (VRO), 2026: relocated from
 * net.raphimc.immediatelyfast, configuration and Oculus lookup moved to VRO-owned classes,
 * and disabled when the standalone ImmediatelyFast mod is installed. Source: ImmediatelyFast
 * Reforged 1.18.2 branch, commit 53d41ab043eacf4664be70d54b18b23b690e537e (version 1.1.10).
 */
package dev.hoyin1600p.vault_render_optimization.compat.immediatelyfast.injection.mixins.hud_batching.consumer;

import com.mojang.blaze3d.vertex.BufferBuilder;
import dev.hoyin1600p.vault_render_optimization.client.hud.VaultHudBatchingHelper;
import dev.hoyin1600p.vault_render_optimization.compat.immediatelyfast.feature.batching.BatchingBuffers;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = Font.class, priority = 1500)
public abstract class MixinTextRenderer {

    @Redirect(
            method = {
                    "drawInternal(Ljava/lang/String;FFILcom/mojang/math/Matrix4f;ZZ)I",
                    "drawInternal(Lnet/minecraft/util/FormattedCharSequence;FFILcom/mojang/math/Matrix4f;Z)I"
            },
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/MultiBufferSource;immediate(Lcom/mojang/blaze3d/vertex/BufferBuilder;)Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;"
            ),
            require = 0
    )
    private MultiBufferSource.BufferSource vro$reuseFontImmediate(BufferBuilder builder) {
        if (BatchingBuffers.TEXT_CONSUMER instanceof MultiBufferSource.BufferSource batched) {
            return batched;
        }
        if (VaultHudBatchingHelper.isActive()) {
            return VaultHudBatchingHelper.textBatch();
        }
        return VaultHudBatchingHelper.acquireScratchImmediate(builder);
    }

    @Redirect(
            method = {
                    "drawInternal(Ljava/lang/String;FFILcom/mojang/math/Matrix4f;ZZ)I",
                    "drawInternal(Lnet/minecraft/util/FormattedCharSequence;FFILcom/mojang/math/Matrix4f;Z)I"
            },
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;endBatch()V"
            ),
            require = 0
    )
    private void vro$finishOrDeferFontImmediate(MultiBufferSource.BufferSource bufferSource) {
        if (bufferSource == BatchingBuffers.TEXT_CONSUMER || VaultHudBatchingHelper.isTextBatch(bufferSource)) {
            return;
        }
        VaultHudBatchingHelper.finishScratchImmediate(bufferSource);
    }

    @ModifyArg(method = "drawInternal(Ljava/lang/String;FFILcom/mojang/math/Matrix4f;ZZ)I", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Font;drawInBatch(Ljava/lang/String;FFIZLcom/mojang/math/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;ZIIZ)I"))
    private MultiBufferSource renderTextIntoBuffer1(MultiBufferSource vertexConsumers) {
        return BatchingBuffers.TEXT_CONSUMER != null ? BatchingBuffers.TEXT_CONSUMER : vertexConsumers;
    }

    @ModifyArg(method = "drawInternal(Lnet/minecraft/util/FormattedCharSequence;FFILcom/mojang/math/Matrix4f;Z)I", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Font;drawInBatch(Lnet/minecraft/util/FormattedCharSequence;FFIZLcom/mojang/math/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;ZII)I"))
    private MultiBufferSource renderTextIntoBuffer2(MultiBufferSource vertexConsumers) {
        return BatchingBuffers.TEXT_CONSUMER != null ? BatchingBuffers.TEXT_CONSUMER : vertexConsumers;
    }

}