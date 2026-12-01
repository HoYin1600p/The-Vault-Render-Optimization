package dev.hoyin1600p.vault_render_optimization.config.spec;

import dev.hoyin1600p.vault_render_optimization.util.ConfigKeys;
import dev.hoyin1600p.vault_render_optimization.util.ConfigSections;
import net.minecraftforge.common.ForgeConfigSpec;

/** Defines Vault Hunters-specific rendering and HUD optimizations. Called once, in order, by {@code ClientOptimizationConfig}. */
public final class VaultHuntersSpec {
    public final ForgeConfigSpec.BooleanValue vaultHudBatching;
    public final ForgeConfigSpec.BooleanValue vaultHudDataCaches;
    public final ForgeConfigSpec.BooleanValue vaultBlockEntityCaches;

    public VaultHuntersSpec(ForgeConfigSpec.Builder builder) {
        builder.push(ConfigSections.VAULT_HUNTERS);
        this.vaultHudBatching = builder.comment(
                "Batch Vault Hunters HUD bar artwork, durability bars, opaque HUD item icons, and HUD text",
                "into isolated private draw buffers so Vault HUD elements render in a handful of draw calls",
                "instead of dozens of separate flushes per frame. Also reuses a single scratch immediate buffer",
                "for plain HUD text calls. Applies live; Compare Mode disables it."
        ).define(ConfigKeys.VAULT_HUD_BATCHING, true);
        this.vaultHudDataCaches = builder.comment(
                "Cache unchanged Vault Hunters HUD data per game tick: bounty HUD lines, worn gear lists,",
                "potion charge lookups, and styled HUD text widths. Applies live; Compare Mode disables it."
        ).define(ConfigKeys.VAULT_HUD_DATA_CACHES, true);
        this.vaultBlockEntityCaches = builder.comment(
                "Reduce per-frame allocations in Vault Hunters block entity renderers: caches God Altar",
                "NBT titles for 20 ticks, reuses constant Vault Altar translation arrays and Complete labels,",
                "and reuses a single stateless BrightnessCombiner across Vault Chests. Applies live."
        ).define(ConfigKeys.VAULT_BLOCK_ENTITY_CACHES, true);
        builder.pop();
    }
}
