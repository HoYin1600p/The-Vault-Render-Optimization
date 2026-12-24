package dev.hoyin1600p.vault_render_optimization.mixin;

import java.util.Map;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "owmii.powah.block.cable.CableNet", remap = false)
public abstract class PowahCableNetClientCrashGuardMixin {
    @Shadow
    private static Map<Level, ?> loadedCables;

    @Redirect(
            method = "addCable",
            at = @At(
                    value = "INVOKE",
                    target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"
            )
    )
    private static Object vaultRenderOptimization$replaceStaleCable(
            Map<Object, Object> cables, Object position, Object cable) {
        cables.put(position, cable);
        return null;
    }

    @Inject(method = "removeCable", at = @At("HEAD"), cancellable = true)
    private static void vro$skipRemoveWhenLevelMapMissing(@Coerce Object cable, CallbackInfo ci) {
        if (!(cable instanceof BlockEntity blockEntity)) {
            return;
        }
        Level level = blockEntity.getLevel();
        if (level != null && !level.isClientSide) {
            return;
        }
        if (loadedCables == null || loadedCables.get(level) == null) {
            ci.cancel();
        }
    }

    @Redirect(
            method = "removeCable",
            at = @At(
                    value = "INVOKE",
                    target = "Ljava/util/Map;remove(Ljava/lang/Object;)Ljava/lang/Object;",
                    ordinal = 0
            )
    )
    private static Object vaultRenderOptimization$removeCableOnlyIfCurrent(
            Map<Object, Object> cables, Object position, @Coerce Object cable) {
        if (cables.get(position) == cable) {
            cables.remove(position);
        }

        // Powah compares this return value with the cable being unloaded. A stale
        // unload is already complete when a replacement occupies the position.
        return cable;
    }
}
