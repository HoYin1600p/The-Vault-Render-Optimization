package dev.hoyin1600p.vault_render_optimization.mixin;

import com.jozufozu.flywheel.util.WorldAttached;
import dev.hoyin1600p.vault_render_optimization.client.create.FlywheelGpuCleanup;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.ref.WeakReference;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Flywheel 0.6.11's {@code WorldAttached.invalidateWorld} removes unloaded worlds from its maps without
 * deleting {@code InstanceWorld} or Create's {@code ContraptionRenderingWorld}, permanently leaking all
 * OpenGL VBOs, VAOs, ModelPools, and GPULightVolume 3D textures on every dimension change.
 */
@Mixin(value = WorldAttached.class, remap = false)
public abstract class FlywheelWorldUnloadCleanupMixin {
    @Shadow
    static List<WeakReference<Map<LevelAccessor, ?>>> allMaps;

    @Inject(method = "invalidateWorld", at = @At("HEAD"), cancellable = true, remap = false)
    private static void vro$deleteWorldAttachedGpuResources(LevelAccessor world, CallbackInfo ci) {
        if (!FlywheelGpuCleanup.shouldFixFlywheelLeaks()) {
            return;
        }
        boolean clientSide = world != null && world.isClientSide();
        Iterator<WeakReference<Map<LevelAccessor, ?>>> iterator = allMaps.iterator();
        while (iterator.hasNext()) {
            Map<LevelAccessor, ?> map = iterator.next().get();
            if (map == null) {
                iterator.remove();
                continue;
            }
            Object removed = map.remove(world);
            if (clientSide && removed != null) {
                FlywheelGpuCleanup.deleteWorldAttachedValue(removed);
            }
        }
        ci.cancel();
    }
}
