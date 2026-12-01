package dev.hoyin1600p.vault_render_optimization.client.render;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Probes Embeddium's {@code ChunkGraphInfo} bytecode to find which {@code updateCullingState}
 * overload reads {@code visibilityData}, supporting both stock Embeddium 0.3.18/0.3.19
 * ({@code (Direction, short)}) and custom 0.3.19 builds such as {@code 5c02ff19}
 * ({@code (int, short)}). Fails closed ({@link Target#NONE}) on unknown layouts.
 */
public final class ChunkGraphVisibilityTarget {
    public static final String CHUNK_GRAPH_INFO_CLASS =
            "me/jellysquid/mods/sodium/client/render/chunk/graph/ChunkGraphInfo.class";
    private static final String OWNER =
            "me/jellysquid/mods/sodium/client/render/chunk/graph/ChunkGraphInfo";
    private static final String METHOD_NAME = "updateCullingState";
    private static final String DIRECTION_DESC = "(Lnet/minecraft/core/Direction;S)V";
    private static final String ORDINAL_DESC = "(IS)V";
    private static final String FIELD_NAME = "visibilityData";
    private static final String FIELD_DESC = "J";

    public enum Target {
        DIRECTION,
        ORDINAL,
        NONE
    }

    private ChunkGraphVisibilityTarget() {
    }

    public static Target detect(byte[] classBytes) {
        if (classBytes == null || classBytes.length == 0) {
            return Target.NONE;
        }
        try {
            boolean[] flags = new boolean[2]; // [0] = direction, [1] = ordinal
            ClassReader reader = new ClassReader(classBytes);
            reader.accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(
                        int access, String name, String descriptor, String signature, String[] exceptions
                ) {
                    if (!METHOD_NAME.equals(name)) {
                        return null;
                    }
                    int slot;
                    if (DIRECTION_DESC.equals(descriptor)) {
                        slot = 0;
                    } else if (ORDINAL_DESC.equals(descriptor)) {
                        slot = 1;
                    } else {
                        return null;
                    }
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitFieldInsn(int opcode, String owner, String fieldName, String fieldDesc) {
                            if (opcode == Opcodes.GETFIELD
                                    && OWNER.equals(owner)
                                    && FIELD_NAME.equals(fieldName)
                                    && FIELD_DESC.equals(fieldDesc)) {
                                flags[slot] = true;
                            }
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);

            if (flags[1]) {
                return Target.ORDINAL;
            }
            if (flags[0]) {
                return Target.DIRECTION;
            }
            return Target.NONE;
        } catch (RuntimeException failure) {
            return Target.NONE;
        }
    }
}
