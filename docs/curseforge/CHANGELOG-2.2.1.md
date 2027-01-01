# The Vault Render Optimization 2.2.1

Critical hotfix for Minecraft 1.18.2 Forge (client-only) fixing an immediate Oculus 1.6.4 crash with Flywheel shader compatibility and shaderpacks like Complementary_meets_VH.zip (POTATO, LOW, MEDIUM, and HIGH profiles), plus exact Flywheel normal and inverse matrix uploads.

## Fixed

- **Oculus 1.6.4 `mat3` buffer overflow crash:** Prevented `ExtendedShader.apply()` from writing a 4x4 `Matrix4f` identity matrix into the 9-float `iris_NormalMat` buffer when GLSL optimizes out `iris_ModelViewMat` after Flywheel shader patching.
- **Exact Flywheel normal & inverse matrices:** Fixed Minecraft 1.18.2 `Matrix4f.invert()` scaling in `NormalMatrixCache`, added exact `InverseMatrix4fCache`, and re-uploaded `iris_ProjMatInverse` / `iris_ModelViewMatInverse` when forward uniforms are stripped.

VRO remains client-only: stop Minecraft, replace `vault_render_optimization.2.2.0.jar` with `vault_render_optimization.2.2.1.jar`, and keep only one version in your `mods` folder.

Full technical release details and version diff:
https://github.com/HoYin1600p/The-Vault-Render-Optimization/releases/tag/v2.2.1
