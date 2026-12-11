# The Vault Render Optimization 2.1.0

Critical update for Minecraft 1.18.2 Forge (client-only) replacing Cloth Config with a built-in Vault Hunters-styled settings UI, adding native Vault Options integration with update badges, and switching Vault upstream fix detection to Forge mod-version metadata.

## Changed

- **Native Vault Hunters-styled settings UI (no Cloth Config required):** Built-in settings screen, dialogs, and bug-report preview that automatically follow Vault Hunters' live light/dark `GUI_STYLE` theme, with cross-tab live search, per-row reset, and unsaved-edit confirmation prompts (including Save & Run / Discard & Run before launching the GPU Benchmark).
- **Vault Options integration & update badges:** Accessible from Forge's **Mods > Config** button, **Options > Vault > Optimization Mods > Vault Render Optimization** (`the_vault 3.22.2+`) with a colored `(Update)` / `(Critical Update)` indicator beside the button, a clickable update badge in the settings title bar linking to CurseForge, and the **Open VRO settings** keybind.
- **Forge mod-version Vault detection:** Replaced `.class` bytecode scanning for Vault upstream fix detection with Forge mod-metadata version parsing across both `1.18.2-22.0.x-remastered.<build>` and `1.18.2-3.22.x.<build>` tracks (and legacy builds), handing `ISpawnerRendererMixin` back to VRO after `22.0.1-remastered.7249` / `3.22.1.7227` where Vault removed `MixinSpawnerBlockRenderer`.

VRO remains client-only: stop Minecraft, replace the old VRO jar with `vault_render_optimization.2.1.0.jar`, and keep only one version in your `mods` folder. Cloth Config is no longer required.

Full technical release details and version diff:
https://github.com/HoYin1600p/The-Vault-Render-Optimization/releases/tag/v2.1.0
