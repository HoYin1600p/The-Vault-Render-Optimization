package dev.hoyin1600p.vault_render_optimization.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.hoyin1600p.vault_render_optimization.client.chunk.terrain.RegionDrawBatchCache;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Guards compiled VRO bytecode against LWJGL 3.2.2 vs 3.2.3+/3.3.x binary incompatibilities.
 *
 * <p>Forge 1.18.2 compiles against LWJGL 3.2.2, which exposes {@code MemoryUtil.memFree(PointerBuffer)}
 * and the {@code mem*GlobalRef} helpers. Starting in LWJGL 3.2.3 (including 3.3.1+ shipped by
 * Prism/macOS/ARM overrides), those signatures were removed or replaced (for example
 * {@code MemoryUtil.memFree(CustomBuffer)}), causing {@link NoSuchMethodError} at runtime.
 * This test checks both an explicit set of removed LWJGL 3.2.2 {@code MemoryUtil} members and
 * full member resolution of every {@code org/lwjgl/**} method and field reference across all
 * compiled VRO classes against LWJGL 3.3.1 jars.</p>
 */
final class LwjglAbiCompatibilityTest {
    private static final String LWJGL_PREFIX = "org/lwjgl/";
    private static final String MEMORY_UTIL_OWNER = "org/lwjgl/system/MemoryUtil";
    private static final String EXPECTED_CLASS =
            "dev/hoyin1600p/vault_render_optimization/client/chunk/terrain/RegionDrawBatchCache$CompactIndexBatch";
    private static final String COMPAT_JARS_PROPERTY = "vro.lwjgl.compatJars";

    /**
     * Public {@code org.lwjgl.system.MemoryUtil} members present in LWJGL 3.2.2 and removed by 3.3.1.
     */
    private static final Set<String> REMOVED_MEMORY_UTIL_METHODS = Set.of(
            "memFree(Lorg/lwjgl/PointerBuffer;)V",
            "memNewGlobalRef(Ljava/lang/Object;)J",
            "memDeleteGlobalRef(J)V",
            "memNewWeakGlobalRef(Ljava/lang/Object;)J",
            "memDeleteWeakGlobalRef(J)V"
    );

    @Test
    void compiledClassesResolveAllLwjglReferencesOnLwjgl331() throws IOException, URISyntaxException {
        LwjglIndex lwjgl331 = loadLwjglCompatIndex();
        Path root = Path.of(RegionDrawBatchCache.class.getProtectionDomain().getCodeSource().getLocation().toURI());

        List<String> violations = new ArrayList<>();
        boolean sawCompactIndexBatch = false;
        int scannedClasses = 0;
        int checkedLwjglRefs = 0;

        for (ClassBytes entry : readCompiledClasses(root)) {
            if (entry.internalName.equals(EXPECTED_CLASS)) {
                sawCompactIndexBatch = true;
            }
            checkedLwjglRefs += scanClass(entry.internalName, entry.bytes, lwjgl331, violations);
            scannedClasses++;
        }

        assertTrue(scannedClasses > 50, "Expected to scan compiled VRO classes, but only scanned " + scannedClasses);
        assertTrue(sawCompactIndexBatch, "Expected to scan " + EXPECTED_CLASS);
        assertTrue(checkedLwjglRefs > 20, "Expected to verify org/lwjgl references, but only saw " + checkedLwjglRefs);
        assertTrue(
                violations.isEmpty(),
                () -> "Found LWJGL 3.2.3+/3.3.1 binary-incompatible references:\n" + String.join("\n", violations)
        );
    }

    @Test
    void compactIndexBatchAllocatesResizesAndFreesCleanly() throws Exception {
        Class<?> batchClass = Class.forName(
                "dev.hoyin1600p.vault_render_optimization.client.chunk.terrain.RegionDrawBatchCache$CompactIndexBatch");
        Constructor<?> ctor = batchClass.getDeclaredConstructor();
        ctor.setAccessible(true);
        Method ensureCapacity = batchClass.getDeclaredMethod("ensureCapacity", int.class);
        ensureCapacity.setAccessible(true);
        Method delete = batchClass.getDeclaredMethod("delete");
        delete.setAccessible(true);

        Object batch = ctor.newInstance();
        try {
            ensureCapacity.invoke(batch, 16);
            ensureCapacity.invoke(batch, 128);
            ensureCapacity.invoke(batch, 8);
            delete.invoke(batch);
            delete.invoke(batch);
        } finally {
            delete.invoke(batch);
        }
    }

    @Test
    void scannerDetectsRemovedAndUnresolvedLwjglReferences() throws IOException {
        LwjglIndex lwjgl331 = loadLwjglCompatIndex();

        // 1. Removed MemoryUtil.memFree(PointerBuffer)
        byte[] badMemFree = buildSyntheticCaller(
                "dev/hoyin1600p/SyntheticMemFreeCaller",
                Opcodes.INVOKESTATIC, MEMORY_UTIL_OWNER, "memFree", "(Lorg/lwjgl/PointerBuffer;)V", false);
        List<String> memFreeViolations = new ArrayList<>();
        scanClass("dev/hoyin1600p/SyntheticMemFreeCaller", badMemFree, lwjgl331, memFreeViolations);
        assertFalse(memFreeViolations.isEmpty(), "Scanner must catch MemoryUtil.memFree(PointerBuffer)");

        // 2. Removed MemoryUtil.memNewGlobalRef(Object)
        byte[] badGlobalRef = buildSyntheticCaller(
                "dev/hoyin1600p/SyntheticGlobalRefCaller",
                Opcodes.INVOKESTATIC, MEMORY_UTIL_OWNER, "memNewGlobalRef", "(Ljava/lang/Object;)J", false);
        List<String> globalRefViolations = new ArrayList<>();
        scanClass("dev/hoyin1600p/SyntheticGlobalRefCaller", badGlobalRef, lwjgl331, globalRefViolations);
        assertFalse(globalRefViolations.isEmpty(), "Scanner must catch MemoryUtil.memNewGlobalRef(Object)");

        // 3. Unresolved method on another LWJGL class against LWJGL 3.3.1 index
        byte[] badGlCall = buildSyntheticCaller(
                "dev/hoyin1600p/SyntheticMissingGlCaller",
                Opcodes.INVOKESTATIC, "org/lwjgl/opengl/GL11", "glNonExistentRemovedCall", "()V", false);
        List<String> missingMethodViolations = new ArrayList<>();
        scanClass("dev/hoyin1600p/SyntheticMissingGlCaller", badGlCall, lwjgl331, missingMethodViolations);
        assertEquals(1, missingMethodViolations.size(), "Scanner must catch unresolved LWJGL 3.3.1 methods");

        // 4. Unresolved field on an LWJGL class against LWJGL 3.3.1 index
        ClassWriter fieldCw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        fieldCw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "dev/hoyin1600p/SyntheticMissingFieldCaller",
                null, "java/lang/Object", null);
        MethodVisitor mv = fieldCw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "badField", "()I", null, null);
        mv.visitCode();
        mv.visitFieldInsn(Opcodes.GETSTATIC, "org/lwjgl/opengl/GL11", "GL_NON_EXISTENT_REMOVED_CONST", "I");
        mv.visitInsn(Opcodes.IRETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        fieldCw.visitEnd();

        List<String> missingFieldViolations = new ArrayList<>();
        scanClass("dev/hoyin1600p/SyntheticMissingFieldCaller", fieldCw.toByteArray(), lwjgl331, missingFieldViolations);
        assertEquals(1, missingFieldViolations.size(), "Scanner must catch unresolved LWJGL 3.3.1 fields");
    }

    private static byte[] buildSyntheticCaller(
            String className,
            int opcode,
            String owner,
            String methodName,
            String descriptor,
            boolean isInterface
    ) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, className, null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "bad", "()V", null, null);
        mv.visitCode();
        mv.visitInsn(Opcodes.ACONST_NULL);
        mv.visitMethodInsn(opcode, owner, methodName, descriptor, isInterface);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    private static List<ClassBytes> readCompiledClasses(Path root) throws IOException {
        List<ClassBytes> result = new ArrayList<>();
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
                    result.add(new ClassBytes(internalName, Files.readAllBytes(file)));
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
                    try (InputStream in = jar.getInputStream(entry)) {
                        result.add(new ClassBytes(internalName, in.readAllBytes()));
                    }
                }
            }
        }
        return result;
    }

    private static LwjglIndex loadLwjglCompatIndex() throws IOException {
        String rawProp = System.getProperty(COMPAT_JARS_PROPERTY);
        assertNotNull(rawProp, "System property " + COMPAT_JARS_PROPERTY + " must be configured by Gradle");
        List<Path> jars = Arrays.stream(rawProp.split(java.util.regex.Pattern.quote(File.pathSeparator)))
                .filter(s -> !s.isBlank())
                .map(Path::of)
                .toList();
        assertFalse(jars.isEmpty(), "Expected LWJGL 3.3.1 jars in " + COMPAT_JARS_PROPERTY);

        Map<String, ClassInfo> classes = new HashMap<>();
        for (Path jarPath : jars) {
            assertTrue(Files.isRegularFile(jarPath), "Missing LWJGL compat jar: " + jarPath);
            try (JarFile jar = new JarFile(jarPath.toFile())) {
                var entries = jar.entries();
                while (entries.hasMoreElements()) {
                    JarEntry entry = entries.nextElement();
                    if (entry.isDirectory() || !entry.getName().endsWith(".class")) {
                        continue;
                    }
                    try (InputStream in = jar.getInputStream(entry)) {
                        ClassInfo info = parseClassInfo(in.readAllBytes());
                        if (info != null) {
                            classes.put(info.name, info);
                        }
                    }
                }
            }
        }

        LwjglIndex index = new LwjglIndex(classes);
        assertTrue(index.classes.containsKey(MEMORY_UTIL_OWNER), "LWJGL 3.3.1 index missing MemoryUtil");
        assertTrue(index.classes.containsKey("org/lwjgl/PointerBuffer"), "LWJGL 3.3.1 index missing PointerBuffer");
        assertTrue(index.classes.containsKey("org/lwjgl/system/CustomBuffer"), "LWJGL 3.3.1 index missing CustomBuffer");
        assertFalse(
                index.hasMethod(MEMORY_UTIL_OWNER, "memFree", "(Lorg/lwjgl/PointerBuffer;)V"),
                "Sanity check failed: LWJGL 3.3.1 must NOT declare MemoryUtil.memFree(PointerBuffer)");
        assertTrue(
                index.hasMethod("org/lwjgl/PointerBuffer", "free", "()V"),
                "Sanity check failed: LWJGL 3.3.1 PointerBuffer must inherit CustomBuffer.free()");
        return index;
    }

    private static ClassInfo parseClassInfo(byte[] bytecode) {
        final String[] holder = new String[2];
        final List<String> interfaces = new ArrayList<>();
        final Set<String> methods = new HashSet<>();
        final Set<String> fields = new HashSet<>();

        new ClassReader(bytecode).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public void visit(int version, int access, String name, String signature, String superName, String[] ifaces) {
                holder[0] = name;
                holder[1] = superName;
                if (ifaces != null) {
                    interfaces.addAll(Arrays.asList(ifaces));
                }
            }

            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                methods.add(name + descriptor);
                return null;
            }

            @Override
            public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                fields.add(name + ":" + descriptor);
                return null;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);

        if (holder[0] == null) {
            return null;
        }
        return new ClassInfo(holder[0], holder[1], interfaces, methods, fields);
    }

    private static int scanClass(
            String className,
            byte[] bytecode,
            LwjglIndex lwjgl331,
            List<String> violations
    ) {
        int[] refCount = {0};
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
                        if (!owner.startsWith(LWJGL_PREFIX)) {
                            return;
                        }
                        refCount[0]++;
                        if (MEMORY_UTIL_OWNER.equals(owner)
                                && REMOVED_MEMORY_UTIL_METHODS.contains(name + descriptor)) {
                            violations.add(className + "#" + methodName + methodDesc
                                    + " invokes removed LWJGL 3.2.2 method " + owner + "." + name + descriptor);
                            return;
                        }
                        if (lwjgl331 != null && !lwjgl331.hasMethod(owner, name, descriptor)) {
                            violations.add(className + "#" + methodName + methodDesc
                                    + " invokes unresolved LWJGL 3.3.1 method " + owner + "." + name + descriptor);
                        }
                    }

                    @Override
                    public void visitFieldInsn(int opcode, String owner, String name, String descriptor) {
                        if (!owner.startsWith(LWJGL_PREFIX)) {
                            return;
                        }
                        refCount[0]++;
                        if (lwjgl331 != null && !lwjgl331.hasField(owner, name, descriptor)) {
                            violations.add(className + "#" + methodName + methodDesc
                                    + " accesses unresolved LWJGL 3.3.1 field " + owner + "." + name + ":" + descriptor);
                        }
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return refCount[0];
    }

    private record ClassBytes(String internalName, byte[] bytes) {
    }

    private record ClassInfo(
            String name,
            String superName,
            List<String> interfaces,
            Set<String> methods,
            Set<String> fields
    ) {
    }

    private static final class LwjglIndex {
        private static final Set<String> OBJECT_METHODS = Set.of(
                "getClass()Ljava/lang/Class;",
                "hashCode()I",
                "equals(Ljava/lang/Object;)Z",
                "toString()Ljava/lang/String;",
                "notify()V",
                "notifyAll()V",
                "wait()V",
                "wait(J)V",
                "wait(JI)V"
        );

        private final Map<String, ClassInfo> classes;

        LwjglIndex(Map<String, ClassInfo> classes) {
            this.classes = classes;
        }

        boolean hasMethod(String owner, String name, String descriptor) {
            String key = name + descriptor;
            if (!classes.containsKey(owner)) {
                return false;
            }
            if (OBJECT_METHODS.contains(key)) {
                return true;
            }
            Deque<String> queue = new ArrayDeque<>();
            Set<String> visited = new HashSet<>();
            queue.add(owner);
            while (!queue.isEmpty()) {
                String current = queue.poll();
                if (!visited.add(current)) {
                    continue;
                }
                ClassInfo info = classes.get(current);
                if (info == null) {
                    continue;
                }
                if (info.methods.contains(key)) {
                    return true;
                }
                if (info.superName != null && !info.superName.equals("java/lang/Object")) {
                    queue.add(info.superName);
                }
                for (String iface : info.interfaces) {
                    queue.add(iface);
                }
            }
            return false;
        }

        boolean hasField(String owner, String name, String descriptor) {
            String key = name + ":" + descriptor;
            if (!classes.containsKey(owner)) {
                return false;
            }
            Deque<String> queue = new ArrayDeque<>();
            Set<String> visited = new HashSet<>();
            queue.add(owner);
            while (!queue.isEmpty()) {
                String current = queue.poll();
                if (!visited.add(current)) {
                    continue;
                }
                ClassInfo info = classes.get(current);
                if (info == null) {
                    continue;
                }
                if (info.fields.contains(key)) {
                    return true;
                }
                if (info.superName != null && !info.superName.equals("java/lang/Object")) {
                    queue.add(info.superName);
                }
                for (String iface : info.interfaces) {
                    queue.add(iface);
                }
            }
            return false;
        }
    }
}
