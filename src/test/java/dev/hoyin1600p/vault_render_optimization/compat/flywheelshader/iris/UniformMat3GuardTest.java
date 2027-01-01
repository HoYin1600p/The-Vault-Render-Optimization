package dev.hoyin1600p.vault_render_optimization.compat.flywheelshader.iris;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.shaders.Program;
import com.mojang.blaze3d.shaders.Shader;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.math.Matrix4f;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

class UniformMat3GuardTest {
    private static final String MIXIN_CLASS_RESOURCE =
            "dev/hoyin1600p/vault_render_optimization/compat/flywheelshader/mixin/iris/MixinUniformMat3Guard.class";

    private static final class RecordingShader implements Shader {
        int dirtyCalls;

        @Override
        public int getId() {
            return 0;
        }

        @Override
        public void markDirty() {
            dirtyCalls++;
        }

        @Override
        public Program getVertexProgram() {
            return null;
        }

        @Override
        public Program getFragmentProgram() {
            return null;
        }

        @Override
        public void attachToProgram() {
        }
    }

    private static Matrix4f identity4f() {
        Matrix4f matrix = new Matrix4f();
        matrix.setIdentity();
        return matrix;
    }

    private static Matrix4f distinct4f() {
        return new Matrix4f(new float[] {
                1.0f, 2.0f, 3.0f, 10.0f,
                4.0f, 5.0f, 6.0f, 11.0f,
                7.0f, 8.0f, 9.0f, 12.0f,
                13.0f, 14.0f, 15.0f, 16.0f
        });
    }

    private static float[] readBuffer(FloatBuffer buffer, int count) {
        float[] out = new float[count];
        for (int i = 0; i < count; i++) {
            out[i] = buffer.get(i);
        }
        return out;
    }

    @Test
    void rawMatrix4fStoreIntoMat3UniformOverflowsBuffer() {
        Matrix4f identity = identity4f();
        try (Uniform normalMat = new Uniform("iris_NormalMat", Uniform.UT_MAT3, 9, null)) {
            assertThrows(IndexOutOfBoundsException.class, () -> normalMat.set(identity));
        }
    }

    @Test
    void guardWritesLiteralIdentityMat3AndMarksDirty() {
        Matrix4f identity = identity4f();
        float[] expected = {1.0f, 0.0f, 0.0f, 0.0f, 1.0f, 0.0f, 0.0f, 0.0f, 1.0f};
        RecordingShader shader = new RecordingShader();

        try (Uniform normalMat = new Uniform("iris_NormalMat", Uniform.UT_MAT3, 9, shader)) {
            shader.dirtyCalls = 0;
            normalMat.getFloatBuffer().position(5);
            assertTrue(UniformMat3Guard.applyMat3Fallback(normalMat, identity));
            assertArrayEquals(expected, readBuffer(normalMat.getFloatBuffer(), 9));
            assertEquals(0, normalMat.getFloatBuffer().position());
            assertEquals(1, shader.dirtyCalls);
        }
    }

    @Test
    void guardWritesLiteralColumnMajorUpperLeftMat3() {
        Matrix4f nonIdentity = distinct4f();
        float[] expected = {1.0f, 4.0f, 7.0f, 2.0f, 5.0f, 8.0f, 3.0f, 6.0f, 9.0f};
        RecordingShader shader = new RecordingShader();

        try (Uniform normalMat = new Uniform("iris_NormalMat", Uniform.UT_MAT3, 9, shader)) {
            shader.dirtyCalls = 0;
            assertTrue(UniformMat3Guard.applyMat3Fallback(normalMat, nonIdentity));
            assertArrayEquals(expected, readBuffer(normalMat.getFloatBuffer(), 9));
            assertEquals(0, normalMat.getFloatBuffer().position());
            assertEquals(1, shader.dirtyCalls);
        }
    }

    @Test
    void guardRejectsMat2Mat4UndersizedOversizedAndLimitedMat3() {
        Matrix4f nonIdentity = distinct4f();
        try (Uniform mat2 = new Uniform("test_Mat2", Uniform.UT_MAT2, 4, null);
             Uniform mat4 = new Uniform("iris_ModelViewMat", Uniform.UT_MAT4, 16, null);
             Uniform undersizedMat3 = new Uniform("bad_Mat3_8", Uniform.UT_MAT3, 8, null);
             Uniform oversizedMat3 = new Uniform("bad_Mat3_16", Uniform.UT_MAT3, 16, null);
             Uniform limitedMat3 = new Uniform("limited_Mat3", Uniform.UT_MAT3, 9, null)) {
            float[] limitedBefore = readBuffer(limitedMat3.getFloatBuffer(), 9);
            limitedMat3.getFloatBuffer().limit(8);
            float[] mat4Before = readBuffer(mat4.getFloatBuffer(), 16);
            float[] mat2Before = readBuffer(mat2.getFloatBuffer(), 4);
            float[] undersizedBefore = readBuffer(undersizedMat3.getFloatBuffer(), 8);
            float[] oversizedBefore = readBuffer(oversizedMat3.getFloatBuffer(), 16);

            assertFalse(UniformMat3Guard.applyMat3Fallback(mat2, nonIdentity));
            assertFalse(UniformMat3Guard.applyMat3Fallback(mat4, nonIdentity));
            assertFalse(UniformMat3Guard.applyMat3Fallback(undersizedMat3, nonIdentity));
            assertFalse(UniformMat3Guard.applyMat3Fallback(oversizedMat3, nonIdentity));
            assertFalse(UniformMat3Guard.applyMat3Fallback(limitedMat3, nonIdentity));

            limitedMat3.getFloatBuffer().limit(9);
            assertArrayEquals(mat2Before, readBuffer(mat2.getFloatBuffer(), 4));
            assertArrayEquals(mat4Before, readBuffer(mat4.getFloatBuffer(), 16));
            assertArrayEquals(undersizedBefore, readBuffer(undersizedMat3.getFloatBuffer(), 8));
            assertArrayEquals(oversizedBefore, readBuffer(oversizedMat3.getFloatBuffer(), 16));
            assertArrayEquals(limitedBefore, readBuffer(limitedMat3.getFloatBuffer(), 9));
        }
    }

    @Test
    void guardReturnsFalseForNullInputs() {
        Matrix4f identity = identity4f();
        try (Uniform normalMat = new Uniform("iris_NormalMat", Uniform.UT_MAT3, 9, null)) {
            assertFalse(UniformMat3Guard.applyMat3Fallback(null, identity));
            assertFalse(UniformMat3Guard.applyMat3Fallback(normalMat, null));
        }
    }

    @Test
    void mixinTargetsUniformSetMatrix4fAtHead() throws Exception {
        assertNotNull(Uniform.class.getDeclaredMethod("set", Matrix4f.class));

        ClassNode node = new ClassNode();
        try (InputStream in = UniformMat3GuardTest.class.getClassLoader().getResourceAsStream(MIXIN_CLASS_RESOURCE)) {
            assertNotNull(in, "Missing compiled class " + MIXIN_CLASS_RESOURCE);
            new ClassReader(in.readAllBytes()).accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_FRAMES);
        }

        AnnotationNode mixinAnn = findAnnotation(node.invisibleAnnotations, "Lorg/spongepowered/asm/mixin/Mixin;");
        assertNotNull(mixinAnn, "@Mixin annotation missing on MixinUniformMat3Guard");
        List<?> targets = valueAsList(mixinAnn, "value");
        assertTrue(targets.contains(Type.getType(Uniform.class)), "Expected @Mixin(Uniform.class), found " + targets);

        MethodNode handler = node.methods.stream()
                .filter(m -> "vroFlywheel$guardMat3FromMatrix4f".equals(m.name))
                .findFirst()
                .orElseThrow();
        assertEquals(
                "(Lcom/mojang/math/Matrix4f;Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V",
                handler.desc);
        AnnotationNode injectAnn = findAnnotation(
                handler.visibleAnnotations, "Lorg/spongepowered/asm/mixin/injection/Inject;");
        assertNotNull(injectAnn, "@Inject annotation missing on handler");
        assertTrue(valueAsList(injectAnn, "method").contains("set(Lcom/mojang/math/Matrix4f;)V"));
        assertEquals(Boolean.TRUE, valueOf(injectAnn, "cancellable"));
        List<?> atNodes = valueAsList(injectAnn, "at");
        assertEquals(1, atNodes.size());
        AnnotationNode atNode = (AnnotationNode) atNodes.get(0);
        assertEquals("HEAD", valueOf(atNode, "value"));
    }

    private static AnnotationNode findAnnotation(List<AnnotationNode> annotations, String desc) {
        if (annotations == null) {
            return null;
        }
        for (AnnotationNode ann : annotations) {
            if (desc.equals(ann.desc)) {
                return ann;
            }
        }
        return null;
    }

    private static Object valueOf(AnnotationNode ann, String key) {
        if (ann.values == null) {
            return null;
        }
        for (int i = 0; i + 1 < ann.values.size(); i += 2) {
            if (key.equals(ann.values.get(i))) {
                return ann.values.get(i + 1);
            }
        }
        return null;
    }

    private static List<?> valueAsList(AnnotationNode ann, String key) {
        Object value = valueOf(ann, key);
        if (value instanceof List<?> list) {
            return list;
        }
        return value != null ? List.of(value) : List.of();
    }
}
