/*
 * SPDX-License-Identifier: LGPL-3.0-or-later
 *
 * Adapted for The Vault Render Optimization from ModernFix.
 * Upstream repository: https://github.com/embeddedt/ModernFix
 * Upstream source: common/src/main/java/org/embeddedt/modernfix/common/mixin/perf/model_optimizations/TransformationMatrixMixin.java
 * Upstream commit: fe855f15304ed788122a27cda4c2495a78374528
 * Original copyright: Copyright (c) 2022 embeddedt and ModernFix contributors
 * The Vault Render Optimization modifications: Copyright (C) 2026 HoYin1600p
 * Modified: 2026-08-30; replaced boxed cache state with allocation-free primitive state.
 */
package dev.hoyin1600p.vault_render_optimization.mixin.backport.modernfix.client.model.transformation;

import com.mojang.math.Matrix4f;
import com.mojang.math.Transformation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(Transformation.class)
public abstract class TransformationMixin {
    @Shadow
    @Final
    private Matrix4f matrix;

    /**
     * @author embeddedt, HoYin1600p
     * @reason Avoids Objects.hash varargs array allocation while preserving exact hash updates
     * if {@code Transformation#ensureDecomposed()} normalizes {@code matrix} in place.
     */
    @Overwrite(remap = false)
    public int hashCode() {
        return this.matrix == null ? 31 : 31 + this.matrix.hashCode();
    }
}
