# The Vault Render Optimization 2.1.1

Critical hotfix for Minecraft 1.18.2 Forge (client-only) fixing an Embeddium chunk rendering crash on clients running LWJGL 3.2.3+ / 3.3.1+.

## Fixed

- **Embeddium chunk rendering crash on LWJGL 3.2.3+ / 3.3.1+:** Fixed `NoSuchMethodError: MemoryUtil.memFree(PointerBuffer)` inside `RegionDrawBatchCache` on Prism Launcher, macOS, ARM, and other setups using LWJGL 3.2.3 or newer, by freeing pointer buffers through `CustomBuffer.free()` (binary-compatible across LWJGL 3.2.1 through 3.4.x).

VRO remains client-only: stop Minecraft, replace `vault_render_optimization.2.1.0.jar` with `vault_render_optimization.2.1.1.jar`, and keep only one version in your `mods` folder.

Full technical release details and version diff:
https://github.com/HoYin1600p/The-Vault-Render-Optimization/releases/tag/v2.1.1
