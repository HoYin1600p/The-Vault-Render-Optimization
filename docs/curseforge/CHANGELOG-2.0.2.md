# The Vault Render Optimization 2.0.2

Small compatibility fix for Xaero's World Map `1.47.0`; older Xaero's World
Map builds such as `1.39.x` continue to work identically.

## Fixed

- **Xaero's World Map `1.47.0` startup crash:** Xaero's World Map `1.47.0`
  changed the signature of `LeveledRegion.saveCacheTextures`, which stopped
  VRO's stale map cache-write guard from applying and crashed the game on
  startup. VRO now detects at startup which signature the installed Xaero's
  World Map uses (`(File, int)` on older builds, `(File, boolean, int)` on
  `1.47.0`) and applies the matching guard, or skips the guard with a single
  log warning on an unknown future Xaero layout instead of crashing.

VRO remains client-only: stop Minecraft, replace the old VRO jar with
`vault_render_optimization.2.0.2.jar`, and keep only one version in your `mods`
folder.

Full technical release details and version diff:
https://github.com/HoYin1600p/The-Vault-Render-Optimization/releases/tag/v2.0.2
