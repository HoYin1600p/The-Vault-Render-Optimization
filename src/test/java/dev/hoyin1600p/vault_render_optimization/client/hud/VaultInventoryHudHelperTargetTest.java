package dev.hoyin1600p.vault_render_optimization.client.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

class VaultInventoryHudHelperTargetTest {
    private static final String HELPER_INTERNAL = "iskallia/vault/client/render/hud/InventoryHudHelper";
    private static final String ABSTRACT_TEXTURE_OWNER = "net/minecraft/client/renderer/texture/AbstractTexture";
    private static final String LIGHTING_OWNER = "com/mojang/blaze3d/platform/Lighting";
    private static final String ITEM_RENDERER_OWNER = "net/minecraft/client/renderer/entity/ItemRenderer";
    private static final String BUFFER_SOURCE_OWNER = "net/minecraft/client/renderer/MultiBufferSource$BufferSource";
    private static final String ITEM_RENDERER_DESC =
            "(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/client/renderer/block/model/ItemTransforms$TransformType;"
                    + "ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;"
                    + "IILnet/minecraft/client/resources/model/BakedModel;)V";
    private static final String RENDER_DECORATIONS_DESC =
            "(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V";

    @Test
    void detectsNineArgSrgAndMojmapLayouts() {
        byte[] srg = helperBytes(true, false, true, -1, -1);
        byte[] mojmap = helperBytes(true, false, false, -1, -1);
        assertEquals(VaultInventoryHudHelperTarget.Target.NINE_ARG, VaultInventoryHudHelperTarget.detect(srg));
        assertEquals(VaultInventoryHudHelperTarget.Target.NINE_ARG, VaultInventoryHudHelperTarget.detect(mojmap));
    }

    @Test
    void detectsTenArgLayoutWithDelegatingNineArgWrapper() {
        byte[] srg7271 = helperBytesWithWrapper(true, -1, -1);
        byte[] mojmap7271 = helperBytesWithWrapper(false, -1, -1);
        assertEquals(VaultInventoryHudHelperTarget.Target.TEN_ARG, VaultInventoryHudHelperTarget.detect(srg7271));
        assertEquals(VaultInventoryHudHelperTarget.Target.TEN_ARG, VaultInventoryHudHelperTarget.detect(mojmap7271));
    }

    @Test
    void failsClosedWhenAnyRedirectSiteIsMissingOrDuplicated() {
        for (int site = 0; site < 6; site++) {
            assertEquals(VaultInventoryHudHelperTarget.Target.NONE,
                    VaultInventoryHudHelperTarget.detect(helperBytesWithWrapper(true, site, -1)),
                    "Missing redirect site " + site + " in 10-arg overload must fail closed");
            assertEquals(VaultInventoryHudHelperTarget.Target.NONE,
                    VaultInventoryHudHelperTarget.detect(helperBytesWithWrapper(true, -1, site)),
                    "Duplicated redirect site " + site + " in 10-arg overload must fail closed");
            assertEquals(VaultInventoryHudHelperTarget.Target.NONE,
                    VaultInventoryHudHelperTarget.detect(helperBytes(true, false, true, site, -1)),
                    "Missing redirect site " + site + " in 9-arg overload must fail closed");
            assertEquals(VaultInventoryHudHelperTarget.Target.NONE,
                    VaultInventoryHudHelperTarget.detect(helperBytes(true, false, true, -1, site)),
                    "Duplicated redirect site " + site + " in 9-arg overload must fail closed");
        }
    }

    @Test
    void failsClosedOnMissingEmptyCorruptAmbiguousOrUnknownLayouts() {
        assertEquals(VaultInventoryHudHelperTarget.Target.NONE, VaultInventoryHudHelperTarget.detect(null));
        assertEquals(VaultInventoryHudHelperTarget.Target.NONE, VaultInventoryHudHelperTarget.detect(new byte[0]));
        assertEquals(VaultInventoryHudHelperTarget.Target.NONE,
                VaultInventoryHudHelperTarget.detect(new byte[] {1, 2, 3, 4}));
        assertEquals(VaultInventoryHudHelperTarget.Target.NONE,
                VaultInventoryHudHelperTarget.detect(helperBytes(false, false, true, -1, -1)));
        assertEquals(VaultInventoryHudHelperTarget.Target.NONE,
                VaultInventoryHudHelperTarget.detect(helperBytes(true, true, true, -1, -1)));
    }

    private static byte[] helperBytes(
            boolean nineArgRenders, boolean tenArgRenders, boolean srg, int omitSite, int duplicateSite) {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, HELPER_INTERNAL, null, "java/lang/Object", null);
        if (nineArgRenders) {
            emitRenderMethod(cw, VaultInventoryHudHelperTarget.NINE_ARG_DESC, srg, omitSite, duplicateSite);
        }
        if (tenArgRenders) {
            emitRenderMethod(cw, VaultInventoryHudHelperTarget.TEN_ARG_DESC, srg, omitSite, duplicateSite);
        }
        cw.visitEnd();
        return cw.toByteArray();
    }

    private static byte[] helperBytesWithWrapper(boolean srg, int omitSite, int duplicateSite) {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, HELPER_INTERNAL, null, "java/lang/Object", null);
        // 9-arg wrapper delegates to 10-arg without invoking any of the 6 redirected sites
        MethodVisitor mv = cw.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                VaultInventoryHudHelperTarget.RENDER_SCALED_GUI_ITEM_NAME,
                VaultInventoryHudHelperTarget.NINE_ARG_DESC,
                null,
                null
        );
        mv.visitCode();
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 10);
        mv.visitEnd();

        emitRenderMethod(cw, VaultInventoryHudHelperTarget.TEN_ARG_DESC, srg, omitSite, duplicateSite);
        cw.visitEnd();
        return cw.toByteArray();
    }

    private static void emitRenderMethod(
            ClassWriter cw, String desc, boolean srg, int omitSite, int duplicateSite) {
        MethodVisitor mv = cw.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                VaultInventoryHudHelperTarget.RENDER_SCALED_GUI_ITEM_NAME,
                desc,
                null,
                null
        );
        mv.visitCode();
        for (int site = 0; site < 6; site++) {
            if (site == omitSite) {
                continue;
            }
            int repeats = site == duplicateSite ? 2 : 1;
            for (int r = 0; r < repeats; r++) {
                emitSite(mv, site, srg);
            }
        }
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(9, 11);
        mv.visitEnd();
    }

    private static void emitSite(MethodVisitor mv, int site, boolean srg) {
        switch (site) {
            case 0 -> mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, ABSTRACT_TEXTURE_OWNER,
                    srg ? "m_117960_" : "setFilter", "(ZZ)V", false);
            case 1 -> mv.visitMethodInsn(Opcodes.INVOKESTATIC, LIGHTING_OWNER,
                    srg ? "m_84930_" : "setupForFlatItems", "()V", false);
            case 2 -> mv.visitMethodInsn(Opcodes.INVOKESTATIC, LIGHTING_OWNER,
                    srg ? "m_84931_" : "setupFor3DItems", "()V", false);
            case 3 -> mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, ITEM_RENDERER_OWNER,
                    srg ? "m_115143_" : "render", ITEM_RENDERER_DESC, false);
            case 4 -> mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, BUFFER_SOURCE_OWNER,
                    srg ? "m_109911_" : "endBatch", "()V", false);
            case 5 -> mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, ITEM_RENDERER_OWNER,
                    srg ? "m_115174_" : "renderGuiItemDecorations", RENDER_DECORATIONS_DESC, false);
            default -> throw new IllegalArgumentException("Unknown site " + site);
        }
    }
}
