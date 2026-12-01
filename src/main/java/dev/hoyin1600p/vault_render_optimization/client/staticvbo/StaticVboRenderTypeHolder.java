package dev.hoyin1600p.vault_render_optimization.client.staticvbo;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.RenderType;

/**
 * Implemented on {@code BufferBuilder} inside {@code BufferBuilderGpuMixin} so static VBO channels
 * can read the exact {@link RenderType} handed out by {@code MultiBufferSource.BufferSource}.
 */
public interface StaticVboRenderTypeHolder {
    RenderType vro$getRenderType();

    void vro$setRenderType(RenderType renderType);

    static void record(VertexConsumer consumer, RenderType renderType) {
        if (consumer instanceof StaticVboRenderTypeHolder holder) {
            holder.vro$setRenderType(renderType);
        }
    }
}
