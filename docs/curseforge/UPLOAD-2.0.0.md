# CurseForge upload sheet: The Vault Render Optimization 2.0.0

## Project metadata

| Field | Value |
| --- | --- |
| Project ID | `1637635` |
| Project slug | `vault-render-optimization` |
| Summary | `Client-side Vault Hunters performance & VRAM stability: Vault HUD batching, Embeddium/Oculus terrain & shadow caches, Flywheel/DH GPU leak fixes, opt-in GPU rendering with benchmark, and settings screen.` |
| Environment | Client only |
| Minecraft | `1.18.2` |
| Forge | `40.3.11+` in the Forge 40.x line |
| Java | 17 |

## File upload

| Field | Value |
| --- | --- |
| Upload file | `vault_render_optimization.2.0.0.jar` |
| Display name | `The Vault Render Optimization 2.0.0` |
| Release channel | Release |
| Changelog type | Markdown |
| Changelog | `CHANGELOG-2.0.0.md` |
| Manual release | No |
| Game-version IDs | `9008`, `7498`, `9638`, `8326` |

The compatibility IDs map to Minecraft 1.18.2, Forge, Client, and Java 17.
Confirm them with the authenticated catalog check at upload time.

## Dependencies

| Project | Relation |
| --- | --- |
| Cloth Config API (348521) | **Optional dependency** (only the settings screen needs it; also a project default relation) |

Cloth Config is `compileOnly` and is not bundled in the jar. Distant Horizons,
Sophisticated Storage, Sophisticated Core, Embeddium, Rubidium, Oculus,
ImmediatelyFast, ItemBorders, and the other integrations are optional runtime
integrations; they must not be bundled or marked as required dependencies.

## Integrity

```text
File: vault_render_optimization.2.0.0.jar
Size: 1345734 bytes
SHA-256: 549dfdc6b4b26fa0487b77d53e64a599c477de6e834bc564e1ef3731a4410094
Source state: v2.0.0 release commit and tag (reproducible build)
```

## Synchronized links

- GitHub Release:
  https://github.com/HoYin1600p/The-Vault-Render-Optimization/releases/tag/v2.0.0
- CurseForge project:
  https://www.curseforge.com/minecraft/mc-mods/vault-render-optimization
- Expected public file URL after upload:
  `https://www.curseforge.com/minecraft/mc-mods/vault-render-optimization/files/{fileId}`

## Update manifest plan

| Field | Value |
| --- | --- |
| Version | `2.0.0` |
| Critical | `true` |
| Message | `Flywheel leak` (published in `update.json` as `[CRITICAL] Flywheel leak`) |
| Production state | Activated in `update.json` on the `v2.0.0` release commit |

## Final safety checks

- Verify the exact release commit, tag, and jar metadata before pushing.
- Verify the GitHub Release asset and the CurseForge upload are the same jar.
- Confirm Cloth Config is listed as an Optional dependency and nothing is Required.
- Confirm the jar contains `LICENSE`, `CREDITS.md`, `THIRD_PARTY_NOTICES.md`,
  and all required upstream license texts, with no third-party mod classes.
- Synchronize CurseForge project description and summary with `DESCRIPTION.md`
  and `SUMMARY.txt` when publishing.
