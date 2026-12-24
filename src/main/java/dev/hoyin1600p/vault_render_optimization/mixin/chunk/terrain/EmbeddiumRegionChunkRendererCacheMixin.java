package dev.hoyin1600p.vault_render_optimization.mixin.chunk.terrain;

import dev.hoyin1600p.vault_render_optimization.client.chunk.terrain.OculusShadowBridge;
import dev.hoyin1600p.vault_render_optimization.client.chunk.terrain.RegionDrawBatchCache;
import dev.hoyin1600p.vault_render_optimization.client.chunk.terrain.VroChunkRenderListAccess;
import dev.hoyin1600p.vault_render_optimization.client.chunk.terrain.VroRenderRegionCacheAccess;
import dev.hoyin1600p.vault_render_optimization.config.ClientOptimizationConfig;
import java.util.List;
import me.jellysquid.mods.sodium.client.SodiumClientMod;
import me.jellysquid.mods.sodium.client.gl.device.CommandList;
import me.jellysquid.mods.sodium.client.gl.device.RenderDevice;
import me.jellysquid.mods.sodium.client.gl.tessellation.GlTessellation;
import me.jellysquid.mods.sodium.client.gl.util.ElementRange;
import me.jellysquid.mods.sodium.client.gl.util.MultiDrawBatch;
import me.jellysquid.mods.sodium.client.model.quad.properties.ModelQuadFacing;
import me.jellysquid.mods.sodium.client.model.vertex.type.ChunkVertexType;
import me.jellysquid.mods.sodium.client.render.chunk.ChunkCameraContext;
import me.jellysquid.mods.sodium.client.render.chunk.ChunkGraphicsState;
import me.jellysquid.mods.sodium.client.render.chunk.ChunkRenderList;
import me.jellysquid.mods.sodium.client.render.chunk.ChunkRenderMatrices;
import me.jellysquid.mods.sodium.client.render.chunk.RegionChunkRenderer;
import me.jellysquid.mods.sodium.client.render.chunk.RenderSection;
import me.jellysquid.mods.sodium.client.render.chunk.ShaderChunkRenderer;
import me.jellysquid.mods.sodium.client.render.chunk.data.ChunkRenderBounds;
import me.jellysquid.mods.sodium.client.render.chunk.passes.BlockRenderPass;
import me.jellysquid.mods.sodium.client.render.chunk.region.RenderRegion;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Per-region exact-validity-box {@link MultiDrawBatch} cache for Embeddium's
 * {@link RegionChunkRenderer}. Compatible with both stock Embeddium 0.3.18 and custom 0.3.19
 * forks, and preserves all Oculus shader-override and shadow-pass hooks untouched.
 */
@Pseudo
@Mixin(value = RegionChunkRenderer.class, remap = false)
public abstract class EmbeddiumRegionChunkRendererCacheMixin extends ShaderChunkRenderer {
    @Shadow
    @Final
    private MultiDrawBatch[] batches;

    @Shadow
    @Final
    private boolean isBlockFaceCullingEnabled;

    @Unique
    private ChunkRenderList vro$activeList;

    @Unique
    private int vro$activeListGen;

    @Unique
    private boolean vro$cacheActive;

    @Unique
    private boolean vro$isShadowPass;

    @Unique
    private RegionDrawBatchCache.Entry vro$hitBatch;

    protected EmbeddiumRegionChunkRendererCacheMixin(RenderDevice device, ChunkVertexType<?> vertexType) {
        super(device, vertexType);
    }

    @Inject(method = "render", at = @At("HEAD"), require = 1)
    private void vro$beginRender(ChunkRenderMatrices matrices, CommandList commandList,
                                 ChunkRenderList list, BlockRenderPass pass,
                                 ChunkCameraContext camera, CallbackInfo ci) {
        this.vro$hitBatch = null;
        if (ClientOptimizationConfig.optimizationsEnabled()
                && ClientOptimizationConfig.terrainDrawBatchCache
                && list instanceof VroChunkRenderListAccess listAccess) {
            this.vro$activeList = list;
            this.vro$activeListGen = listAccess.vro$getGeneration();
            this.vro$isShadowPass = OculusShadowBridge.areShadowsRendering();
            this.vro$cacheActive = true;
        } else {
            this.vro$activeList = null;
            this.vro$cacheActive = false;
        }
    }

    @Inject(method = "render", at = @At("RETURN"), require = 1)
    private void vro$endRender(ChunkRenderMatrices matrices, CommandList commandList,
                               ChunkRenderList list, BlockRenderPass pass,
                               ChunkCameraContext camera, CallbackInfo ci) {
        this.vro$activeList = null;
        this.vro$hitBatch = null;
        this.vro$cacheActive = false;
    }

    @Inject(method = "buildDrawBatches", at = @At("HEAD"), cancellable = true, require = 1)
    private void vro$buildOrReuseDrawBatches(List<RenderSection> sections, BlockRenderPass pass,
                                             ChunkCameraContext camera, CallbackInfoReturnable<Boolean> cir) {
        this.vro$hitBatch = null;
        if (!this.vro$cacheActive) {
            return;
        }
        final int sectionCount = sections.size();
        if (sectionCount == 0) {
            cir.setReturnValue(false);
            return;
        }
        RenderRegion region = sections.get(0).getRegion();
        if (!(region instanceof VroRenderRegionCacheAccess regionAccess)) {
            return;
        }

        final boolean reverse = pass.isTranslucent();
        final boolean useFaceCulling = this.isBlockFaceCullingEnabled
                && !this.vro$isShadowPass
                && !(reverse && SodiumClientMod.options().performance.useTranslucentFaceSorting);
        final int stride = this.vertexFormat.getStride();
        final float camX = camera.posX;
        final float camY = camera.posY;
        final float camZ = camera.posZ;
        final int uploadGen = regionAccess.vro$getUploadGeneration();

        RegionDrawBatchCache.Entry entry = regionAccess.vro$getOrCreateDrawBatchCache()
                .getOrCreateSlot(pass.ordinal(), this.vro$isShadowPass);

        if (entry.matches(this.vro$activeList, this.vro$activeListGen, uploadGen,
                useFaceCulling, stride, camX, camY, camZ)) {
            if (entry.isEmpty()) {
                cir.setReturnValue(false);
            } else {
                this.vro$hitBatch = entry;
                cir.setReturnValue(true);
            }
            return;
        }

        // Cache miss: build into RegionChunkRenderer's scratch batches while computing exact ValidBox.
        final MultiDrawBatch[] scratch = this.batches;
        for (MultiDrawBatch batch : scratch) {
            batch.begin();
        }

        entry.invalidate();
        final RegionDrawBatchCache.ValidBox box = entry.validBox;
        box.reset();

        for (int i = 0; i < sectionCount; i++) {
            RenderSection render = sections.get(reverse ? (sectionCount - 1 - i) : i);
            ChunkGraphicsState state = render.getGraphicsState(pass);
            if (state == null) {
                continue;
            }

            long indexOffset = state.getIndexSegment().getOffset();
            int baseVertex = state.getVertexSegment().getOffset() / stride;

            vro$addDrawCall(scratch, state.getModelPart(ModelQuadFacing.UNASSIGNED), indexOffset, baseVertex);

            if (useFaceCulling) {
                ChunkRenderBounds bounds = render.getBounds();
                ElementRange part;

                part = state.getModelPart(ModelQuadFacing.UP);
                if (part != null && box.testGreaterY(camY, bounds.y1 - 3.0f)) {
                    vro$addDrawCall(scratch, part, indexOffset, baseVertex);
                }

                part = state.getModelPart(ModelQuadFacing.DOWN);
                if (part != null && box.testLessY(camY, bounds.y2 + 3.0f)) {
                    vro$addDrawCall(scratch, part, indexOffset, baseVertex);
                }

                part = state.getModelPart(ModelQuadFacing.EAST);
                if (part != null && box.testGreaterX(camX, bounds.x1 - 3.0f)) {
                    vro$addDrawCall(scratch, part, indexOffset, baseVertex);
                }

                part = state.getModelPart(ModelQuadFacing.WEST);
                if (part != null && box.testLessX(camX, bounds.x2 + 3.0f)) {
                    vro$addDrawCall(scratch, part, indexOffset, baseVertex);
                }

                part = state.getModelPart(ModelQuadFacing.SOUTH);
                if (part != null && box.testGreaterZ(camZ, bounds.z1 - 3.0f)) {
                    vro$addDrawCall(scratch, part, indexOffset, baseVertex);
                }

                part = state.getModelPart(ModelQuadFacing.NORTH);
                if (part != null && box.testLessZ(camZ, bounds.z2 + 3.0f)) {
                    vro$addDrawCall(scratch, part, indexOffset, baseVertex);
                }
            } else {
                for (ModelQuadFacing facing : ModelQuadFacing.DIRECTIONS) {
                    vro$addDrawCall(scratch, state.getModelPart(facing), indexOffset, baseVertex);
                }
            }
        }

        boolean nonEmpty = false;
        for (MultiDrawBatch batch : scratch) {
            batch.end();
            nonEmpty |= !batch.isEmpty();
        }

        entry.capture(this.vro$activeList, this.vro$activeListGen, uploadGen,
                useFaceCulling, stride, scratch, nonEmpty);
        // On a miss, leave vro$hitBatch == null so executeDrawBatches draws directly from scratch.
        cir.setReturnValue(nonEmpty);
    }

    @Inject(method = "executeDrawBatches", at = @At("HEAD"), cancellable = true, require = 1)
    private void vro$executeCachedBatches(CommandList commandList, GlTessellation tessellation, CallbackInfo ci) {
        RegionDrawBatchCache.Entry cached = this.vro$hitBatch;
        if (cached != null) {
            this.vro$hitBatch = null;
            cached.execute(commandList, tessellation);
            ci.cancel();
        }
    }

    @Unique
    private static void vro$addDrawCall(MultiDrawBatch[] batches, ElementRange part,
                                        long baseIndexPointer, int baseVertexIndex) {
        if (part != null) {
            MultiDrawBatch batch = batches[part.indexType().ordinal()];
            batch.add(baseIndexPointer + part.elementPointer(), part.elementCount(), baseVertexIndex + part.baseVertex());
        }
    }
}
