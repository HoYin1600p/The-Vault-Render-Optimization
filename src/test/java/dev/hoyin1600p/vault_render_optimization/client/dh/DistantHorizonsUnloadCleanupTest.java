package dev.hoyin1600p.vault_render_optimization.client.dh;

import dev.hoyin1600p.vault_render_optimization.config.ClientOptimizationConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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

    private enum FakeContainerState {
        READY_TO_UPLOAD,
        UPDATING_DATA,
        RENDER
    }

    private static final class FakeContainer implements AutoCloseable {
        FakeContainerState state;
        int closeCount;

        FakeContainer(FakeContainerState state) {
            this.state = state;
        }

        public FakeContainerState getState() {
            return this.state;
        }

        @Override
        public void close() {
            this.closeCount++;
        }
    }

    private static final class FakeBoxGroup {
        FakeContainer vertexBufferContainer;
        FakeContainer altVertexBufferContainer;

        FakeBoxGroup(FakeContainer primary, FakeContainer alt) {
            this.vertexBufferContainer = primary;
            this.altVertexBufferContainer = alt;
        }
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

    @Test
    void closeDefersWhileAltContainerUpdatingAndNeverNullsFields() throws Exception {
        FakeContainer primary = new FakeContainer(FakeContainerState.RENDER);
        FakeContainer alt = new FakeContainer(FakeContainerState.UPDATING_DATA);
        FakeBoxGroup group = new FakeBoxGroup(primary, alt);

        Field primaryField = FakeBoxGroup.class.getDeclaredField("vertexBufferContainer");
        Field altField = FakeBoxGroup.class.getDeclaredField("altVertexBufferContainer");
        Method getStateMethod = FakeContainer.class.getMethod("getState");

        DistantHorizonsUnloadCleanup.closeOrDeferGroupsForTest(
                List.of(group), primaryField, altField, getStateMethod);

        // Fields stay non-null and nothing is closed while async prep is in progress.
        assertNotNull(group.vertexBufferContainer);
        assertNotNull(group.altVertexBufferContainer);
        assertEquals(0, primary.closeCount);
        assertEquals(0, alt.closeCount);
        assertEquals(1, DistantHorizonsUnloadCleanup.deferredGroupCountForTest());

        // Still deferred if async prep hasn't completed.
        DistantHorizonsUnloadCleanup.drainDeferredGroupsForTest(false);
        assertEquals(0, primary.closeCount);
        assertEquals(0, alt.closeCount);
        assertEquals(1, DistantHorizonsUnloadCleanup.deferredGroupCountForTest());

        // Once async prep completes, both containers close exactly once and fields remain non-null.
        alt.state = FakeContainerState.READY_TO_UPLOAD;
        DistantHorizonsUnloadCleanup.drainDeferredGroupsForTest(false);
        assertEquals(0, DistantHorizonsUnloadCleanup.deferredGroupCountForTest());
        assertEquals(1, primary.closeCount);
        assertEquals(1, alt.closeCount);
        assertNotNull(group.vertexBufferContainer);
        assertNotNull(group.altVertexBufferContainer);
    }
}
