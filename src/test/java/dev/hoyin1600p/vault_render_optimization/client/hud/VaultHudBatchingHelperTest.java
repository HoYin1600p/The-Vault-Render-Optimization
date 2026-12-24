package dev.hoyin1600p.vault_render_optimization.client.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class VaultHudBatchingHelperTest {
    @AfterEach
    void tearDown() {
        VaultHudBatchingHelper.resetForTest();
        VaultHudCacheCleanup.clearRegistrationsForTest();
    }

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

    @Test
    void immediateDrawGuiItemMatchesOnlyVaultPotion() {
        assertTrue(VaultHudBatchingHelper.isImmediateDrawGuiItemId(new ResourceLocation("the_vault", "vault_potion")));
        assertFalse(VaultHudBatchingHelper.isImmediateDrawGuiItemId(null));
        assertFalse(VaultHudBatchingHelper.isImmediateDrawGuiItemId(new ResourceLocation("minecraft", "potion")));
        assertFalse(VaultHudBatchingHelper.isImmediateDrawGuiItemId(new ResourceLocation("the_vault", "bottle")));
        assertFalse(VaultHudBatchingHelper.isImmediateDrawGuiItemId(new ResourceLocation("the_vault", "vault_sword")));
    }

    @Test
    void abortFrameIsIdempotentAndResetsActiveAndFlags() {
        VaultHudBatchingHelper.activateForTest();
        VaultHudBatchingHelper.markItemBatched();
        assertTrue(VaultHudBatchingHelper.isActive());
        assertTrue(VaultHudBatchingHelper.isCurrentItemBatched());

        VaultHudBatchingHelper.abortFrame();
        assertFalse(VaultHudBatchingHelper.isActive());
        assertFalse(VaultHudBatchingHelper.isFlushing());
        assertFalse(VaultHudBatchingHelper.isCurrentItemBatchedRaw());

        VaultHudBatchingHelper.abortFrame();
        assertFalse(VaultHudBatchingHelper.isActive());
    }

    @Test
    void beginFrameAbortsStaleActiveStateEvenWhenSubsequentStartIsIneligible() {
        VaultHudBatchingHelper.activateForTest();
        VaultHudBatchingHelper.markItemBatched();
        assertTrue(VaultHudBatchingHelper.isActive());

        VaultHudBatchingHelper.beginFrame();
        assertFalse(VaultHudBatchingHelper.isActive());
        assertFalse(VaultHudBatchingHelper.isCurrentItemBatchedRaw());
        assertFalse(VaultHudBatchingHelper.isFlushing());
    }

    @Test
    void flushPendingNoOpsWhenInactiveOrEmpty() {
        VaultHudBatchingHelper.flushPending();
        assertFalse(VaultHudBatchingHelper.isActive());

        VaultHudBatchingHelper.activateForTest();
        VaultHudBatchingHelper.flushPending();
        assertTrue(VaultHudBatchingHelper.isActive());
        assertFalse(VaultHudBatchingHelper.isFlushing());
    }

    @Test
    void safeDiscardBuilderTerminatesActiveBuilderSoItCanBeReused() {
        assertNull(VaultHudBatchingHelper.safeDiscardBuilder(null));

        BufferBuilder builder = new BufferBuilder(256);
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        builder.vertex(0.0D, 0.0D, 0.0D).color(255, 255, 255, 255).endVertex();
        builder.vertex(1.0D, 0.0D, 0.0D).color(255, 255, 255, 255).endVertex();
        builder.vertex(1.0D, 1.0D, 0.0D).color(255, 255, 255, 255).endVertex();
        builder.vertex(0.0D, 1.0D, 0.0D).color(255, 255, 255, 255).endVertex();
        assertTrue(builder.building());

        BufferBuilder result = VaultHudBatchingHelper.safeDiscardBuilder(builder);
        assertNotNull(result);
        assertFalse(result.building());

        result.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        assertTrue(result.building());
        VaultHudBatchingHelper.safeDiscardBuilder(result);
        assertFalse(result.building());
    }

    @Test
    void vaultHudCacheCleanupAbortsFrameAndRunsAllClearersEvenWhenOneThrows() {
        AtomicInteger ran = new AtomicInteger();
        VaultHudBatchingHelper.activateForTest();
        VaultHudCacheCleanup.register(() -> {
            ran.incrementAndGet();
            throw new IllegalStateException("boom");
        });
        VaultHudCacheCleanup.register(ran::incrementAndGet);

        VaultHudCacheCleanup.onWorldUnload();

        assertFalse(VaultHudBatchingHelper.isActive());
        assertEquals(2, ran.get());
    }
}
