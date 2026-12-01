# The Vault Render Optimization 2.0.1

Small compatibility fix for custom Embeddium `0.3.19-git.5c02ff19+mc1.18.2`
builds; stock Embeddium `0.3.18` and earlier `0.3.19` builds continue to work
identically.

## Fixed

- **Embeddium `ChunkGraphInfo` angle-occlusion compatibility:** VRO now detects
  at startup which `ChunkGraphInfo.updateCullingState` overload reads
  `visibilityData` (`(Direction, short)` on stock Embeddium `0.3.18`/older
  `0.3.19`, or `(int, short)` on custom `0.3.19-git.5c02ff19+mc1.18.2`) and
  fails closed on unknown future Embeddium layouts instead of throwing a mixin
  injection error on world join.

VRO remains client-only: stop Minecraft, replace the old VRO jar with
`vault_render_optimization.2.0.1.jar`, and keep only one version in your `mods`
folder.

Full technical release details and version diff:
https://github.com/HoYin1600p/The-Vault-Render-Optimization/releases/tag/v2.0.1
