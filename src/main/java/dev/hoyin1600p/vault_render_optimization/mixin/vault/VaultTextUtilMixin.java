package dev.hoyin1600p.vault_render_optimization.mixin.vault;

import dev.hoyin1600p.vault_render_optimization.config.ClientOptimizationConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Replaces {@code TextUtil.fullNumber(long)}'s per-call {@code String.format(Locale.ROOT, "%,d", ...)}
 * (which instantiates a fresh {@code DecimalFormat} every call) with a direct zero-Formatter
 * comma-grouping formatter.
 */
@Pseudo
@Mixin(targets = "iskallia.vault.util.TextUtil", remap = false)
public abstract class VaultTextUtilMixin {
    @Inject(method = "fullNumber(J)Ljava/lang/String;", at = @At("HEAD"), cancellable = true, require = 0)
    private static void vro$fastFullNumber(long value, CallbackInfoReturnable<String> cir) {
        if (!ClientOptimizationConfig.optimizationsEnabled()
                || !ClientOptimizationConfig.vaultHudDataCaches) {
            return;
        }
        if (value > -1000L && value < 1000L) {
            cir.setReturnValue(Long.toString(value));
            return;
        }
        if (value == Long.MIN_VALUE) {
            cir.setReturnValue("-9,223,372,036,854,775,808");
            return;
        }
        boolean negative = value < 0L;
        long abs = negative ? -value : value;
        char[] buf = new char[26];
        int pos = buf.length;
        int digits = 0;
        while (abs > 0L) {
            if (digits > 0 && (digits % 3) == 0) {
                buf[--pos] = ',';
            }
            buf[--pos] = (char) ('0' + (abs % 10L));
            abs /= 10L;
            digits++;
        }
        if (negative) {
            buf[--pos] = '-';
        }
        cir.setReturnValue(new String(buf, pos, buf.length - pos));
    }
}
