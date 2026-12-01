package dev.hoyin1600p.vault_render_optimization.client.dh;

import dev.hoyin1600p.vault_render_optimization.config.ClientOptimizationConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DistantHorizonsUnloadCleanupTest {
    private enum FakeUploadMethod {
        AUTO,
        BUFFER_STORAGE,
        DATA,
        SUB_DATA
    }

    @AfterEach
    void tearDown() {
        ClientOptimizationConfig.distantHorizonsUnloadCleanup = true;
        ClientOptimizationConfig.distantHorizonsMutableBufferUpload = false;
        DistantHorizonsUnloadCleanup.resetForTest();
    }

    @Test
    void closeTailQueuesDrainOnlyWhenEnabled() {
        ClientOptimizationConfig.distantHorizonsUnloadCleanup = false;
        DistantHorizonsUnloadCleanup.onClientLevelModuleCloseTail();
        assertEquals(0, DistantHorizonsUnloadCleanup.pendingDrainTicksForTest());

        ClientOptimizationConfig.distantHorizonsUnloadCleanup = true;
        DistantHorizonsUnloadCleanup.onClientLevelModuleCloseTail();
        assertTrue(DistantHorizonsUnloadCleanup.pendingDrainTicksForTest() > 0);
    }

    @Test
    void mutableUploadOverrideOnlySwapsBufferStorageWhenEnabled() {
        ClientOptimizationConfig.distantHorizonsMutableBufferUpload = false;
        assertNull(DistantHorizonsUnloadCleanup.resolveMutableUploadMethodOverride(FakeUploadMethod.BUFFER_STORAGE));

        ClientOptimizationConfig.distantHorizonsMutableBufferUpload = true;
        assertEquals(FakeUploadMethod.DATA,
                DistantHorizonsUnloadCleanup.resolveMutableUploadMethodOverride(FakeUploadMethod.BUFFER_STORAGE));
        assertNull(DistantHorizonsUnloadCleanup.resolveMutableUploadMethodOverride(FakeUploadMethod.DATA));
        assertNull(DistantHorizonsUnloadCleanup.resolveMutableUploadMethodOverride(FakeUploadMethod.SUB_DATA));
        assertNull(DistantHorizonsUnloadCleanup.resolveMutableUploadMethodOverride(null));
    }
}
