package dev.hoyin1600p.vault_render_optimization.mixin;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.hoyin1600p.vault_render_optimization.client.hud.VaultInventoryHudHelperTarget;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class VaultRenderOptimizationMixinPluginVaultHudTest {
    private static final String TARGET = "iskallia.vault.client.render.hud.InventoryHudHelper";
    private static final String MIXIN_PKG = "dev.hoyin1600p.vault_render_optimization.mixin.vault.";
    private static final String NINE_ARG = MIXIN_PKG + VaultInventoryHudHelperTarget.NINE_ARG_MIXIN;
    private static final String TEN_ARG = MIXIN_PKG + VaultInventoryHudHelperTarget.TEN_ARG_MIXIN;

    @Test
    void nineArgTargetSelectsOnlyLegacyHudMixin() {
        VaultRenderOptimizationMixinPlugin plugin =
                VaultRenderOptimizationMixinPlugin.forVaultInventoryHudHelperTarget(
                        VaultInventoryHudHelperTarget.Target.NINE_ARG);

        assertTrue(plugin.shouldApplyMixin(TARGET, NINE_ARG));
        assertFalse(plugin.shouldApplyMixin(TARGET, TEN_ARG));
    }

    @Test
    void tenArgTargetSelectsOnlyTintHudMixin() {
        VaultRenderOptimizationMixinPlugin plugin =
                VaultRenderOptimizationMixinPlugin.forVaultInventoryHudHelperTarget(
                        VaultInventoryHudHelperTarget.Target.TEN_ARG);

        assertFalse(plugin.shouldApplyMixin(TARGET, NINE_ARG));
        assertTrue(plugin.shouldApplyMixin(TARGET, TEN_ARG));
    }

    @Test
    void noneTargetAndDefaultStateFailClosedForBothHudMixins() {
        for (VaultRenderOptimizationMixinPlugin plugin : new VaultRenderOptimizationMixinPlugin[] {
                new VaultRenderOptimizationMixinPlugin(),
                VaultRenderOptimizationMixinPlugin.forVaultInventoryHudHelperTarget(
                        VaultInventoryHudHelperTarget.Target.NONE),
                VaultRenderOptimizationMixinPlugin.forVaultInventoryHudHelperTarget(null)
        }) {
            assertFalse(plugin.shouldApplyMixin(TARGET, NINE_ARG));
            assertFalse(plugin.shouldApplyMixin(TARGET, TEN_ARG));
        }
    }

    @Test
    void mixinConfigRegistersBothVaultInventoryHudHelperMixins() throws Exception {
        String mixinJson = Files.readString(Path.of("src/main/resources/mixins.vault_render_optimization.json"));
        assertTrue(mixinJson.contains("\"vault." + VaultInventoryHudHelperTarget.NINE_ARG_MIXIN + "\""));
        assertTrue(mixinJson.contains("\"vault." + VaultInventoryHudHelperTarget.TEN_ARG_MIXIN + "\""));
    }

    @Test
    void mixinConfigRegistersVaultHudFlushMixins() throws Exception {
        String mixinJson = Files.readString(Path.of("src/main/resources/mixins.vault_render_optimization.json"));
        assertTrue(mixinJson.contains("\"vault.VaultHudGuiFlushMixin\""));
        assertTrue(mixinJson.contains("\"vault.VaultHudScissorFlushMixin\""));
        assertTrue(mixinJson.contains("\"vault.VaultHudScreenDrawFlushMixin\""));
    }
}
