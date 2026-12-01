package dev.hoyin1600p.vault_render_optimization.config.spec;

import dev.hoyin1600p.vault_render_optimization.util.ConfigKeys;
import dev.hoyin1600p.vault_render_optimization.util.ConfigSections;
import net.minecraftforge.common.ForgeConfigSpec;

/** Defines the chunk update settings. Called once, in order, by {@code ClientOptimizationConfig}. */
public final class ChunkSpec {
    public final ForgeConfigSpec.BooleanValue deferChunkUpdates;
    public final ForgeConfigSpec.BooleanValue indexOnlySorting;
    public final ForgeConfigSpec.BooleanValue sortGeometryCache;
    public final ForgeConfigSpec.BooleanValue adaptiveChunkBudget;
    public final ForgeConfigSpec.BooleanValue farsightChunkBound;
    public final ForgeConfigSpec.BooleanValue distantHorizonsUnloadCleanup;
    public final ForgeConfigSpec.BooleanValue distantHorizonsMutableBufferUpload;
    public final ForgeConfigSpec.BooleanValue terrainDrawBatchCache;
    public final ForgeConfigSpec.BooleanValue shadowChunkGraphCache;
    public final ForgeConfigSpec.IntValue shadowChunkGraphRefreshTicks;

    public ChunkSpec(ForgeConfigSpec.Builder builder) {
        builder.push(ConfigSections.CHUNK_UPDATES);
        this.deferChunkUpdates = builder.comment(
                "Use the renderer's existing asynchronous chunk-update path to reduce render-thread stalls.",
                "Default-on for vanilla Forge and validated Embeddium/Rubidium versions; no renderer mod is required.",
                "Visible block changes can be delayed under load. No render distance or world data is changed.",
                "Does not edit vanilla/renderer settings. Off and Compare Mode yield to those settings.",
                "The /vro chunks defer on|off command applies immediately to new scheduling decisions."
        ).define("defer_updates", true);
        this.indexOnlySorting = builder.comment(
                "Reuse unchanged terrain vertices during translucent sorting on validated Embeddium builds.",
                "Only drawing-order indices are uploaded. Vanilla and Rubidium 0.5.6 are unchanged.",
                "Off/Compare Mode affects new jobs; already queued index-only jobs finish safely.",
                "Use /vro chunks sorting on|off|status without a restart."
        ).define("index_only_sorting", true);
        this.sortGeometryCache = builder.comment(
                "Experimental: cache immutable triangle centers for validated Embeddium index-only sorting.",
                "Bounded to 16 MiB globally; preserves native stable distance order and generation checks.",
                "Defaults off pending in-game water/glass and shader comparisons."
        ).define("sort_geometry_cache", false);
        this.adaptiveChunkBudget = builder.comment(
                "Experimental v2: dynamically pace updates to already-built terrain using measured costs.",
                "Default-on on supported renderers; an explicit adaptive_budget_v2=false remains respected.",
                "Initial terrain and delayed/overloaded queues use native scheduling/draining automatically.",
                "Requires validated Embeddium and effective asynchronous chunk updates; vanilla/Rubidium unchanged.",
                "Uses conservative startup budgets, bounded feedback and queue backpressure; not an FPS guarantee.",
                "Off/Compare Mode restores native draining and scheduling; /vro chunks budget on|off|status is hot."
        ).define("adaptive_budget_v2", true);
        this.farsightChunkBound = builder.comment(
                "Only with Farsight installed: forget client chunks farther than max(server view distance,",
                "render distance) + 1 chunks, once per second, exactly as the forget packet Farsight cancels would",
                "(chunk drop, light release, Embeddium/Rubidium render sections). Chunks within render distance stay.",
                "This is a leak fix: Compare Mode does not affect it, and VH Accelerator leaves this job to VRO,",
                "so turning it off means nothing bounds Farsight's retained chunks until the level changes."
        ).define("farsight_chunk_bound", true);
        this.distantHorizonsUnloadCleanup = builder.comment(
                "Only with Distant Horizons installed: close DH generic render box groups (clouds/beacons)",
                "when a client level unloads so their raw OpenGL VBOs are deleted, and drain DH's render-thread",
                "buffer-deletion queue promptly even in dimensions where DH rendering is disabled.",
                "This is a leak fix: Compare Mode does not affect it."
        ).define(ConfigKeys.DISTANT_HORIZONS_UNLOAD_CLEANUP, true);
        this.distantHorizonsMutableBufferUpload = builder.comment(
                "Only with Distant Horizons installed: override DH's OpenGL upload method from immutable",
                "glBufferStorage (BUFFER_STORAGE) to mutable glBufferData (DATA). Workaround for NVIDIA",
                "WDDM drivers that retain Dedicated VRAM slabs after destroying large glBufferStorage pools."
        ).define(ConfigKeys.DISTANT_HORIZONS_MUTABLE_BUFFER_UPLOAD, false);
        this.terrainDrawBatchCache = builder.comment(
                "On Embeddium: cache each render region's MultiDrawBatch per render pass (main and shadow)",
                "with an exact IEEE-754 camera validity box derived from face-culling plane thresholds.",
                "Invalidated automatically on chunk upload, unload, arena resize, or graph rebuild.",
                "Bit-for-bit identical to rebuilding; applies live and frees cached buffers when turned off."
        ).define(ConfigKeys.TERRAIN_DRAW_BATCH_CACHE, true);
        this.shadowChunkGraphCache = builder.comment(
                "On Embeddium with Oculus shaders: swaps lastFogDistance properly between main and shadow passes",
                "and reuses the shadow-pass chunk graph while the camera is stationary and no chunks changed,",
                "refreshing immediately on camera movement, rotation, block/chunk edits, or /time set.",
                "Applies live; Compare Mode disables it."
        ).define(ConfigKeys.SHADOW_CHUNK_GRAPH_CACHE, true);
        this.shadowChunkGraphRefreshTicks = builder.comment(
                "How many game ticks between stationary shadow-pass chunk graph refreshes to track sun movement.",
                "Movement, rotation, chunk loads/rebuilds, and /time jumps always refresh immediately.",
                "Default 4 ticks (200 ms, ~0.06 degrees of sun motion). Only used when shadow_chunk_graph_cache is on."
        ).defineInRange(ConfigKeys.SHADOW_CHUNK_GRAPH_REFRESH_TICKS, 4, 1, 20);
        builder.pop();
    }
}
