# The Vault Render Optimization 2.2.0

Critical update for Minecraft 1.18.2 Forge (client-only) fixing invisible terrain faces during Embeddium region batch resizing, Vault HUD overlay ordering and dynamic Vault Potion rendering, static VBO native memory leaks, vanilla/Forge unload crashes, player mob pushback, and Create/Flywheel/Oculus stability issues.

## Fixed

- **Terrain draw-batch cache invisible faces:** Fixes brief disappearing block faces around the player during Embeddium region draw-batch resizing and eviction.
- **Vault HUD overlay ordering & Vault Potion rendering:** Flushes pending Vault HUD batches cleanly across GUI, scissor, and screen-draw boundaries while preserving OpenGL state, clears HUD caches on world unload, and bypasses item batching for `the_vault:vault_potion` so dynamic fill levels render properly.
- **Static VBO & GPU rendering hardening:** Fixes native memory leaks in static armor/GeckoLib VBO caches and hardens GPU entity/block upload and audit paths.
- **Vanilla/Forge unload, collision & mod-compatibility fixes:** Hardens world-unload cleanup, client mob pushback handling, Create contraption rendering and bounds invalidation, Flywheel GPU instancer buffers, Oculus/Iris shader compatibility, Distant Horizons unload cleanup, Farsight chunk bounds, particle collision caching, Sophisticated Storage barrels, Powah cable-net crash guards, sound engine optimizations, Xaero map cache write guards, and built-in ImmediatelyFast.

## Changed

- **Settings UI, GPU benchmark & diagnostics polish:** Adds save-failure error dialogs, a Cancel benchmark button, updated duration/result messages, improved bug-report scrubbing, and update-notice hardening.

VRO remains client-only: stop Minecraft, replace `vault_render_optimization.2.1.1.jar` with `vault_render_optimization.2.2.0.jar`, and keep only one version in your `mods` folder.

Full technical release details and version diff:
https://github.com/HoYin1600p/The-Vault-Render-Optimization/releases/tag/v2.2.0
