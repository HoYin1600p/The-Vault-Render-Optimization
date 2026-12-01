package dev.hoyin1600p.vault_render_optimization.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.InputStream;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

class ChunkGraphVisibilityTargetTest {
    private static final String OWNER =
            "me/jellysquid/mods/sodium/client/render/chunk/graph/ChunkGraphInfo";

    @Test
    void detectsStockDirectionOverload() {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, OWNER, null, "java/lang/Object", null);
        cw.visitField(Opcodes.ACC_PRIVATE, "visibilityData", "J", null, null).visitEnd();

        MethodVisitor mv = cw.visitMethod(
                Opcodes.ACC_PUBLIC, "updateCullingState", "(Lnet/minecraft/core/Direction;S)V", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitFieldInsn(Opcodes.GETFIELD, OWNER, "visibilityData", "J");
        mv.visitInsn(Opcodes.POP2);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(2, 3);
        mv.visitEnd();
        cw.visitEnd();

        assertEquals(ChunkGraphVisibilityTarget.Target.DIRECTION, ChunkGraphVisibilityTarget.detect(cw.toByteArray()));
    }

    @Test
    void detectsOrdinalOverloadWhenDirectionDelegates() {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, OWNER, null, "java/lang/Object", null);
        cw.visitField(Opcodes.ACC_PRIVATE, "visibilityData", "J", null, null).visitEnd();

        // Delegating (Direction, short) method with no visibilityData GETFIELD (matches 5c02ff19)
        MethodVisitor dir = cw.visitMethod(
                Opcodes.ACC_PUBLIC, "updateCullingState", "(Lnet/minecraft/core/Direction;S)V", null, null);
        dir.visitCode();
        dir.visitVarInsn(Opcodes.ALOAD, 0);
        dir.visitInsn(Opcodes.ICONST_0);
        dir.visitVarInsn(Opcodes.ILOAD, 2);
        dir.visitMethodInsn(Opcodes.INVOKEVIRTUAL, OWNER, "updateCullingState", "(IS)V", false);
        dir.visitInsn(Opcodes.RETURN);
        dir.visitMaxs(3, 3);
        dir.visitEnd();

        // Actual (int, short) method that reads visibilityData
        MethodVisitor ord = cw.visitMethod(
                Opcodes.ACC_PUBLIC, "updateCullingState", "(IS)V", null, null);
        ord.visitCode();
        ord.visitVarInsn(Opcodes.ALOAD, 0);
        ord.visitFieldInsn(Opcodes.GETFIELD, OWNER, "visibilityData", "J");
        ord.visitInsn(Opcodes.POP2);
        ord.visitInsn(Opcodes.RETURN);
        ord.visitMaxs(2, 3);
        ord.visitEnd();
        cw.visitEnd();

        assertEquals(ChunkGraphVisibilityTarget.Target.ORDINAL, ChunkGraphVisibilityTarget.detect(cw.toByteArray()));
    }

    @Test
    void failsClosedOnUnknownOrMalformedBytecode() {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, OWNER, null, "java/lang/Object", null);
        MethodVisitor mv = cw.visitMethod(
                Opcodes.ACC_PUBLIC, "updateCullingState", "(Lnet/minecraft/core/Direction;S)V", null, null);
        mv.visitCode();
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 3);
        mv.visitEnd();
        cw.visitEnd();

        assertEquals(ChunkGraphVisibilityTarget.Target.NONE, ChunkGraphVisibilityTarget.detect(cw.toByteArray()));
        assertEquals(ChunkGraphVisibilityTarget.Target.NONE, ChunkGraphVisibilityTarget.detect(null));
        assertEquals(ChunkGraphVisibilityTarget.Target.NONE, ChunkGraphVisibilityTarget.detect(new byte[0]));
        assertEquals(ChunkGraphVisibilityTarget.Target.NONE, ChunkGraphVisibilityTarget.detect(new byte[] {1, 2, 3}));
    }

    @Test
    void detectsStockCompileClasspathChunkGraphInfo() throws Exception {
        try (InputStream in = ChunkGraphVisibilityTargetTest.class.getClassLoader()
                .getResourceAsStream(ChunkGraphVisibilityTarget.CHUNK_GRAPH_INFO_CLASS)) {
            assertNotNull(in, "Compile-classpath Embeddium ChunkGraphInfo.class must exist");
            byte[] bytes = in.readAllBytes();
            assertEquals(ChunkGraphVisibilityTarget.Target.DIRECTION, ChunkGraphVisibilityTarget.detect(bytes));
        }
    }
}
