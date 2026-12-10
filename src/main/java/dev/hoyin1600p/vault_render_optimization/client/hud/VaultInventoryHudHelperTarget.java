package dev.hoyin1600p.vault_render_optimization.client.hud;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Probes Vault Hunters' {@code InventoryHudHelper} bytecode to select the matching HUD item
 * batching mixin and verify all six redirected call sites appear exactly once in the target body:
 * <ul>
 *   <li>{@link Target#NINE_ARG}: {@code renderScaledGuiItem(..., boolean, float)} owns the
 *       reviewed body (Vault Hunters 22.0.1-remastered.7249 and earlier reworked HUD builds)</li>
 *   <li>{@link Target#TEN_ARG}: {@code renderScaledGuiItem(..., boolean, float, int)} (with
 *       {@code tintRgb}) owns the reviewed body and the 9-arg overload delegates to it
 *       (Vault Hunters 22.0.1-remastered.7271+)</li>
 *   <li>{@link Target#NONE}: class absent, incompatible, body drifted, or malformed layout
 *       (fail closed)</li>
 * </ul>
 */
public final class VaultInventoryHudHelperTarget {
    public static final String INVENTORY_HUD_HELPER_CLASS =
            "iskallia/vault/client/render/hud/InventoryHudHelper.class";

    public static final String NINE_ARG_MIXIN = "VaultInventoryHudHelperMixin";
    public static final String TEN_ARG_MIXIN = "VaultInventoryHudHelperTintMixin";

    public static final String RENDER_SCALED_GUI_ITEM_NAME = "renderScaledGuiItem";
    public static final String NINE_ARG_DESC =
            "(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/item/ItemStack;IIZFLjava/lang/String;ZF)V";
    public static final String TEN_ARG_DESC =
            "(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/item/ItemStack;IIZFLjava/lang/String;ZFI)V";

    public static final String NINE_ARG_SELECTOR = RENDER_SCALED_GUI_ITEM_NAME + NINE_ARG_DESC;
    public static final String TEN_ARG_SELECTOR = RENDER_SCALED_GUI_ITEM_NAME + TEN_ARG_DESC;

    private static final String ABSTRACT_TEXTURE_OWNER = "net/minecraft/client/renderer/texture/AbstractTexture";
    private static final String SET_FILTER_SRG = "m_117960_";
    private static final String SET_FILTER_MOJMAP = "setFilter";
    private static final String SET_FILTER_DESC = "(ZZ)V";

    private static final String LIGHTING_OWNER = "com/mojang/blaze3d/platform/Lighting";
    private static final String SETUP_FLAT_SRG = "m_84930_";
    private static final String SETUP_FLAT_MOJMAP = "setupForFlatItems";
    private static final String SETUP_3D_SRG = "m_84931_";
    private static final String SETUP_3D_MOJMAP = "setupFor3DItems";
    private static final String VOID_DESC = "()V";

    private static final String ITEM_RENDERER_OWNER = "net/minecraft/client/renderer/entity/ItemRenderer";
    private static final String ITEM_RENDERER_RENDER_SRG = "m_115143_";
    private static final String ITEM_RENDERER_RENDER_MOJMAP = "render";
    private static final String ITEM_RENDERER_RENDER_DESC =
            "(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/client/renderer/block/model/ItemTransforms$TransformType;"
                    + "ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;"
                    + "IILnet/minecraft/client/resources/model/BakedModel;)V";

    private static final String BUFFER_SOURCE_OWNER = "net/minecraft/client/renderer/MultiBufferSource$BufferSource";
    private static final String END_BATCH_SRG = "m_109911_";
    private static final String END_BATCH_MOJMAP = "endBatch";

    private static final String RENDER_DECORATIONS_SRG = "m_115174_";
    private static final String RENDER_DECORATIONS_MOJMAP = "renderGuiItemDecorations";
    private static final String RENDER_DECORATIONS_DESC =
            "(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V";

    private static final int REDIRECT_TARGET_COUNT = 6;

    public enum Target {
        NINE_ARG,
        TEN_ARG,
        NONE
    }

    private VaultInventoryHudHelperTarget() {
    }

    public static Target detect(byte[] inventoryHudHelperBytes) {
        if (inventoryHudHelperBytes == null || inventoryHudHelperBytes.length == 0) {
            return Target.NONE;
        }
        try {
            // [slot][site]: 0=setFilter, 1=setupFlat, 2=setup3D, 3=itemRender, 4=endBatch, 5=decorations
            int[][] counts = new int[2][REDIRECT_TARGET_COUNT];
            new ClassReader(inventoryHudHelperBytes).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(
                        int access, String name, String descriptor, String signature, String[] exceptions
                ) {
                    if ((access & Opcodes.ACC_STATIC) == 0 || !RENDER_SCALED_GUI_ITEM_NAME.equals(name)) {
                        return null;
                    }
                    final int slot;
                    if (NINE_ARG_DESC.equals(descriptor)) {
                        slot = 0;
                    } else if (TEN_ARG_DESC.equals(descriptor)) {
                        slot = 1;
                    } else {
                        return null;
                    }
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(
                                int opcode, String owner, String callName, String callDesc, boolean isInterface
                        ) {
                            if (opcode == Opcodes.INVOKEVIRTUAL
                                    && ABSTRACT_TEXTURE_OWNER.equals(owner)
                                    && SET_FILTER_DESC.equals(callDesc)
                                    && (SET_FILTER_SRG.equals(callName) || SET_FILTER_MOJMAP.equals(callName))) {
                                counts[slot][0]++;
                            } else if (opcode == Opcodes.INVOKESTATIC
                                    && LIGHTING_OWNER.equals(owner)
                                    && VOID_DESC.equals(callDesc)
                                    && (SETUP_FLAT_SRG.equals(callName) || SETUP_FLAT_MOJMAP.equals(callName))) {
                                counts[slot][1]++;
                            } else if (opcode == Opcodes.INVOKESTATIC
                                    && LIGHTING_OWNER.equals(owner)
                                    && VOID_DESC.equals(callDesc)
                                    && (SETUP_3D_SRG.equals(callName) || SETUP_3D_MOJMAP.equals(callName))) {
                                counts[slot][2]++;
                            } else if (opcode == Opcodes.INVOKEVIRTUAL
                                    && ITEM_RENDERER_OWNER.equals(owner)
                                    && ITEM_RENDERER_RENDER_DESC.equals(callDesc)
                                    && (ITEM_RENDERER_RENDER_SRG.equals(callName)
                                    || ITEM_RENDERER_RENDER_MOJMAP.equals(callName))) {
                                counts[slot][3]++;
                            } else if (opcode == Opcodes.INVOKEVIRTUAL
                                    && BUFFER_SOURCE_OWNER.equals(owner)
                                    && VOID_DESC.equals(callDesc)
                                    && (END_BATCH_SRG.equals(callName) || END_BATCH_MOJMAP.equals(callName))) {
                                counts[slot][4]++;
                            } else if (opcode == Opcodes.INVOKEVIRTUAL
                                    && ITEM_RENDERER_OWNER.equals(owner)
                                    && RENDER_DECORATIONS_DESC.equals(callDesc)
                                    && (RENDER_DECORATIONS_SRG.equals(callName)
                                    || RENDER_DECORATIONS_MOJMAP.equals(callName))) {
                                counts[slot][5]++;
                            }
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);

            boolean nineMatches = allExactOnce(counts[0]);
            boolean tenMatches = allExactOnce(counts[1]);
            boolean nineHasAnySite = hasAnySite(counts[0]);
            boolean tenHasAnySite = hasAnySite(counts[1]);

            if (nineMatches && tenMatches) {
                return Target.NONE;
            }
            if (tenMatches && !nineHasAnySite) {
                return Target.TEN_ARG;
            }
            if (nineMatches && !tenHasAnySite) {
                return Target.NINE_ARG;
            }
            return Target.NONE;
        } catch (RuntimeException failure) {
            return Target.NONE;
        }
    }

    private static boolean allExactOnce(int[] siteCounts) {
        for (int count : siteCounts) {
            if (count != 1) {
                return false;
            }
        }
        return true;
    }

    private static boolean hasAnySite(int[] siteCounts) {
        for (int count : siteCounts) {
            if (count > 0) {
                return true;
            }
        }
        return false;
    }
}
