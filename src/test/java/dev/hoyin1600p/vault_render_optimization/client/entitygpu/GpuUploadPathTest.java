package dev.hoyin1600p.vault_render_optimization.client.entitygpu;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class GpuUploadPathTest {
    @AfterEach
    void resetFlag() {
        GpuUploadPath.uploadArmed = false;
    }

    @Test
    void offThreadArmUploadDoesNotDisarmRenderThreadUpload() {
        GpuUploadPath.uploadArmed = false;

        // Worker thread call leaves flag false.
        GpuUploadPath.armUpload(false);
        assertFalse(GpuUploadPath.uploadArmed);

        // Render thread arms the upload.
        GpuUploadPath.armUpload(true);
        assertTrue(GpuUploadPath.uploadArmed);

        // Concurrent worker thread call must not overwrite render thread's armed flag.
        GpuUploadPath.armUpload(false);
        assertTrue(GpuUploadPath.uploadArmed);
    }
}
