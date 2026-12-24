package dev.hoyin1600p.vault_render_optimization.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Matrix4f;
import dev.hoyin1600p.vault_render_optimization.compat.immediatelyfast.VroImmediatelyFast;
import dev.hoyin1600p.vault_render_optimization.compat.immediatelyfast.feature.batching.ItemModelBatchableImmediate;
import dev.hoyin1600p.vault_render_optimization.compat.immediatelyfast.feature.core.BatchableImmediate;
import dev.hoyin1600p.vault_render_optimization.config.ClientOptimizationConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import org.lwjgl.opengl.GL11;

/**
 * Self-contained, privately buffered HUD batcher scoped strictly to Vault Hunters'
 * {@code HudEntries.renderPlay} pass, plus a zero-allocation scratch {@link BatchableImmediate}
 * for unbatched {@code Font.drawInternal} / {@code FontHelper.drawStringWithBorder} calls.
 *
 * <p>Never touches {@code BatchingBuffers}'s global consumers, so it cannot interfere with
 * {@code ForgeIngameGui}, {@code BetterF3}, Xaero's minimap, vanilla menus, or Distant Horizons.</p>
 */
public final class VaultHudBatchingHelper {
    private static final float BAR_ATLAS_WIDTH = 128.0F;
    private static final float BAR_ATLAS_HEIGHT = 256.0F;
    private static final int WHITE_TINT_RGB = 0xFFFFFF;
    private static final String VAULT_NAMESPACE = "the_vault";
    private static final String VAULT_POTION_PATH = "vault_potion";

    private static final List<PendingDecoration> PENDING_DECORATIONS = new ArrayList<>(16);
    private static final AtomicBoolean FRAME_BOUNDARY_HOOKED = new AtomicBoolean();

    private static BufferBuilder barArtBuilder;
    private static ResourceLocation barArtAtlas;
    private static boolean barArtActive;

    private static BufferBuilder usesBarBuilder;
    private static boolean usesBarActive;

    private static BatchableImmediate textBatch;
    private static ItemModelBatchableImmediate litItemBatch;
    private static ItemModelBatchableImmediate unlitItemBatch;

    private static BatchableImmediate scratchTextImmediate;
    private static boolean scratchInUse;

    private static boolean active;
    private static boolean currentItemBatched;
    private static boolean flushing;
    private static int pendingCount;

    private VaultHudBatchingHelper() {
    }

    public static boolean isActive() {
        return active;
    }

    static boolean isFlushing() {
        return flushing;
    }

    static boolean isCurrentItemBatchedRaw() {
        return currentItemBatched;
    }

    static void activateForTest() {
        active = true;
        currentItemBatched = false;
        flushing = false;
        pendingCount = 0;
        barArtActive = false;
        barArtAtlas = null;
        usesBarActive = false;
    }

    static void resetForTest() {
        active = false;
        currentItemBatched = false;
        flushing = false;
        pendingCount = 0;
        barArtActive = false;
        barArtAtlas = null;
        usesBarActive = false;
    }

    private static void ensureFrameBoundaryHook() {
        if (!FRAME_BOUNDARY_HOOKED.compareAndSet(false, true)) {
            return;
        }
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, (TickEvent.RenderTickEvent event) -> {
            if (event.phase == TickEvent.Phase.END && active) {
                abortFrame();
            }
        });
    }

    public static boolean isImmediateDrawGuiItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        return isImmediateDrawGuiItemId(stack.getItem().getRegistryName());
    }

    static boolean isImmediateDrawGuiItemId(ResourceLocation id) {
        return id != null
                && VAULT_NAMESPACE.equals(id.getNamespace())
                && VAULT_POTION_PATH.equals(id.getPath());
    }

    private static boolean canBatchScaledItem(boolean grayscale, float alpha) {
        return active && !grayscale && alpha >= 0.999F;
    }

    public static boolean canBatchScaledItem(ItemStack stack, boolean grayscale, float alpha) {
        return canBatchScaledItem(grayscale, alpha) && !isImmediateDrawGuiItem(stack);
    }

    private static boolean canBatchScaledItem(boolean grayscale, float alpha, int tintRgb) {
        return canBatchScaledItem(grayscale, alpha) && isWhiteTintRgb(tintRgb);
    }

    public static boolean canBatchScaledItem(ItemStack stack, boolean grayscale, float alpha, int tintRgb) {
        return canBatchScaledItem(grayscale, alpha, tintRgb) && !isImmediateDrawGuiItem(stack);
    }

    static boolean isWhiteTintRgb(int tintRgb) {
        return (tintRgb & WHITE_TINT_RGB) == WHITE_TINT_RGB;
    }

    public static void beginFrame() {
        scratchInUse = false;
        if (active) {
            abortFrame();
        }
        if (!ClientOptimizationConfig.optimizationsEnabled()
                || !ClientOptimizationConfig.vaultHudBatching
                || !VroImmediatelyFast.applied()
                || !VroImmediatelyFast.config.hud_batching
                || !RenderSystem.isOnRenderThread()) {
            return;
        }
        ensureFrameBoundaryHook();
        active = true;
        currentItemBatched = false;
        flushing = false;
        pendingCount = 0;
        barArtActive = false;
        barArtAtlas = null;
        usesBarActive = false;
    }

    public static MultiBufferSource.BufferSource textBatch() {
        if (textBatch == null) {
            textBatch = new BatchableImmediate();
        }
        return textBatch;
    }

    public static boolean isTextBatch(MultiBufferSource.BufferSource source) {
        return source != null && source == textBatch;
    }

    public static MultiBufferSource.BufferSource itemBatch(boolean usesBlockLight) {
        if (usesBlockLight) {
            if (litItemBatch == null) {
                litItemBatch = new ItemModelBatchableImmediate(true);
            }
            return litItemBatch;
        }
        if (unlitItemBatch == null) {
            unlitItemBatch = new ItemModelBatchableImmediate(false);
        }
        return unlitItemBatch;
    }

    public static MultiBufferSource.BufferSource acquireScratchImmediate(BufferBuilder fallback) {
        if (!ClientOptimizationConfig.optimizationsEnabled()
                || !ClientOptimizationConfig.vaultHudBatching
                || !VroImmediatelyFast.applied()
                || !RenderSystem.isOnRenderThread()) {
            return MultiBufferSource.immediate(fallback);
        }
        if (scratchTextImmediate == null) {
            scratchTextImmediate = new BatchableImmediate();
        }
        if (scratchInUse || scratchTextImmediate.hasActiveLayers()) {
            return MultiBufferSource.immediate(fallback);
        }
        scratchInUse = true;
        return scratchTextImmediate;
    }

    public static void finishScratchImmediate(MultiBufferSource.BufferSource source) {
        if (source == scratchTextImmediate) {
            try {
                source.endBatch();
            } finally {
                scratchInUse = false;
            }
            return;
        }
        source.endBatch();
    }

    public static void addBarArtQuad(
            ResourceLocation atlas,
            Matrix4f matrix,
            float x,
            float y,
            int w,
            int h,
            int u,
            int v,
            float alpha
    ) {
        if (barArtBuilder == null) {
            barArtBuilder = new BufferBuilder(4096);
        }
        if (!barArtActive) {
            barArtBuilder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
            barArtActive = true;
            barArtAtlas = atlas;
        } else if (barArtAtlas != atlas && !atlas.equals(barArtAtlas)) {
            flushBarArt();
            barArtBuilder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
            barArtActive = true;
            barArtAtlas = atlas;
        }

        int a = Math.round(Mth.clamp(Math.min(1.0F, alpha), 0.0F, 1.0F) * 255.0F);
        float u0 = u / BAR_ATLAS_WIDTH;
        float v0 = v / BAR_ATLAS_HEIGHT;
        float u1 = (u + w) / BAR_ATLAS_WIDTH;
        float v1 = (v + h) / BAR_ATLAS_HEIGHT;

        barArtBuilder.vertex(matrix, x, y + h, 0.0F).color(255, 255, 255, a).uv(u0, v1).endVertex();
        barArtBuilder.vertex(matrix, x + w, y + h, 0.0F).color(255, 255, 255, a).uv(u1, v1).endVertex();
        barArtBuilder.vertex(matrix, x + w, y, 0.0F).color(255, 255, 255, a).uv(u1, v0).endVertex();
        barArtBuilder.vertex(matrix, x, y, 0.0F).color(255, 255, 255, a).uv(u0, v0).endVertex();
    }

    public static void addUsesBarQuads(
            Matrix4f matrix,
            int barX,
            int barY,
            int bgW,
            int bgH,
            int fillW,
            int fillH,
            int r,
            int g,
            int b
    ) {
        if (usesBarBuilder == null) {
            usesBarBuilder = new BufferBuilder(2048);
        }
        if (!usesBarActive) {
            usesBarBuilder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            usesBarActive = true;
        }

        emitColoredQuad(usesBarBuilder, matrix, barX, barY, bgW, bgH, 0, 0, 0, 255);
        emitColoredQuad(usesBarBuilder, matrix, barX, barY, fillW, fillH, r, g, b, 255);
    }

    public static void batchUsesBar(PoseStack poseStack, ItemStack stack, int x, int y, float scale) {
        int barWidth = stack.getBarWidth();
        if (stack.getDamageValue() >= stack.getMaxDamage()) {
            return;
        }
        int barColor = stack.getBarColor();
        int barX = (int) (x + 2.0F * scale);
        int barY = (int) (y + 13.0F * scale);
        int bgW = (int) (13.0F * scale);
        int bgH = (int) (2.0F * scale);
        int fillW = (int) (barWidth * scale);
        int fillH = (int) (1.0F * scale);
        addUsesBarQuads(
                poseStack.last().pose(),
                barX,
                barY,
                bgW,
                bgH,
                fillW,
                fillH,
                (barColor >> 16) & 255,
                (barColor >> 8) & 255,
                barColor & 255
        );
    }

    private static void emitColoredQuad(
            BufferBuilder builder,
            Matrix4f matrix,
            int x,
            int y,
            int w,
            int h,
            int r,
            int g,
            int b,
            int a
    ) {
        builder.vertex(matrix, x, y, 0.0F).color(r, g, b, a).endVertex();
        builder.vertex(matrix, x, y + h, 0.0F).color(r, g, b, a).endVertex();
        builder.vertex(matrix, x + w, y + h, 0.0F).color(r, g, b, a).endVertex();
        builder.vertex(matrix, x + w, y, 0.0F).color(r, g, b, a).endVertex();
    }

    public static void beginScaledItem() {
        currentItemBatched = false;
    }

    public static void markItemBatched() {
        currentItemBatched = true;
    }

    public static boolean isCurrentItemBatched() {
        return active && currentItemBatched;
    }

    public static void endScaledItem() {
        currentItemBatched = false;
    }

    public static boolean deferDecoration(Font font, ItemStack stack, int x, int y, String text) {
        if (!active || !currentItemBatched) {
            return false;
        }
        PendingDecoration slot;
        if (pendingCount < PENDING_DECORATIONS.size()) {
            slot = PENDING_DECORATIONS.get(pendingCount);
        } else {
            slot = new PendingDecoration();
            PENDING_DECORATIONS.add(slot);
        }
        slot.font = font;
        slot.stack = stack;
        slot.x = x;
        slot.y = y;
        slot.text = text;
        slot.modelView.load(RenderSystem.getModelViewMatrix());
        pendingCount++;
        return true;
    }

    private static boolean hasPendingWork() {
        return (barArtActive && barArtBuilder != null)
                || (unlitItemBatch != null && unlitItemBatch.hasActiveLayers())
                || (litItemBatch != null && litItemBatch.hasActiveLayers())
                || pendingCount > 0
                || (usesBarActive && usesBarBuilder != null)
                || (textBatch != null && textBatch.hasActiveLayers());
    }

    /**
     * Submits all currently queued batches in original order while keeping batching active.
     * Preserves the caller's OpenGL/RenderSystem state so immediate draws that trigger this
     * flush (such as {@code GuiComponent.innerBlit} or {@code ScreenDrawHelper.draw}) render
     * with their own shader, texture, color, blend, and depth settings.
     */
    public static void flushPending() {
        if (!active || flushing || !hasPendingWork()) {
            return;
        }
        boolean prevBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        int prevSrcRgb = GL11.glGetInteger(org.lwjgl.opengl.GL14C.GL_BLEND_SRC_RGB);
        int prevDstRgb = GL11.glGetInteger(org.lwjgl.opengl.GL14C.GL_BLEND_DST_RGB);
        int prevSrcAlpha = GL11.glGetInteger(org.lwjgl.opengl.GL14C.GL_BLEND_SRC_ALPHA);
        int prevDstAlpha = GL11.glGetInteger(org.lwjgl.opengl.GL14C.GL_BLEND_DST_ALPHA);
        boolean prevDepth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        int prevDepthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        ShaderInstance prevShader = RenderSystem.getShader();
        int prevTexture0 = RenderSystem.getShaderTexture(0);
        float[] shaderColor = RenderSystem.getShaderColor();
        float prevR = shaderColor[0];
        float prevG = shaderColor[1];
        float prevB = shaderColor[2];
        float prevA = shaderColor[3];
        try {
            flushQueues();
        } catch (Throwable failure) {
            abortFrame();
            throw failure;
        } finally {
            RenderSystem.blendFuncSeparate(prevSrcRgb, prevDstRgb, prevSrcAlpha, prevDstAlpha);
            if (prevBlend) {
                RenderSystem.enableBlend();
            } else {
                RenderSystem.disableBlend();
            }
            RenderSystem.depthFunc(prevDepthFunc);
            if (prevDepth) {
                RenderSystem.enableDepthTest();
            } else {
                RenderSystem.disableDepthTest();
            }
            // Avoid core-profile-invalid glIsEnabled(GL_TEXTURE_2D); flushQueues restores texture enabled.
            RenderSystem.enableTexture();
            RenderSystem.setShader(() -> prevShader);
            RenderSystem.setShaderTexture(0, prevTexture0);
            RenderSystem.setShaderColor(prevR, prevG, prevB, prevA);
        }
    }

    private static void flushQueues() {
        flushing = true;
        try {
            flushBarArt();

            if (unlitItemBatch != null && unlitItemBatch.hasActiveLayers()) {
                unlitItemBatch.endBatch();
            }
            if (litItemBatch != null && litItemBatch.hasActiveLayers()) {
                litItemBatch.endBatch();
            }

            if (pendingCount > 0) {
                int count = pendingCount;
                ItemRenderer itemRenderer = Minecraft.getInstance().getItemRenderer();
                PoseStack modelViewStack = RenderSystem.getModelViewStack();
                modelViewStack.pushPose();
                try {
                    for (int i = 0; i < count; i++) {
                        PendingDecoration d = PENDING_DECORATIONS.get(i);
                        modelViewStack.last().pose().load(d.modelView);
                        RenderSystem.applyModelViewMatrix();
                        itemRenderer.renderGuiItemDecorations(d.font, d.stack, d.x, d.y, d.text);
                        d.clearRefs();
                    }
                } finally {
                    for (int i = 0; i < count; i++) {
                        PENDING_DECORATIONS.get(i).clearRefs();
                    }
                    pendingCount = 0;
                    modelViewStack.popPose();
                    RenderSystem.applyModelViewMatrix();
                }
            }

            flushUsesBars();

            if (textBatch != null && textBatch.hasActiveLayers()) {
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
                textBatch.endBatch();
            }
        } finally {
            flushing = false;
        }
    }

    public static void endFrame() {
        if (!active) {
            return;
        }
        try {
            flushQueues();
        } finally {
            abortFrame();
        }
    }

    /**
     * Idempotently discards all queued Vault HUD batches without submitting geometry and resets
     * frame flags. Safe to call after an interrupted render, on frame boundaries, or on world unload.
     */
    public static void abortFrame() {
        active = false;
        currentItemBatched = false;
        flushing = false;
        scratchInUse = false;

        for (int i = 0; i < pendingCount; i++) {
            PENDING_DECORATIONS.get(i).clearRefs();
        }
        pendingCount = 0;

        barArtActive = false;
        barArtAtlas = null;
        barArtBuilder = safeDiscardBuilder(barArtBuilder);

        usesBarActive = false;
        usesBarBuilder = safeDiscardBuilder(usesBarBuilder);

        safeCloseBatch(unlitItemBatch);
        safeCloseBatch(litItemBatch);
        safeCloseBatch(textBatch);

        if (RenderSystem.isOnRenderThread()) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableTexture();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    static BufferBuilder safeDiscardBuilder(BufferBuilder builder) {
        if (builder == null) {
            return null;
        }
        if (builder.building()) {
            try {
                builder.end();
            } catch (RuntimeException ignored) {
                // Failed flush may have left vertex state inconsistent.
            }
            try {
                builder.discard();
            } catch (RuntimeException ignored) {
                // Builder will be dropped below if it is still marked building.
            }
        }
        return builder.building() ? null : builder;
    }

    private static void safeCloseBatch(BatchableImmediate batch) {
        if (batch == null || !batch.hasActiveLayers()) {
            return;
        }
        try {
            batch.close();
        } catch (RuntimeException ignored) {
            // Avoid masking the original HUD exception during abort cleanup.
        }
    }

    private static void flushBarArt() {
        if (!barArtActive || barArtBuilder == null) {
            return;
        }
        barArtActive = false;
        ResourceLocation atlas = barArtAtlas;
        barArtAtlas = null;
        if (!barArtBuilder.building()) {
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableTexture();
        RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
        if (atlas != null) {
            RenderSystem.setShaderTexture(0, atlas);
        }
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        barArtBuilder.end();
        BufferUploader.end(barArtBuilder);
    }

    private static void flushUsesBars() {
        if (!usesBarActive || usesBarBuilder == null) {
            return;
        }
        usesBarActive = false;
        if (!usesBarBuilder.building()) {
            return;
        }
        RenderSystem.disableDepthTest();
        RenderSystem.disableTexture();
        RenderSystem.disableBlend();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        try {
            usesBarBuilder.end();
            BufferUploader.end(usesBarBuilder);
        } finally {
            RenderSystem.enableBlend();
            RenderSystem.enableTexture();
            RenderSystem.enableDepthTest();
        }
    }

    private static final class PendingDecoration {
        Font font;
        ItemStack stack;
        int x;
        int y;
        String text;
        final Matrix4f modelView = new Matrix4f();

        void clearRefs() {
            font = null;
            stack = null;
            text = null;
        }
    }
}
