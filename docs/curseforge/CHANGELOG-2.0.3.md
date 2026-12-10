# The Vault Render Optimization 2.0.3

Compatibility update for **Vault Hunters 3.22.2** (`3.22.2.7276`) and **Vault Hunters Remastered 4.0.2** (`22.0.2-remastered.7275`), while keeping full backward compatibility with older Vault Hunters builds.

## Fixed

- **Vault Hunters `3.22.2` / `Remastered 4.0.2` HUD item batching:** Vault Hunters `7271+` moved `InventoryHudHelper.renderScaledGuiItem` into a new 10-argument overload with an `int tintRgb` parameter, which bypassed VRO `2.0.2`'s HUD item batching. VRO now probes `InventoryHudHelper` bytecode at startup and selects the matching 9-argument (`3.22.0`–`3.22.1` / `22.0.0`–`22.0.1`) or 10-argument (`3.22.2` / `Remastered 4.0.2`) mixin automatically—passing custom non-white tints through Vault's native tinted render path and failing closed safely on unknown future layouts.

VRO remains client-only: stop Minecraft, replace the old VRO jar with `vault_render_optimization.2.0.3.jar`, and keep only one version in your `mods` folder.

Full technical release details and version diff:
https://github.com/HoYin1600p/The-Vault-Render-Optimization/releases/tag/v2.0.3
