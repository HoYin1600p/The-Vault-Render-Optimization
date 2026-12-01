package dev.hoyin1600p.vault_render_optimization.mixin;

import com.jozufozu.flywheel.backend.instancing.instancing.InstancedMaterialGroup;
import com.jozufozu.flywheel.backend.model.ModelAllocator;
import com.jozufozu.flywheel.backend.model.ModelPool;
import dev.hoyin1600p.vault_render_optimization.client.create.FlywheelGpuCleanup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Flywheel 0.6.11's {@code InstancedMaterialGroup.delete()} frees its materials but never deletes its
 * {@code ModelPool} allocator VBO, leaking a {@code MappedGlBuffer} on every reload or dimension unload.
 */
@Mixin(value = InstancedMaterialGroup.class, remap = false)
public abstract class FlywheelInstancedMaterialGroupCleanupMixin {
    @Shadow
    private ModelAllocator allocator;

    @Inject(method = "delete", at = @At("TAIL"), remap = false)
    private void vro$deleteModelPool(CallbackInfo ci) {
        if (!FlywheelGpuCleanup.shouldFixFlywheelLeaks()) {
            return;
        }
        if (this.allocator instanceof ModelPool pool) {
            pool.delete();
            this.allocator = null;
        }
    }
}
