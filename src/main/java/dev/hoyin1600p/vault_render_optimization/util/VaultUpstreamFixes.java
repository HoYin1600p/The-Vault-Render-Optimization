package dev.hoyin1600p.vault_render_optimization.util;

import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiPredicate;

/**
 * VRO fixes that Vault now ships itself. Each mixin steps aside based on {@code the_vault}'s Forge
 * mod version ({@code 1.18.2-22.0.x-remastered.<build>} or {@code 1.18.2-3.22.x.<build>}), never
 * by scanning Vault {@code .class} files, so older Vault builds keep VRO's fix.
 */
public final class VaultUpstreamFixes {
    public static final Map<String, BiPredicate<VaultVersion, Boolean>> FIXES = Map.of(
            // Vault 22.0.0-remastered+ / 3.22.0+: listeners cached in firing order.
            "VaultEventMixin", (v, bblib) -> v.hasCachedEventListeners(),
            // Vault 22.0.0-remastered.7209+ / 3.22.0+ / bblib-backed 3.21.77+: learned-ability cache.
            "ClientAbilityDataMixin", VaultVersion::hasCachedLearnedAbilities,
            // Vault 22.0.0-remastered.7209+ / 3.22.0+: tool model locations built once via GearDataCache.
            "ToolItemRendererMixin", (v, bblib) -> v.hasRenderCaches7209(),
            // Vault 22.0.0-remastered.7209+ / 3.22.0+: armour texture cached on the render path.
            "VaultArmorItemMixin", (v, bblib) -> v.hasRenderCaches7209(),
            // Vault 22.0.0-remastered.7209+ / 3.22.0+: one armour layer factory per model.
            "VaultArmorRenderPropertiesMixin", (v, bblib) -> v.hasRenderCaches7209(),
            // Vault 7209 through 22.0.1 / 3.22.1: Vault's MixinSpawnerBlockRenderer culls spawners
            // (removed in 22.0.2 / 3.22.2 when Vault replaced iSpawner with native Vault spawners).
            "ISpawnerRendererMixin", (v, bblib) -> v.hasISpawnerRendererCull(),
            // Vault 22.0.1-remastered.7237+ / 3.22.1.7237+ (3.22.2+): MixinItemStack guards empty stacks.
            "EmptyItemStackEntityReferenceMixin", (v, bblib) -> v.hasEmptyItemStackEntityFix()
    );

    public static final Set<String> TRACKED_MIXINS = Collections.unmodifiableSet(FIXES.keySet());

    private VaultUpstreamFixes() {
    }

    /** Whether Vault at {@code rawVaultVersion} already ships the fix for {@code mixinSimpleName}. */
    public static boolean absorbed(String mixinSimpleName, String rawVaultVersion) {
        return absorbed(mixinSimpleName, rawVaultVersion, false);
    }

    /** Whether Vault at {@code rawVaultVersion} already ships the fix for {@code mixinSimpleName}. */
    public static boolean absorbed(String mixinSimpleName, String rawVaultVersion, boolean hasBblibDependency) {
        return VaultVersion.parse(rawVaultVersion)
                .map(version -> absorbed(mixinSimpleName, version, hasBblibDependency))
                .orElse(false);
    }

    /** Whether {@code version} already ships the fix for {@code mixinSimpleName}. */
    public static boolean absorbed(String mixinSimpleName, VaultVersion version, boolean hasBblibDependency) {
        if (mixinSimpleName == null || version == null) {
            return false;
        }
        BiPredicate<VaultVersion, Boolean> predicate = FIXES.get(mixinSimpleName);
        return predicate != null && predicate.test(version, hasBblibDependency);
    }

    /** Returns every VRO mixin simple name whose fix is already shipped by {@code rawVaultVersion}. */
    public static Set<String> absorbedFixes(String rawVaultVersion) {
        return absorbedFixes(rawVaultVersion, false);
    }

    /** Returns every VRO mixin simple name whose fix is already shipped by {@code rawVaultVersion}. */
    public static Set<String> absorbedFixes(String rawVaultVersion, boolean hasBblibDependency) {
        Optional<VaultVersion> parsed = VaultVersion.parse(rawVaultVersion);
        if (parsed.isEmpty()) {
            return Set.of();
        }
        return absorbedFixes(parsed.get(), hasBblibDependency);
    }

    /** Returns every VRO mixin simple name whose fix is already shipped by {@code version}, sorted. */
    public static Set<String> absorbedFixes(VaultVersion version, boolean hasBblibDependency) {
        if (version == null) {
            return Set.of();
        }
        Set<String> absorbed = new TreeSet<>();
        for (Map.Entry<String, BiPredicate<VaultVersion, Boolean>> entry : FIXES.entrySet()) {
            if (entry.getValue().test(version, hasBblibDependency)) {
                absorbed.add(entry.getKey());
            }
        }
        return Collections.unmodifiableSet(absorbed);
    }
}
