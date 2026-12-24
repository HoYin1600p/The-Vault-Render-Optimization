package dev.hoyin1600p.vault_render_optimization.mixin;

import com.jozufozu.flywheel.Flywheel;
import com.jozufozu.flywheel.api.InstanceData;
import com.jozufozu.flywheel.api.struct.Instanced;
import com.jozufozu.flywheel.api.struct.StructWriter;
import com.jozufozu.flywheel.backend.gl.buffer.GlBuffer;
import com.jozufozu.flywheel.backend.gl.buffer.GlBufferType;
import com.jozufozu.flywheel.backend.gl.buffer.GlBufferUsage;
import com.jozufozu.flywheel.backend.gl.buffer.MappedBuffer;
import com.jozufozu.flywheel.backend.gl.buffer.MappedGlBuffer;
import com.jozufozu.flywheel.backend.instancing.AbstractInstancer;
import com.jozufozu.flywheel.backend.instancing.instancing.GPUInstancer;
import com.jozufozu.flywheel.core.layout.BufferLayout;
import dev.hoyin1600p.vault_render_optimization.client.create.FlywheelGpuCleanup;
import org.lwjgl.opengl.GL30;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.ByteBuffer;

/**
 * Eliminates synchronous GPU pipeline stalls in Flywheel's {@code GPUInstancer}:
 * 1. Allocates per-frame instance VBOs as {@code GL_DYNAMIC_DRAW} instead of {@code GL_STATIC_DRAW}.
 * 2. Orphan-rewrites small/medium instance VBOs with {@code GL_MAP_WRITE_BIT | GL_MAP_INVALIDATE_BUFFER_BIT}
 *    so NVIDIA WDDM drivers do not stall or build up read-modify-write staging copies in Shared GPU memory.
 */
@Mixin(value = GPUInstancer.class, remap = false)
public abstract class FlywheelGpuInstancerBufferMixin<D extends InstanceData> extends AbstractInstancer<D> {
    @Unique
    private static final long VRO$MAX_ORPHAN_REWRITE_BYTES = 512L * 1024L;

    @Shadow
    @Final
    private BufferLayout instanceFormat;

    @Shadow
    @Final
    private Instanced<D> instancedType;

    @Shadow
    private GlBuffer instanceVBO;

    protected FlywheelGpuInstancerBufferMixin() {
        super(null, null);
    }

    @Redirect(
            method = "init",
            at = @At(
                    value = "NEW",
                    target = "(Lcom/jozufozu/flywheel/backend/gl/buffer/GlBufferType;)Lcom/jozufozu/flywheel/backend/gl/buffer/MappedGlBuffer;"
            ),
            remap = false
    )
    private MappedGlBuffer vro$useDynamicDrawUsage(GlBufferType type) {
        if (FlywheelGpuCleanup.shouldUseDynamicBufferUpdates()) {
            return new MappedGlBuffer(type, GlBufferUsage.DYNAMIC_DRAW);
        }
        return new MappedGlBuffer(type);
    }

    @Inject(method = "updateBuffer", at = @At("HEAD"), cancellable = true, remap = false)
    private void vro$orphanRewriteDynamicBuffer(CallbackInfo ci) {
        if (!FlywheelGpuCleanup.shouldUseDynamicBufferUpdates()) {
            return;
        }
        int size = this.data.size();
        if (size <= 0 || !(this.instanceVBO instanceof MappedGlBuffer mappedVbo)) {
            return;
        }
        long capacity = mappedVbo.getCapacity();
        long usedBytes = (long) size * this.instanceFormat.getStride();
        if (capacity <= 0L || usedBytes <= 0L || usedBytes > capacity || capacity > VRO$MAX_ORPHAN_REWRITE_BYTES) {
            return;
        }

        ByteBuffer raw = GL30.glMapBufferRange(
                mappedVbo.getType().glEnum,
                0L,
                capacity,
                GL30.GL_MAP_WRITE_BIT | GL30.GL_MAP_INVALIDATE_BUFFER_BIT
        );
        if (raw == null) {
            return;
        }

        boolean completed = false;
        try {
            try (MappedBuffer mapped = new MappedBuffer(mappedVbo, raw, 0L, capacity)) {
                StructWriter<D> writer = this.instancedType.getWriter(mapped);
                for (int i = 0; i < size; i++) {
                    D instance = this.data.get(i);
                    writer.write(instance);
                }
            }
            // Commit only after MappedBuffer.close() (glUnmapBuffer) succeeds.
            completed = true;
        } catch (Exception failure) {
            Flywheel.LOGGER.error("Error updating GPUInstancer with invalidated buffer:", failure);
        }
        if (completed) {
            for (int i = 0; i < size; i++) {
                this.data.get(i).checkDirtyAndClear();
            }
            ci.cancel();
        } else {
            // GL_MAP_INVALIDATE_BUFFER_BIT discarded prior contents; force the fallback update
            // to rewrite every active instance rather than only those previously marked dirty.
            for (int i = 0; i < size; i++) {
                D instance = this.data.get(i);
                if (instance != null && instance.getOwner() != null) {
                    instance.markDirty();
                }
            }
        }
    }
}
