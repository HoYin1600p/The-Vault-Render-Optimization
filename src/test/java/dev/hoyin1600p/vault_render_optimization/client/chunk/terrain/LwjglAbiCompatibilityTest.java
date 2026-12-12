package dev.hoyin1600p.vault_render_optimization.client.chunk.terrain;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Guards compiled VRO bytecode against LWJGL 3.2.2 vs 3.2.3+/3.3.x binary incompatibilities.
 *
 * <p>Forge 1.18.2 compiles against LWJGL 3.2.2, which exposes {@code MemoryUtil.memFree(PointerBuffer)}.
 * Starting in LWJGL 3.2.3 (including 3.3.1+ shipped by Prism/macOS/ARM overrides), that overload was
 * replaced by {@code MemoryUtil.memFree(CustomBuffer)}, causing {@link NoSuchMethodError} at runtime.
 * Calling {@code pointerBuffer.free()} (inherited from {@code CustomBuffer}) is binary-compatible
 * across all LWJGL 3.2.x–3.4.x releases.</p>
 */
final class LwjglAbiCompatibilityTest {
    private static final String MEMORY_UTIL_OWNER = "org/lwjgl/system/MemoryUtil";
    private static final String FORBIDDEN_METHOD = "memFree";
    private static final String FORBIDDEN_DESC = "(Lorg/lwjgl/PointerBuffer;)V";
    private static final String EXPECTED_CLASS =
            "dev/hoyin1600p/vault_render_optimization/client/chunk/terrain/RegionDrawBatchCache$CompactIndexBatch";

    @Test
    void compiledClassesNeverInvokeRemovedPointerBufferMemFree() throws IOException, URISyntaxException {
        Path root = Path.of(RegionDrawBatchCache.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        List<String> violations = new ArrayList<>();
        boolean sawCompactIndexBatch = false;
        int scanned = 0;

        if (Files.isDirectory(root)) {
            try (Stream<Path> walk = Files.walk(root)) {
                List<Path> classFiles = walk
                        .filter(Files::isRegularFile)
                        .filter(p -> p.getFileName().toString().endsWith(".class"))
                        .toList();
                for (Path file : classFiles) {
                    String internalName = root.relativize(file).toString()
                            .replace('\\', '/')
                            .replaceAll("\\.class$", "");
                    if (internalName.equals(EXPECTED_CLASS)) {
                        sawCompactIndexBatch = true;
                    }
                    scanClass(internalName, Files.readAllBytes(file), violations);
                    scanned++;
                }
            }
        } else {
            try (JarFile jar = new JarFile(root.toFile())) {
                var entries = jar.entries();
                while (entries.hasMoreElements()) {
                    JarEntry entry = entries.nextElement();
                    if (entry.isDirectory() || !entry.getName().endsWith(".class")) {
                        continue;
                    }
                    String internalName = entry.getName().replaceAll("\\.class$", "");
                    if (internalName.equals(EXPECTED_CLASS)) {
                        sawCompactIndexBatch = true;
                    }
                    try (InputStream in = jar.getInputStream(entry)) {
                        scanClass(internalName, in.readAllBytes(), violations);
                    }
                    scanned++;
                }
            }
        }

        assertTrue(scanned > 50, "Expected to scan compiled VRO classes, but only scanned " + scanned);
        assertTrue(sawCompactIndexBatch, "Expected to scan " + EXPECTED_CLASS);
        assertTrue(
                violations.isEmpty(),
                () -> "Found LWJGL 3.2.3+ binary-incompatible calls:\n" + String.join("\n", violations)
        );
    }

    @Test
    void scannerDetectsRemovedPointerBufferMemFreeCall() {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "dev/hoyin1600p/SyntheticLwjglCaller",
                null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                "bad", "(Lorg/lwjgl/PointerBuffer;)V", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, MEMORY_UTIL_OWNER, FORBIDDEN_METHOD, FORBIDDEN_DESC, false);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();

        List<String> violations = new ArrayList<>();
        scanClass("dev/hoyin1600p/SyntheticLwjglCaller", cw.toByteArray(), violations);
        assertFalse(violations.isEmpty(), "Scanner must catch MemoryUtil.memFree(PointerBuffer)");
    }

    private static void scanClass(String className, byte[] bytecode, List<String> violations) {
        new ClassReader(bytecode).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(
                    int access,
                    String methodName,
                    String methodDesc,
                    String signature,
                    String[] exceptions
            ) {
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitMethodInsn(
                            int opcode,
                            String owner,
                            String name,
                            String descriptor,
                            boolean isInterface
                    ) {
                        if (MEMORY_UTIL_OWNER.equals(owner)
                                && FORBIDDEN_METHOD.equals(name)
                                && FORBIDDEN_DESC.equals(descriptor)) {
                            violations.add(className + "#" + methodName + methodDesc
                                    + " invokes " + owner + "." + name + descriptor);
                        }
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
    }
}
