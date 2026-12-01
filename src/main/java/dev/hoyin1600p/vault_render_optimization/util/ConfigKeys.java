package dev.hoyin1600p.vault_render_optimization.util;

/** Names of config values and files that more than one class refers to. */
public final class ConfigKeys {
    /** The client config file, relative to the Forge config directory. */
    public static final String CLIENT_CONFIG_FILE = "vault_render_optimization-client.toml";

    public static final String ALLOCATION_FREE_FRUSTUM = "allocation_free_frustum";
    public static final String ANGLE_SECTION_OCCLUSION = "angle_section_occlusion";
    public static final String ASYNC_ARENA_GROWTH_DIVISOR = "asyncArenaGrowthDivisor";
    public static final String ASYNC_ARENA_MAX_HEADROOM_MIB = "asyncArenaMaxHeadroomMib";
    public static final String BLOCK_ENTITY_RENDER_BOUNDS_CACHE = "block_entity_render_bounds_cache";
    public static final String COMPARE_MODE = "compare_mode";
    public static final String CREATE_FLYWHEEL_DYNAMIC_BUFFER_UPDATES = "flywheel_dynamic_buffer_updates";
    public static final String CREATE_FLYWHEEL_GPU_LEAK_FIXES = "flywheel_gpu_leak_fixes";
    public static final String DISTANT_HORIZONS_MUTABLE_BUFFER_UPLOAD = "distant_horizons_mutable_buffer_upload";
    public static final String DISTANT_HORIZONS_UNLOAD_CLEANUP = "distant_horizons_unload_cleanup";
    public static final String ENTITY_PASSENGER_FAST_PATH = "entity_passenger_fast_path";
    public static final String FASTLOAD_FRUSTUM_BYPASS = "fastload_frustum_bypass";
    public static final String GPU_ENTITY_MODELS = "gpu_entity_models";
    public static final String GPU_ENTITY_MODELS_WITH_SHADERS = "gpu_entity_models_with_shaders";
    public static final String GPU_ITEMS = "gpu_items";
    public static final String GPU_PARTICLES = "gpu_particles";
    public static final String GPU_PARTICLES_WITH_SHADERS = "gpu_particles_with_shaders";
    public static final String GPU_STATIC_ARMOR_VBOS = "gpu_static_armor_vbos";
    public static final String GPU_STATIC_GECKOLIB_VBOS = "gpu_static_geckolib_vbos";
    public static final String HORIZONTAL_ENABLED = "horizontal_enabled";
    public static final String HUD_TEXT_GEOMETRY = "hud_text_geometry";
    public static final String PARTICLE_COLLISION_CACHE = "particle_collision_cache";
    public static final String PARTICLE_PROVIDER_CACHE = "particle_provider_cache";
    public static final String PARTICLE_SHARED_RANDOM = "particle_shared_random";
    public static final String PARTICLE_TICK_COMPACTION = "particle_tick_compaction";
    public static final String SHADOW_CHUNK_GRAPH_CACHE = "shadow_chunk_graph_cache";
    public static final String SHADOW_CHUNK_GRAPH_REFRESH_TICKS = "shadow_chunk_graph_refresh_ticks";
    public static final String SKY_ANGLE_CACHING = "sky_angle_caching";
    public static final String SOUND_CHANNEL_CULLING = "sound_channel_culling";
    public static final String SOUND_DISTANCE_CULLING = "sound_distance_culling";
    public static final String TERRAIN_DRAW_BATCH_CACHE = "terrain_draw_batch_cache";
    public static final String VAULT_BLOCK_ENTITY_CACHES = "vault_block_entity_caches";
    public static final String VAULT_HUD_BATCHING = "vault_hud_batching";
    public static final String VAULT_HUD_DATA_CACHES = "vault_hud_data_caches";

    private ConfigKeys() {
    }
}
