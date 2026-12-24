package dev.hoyin1600p.vault_render_optimization.renderertransfer;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class RubidiumRenderSectionMixinTest {
    private static final Path SOURCE = Path.of(
            "src/main/java/dev/hoyin1600p/vault_render_optimization/mixin/backport/embeddium/chunk/RubidiumRenderSectionMixin.java"
    );

    @Test
    void rubidiumNeverSuppressesActiveBuildTaskWithNull() throws IOException {
        String source = Files.readString(SOURCE);
        int start = source.indexOf("public boolean vro$hasActiveBuildTask()");
        assertTrue(start >= 0);
        String body = source.substring(start, source.indexOf('}', start));
        assertTrue(body.contains("return false;"),
                "Rubidium 0.5.6 must not return true from vro$hasActiveBuildTask()");
        assertFalse(body.contains("ChunkRebuildDeduplicationPolicy.hasActiveTask"));
    }

    @Test
    void rubidiumRetainsPendingRebuildCoalescing() throws IOException {
        String source = Files.readString(SOURCE);
        assertTrue(source.contains("public boolean vro$hasEquivalentPendingRebuild(boolean important)"));
        assertTrue(source.contains("ChunkRebuildDeduplicationPolicy.hasEquivalentPending("));
    }
}
