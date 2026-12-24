package dev.hoyin1600p.vault_render_optimization.compat.immediatelyfast;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

class VroImmediatelyFastConfigLoadTest {
    @Test
    void missingFileReturnsDefaultsAndRequestsWriteBack(@TempDir Path dir) {
        Path file = dir.resolve(VroImmediatelyFast.CONFIG_FILE);
        var result = VroImmediatelyFast.readConfigResult(file);
        assertTrue(result.writeBack());
        assertTrue(result.config().enabled);
    }

    @Test
    void validFileLoadsValuesAndAllowsWriteBack(@TempDir Path dir) throws IOException {
        Path file = dir.resolve(VroImmediatelyFast.CONFIG_FILE);
        Files.writeString(file, "{\"enabled\": false, \"hud_batching\": false}");
        var result = VroImmediatelyFast.readConfigResult(file);
        assertTrue(result.writeBack());
        assertFalse(result.config().enabled);
        assertFalse(result.config().hud_batching);
    }

    @Test
    void malformedJsonReturnsDefaultsWithoutOverwriting(@TempDir Path dir) throws IOException {
        Path file = dir.resolve(VroImmediatelyFast.CONFIG_FILE);
        Files.writeString(file, "{not valid json");
        var result = VroImmediatelyFast.readConfigResult(file);
        assertFalse(result.writeBack(), "Malformed config must never be overwritten with defaults");
        assertTrue(result.config().enabled);
    }

    @Test
    void emptyJsonReturnsDefaultsWithoutOverwriting(@TempDir Path dir) throws IOException {
        Path file = dir.resolve(VroImmediatelyFast.CONFIG_FILE);
        Files.writeString(file, "   ");
        var result = VroImmediatelyFast.readConfigResult(file);
        assertFalse(result.writeBack(), "Empty config must never be overwritten with defaults");
        assertTrue(result.config().enabled);
    }

    @Test
    void ownershipDecisionChecksCompareModeAndDoesNotReleaseFallbackBuffer() throws IOException {
        ClassNode ifNode = readClass("dev/hoyin1600p/vault_render_optimization/compat/immediatelyfast/VroImmediatelyFast");
        boolean checksCompareMode = false;
        for (var method : ifNode.methods) {
            if (method.name.equals("decide")) {
                for (var insn : method.instructions) {
                    if (insn instanceof MethodInsnNode call
                            && call.owner.endsWith("BootstrapRenderBackportConfig")
                            && call.name.equals("compareMode")) {
                        checksCompareMode = true;
                    }
                }
            }
        }
        assertTrue(checksCompareMode, "VroImmediatelyFast.decide must consult BootstrapRenderBackportConfig.compareMode()");

        ClassNode vcpNode = readClass("dev/hoyin1600p/vault_render_optimization/compat/immediatelyfast/injection/mixins/core/MixinVertexConsumerProvider");
        boolean releasesFallback = false;
        for (var method : vcpNode.methods) {
            for (var insn : method.instructions) {
                if (insn instanceof MethodInsnNode call && call.name.equals("release")) {
                    releasesFallback = true;
                }
            }
        }
        assertFalse(releasesFallback, "MixinVertexConsumerProvider must not release caller-owned fallback buffers");
    }

    private static ClassNode readClass(String internalName) throws IOException {
        ClassNode node = new ClassNode();
        try (InputStream stream = VroImmediatelyFastConfigLoadTest.class.getResourceAsStream("/" + internalName + ".class")) {
            assertNotNull(stream, "Missing class " + internalName);
            new ClassReader(stream).accept(node, 0);
        }
        return node;
    }
}
