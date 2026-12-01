package dev.hoyin1600p.vault_render_optimization.mixin.chunk.terrain;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.hoyin1600p.vault_render_optimization.client.chunk.terrain.OculusShadowBridge;
import dev.hoyin1600p.vault_render_optimization.client.chunk.terrain.ShadowChunkGraphCache;
import dev.hoyin1600p.vault_render_optimization.client.chunk.terrain.VroRenderSectionManagerAccess;
import dev.hoyin1600p.vault_render_optimization.config.ClientOptimizationConfig;
import me.jellysquid.mods.sodium.client.gl.device.CommandList;
import me.jellysquid.mods.sodium.client.render.SodiumWorldRenderer;
import me.jellysquid.mods.sodium.client.render.chunk.RenderSectionManager;
import me.jellysquid.mods.sodium.client.util.frustum.Frustum;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fixes Oculus's missing {@code lastFogDistance} swap between main and shadow passes and caches
 * the shadow-pass chunk graph across stationary frames while keeping
 * {@code ShadowRenderer.visibleBlockEntities} in sync.
 */
@Pseudo
@Mixin(value = SodiumWorldRenderer.class, priority = 1100, remap = false)
public abstract class EmbeddiumSodiumWorldRendererShadowGraphMixin {
    @Shadow
    @Final
    private Minecraft client;

    @Shadow
    private ClientLevel world;

    @Shadow
    private int renderDistance;

    @Shadow
    private float lastFogDistance;

    @Unique
    private final ShadowChunkGraphCache vro$shadowGraphCache = new ShadowChunkGraphCache();

    @Unique
    private boolean vro$wasShadowPass;

    @Unique
    private float vro$swapLastFogDistance = Float.POSITIVE_INFINITY;

    @Inject(method = "updateChunks", at = @At("HEAD"), require = 1)
    private void vro$swapLastFogDistanceBetweenPasses(Camera camera, Frustum frustum, int frame,
                                                      boolean spectator, CallbackInfo ci) {
        boolean isShadow = OculusShadowBridge.areShadowsRendering();
        if (isShadow != this.vro$wasShadowPass) {
            if (ClientOptimizationConfig.optimizationsEnabled()
                    && ClientOptimizationConfig.shadowChunkGraphCache) {
                float previous = this.lastFogDistance;
                this.lastFogDistance = this.vro$swapLastFogDistance;
                this.vro$swapLastFogDistance = previous;
            } else {
                this.vro$swapLastFogDistance = this.lastFogDistance;
            }
            this.vro$wasShadowPass = isShadow;
        }
    }

    @Redirect(
            method = "updateChunks",
            at = @At(
                    value = "INVOKE",
                    target = "Lme/jellysquid/mods/sodium/client/render/chunk/RenderSectionManager;update(Lnet/minecraft/client/Camera;Lme/jellysquid/mods/sodium/client/util/frustum/Frustum;IZ)V"
            ),
            require = 1
    )
    private void vro$updateOrReuseShadowGraph(RenderSectionManager manager, Camera camera,
                                              Frustum frustum, int frame, boolean spectator) {
        if (!this.vro$wasShadowPass
                || !ClientOptimizationConfig.optimizationsEnabled()
                || !ClientOptimizationConfig.shadowChunkGraphCache
                || !(manager instanceof VroRenderSectionManagerAccess access)
                || this.world == null) {
            manager.update(camera, frustum, frame, spectator);
            return;
        }

        Vec3 pos = camera.getPosition();
        float yaw = camera.getYRot();
        float pitch = camera.getXRot();
        float fogDistance = RenderSystem.getShaderFogEnd();
        int terrainGen = access.vro$getTerrainMutationGeneration();
        long gameTime = this.world.getGameTime();
        long wallNanos = System.nanoTime();
        float timeOfDay = this.world.getTimeOfDay(1.0F);
        int refreshTicks = ClientOptimizationConfig.shadowChunkGraphRefreshTicks;

        if (this.vro$shadowGraphCache.canReuse(
                terrainGen, pos.x, pos.y, pos.z, yaw, pitch, fogDistance,
                spectator, this.renderDistance, this.client.smartCull,
                gameTime, wallNanos, timeOfDay, refreshTicks)) {
            access.vro$clearNeedsUpdate();
            OculusShadowBridge.publishVisibleBlockEntities(access.vro$getVisibleBlockEntities());
            return;
        }

        manager.update(camera, frustum, frame, spectator);
        this.vro$shadowGraphCache.record(
                terrainGen, pos.x, pos.y, pos.z, yaw, pitch, fogDistance,
                spectator, this.renderDistance, this.client.smartCull,
                gameTime, wallNanos, timeOfDay);
    }

    @Inject(method = "initRenderer", at = @At("HEAD"), require = 1)
    private void vro$onInitRenderer(CommandList commandList, CallbackInfo ci) {
        this.vro$shadowGraphCache.invalidate();
        this.vro$swapLastFogDistance = Float.POSITIVE_INFINITY;
        this.vro$wasShadowPass = false;
    }

    @Inject(method = "setWorld", at = @At("HEAD"), require = 1)
    private void vro$onSetWorld(ClientLevel world, CallbackInfo ci) {
        this.vro$shadowGraphCache.invalidate();
        this.vro$swapLastFogDistance = Float.POSITIVE_INFINITY;
        this.vro$wasShadowPass = false;
    }
}
