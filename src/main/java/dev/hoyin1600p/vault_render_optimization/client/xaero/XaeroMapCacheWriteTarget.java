package dev.hoyin1600p.vault_render_optimization.client.xaero;

import dev.hoyin1600p.vault_render_optimization.VaultRenderOptimization;
import java.util.concurrent.atomic.AtomicBoolean;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Probes Xaero's World Map {@code LeveledRegion} and {@code MapSaveLoad} bytecode to select the
 * matching cache-write guard mixin pair:
 * <ul>
 *   <li>{@link Target#LEGACY_TWO_ARG}: {@code LeveledRegion.saveCacheTextures(File, int)} (e.g. 1.39.x)</li>
 *   <li>{@link Target#MODERN_THREE_ARG}: {@code LeveledRegion.saveCacheTextures(File, boolean, int)} (1.47.0+)</li>
 *   <li>{@link Target#NONE}: missing, incompatible, or malformed layout (fail closed)</li>
 * </ul>
 */
public final class XaeroMapCacheWriteTarget {
    public static final String LEVELED_REGION_CLASS = "xaero/map/region/LeveledRegion.class";
    public static final String MAP_SAVE_LOAD_CLASS = "xaero/map/file/MapSaveLoad.class";

    public static final String LEGACY_ACCESS_MIXIN = "XaeroLeveledRegionAccess";
    public static final String LEGACY_GUARD_MIXIN = "XaeroMapCacheWriteGuardMixin";
    public static final String MODERN_ACCESS_MIXIN = "XaeroLeveledRegionThreeArgAccess";
    public static final String MODERN_GUARD_MIXIN = "XaeroMapCacheWriteGuardThreeArgMixin";

    private static final String LEVELED_REGION_OWNER = "xaero/map/region/LeveledRegion";
    private static final String IS_ALL_CACHE_PREPARED_NAME = "isAllCachePrepared";
    private static final String IS_ALL_CACHE_PREPARED_DESC = "()Z";
    private static final String DELETE_BUFFERS_NAME = "deleteBuffers";
    private static final String DELETE_BUFFERS_DESC = "()V";
    private static final String SAVE_CACHE_TEXTURES_NAME = "saveCacheTextures";
    private static final String LEGACY_SAVE_DESC = "(Ljava/io/File;I)Z";
    private static final String MODERN_SAVE_DESC = "(Ljava/io/File;ZI)Z";
    private static final String RUN_METHOD_NAME = "run";

    private static final AtomicBoolean REPORTED_STALE_WRITE = new AtomicBoolean();

    public enum Target {
        LEGACY_TWO_ARG,
        MODERN_THREE_ARG,
        NONE
    }

    private XaeroMapCacheWriteTarget() {
    }

    public static Target detect(byte[] leveledRegionBytes, byte[] mapSaveLoadBytes) {
        if (leveledRegionBytes == null || leveledRegionBytes.length == 0
                || mapSaveLoadBytes == null || mapSaveLoadBytes.length == 0) {
            return Target.NONE;
        }
        try {
            // [0]=isAllCachePrepared, [1]=deleteBuffers, [2]=legacy saveCacheTextures, [3]=modern saveCacheTextures
            boolean[] regionMethods = new boolean[4];
            new ClassReader(leveledRegionBytes).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(
                        int access, String name, String descriptor, String signature, String[] exceptions
                ) {
                    if ((access & Opcodes.ACC_STATIC) != 0) {
                        return null;
                    }
                    if (IS_ALL_CACHE_PREPARED_NAME.equals(name) && IS_ALL_CACHE_PREPARED_DESC.equals(descriptor)) {
                        regionMethods[0] = true;
                    } else if (DELETE_BUFFERS_NAME.equals(name) && DELETE_BUFFERS_DESC.equals(descriptor)) {
                        regionMethods[1] = true;
                    } else if (SAVE_CACHE_TEXTURES_NAME.equals(name) && LEGACY_SAVE_DESC.equals(descriptor)) {
                        regionMethods[2] = true;
                    } else if (SAVE_CACHE_TEXTURES_NAME.equals(name) && MODERN_SAVE_DESC.equals(descriptor)) {
                        regionMethods[3] = true;
                    }
                    return null;
                }
            }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);

            if (!regionMethods[0] || !regionMethods[1] || (!regionMethods[2] && !regionMethods[3])) {
                return Target.NONE;
            }

            // [0]=callsLegacy, [1]=callsModern, [2]=hasStaticRun
            boolean[] runCalls = new boolean[3];
            new ClassReader(mapSaveLoadBytes).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(
                        int access, String name, String descriptor, String signature, String[] exceptions
                ) {
                    if (!RUN_METHOD_NAME.equals(name)) {
                        return null;
                    }
                    if ((access & Opcodes.ACC_STATIC) != 0) {
                        runCalls[2] = true;
                        return null;
                    }
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(
                                int opcode, String owner, String callName, String callDesc, boolean isInterface
                        ) {
                            if (opcode == Opcodes.INVOKEVIRTUAL
                                    && LEVELED_REGION_OWNER.equals(owner)
                                    && SAVE_CACHE_TEXTURES_NAME.equals(callName)) {
                                if (LEGACY_SAVE_DESC.equals(callDesc)) {
                                    runCalls[0] = true;
                                } else if (MODERN_SAVE_DESC.equals(callDesc)) {
                                    runCalls[1] = true;
                                }
                            }
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);

            if (runCalls[2] || (runCalls[0] && runCalls[1])) {
                return Target.NONE;
            }
            if (runCalls[1] && regionMethods[3]) {
                return Target.MODERN_THREE_ARG;
            }
            if (runCalls[0] && regionMethods[2]) {
                return Target.LEGACY_TWO_ARG;
            }
            return Target.NONE;
        } catch (RuntimeException failure) {
            return Target.NONE;
        }
    }

    public static void logStaleWriteSkipped() {
        if (REPORTED_STALE_WRITE.compareAndSet(false, true)) {
            VaultRenderOptimization.LOGGER.warn(
                    "Skipped a stale Xaero map cache write after its region was invalidated; "
                            + "later occurrences will be logged at debug level"
            );
        } else {
            VaultRenderOptimization.LOGGER.debug(
                    "Skipped another stale Xaero map cache write after its region was invalidated"
            );
        }
    }
}
