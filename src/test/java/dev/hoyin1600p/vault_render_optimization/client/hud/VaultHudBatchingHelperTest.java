package dev.hoyin1600p.vault_render_optimization.client.hud;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class VaultHudBatchingHelperTest {
    @Test
    void whiteTintRgbAllowsOpaqueWhiteAndRejectsCustomRgbTints() {
        assertTrue(VaultHudBatchingHelper.isWhiteTintRgb(0xFFFFFF));
        assertTrue(VaultHudBatchingHelper.isWhiteTintRgb(0xFFFFFFFF));
        assertTrue(VaultHudBatchingHelper.isWhiteTintRgb(0x00FFFFFF));
        assertFalse(VaultHudBatchingHelper.isWhiteTintRgb(0x000000));
        assertFalse(VaultHudBatchingHelper.isWhiteTintRgb(0xFF0000));
        assertFalse(VaultHudBatchingHelper.isWhiteTintRgb(0xFEFFFF));
        assertFalse(VaultHudBatchingHelper.isWhiteTintRgb(0xFFFFFE));
    }
}
