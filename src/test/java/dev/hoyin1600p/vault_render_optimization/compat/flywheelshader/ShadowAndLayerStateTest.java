package dev.hoyin1600p.vault_render_optimization.compat.flywheelshader;

import static org.junit.jupiter.api.Assertions.*;

import dev.hoyin1600p.vault_render_optimization.compat.flywheelshader.compiler.IrisProgramCompilerBase;
import dev.hoyin1600p.vault_render_optimization.compat.flywheelshader.flywheel.RenderLayerEventStateManager;
import java.io.IOException;
import java.io.InputStream;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

class ShadowAndLayerStateTest {
    @Test
    void shadowRendererResetsOnAllReturnsAndLevelRenderHeadClearsShadowFlag() throws IOException {
        ClassNode shadow = readClass("dev/hoyin1600p/vault_render_optimization/compat/flywheelshader/mixin/iris/MixinShadowRenderer");
        var tail = shadow.methods.stream()
                .filter(m -> m.name.equals("injectRenderShadowTail"))
                .findFirst()
                .orElseThrow();
        String atValue = findInjectAtValue(tail.visibleAnnotations);
        assertEquals("RETURN", atValue, "Shadow flag reset must run on RETURN so early returns cannot latch it");

        ClassNode level = readClass("dev/hoyin1600p/vault_render_optimization/compat/flywheelshader/mixin/MixinLevelRender");
        var head = level.methods.stream()
                .filter(m -> m.name.equals("vroFlywheel$renderLayerHead"))
                .findFirst()
                .orElseThrow();
        boolean clearsShadow = false;
        for (var insn : head.instructions) {
            if (insn instanceof MethodInsnNode call
                    && call.owner.endsWith("RenderLayerEventStateManager")
                    && call.name.equals("setRenderingShadow")) {
                clearsShadow = true;
            }
        }
        assertTrue(clearsShadow, "MixinLevelRender HEAD must clear renderingShadow each frame");
    }

    @Test
    void contraptionDispatcherGatesOnSkipAndShadowFailure() throws IOException {
        ClassNode node = readClass("dev/hoyin1600p/vault_render_optimization/compat/flywheelshader/mixin/flw/MixinContraptionRenderDispatcher");
        boolean checksSkip = false;
        boolean checksFailed = false;
        for (var method : node.methods) {
            for (var insn : method.instructions) {
                if (insn instanceof MethodInsnNode call) {
                    if (call.name.equals("isSkip")) checksSkip = true;
                    if (call.name.equals("hasFailed")) checksFailed = true;
                }
            }
        }
        assertTrue(checksSkip, "MixinContraptionRenderDispatcher must skip original opaque passes during deferred replay");
        assertTrue(checksFailed, "MixinContraptionRenderDispatcher must suppress shadow pass after shader failure");
    }

    @Test
    void programSamplersScopesUnit4ReservationToFlywheelCompile() throws IOException {
        assertFalse(IrisProgramCompilerBase.isCompilingFlywheelShader());
        ClassNode samplers = readClass("dev/hoyin1600p/vault_render_optimization/compat/flywheelshader/mixin/iris/MixinProgramSamplers");
        boolean checksScope = false;
        for (var method : samplers.methods) {
            for (var insn : method.instructions) {
                if (insn instanceof MethodInsnNode call
                        && call.owner.endsWith("IrisProgramCompilerBase")
                        && call.name.equals("isCompilingFlywheelShader")) {
                    checksScope = true;
                }
            }
        }
        assertTrue(checksScope, "MixinProgramSamplers must scope unit 4 reservation to Flywheel shader compilation");
    }

    @Test
    void shaderWarpUsesShadowMatricesAndDoesNotAllocateSyntheticModelViewUniform() throws IOException {
        ClassNode warp = readClass("dev/hoyin1600p/vault_render_optimization/compat/flywheelshader/flywheel/IrisFlwCompatShaderWarp");
        boolean checksShadow = false;
        boolean setsShadowModelView = false;
        boolean allocatesSyntheticUniform = false;
        for (var method : warp.methods) {
            for (var insn : method.instructions) {
                if (insn instanceof MethodInsnNode call) {
                    if (call.name.equals("isRenderingShadowPass")) checksShadow = true;
                    if (call.owner.equals("com/mojang/blaze3d/shaders/Uniform") && call.name.equals("<init>")) {
                        allocatesSyntheticUniform = true;
                    }
                } else if (insn instanceof org.objectweb.asm.tree.FieldInsnNode field) {
                    if (field.owner.endsWith("ShadowRenderer") && field.name.equals("MODELVIEW")) {
                        setsShadowModelView = true;
                    }
                }
            }
        }
        assertTrue(checksShadow && setsShadowModelView, "IrisFlwCompatShaderWarp must use shadow matrices during shadow pass");
        assertFalse(allocatesSyntheticUniform, "IrisFlwCompatShaderWarp must not allocate an unclosed synthetic Uniform");
    }

    @Test
    void renderLayerStateTogglesCleanly() {
        boolean prevSkip = RenderLayerEventStateManager.isSkip();
        boolean prevShadow = RenderLayerEventStateManager.isRenderingShadow();
        try {
            RenderLayerEventStateManager.setSkip(true);
            RenderLayerEventStateManager.setRenderingShadow(true);
            assertTrue(RenderLayerEventStateManager.isSkip());
            assertTrue(RenderLayerEventStateManager.isRenderingShadow());
            RenderLayerEventStateManager.setSkip(false);
            RenderLayerEventStateManager.setRenderingShadow(false);
            assertFalse(RenderLayerEventStateManager.isSkip());
            assertFalse(RenderLayerEventStateManager.isRenderingShadow());
        } finally {
            RenderLayerEventStateManager.setSkip(prevSkip);
            RenderLayerEventStateManager.setRenderingShadow(prevShadow);
        }
    }

    private static String findInjectAtValue(java.util.List<AnnotationNode> annotations) {
        if (annotations == null) return null;
        for (AnnotationNode ann : annotations) {
            if (!ann.desc.endsWith("injection/Inject;") || ann.values == null) continue;
            for (int i = 0; i + 1 < ann.values.size(); i += 2) {
                if ("at".equals(ann.values.get(i))) {
                    Object raw = ann.values.get(i + 1);
                    AnnotationNode at = null;
                    if (raw instanceof AnnotationNode node) {
                        at = node;
                    } else if (raw instanceof java.util.List<?> list && !list.isEmpty() && list.get(0) instanceof AnnotationNode node) {
                        at = node;
                    }
                    if (at != null && at.values != null) {
                        for (int j = 0; j + 1 < at.values.size(); j += 2) {
                            if ("value".equals(at.values.get(j))) {
                                return (String) at.values.get(j + 1);
                            }
                        }
                    }
                }
            }
        }
        return null;
    }

    private static ClassNode readClass(String internalName) throws IOException {
        ClassNode node = new ClassNode();
        try (InputStream stream = ShadowAndLayerStateTest.class.getResourceAsStream("/" + internalName + ".class")) {
            assertNotNull(stream, "Missing class " + internalName);
            new ClassReader(stream).accept(node, 0);
        }
        return node;
    }
}
