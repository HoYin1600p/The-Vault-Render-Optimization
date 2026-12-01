# The Vault Render Optimization 2.0.0

Major Vault Hunters performance and GPU memory stability release: adds Vault HUD
batching and caches with a new Vault Hunters settings tab, Embeddium terrain
draw-batch and Oculus shadow-pass chunk graph caches, Flywheel/Create and
Distant Horizons OpenGL VRAM leak and NVIDIA stall fixes, opt-in static GPU
VBO rendering for 3D armor transmogs and GeckoLib models, zero-allocation
entity/block-entity fast paths, and automatic update-check retries.

## Added

- **Vault Hunters HUD batching, data caches, and Settings tab**
  (`[vault_hunters]`, default on, live toggles): batches Vault HUD bars, item
  icons, durability bars, and text into private buffers; caches unchanged
  per-tick bounty lines, worn gear, potion charges, and text widths; and caches
  God Altar NBT titles, Vault Altar slot arrays, and Vault Chest
  `BrightnessCombiner` instances.
- **Embeddium terrain draw-batch cache** (`terrain_draw_batch_cache`, default
  on, live): caches each Embeddium render region's `MultiDrawBatch` per pass
  (main and shadow) behind an exact camera validity box with automatic
  invalidation — bit-for-bit identical output with less CPU overhead per frame.
- **Oculus shadow-pass chunk graph cache** (`shadow_chunk_graph_cache`, default
  on, live): properly swaps `lastFogDistance` between main and shadow passes
  and reuses the shadow-pass chunk graph while the camera is stationary and no
  chunks change, refreshing immediately on movement, rotation, edits, or `/time`
  jumps (and periodically every 4 ticks by default to track sun motion).
- **Flywheel, Create & Distant Horizons GPU memory leak and NVIDIA stall
  fixes** (`flywheel_gpu_leak_fixes`, `flywheel_dynamic_buffer_updates`,
  `distant_horizons_unload_cleanup`, default on; optional
  `distant_horizons_mutable_buffer_upload`, default off): deletes leaked
  Flywheel instance worlds, contraption worlds, `ModelPool` VBOs, and
  `ArrayModelRenderer` VAOs on unload/reload; switches animated Flywheel
  instance buffers to non-stalling `DYNAMIC_DRAW` orphan-rewrites to eliminate
  NVIDIA WDDM stalls and shared-memory buildup; and frees Distant Horizons
  generic box-group VBOs while draining DH's buffer-deletion queue across Vault
  and dimension transitions. Verified flat VRAM across 19 dimension swaps
  (including 5 Vaults) and 3 shader toggles in a 4K shader + 64-chunk DH test.
- **Opt-in static GPU VBOs for 3D armor transmogs and GeckoLib**
  (`gpu_static_armor_vbos`, `gpu_static_geckolib_vbos`, default off, live,
  testable in the GPU benchmark): uploads high-poly rigid 3D armor parts and
  GeckoLib 3 bones once to GPU-resident VBOs. Works with or without Oculus
  shader packs and without OpenGL 4.3 compute shaders (`gpu_static_geckolib_vbos`
  automatically yields whenever `gpu_entity_models` is active).
- **General CPU render fast paths** (`block_entity_render_bounds_cache`,
  `entity_passenger_fast_path`, default on, live): caches default block-entity
  render bounding boxes per `(BlockState, Level)` and replaces vanilla's
  per-entity `Stream` allocation in `Entity.hasIndirectPassenger` with a
  zero-allocation loop.

## Changed

- **Update notifier parity:** failed background update checks now retry
  automatically on a bounded schedule (`30 s`, `2 min`, `10 min`).
- **Renderer compatibility:** added validated support for custom Embeddium
  `0.3.19-git.5c02ff19+mc1.18.2` and tested alongside Oculus
  `1.6.10-dh-compat` and Distant Horizons `3.3.5`.

VRO remains client-only: stop Minecraft, replace the old VRO jar with
`vault_render_optimization.2.0.0.jar`, and keep only one version in your `mods`
folder.

Full technical release details and version diff:
https://github.com/HoYin1600p/The-Vault-Render-Optimization/releases/tag/v2.0.0
