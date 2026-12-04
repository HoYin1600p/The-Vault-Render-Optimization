package dev.hoyin1600p.vault_render_optimization.mixin;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.hoyin1600p.vault_render_optimization.client.xaero.XaeroMapCacheWriteTarget;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class VaultRenderOptimizationMixinPluginXaeroTest {
    private static final String MIXIN_PKG = "dev.hoyin1600p.vault_render_optimization.mixin.";
    private static final String LEGACY_ACCESS = MIXIN_PKG + XaeroMapCacheWriteTarget.LEGACY_ACCESS_MIXIN;
    private static final String LEGACY_GUARD = MIXIN_PKG + XaeroMapCacheWriteTarget.LEGACY_GUARD_MIXIN;
    private static final String MODERN_ACCESS = MIXIN_PKG + XaeroMapCacheWriteTarget.MODERN_ACCESS_MIXIN;
    private static final String MODERN_GUARD = MIXIN_PKG + XaeroMapCacheWriteTarget.MODERN_GUARD_MIXIN;

    @Test
    void legacyTwoArgTargetSelectsOnlyLegacyPair() {
        VaultRenderOptimizationMixinPlugin plugin =
                new VaultRenderOptimizationMixinPlugin(XaeroMapCacheWriteTarget.Target.LEGACY_TWO_ARG);

        assertTrue(plugin.shouldApplyMixin("xaero.map.region.LeveledRegion", LEGACY_ACCESS));
        assertTrue(plugin.shouldApplyMixin("xaero.map.file.MapSaveLoad", LEGACY_GUARD));
        assertFalse(plugin.shouldApplyMixin("xaero.map.region.LeveledRegion", MODERN_ACCESS));
        assertFalse(plugin.shouldApplyMixin("xaero.map.file.MapSaveLoad", MODERN_GUARD));
    }

    @Test
    void modernThreeArgTargetSelectsOnlyModernPair() {
        VaultRenderOptimizationMixinPlugin plugin =
                new VaultRenderOptimizationMixinPlugin(XaeroMapCacheWriteTarget.Target.MODERN_THREE_ARG);

        assertFalse(plugin.shouldApplyMixin("xaero.map.region.LeveledRegion", LEGACY_ACCESS));
        assertFalse(plugin.shouldApplyMixin("xaero.map.file.MapSaveLoad", LEGACY_GUARD));
        assertTrue(plugin.shouldApplyMixin("xaero.map.region.LeveledRegion", MODERN_ACCESS));
        assertTrue(plugin.shouldApplyMixin("xaero.map.file.MapSaveLoad", MODERN_GUARD));
    }

    @Test
    void noneTargetAndDefaultStateFailClosedForAllXaeroGuardMixins() {
        for (VaultRenderOptimizationMixinPlugin plugin : new VaultRenderOptimizationMixinPlugin[] {
                new VaultRenderOptimizationMixinPlugin(),
                new VaultRenderOptimizationMixinPlugin(XaeroMapCacheWriteTarget.Target.NONE),
                new VaultRenderOptimizationMixinPlugin(null)
        }) {
            assertFalse(plugin.shouldApplyMixin("xaero.map.region.LeveledRegion", LEGACY_ACCESS));
            assertFalse(plugin.shouldApplyMixin("xaero.map.file.MapSaveLoad", LEGACY_GUARD));
            assertFalse(plugin.shouldApplyMixin("xaero.map.region.LeveledRegion", MODERN_ACCESS));
            assertFalse(plugin.shouldApplyMixin("xaero.map.file.MapSaveLoad", MODERN_GUARD));
        }
    }

    @Test
    void mixinConfigRegistersBothXaeroGuardPairs() throws Exception {
        String mixinJson = Files.readString(Path.of("src/main/resources/mixins.vault_render_optimization.json"));
        assertTrue(mixinJson.contains("\"" + XaeroMapCacheWriteTarget.LEGACY_ACCESS_MIXIN + "\""));
        assertTrue(mixinJson.contains("\"" + XaeroMapCacheWriteTarget.LEGACY_GUARD_MIXIN + "\""));
        assertTrue(mixinJson.contains("\"" + XaeroMapCacheWriteTarget.MODERN_ACCESS_MIXIN + "\""));
        assertTrue(mixinJson.contains("\"" + XaeroMapCacheWriteTarget.MODERN_GUARD_MIXIN + "\""));
    }
}
