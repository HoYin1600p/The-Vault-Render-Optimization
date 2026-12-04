package dev.hoyin1600p.vault_render_optimization.client.xaero;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

class XaeroMapCacheWriteTargetTest {
    private static final String LEVELED_REGION = "xaero/map/region/LeveledRegion";
    private static final String MAP_SAVE_LOAD = "xaero/map/file/MapSaveLoad";
    private static final String LEGACY_DESC = "(Ljava/io/File;I)Z";
    private static final String MODERN_DESC = "(Ljava/io/File;ZI)Z";
    private static final String FUTURE_FOUR_ARG_DESC = "(Ljava/io/File;ZII)Z";
    private static final String RUN_DESC = "(Ljava/lang/Object;Ljava/lang/Object;)V";

    @Test
    void detectsLegacyTwoArgLayout() {
        byte[] region = buildLeveledRegion(true, true, List.of(LEGACY_DESC));
        byte[] saveLoad = buildMapSaveLoad(false, List.of(LEGACY_DESC));

        assertEquals(XaeroMapCacheWriteTarget.Target.LEGACY_TWO_ARG,
                XaeroMapCacheWriteTarget.detect(region, saveLoad));
    }

    @Test
    void detectsModernThreeArgLayout() {
        byte[] region = buildLeveledRegion(true, true, List.of(MODERN_DESC));
        byte[] saveLoad = buildMapSaveLoad(false, List.of(MODERN_DESC));

        assertEquals(XaeroMapCacheWriteTarget.Target.MODERN_THREE_ARG,
                XaeroMapCacheWriteTarget.detect(region, saveLoad));
    }

    @Test
    void detectsModernLayoutWhenRegionDeclaresBothOverloadsAndRunCallsModern() {
        byte[] region = buildLeveledRegion(true, true, List.of(LEGACY_DESC, MODERN_DESC));
        byte[] saveLoad = buildMapSaveLoad(false, List.of(MODERN_DESC));

        assertEquals(XaeroMapCacheWriteTarget.Target.MODERN_THREE_ARG,
                XaeroMapCacheWriteTarget.detect(region, saveLoad));
    }

    @Test
    void failsClosedWhenRequiredRegionHelpersAreMissing() {
        byte[] saveLoad = buildMapSaveLoad(false, List.of(MODERN_DESC));

        byte[] missingPrepared = buildLeveledRegion(false, true, List.of(MODERN_DESC));
        byte[] missingDelete = buildLeveledRegion(true, false, List.of(MODERN_DESC));

        assertEquals(XaeroMapCacheWriteTarget.Target.NONE,
                XaeroMapCacheWriteTarget.detect(missingPrepared, saveLoad));
        assertEquals(XaeroMapCacheWriteTarget.Target.NONE,
                XaeroMapCacheWriteTarget.detect(missingDelete, saveLoad));
    }

    @Test
    void failsClosedWhenRegionAndCallerDescriptorsMismatch() {
        byte[] modernRegion = buildLeveledRegion(true, true, List.of(MODERN_DESC));
        byte[] legacyRegion = buildLeveledRegion(true, true, List.of(LEGACY_DESC));
        byte[] modernCaller = buildMapSaveLoad(false, List.of(MODERN_DESC));
        byte[] legacyCaller = buildMapSaveLoad(false, List.of(LEGACY_DESC));

        assertEquals(XaeroMapCacheWriteTarget.Target.NONE,
                XaeroMapCacheWriteTarget.detect(modernRegion, legacyCaller));
        assertEquals(XaeroMapCacheWriteTarget.Target.NONE,
                XaeroMapCacheWriteTarget.detect(legacyRegion, modernCaller));
    }

    @Test
    void failsClosedOnUnknownFutureDescriptor() {
        byte[] futureRegion = buildLeveledRegion(true, true, List.of(FUTURE_FOUR_ARG_DESC));
        byte[] futureCaller = buildMapSaveLoad(false, List.of(FUTURE_FOUR_ARG_DESC));

        assertEquals(XaeroMapCacheWriteTarget.Target.NONE,
                XaeroMapCacheWriteTarget.detect(futureRegion, futureCaller));
    }

    @Test
    void failsClosedWhenRunIsStaticAmbiguousOrDoesNotInvokeSave() {
        byte[] bothRegion = buildLeveledRegion(true, true, List.of(LEGACY_DESC, MODERN_DESC));

        byte[] ambiguousCaller = buildMapSaveLoad(false, List.of(LEGACY_DESC, MODERN_DESC));
        byte[] staticRunCaller = buildMapSaveLoad(true, List.of(MODERN_DESC));
        byte[] noCallCaller = buildMapSaveLoad(false, List.of());

        assertEquals(XaeroMapCacheWriteTarget.Target.NONE,
                XaeroMapCacheWriteTarget.detect(bothRegion, ambiguousCaller));
        assertEquals(XaeroMapCacheWriteTarget.Target.NONE,
                XaeroMapCacheWriteTarget.detect(bothRegion, staticRunCaller));
        assertEquals(XaeroMapCacheWriteTarget.Target.NONE,
                XaeroMapCacheWriteTarget.detect(bothRegion, noCallCaller));
    }

    @Test
    void failsClosedOnNullEmptyOrMalformedBytecode() {
        byte[] validRegion = buildLeveledRegion(true, true, List.of(MODERN_DESC));
        byte[] validCaller = buildMapSaveLoad(false, List.of(MODERN_DESC));

        assertEquals(XaeroMapCacheWriteTarget.Target.NONE, XaeroMapCacheWriteTarget.detect(null, validCaller));
        assertEquals(XaeroMapCacheWriteTarget.Target.NONE, XaeroMapCacheWriteTarget.detect(validRegion, null));
        assertEquals(XaeroMapCacheWriteTarget.Target.NONE, XaeroMapCacheWriteTarget.detect(new byte[0], validCaller));
        assertEquals(XaeroMapCacheWriteTarget.Target.NONE, XaeroMapCacheWriteTarget.detect(validRegion, new byte[0]));
        assertEquals(XaeroMapCacheWriteTarget.Target.NONE,
                XaeroMapCacheWriteTarget.detect(new byte[] {1, 2, 3}, validCaller));
        assertEquals(XaeroMapCacheWriteTarget.Target.NONE,
                XaeroMapCacheWriteTarget.detect(validRegion, new byte[] {1, 2, 3}));
    }

    private static byte[] buildLeveledRegion(
            boolean includePrepared,
            boolean includeDeleteBuffers,
            List<String> saveDescriptors
    ) {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, LEVELED_REGION, null, "java/lang/Object", null);

        if (includePrepared) {
            MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "isAllCachePrepared", "()Z", null, null);
            mv.visitCode();
            mv.visitInsn(Opcodes.ICONST_1);
            mv.visitInsn(Opcodes.IRETURN);
            mv.visitMaxs(1, 1);
            mv.visitEnd();
        }
        if (includeDeleteBuffers) {
            MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "deleteBuffers", "()V", null, null);
            mv.visitCode();
            mv.visitInsn(Opcodes.RETURN);
            mv.visitMaxs(0, 1);
            mv.visitEnd();
        }
        for (String desc : saveDescriptors) {
            MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "saveCacheTextures", desc, null, null);
            mv.visitCode();
            mv.visitInsn(Opcodes.ICONST_1);
            mv.visitInsn(Opcodes.IRETURN);
            mv.visitMaxs(1, 5);
            mv.visitEnd();
        }

        cw.visitEnd();
        return cw.toByteArray();
    }

    private static byte[] buildMapSaveLoad(boolean staticRun, List<String> invokedDescriptors) {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, MAP_SAVE_LOAD, null, "java/lang/Object", null);

        int access = Opcodes.ACC_PUBLIC | (staticRun ? Opcodes.ACC_STATIC : 0);
        MethodVisitor mv = cw.visitMethod(access, "run", RUN_DESC, null, null);
        mv.visitCode();
        for (String desc : invokedDescriptors) {
            mv.visitInsn(Opcodes.ACONST_NULL); // region
            mv.visitInsn(Opcodes.ACONST_NULL); // File
            if (MODERN_DESC.equals(desc)) {
                mv.visitInsn(Opcodes.ICONST_0); // boolean debug
                mv.visitIntInsn(Opcodes.BIPUSH, 10); // int extraAttempts
            } else if (FUTURE_FOUR_ARG_DESC.equals(desc)) {
                mv.visitInsn(Opcodes.ICONST_0);
                mv.visitIntInsn(Opcodes.BIPUSH, 10);
                mv.visitInsn(Opcodes.ICONST_1);
            } else {
                mv.visitIntInsn(Opcodes.BIPUSH, 10);
            }
            mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, LEVELED_REGION, "saveCacheTextures", desc, false);
            mv.visitInsn(Opcodes.POP);
        }
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(5, 4);
        mv.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }
}
