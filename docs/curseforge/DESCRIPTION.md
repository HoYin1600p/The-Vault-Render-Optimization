# The Vault Render Optimization

**Client-side performance and GPU memory stability for Vault Hunters: Vault HUD batching, Embeddium terrain and Oculus shadow caches, Flywheel/Create and Distant Horizons VRAM leak fixes, optional GPU rendering with an in-game benchmark, a settings screen, and faster particles, chunks, and storage displays.**

The Vault Render Optimization (VRO) is a Minecraft 1.18.2 Forge mod that cuts repeated client work and fixes long-session OpenGL VRAM leaks while preserving normal models, textures, animations, effects, loot, and server gameplay. VRO includes default-on optimizations for the Vault Hunters HUD, Embeddium terrain draw batches, Oculus shadow passes, Create/Flywheel, Distant Horizons unloads, particles, and storage displays, plus optional GPU rendering (compute shaders and static VBOs) with an in-game benchmark that measures which GPU paths actually help your PC. VRO works with official and custom Vault Hunters packs, and its generic optimizations remain available when Vault Hunters is not installed.

VRO is client-side. The remote server does not need it.

## GPU rendering (opt-in)

VRO offers two opt-in GPU rendering channels so you can move repeated model, item, armor, and particle vertex work onto your graphics card without changing visible output. Every compute path passes a startup self-test, and `/vro gpuentity verify` compares compute output with vanilla's while you play. Nothing is hidden or skipped to gain speed.

Whether GPU rendering helps depends on your CPU and graphics card, so all GPU paths are **off by default**. Turn them on in the GPU rendering tab, or run the GPU benchmark below and let it recommend them. **Experimental** never turns GPU switches on.

*   **Compute-shader entity models (`gpu_entity_models`):** mobs, armor stands, armor, chests, beds, shulker boxes, signs, Vault Hunters' GeckoLib mobs (knights, bosses, pets and more), GeckoLib block entities, and Citadel models.
*   **Compute-shader items (`gpu_items`):** items on the ground, in item frames, held in hands and on armor stands, including flat items such as gems and loot. Whole block models drawn by block entities use the same path. Enchanted items stay on the CPU.
*   **Compute-shader particles (`gpu_particles`):** billboard particles are written the same way. Every particle is still drawn.
*   **Static GPU VBOs for 3D armor & GeckoLib (`gpu_static_armor_vbos`, `gpu_static_geckolib_vbos`):** uploads high-poly rigid 3D armor transmogs (including enchanted glint overlays) and GeckoLib 3 bones once to GPU-resident vertex buffers and draws them via uniform updates. Works standalone without OpenGL 4.3 compute shaders, both with and without Oculus shader packs; `gpu_static_geckolib_vbos` automatically steps aside whenever `gpu_entity_models` is active.
*   **Shader packs:** with an Oculus shader pack the compute paths pause by default, because shader packs usually make the graphics card the bottleneck already. Players held back by a slower CPU can keep them on in the settings screen, or use the static VBO paths which work directly with Oculus shaders.

In test scenes compute entity models gave about +8-11% FPS in a crowded mob scene and about +50% with 192 GeckoLib mobs in view. Results depend on your hardware and scene. The compute paths need OpenGL 4.3 (or the equivalent extensions) and switch themselves off on unsupported drivers, in Compare Mode, or when another mod changes the same rendering code; normal CPU rendering then takes over.

## GPU benchmark

The GPU rendering tab ends with a **Run GPU benchmark** button. It fills the view in front of you with a crowd only you can see (180 mobs, half of them Vault Hunters mobs, plus armour stands, dropped items and particles), then measures every GPU switch (compute and static VBO paths) on and off and recommends a change only when the difference is bigger than the measured noise. When it finishes it lists the recommended changes with their FPS gains and saves them only if you choose **Apply**.

*   Takes about 5 minutes (up to 7 with a shader pack). You cannot move or look around until it ends; opening a menu pauses it.
*   Stand somewhere safe, above a flat open area, facing empty space: the crowd appears in front of you.
*   Works on servers where you are not an operator. Nothing is spawned for other players, and the crowd is removed when the run ends.

## Settings screen

Every VRO setting has an in-game screen, grouped into tabs: GPU rendering, Chunks & terrain, Entities & particles, Interface & HUD, Vault Hunters, Mod compatibility, ImmediatelyFast, Updates and Diagnostics.

*   Open it from the Forge **Mods** list (**Config**), from Vault Hunters **Options > Vault > Optimization Mods** (`the_vault 3.22.2+`, with a colored `(Update)` / `(Critical Update)` indicator beside the button when an update is available), or with a key you choose in **Options > Controls** under "The Vault Render Optimization" (unbound by default).
*   Includes live search across all tabs, a clickable title-bar update badge linking to CurseForge, per-row reset buttons, and unsaved-change prompts on Cancel/Esc and GPU Benchmark.
*   Each setting has a short summary; click it to expand a plain-English explanation. Settings that need a restart are marked, and saving tells you which ones changed.
*   **Default** resets everything to the shipped settings; **Experimental** turns on the experimental settings that ship off (never the GPU switches), listing them first. Both ask before applying.
*   **Report a bug** (footer & Diagnostics tab) previews a GitHub issue with your versions, rendering mods and VRO status, with your user folder and player name removed. It can copy your newest crash report to the clipboard and open the issue page; nothing is uploaded.
*   Native Vault Hunters-styled UI that matches Vault Hunters' active GUI theme (`3.22+`) and keeps the same layout at every resolution and GUI scale — no Cloth Config required.

VRO can also check its update manifest in the background and show an update row on the main menu plus occasional CurseForge reminders in chat; see Update notices below.

## Vault Hunters improvements

*   Batches Vault Hunters HUD bar artwork, durability bars, opaque HUD item icons, and HUD text into isolated private draw buffers so the Vault HUD draws in a handful of batches instead of dozens of separate flushes per frame.
*   Caches unchanged per-tick Vault HUD data (bounty module lines, worn gear lists/durability/attributes, potion extra-charge scans, and styled HUD text widths) and caches God Altar NBT titles, Vault Altar slot arrays, and Vault Chest `BrightnessCombiner` instances (all live-configurable under the new **Vault Hunters** settings tab).
*   Caches repeated Vault gear, armor, tool-model, ability HUD, durability, and damage-number work.
*   Reduces repeated client render-event processing used by Vault lighting, biome colors, dimension effects, and end-of-level rendering.
*   Defers unused Vault Loot Beams tooltip work and clears retained data when a world unloads.
*   Reduces iSpawner display-item work without changing its animation or configured viewing distance.
*   Resolves the Vault map and Xaero's World Map `M`\-key conflict.
*   Isolates Vault elixir number rendering so it cannot corrupt later particle colors.

Vault `22.0.0-remastered.7209+`, `3.22.0.7210+`, `22.0.1-remastered.7237+`, and `3.22.2+` / `22.0.2+` now include several of these fixes themselves (the ability list, tool model, armor texture, render-event caches, and empty-`ItemStack` entity-reference cleanup, plus iSpawner culling on `7209`–`7249` / `3.22.0`–`3.22.1`). VRO checks `the_vault`'s Forge mod version metadata at startup to leave those fixes to Vault on matching builds and keep them active on older builds.

## Create, Flywheel, and shader improvements

*   Divides large Create contraptions into render sections so off-screen pieces can be skipped without lowering model detail.
*   Skips off-screen contraption actors and special block entities when it is safe to do so.
*   Keeps Flywheel GPU instancing available with supported Oculus shader stacks, avoiding the severe fallback-renderer slowdown seen around large moving contraptions.
*   Works with supported Rubidium and Embeddium configurations.
*   Allows shader packs to provide dedicated Flywheel scene and shadow programs. When they are unavailable or fail to compile, VRO automatically retries its generated compatibility path and then falls back safely.
*   Turns on Flywheel's instancing renderer for the current session when a pack ships it disabled, without changing Flywheel's own config file, while keeping its hardware and shader failure safeguards.
*   Keeps Flywheel model formats synchronized across Oculus startup and resource-reload pipeline transitions.
*   **GPU VRAM leak and NVIDIA stall fixes:** deletes Flywheel instance worlds, contraption worlds, `ModelPool` VBOs, and `ArrayModelRenderer` VAOs on world unload, reload, or contraption removal, and switches animated Flywheel instance buffers to non-stalling `DYNAMIC_DRAW` orphan-rewrites (`GL_MAP_INVALIDATE_BUFFER_BIT`) to eliminate NVIDIA WDDM `glMapBufferRange` stalls and shared GPU memory buildup.

Use `/vro create status` to see the active Flywheel backend, shader path, and contraption-culling activity. Shader compatibility can be changed immediately with `/vro create shader_compat on|off|status`.

## General performance and memory

*   **Embeddium terrain draw-batch cache:** caches each render region's `MultiDrawBatch` per pass (main and shadow) behind an exact camera validity box with automatic invalidation — bit-for-bit identical terrain drawing with less CPU overhead per frame.
*   **Oculus shadow-pass chunk graph cache:** swaps `lastFogDistance` properly between main and shadow passes and reuses the shadow-pass chunk graph while the camera is stationary and no chunks change, refreshing immediately on camera movement, rotation, edits, or `/time` jumps (and periodically to track sun motion).
*   **Distant Horizons unload cleanup (optional):** when Distant Horizons is installed, closes DH generic render box groups (clouds/beacons) on client level unload and drains DH's render-thread buffer-deletion queue promptly across Vault and dimension transitions. Also includes an opt-in `glBufferData` upload workaround for NVIDIA WDDM drivers.
*   **Zero-allocation entity & block-entity fast paths:** caches Forge's default `BlockEntity.getRenderBoundingBox()` per `(BlockState, Level)` and replaces vanilla's per-entity `Stream` allocation in `Entity.hasIndirectPassenger` with a direct loop.
*   Reduces client collision work around dense mob farms and rapid kill systems.
*   Builds ordinary particle billboards from the camera basis, reuses Rubidium/Embeddium packed output, shares same-tick light results, and skips empty particle, toast, tutorial, debug, and renderer setup work without hiding visible effects.
*   Makes particle-heavy moments such as Vault Hunters Nova bursts cheaper: collisions read each block once per tick instead of once per particle, dead particles are removed in one pass, particles share one random generator, and particle providers are looked up once. Every particle is kept.
*   Includes a built-in copy of ImmediatelyFast for HUD, ItemBorders, text, map and buffer-upload batching (preserving `GL_STATIC_DRAW` buffers). It switches itself off when the standalone ImmediatelyFast mod is installed.
*   With Farsight installed, releases client chunks the server has already unloaded once they are far outside your view, so memory no longer grows for the whole session.
*   Adapts eleven later ModernFix render/model improvements for chunk meshing, model caches, profile textures, texture stitching, and Forge/CTM concurrency.
*   Carries eight guarded Embeddium/Rubidium corrections for chunk rebuilds, bounded native buffers, arena growth, custom block faces, fluid lighting, shader color, vertex writers, and optional CodeChickenLib rendering.
*   Uses angle-based chunk section visibility path occlusion on Embeddium 0.3.18/0.3.19 (skipping spectator mode and Oculus shadow passes) to cut unreachable terrain sections without visual change.
*   Uses renderer-native asynchronous chunk scheduling by default to reduce blocking rebuild stalls without changing another mod's settings.
*   Avoids copying and uploading unchanged terrain vertices during supported Embeddium transparency re-sorts.
*   Paces already-built Embeddium terrain work under measured load while leaving initial and cached-terrain loading on the renderer's native path.
*   Makes Sophisticated Storage barrel displays cheaper by culling hidden or covered front faces (including fill bars, while skipping virtual/contraption worlds), caching quantity labels, emitting fill bars without temporary vertex objects, and avoiding chunk rebuilds for count/fill-only updates. Tier badges are unchanged.
*   Compacts baked-model and block-state data beyond the reductions already present in FerriteCore 4.2.2.
*   Adds separate vertical and horizontal terrain-section culling. Vertical culling is enabled by default; horizontal culling is optional.
*   Skips inaudible out-of-range sounds and saturated OpenAL static-channel setup, and reuses per-frame sky angle queries.
*   Cleans up retained Create Addition, Powah, Vault Loot Beams, and empty-item references during long sessions and world changes.

## Renderer ownership and safe fallback

VRO applies each backport only when its exact supported target is present and no validated owner is already handling that path. It yields to genuinely active ModernFix features, recognizes Embeddium's same-JAR Rubidium compatibility identity, and blocks unknown or ambiguous renderer layouts instead of guessing.

The supported renderer-transfer baselines are Embeddium `0.3.18+mc1.18.2` and `0.3.19+mc1.18.2`, plus Rubidium `0.5.6`. Compare Mode yields performance-sensitive work while narrow correctness guards remain active. Use `/vro backports` for ModernFix ownership details; renderer-transfer decisions are also reported in the startup log.

## Stability fixes

VRO includes client-side guards for several known stale-state crashes, including Powah cable replacement, Vault Integrations altar conduits, and Xaero's World Map cache writes. It also prevents The Vault's native grayscale shader from uploading startup values without its OpenGL program bound. These fixes do not change server behavior.

## Update notices

VRO checks its repository-owned update manifest in the background and never downloads or installs files. When an allowed release is available, it can show a small coordinated main-menu row and an occasional in-world reminder linking to this official CurseForge page.

Update checks are enabled by default (with bounded automatic retries on failed fetches), while displayed update types default to critical-only. Use `/vro updates all` to include normal release notices or `/vro updates off` to disable VRO's menu and chat notices immediately. Short timeouts, response limits, and fail-closed parsing keep network or manifest problems nonfatal. Rejoining, changing dimensions, or transferring servers does not repeat a reminder during the same Minecraft launch.

## Compatibility

*   **Minecraft:** 1.18.2
*   **Forge:** 40.3.11 or newer in the Forge 40.x line
*   **Environment:** Client only
*   **Vault Hunters:** Official Third Edition, Remastered, Wolds Vaults, and selected custom 1.18.2 baselines
*   **Create shader path:** Create 0.5.1.i, Flywheel 0.6.11, Oculus 1.6.x, and supported Rubidium or Embeddium releases
*   **Renderer-transfer baselines:** Embeddium 0.3.18/0.3.19 and Rubidium 0.5.6
*   **Sophisticated Storage display path:** Sophisticated Storage 1.18.2-0.9.8.915 with Sophisticated Core 1.18.2-0.6.4.604
*   **Oculus:** 1.6.4 and the 1.6.5, 1.6.7, 1.6.8, 1.6.9, and 1.6.10 dh-compat builds
*   **Distant Horizons:** 3.3.5 (optional unload cleanup integration)
*   **Settings screen:** Built-in native Vault Hunters-styled UI (no Cloth Config required; integrates with Vault Hunters Options on `the_vault 3.22.2+`)

Optional integrations load only when their target mod is present. VRO yields overlapping work when Entity Collision FPS Fix, BadOptimizations, Particle Core, Flerovium, or Better Fps - Render Distance is installed.

## Installation

1.  Stop Minecraft.
2.  Remove or disable older VRO jars.
3.  Download the latest release and place its VRO jar in the instance's `mods` folder.
4.  Keep only one active VRO jar.

No server installation, world migration, cache deletion, or settings reset is required.

## In-game controls

| Command                                 |Purpose                                                        |
| --------------------------------------- |-------------------------------------------------------------- |
| Settings key (set in Controls)          |Open the VRO settings screen.                                  |
| <code>/vro</code>                       |Show the current Compare Mode state.                           |
| <code>/vro gpuentity status|stats|verify on|off</code> |Show GPU rendering status and counters, or compare GPU output with vanilla. |
| <code>/vro benchmark gpu start|cancel|status|result</code> |Run the GPU benchmark from chat (the GPU rendering tab has a button for it). |
| <code>/vro feature list</code>          |List the GPU feature switches (`/vro feature <name> on|off`).  |
| <code>/vro compare on|off|status</code> |Compare VRO optimizations without restarting Minecraft.        |
| <code>/vro updates on|off|status|critical|all</code> |Control update checks and choose critical-only or all notices. |
| <code>/vro backports</code>             |Show the startup owner and reason for each ModernFix-derived backport. |
| <code>/vro particles</code>             |Control hot billboard ownership, shared light caching, and particle diagnostics. |
| <code>/vro chunks status</code>         |Show chunk deferral, sorting, adaptive pacing, and observed renderer state. |
| <code>/vro chunks defer on|off</code>   |Control renderer-native asynchronous chunk updates immediately. |
| <code>/vro chunks sorting on|off|status</code> |Control supported Embeddium index-only transparency sorting. |
| <code>/vro chunks budget on|off|status</code> |Control supported Embeddium adaptive chunk pacing and diagnostics. |
| <code>/vro storage on|off|status</code> |Control Sophisticated Storage display paths and diagnostics. |
| <code>/vro culling</code>               |View or change vertical and horizontal terrain culling.        |
| <code>/vro create status</code>         |Show Create, Flywheel, shader-path, and culling status.        |
| <code>/vro create shader_compat on|off|status</code> |Control Flywheel compatibility with Oculus shaders.            |

Crash guards, world cleanup, and map-key compatibility remain active in Compare Mode because they are correctness fixes rather than performance features.

## Source, support, and credits

*   [Source code](https://github.com/HoYin1600p/The-Vault-Render-Optimization)
*   [Issue tracker](https://github.com/HoYin1600p/The-Vault-Render-Optimization/issues)
*   [Installation and compatibility](https://github.com/HoYin1600p/The-Vault-Render-Optimization/blob/main/docs/INSTALLATION.md)
*   [Create shader compatibility](https://github.com/HoYin1600p/The-Vault-Render-Optimization/blob/main/docs/FLYWHEEL_SHADER_COMPAT.md)
*   [ModernFix backports](https://github.com/HoYin1600p/The-Vault-Render-Optimization/blob/main/docs/MODERNFIX_RENDER_BACKPORTS.md)
*   [Embeddium/Rubidium ownership transfers](https://github.com/HoYin1600p/The-Vault-Render-Optimization/blob/main/docs/EMBEDDIUM_OWNERSHIP_TRANSFER.md)
*   [Particle optimizations](https://github.com/HoYin1600p/The-Vault-Render-Optimization/blob/main/docs/PARTICLE_OPTIMIZATIONS.md)
*   [Chunk update deferral](https://github.com/HoYin1600p/The-Vault-Render-Optimization/blob/main/docs/CHUNK_UPDATE_DEFERRAL.md)
*   [Adaptive chunk budgets](https://github.com/HoYin1600p/The-Vault-Render-Optimization/blob/main/docs/ADAPTIVE_CHUNK_BUDGET.md)
*   [Sophisticated Storage rendering](https://github.com/HoYin1600p/The-Vault-Render-Optimization/blob/main/docs/SOPHISTICATED_STORAGE.md)
*   [Index-only transparency sorting](https://github.com/HoYin1600p/The-Vault-Render-Optimization/blob/main/docs/INDEX_ONLY_SORTING.md)
*   [Complete changelog](https://github.com/HoYin1600p/The-Vault-Render-Optimization/blob/main/CHANGELOG.md)
*   [Credits](https://github.com/HoYin1600p/The-Vault-Render-Optimization/blob/main/CREDITS.md)
*   [Third-party notices](https://github.com/HoYin1600p/The-Vault-Render-Optimization/blob/main/THIRD_PARTY_NOTICES.md)

VRO was developed by [HoYin1600p](https://github.com/HoYin1600p) and is licensed under GNU AGPL v3.0 or later. Complete adapted-source attribution and license notices are included in the public repository and release jar.

No third-party mod jar, Vault Hunters source, shader pack, or decompiled class is bundled. The built-in ImmediatelyFast copy is relocated, attributed source used under its license. Minecraft is a trademark of Microsoft. Vault Hunters belongs to its respective authors. This independent project is not affiliated with Mojang, Microsoft, Forge, Iskallia, or the credited projects.
