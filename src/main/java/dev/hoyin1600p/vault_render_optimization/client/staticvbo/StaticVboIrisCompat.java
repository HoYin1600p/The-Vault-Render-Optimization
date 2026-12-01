package dev.hoyin1600p.vault_render_optimization.client.staticvbo;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;

/**
 * Optional, zero-hard-dependency reflection bridge to standard upstream Oculus / Iris.
 *
 * <p>Works identically on plain Forge 1.18.2 without Oculus installed (all queries cleanly return
 * {@code false}) and adapts automatically when any standard Oculus/Iris shader pack is active:
 * shadow-pass detection, extended entity vertex format compatibility, and
 * {@code EntityRenderStateShard} binding for wrapped entity buffers.</p>
 */
public final class StaticVboIrisCompat {
    private static boolean initialized;
    private static VertexFormat irisEntityFormat;
    private static Object blockRenderingSettings;
    private static Method shouldUseExtendedFormatMethod;
    private static Method beginWithoutExtendingMethod;
    private static Method areShadowsRenderingMethod;
    private static RenderStateShard entityRenderStateShard;
    private static Field gbufferEntitiesField;
    private static Field gbufferBlockEntitiesField;
    private static Field gbufferOutlineField;

    private StaticVboIrisCompat() {
    }

    public static VertexFormat extendedFormatOrNull() {
        init();
        return irisEntityFormat;
    }

    public static boolean isShadowPass() {
        init();
        if (areShadowsRenderingMethod == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(areShadowsRenderingMethod.invoke(null));
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return false;
        }
    }

    public static boolean isExtendedFormatActive() {
        init();
        if (blockRenderingSettings == null || shouldUseExtendedFormatMethod == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(shouldUseExtendedFormatMethod.invoke(blockRenderingSettings));
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return false;
        }
    }

    public static boolean isIrisWrappedRenderType(RenderType type) {
        if (type == null) {
            return false;
        }
        String name = type.getClass().getName();
        return name.contains(".iris.layer.");
    }

    public static boolean isGbufferPhaseActive() {
        init();
        if (gbufferEntitiesField == null && gbufferBlockEntitiesField == null && gbufferOutlineField == null) {
            return false;
        }
        try {
            if (gbufferEntitiesField != null && gbufferEntitiesField.getBoolean(null)) {
                return true;
            }
            if (gbufferBlockEntitiesField != null && gbufferBlockEntitiesField.getBoolean(null)) {
                return true;
            }
            if (gbufferOutlineField != null && gbufferOutlineField.getBoolean(null)) {
                return true;
            }
            return false;
        } catch (IllegalAccessException | RuntimeException ignored) {
            return false;
        }
    }

    public static boolean setupEntityRenderState() {
        init();
        if (entityRenderStateShard != null && !isGbufferPhaseActive()) {
            entityRenderStateShard.setupRenderState();
            return true;
        }
        return false;
    }

    public static void clearEntityRenderState() {
        if (entityRenderStateShard != null) {
            entityRenderStateShard.clearRenderState();
        }
    }

    public static boolean canBuildVboForFormat(VertexFormat targetFormat) {
        if (targetFormat == null) {
            return false;
        }
        if (targetFormat == DefaultVertexFormat.NEW_ENTITY || targetFormat == DefaultVertexFormat.POSITION_TEX) {
            return !isExtendedFormatActive() || beginWithoutExtendingMethod != null;
        }
        init();
        return irisEntityFormat != null
                && targetFormat.equals(irisEntityFormat)
                && isExtendedFormatActive();
    }

    public static boolean isExtendedShader(ShaderInstance shader, VertexFormat shaderFormat) {
        return (shaderFormat != DefaultVertexFormat.NEW_ENTITY && shaderFormat != DefaultVertexFormat.POSITION_TEX)
                || shader.getClass().getName().endsWith("ExtendedShader");
    }

    public static void beginBufferForFormat(BufferBuilder builder, VertexFormat.Mode mode, VertexFormat targetFormat) {
        boolean standardFormat = targetFormat == DefaultVertexFormat.NEW_ENTITY
                || targetFormat == DefaultVertexFormat.POSITION_TEX;
        if (standardFormat && isExtendedFormatActive() && beginWithoutExtendingMethod != null) {
            try {
                beginWithoutExtendingMethod.invoke(builder, mode, targetFormat);
                return;
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("Failed to start unextended BufferBuilder under Oculus/Iris", error);
            }
        }
        // Under Oculus/Iris with extended entity format active, MixinBufferBuilder automatically
        // upgrades NEW_ENTITY -> IrisVertexFormats.ENTITY and computes normals/tangents/mid-UV once.
        VertexFormat baseFormat = targetFormat == DefaultVertexFormat.POSITION_TEX
                ? DefaultVertexFormat.POSITION_TEX
                : DefaultVertexFormat.NEW_ENTITY;
        builder.begin(mode, baseFormat);
    }

    private static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        String[] prefixes = {"net.coderbot.iris", "net.irisshaders.iris"};
        for (String prefix : prefixes) {
            try {
                Class<?> formatsClass = Class.forName(prefix + ".vertices.IrisVertexFormats");
                Field entityField = formatsClass.getField("ENTITY");
                if (entityField.get(null) instanceof VertexFormat vf) {
                    irisEntityFormat = vf;
                }

                Class<?> settingsClass = Class.forName(prefix + ".block_rendering.BlockRenderingSettings");
                Field instanceField = settingsClass.getField("INSTANCE");
                blockRenderingSettings = instanceField.get(null);
                shouldUseExtendedFormatMethod = settingsClass.getMethod("shouldUseExtendedVertexFormat");

                Class<?> extendingClass = Class.forName(prefix + ".vertices.ExtendingBufferBuilder");
                beginWithoutExtendingMethod = extendingClass.getMethod(
                        "iris$beginWithoutExtending", VertexFormat.Mode.class, VertexFormat.class);

                try {
                    Class<?> shadowStateClass = Class.forName(prefix + ".shadows.ShadowRenderingState");
                    areShadowsRenderingMethod = shadowStateClass.getMethod("areShadowsCurrentlyBeingRendered");
                } catch (ReflectiveOperationException | LinkageError ignored) {
                    areShadowsRenderingMethod = null;
                }
                try {
                    Class<?> entityShardClass = Class.forName(prefix + ".layer.EntityRenderStateShard");
                    Field shardInstance = entityShardClass.getField("INSTANCE");
                    if (shardInstance.get(null) instanceof RenderStateShard shard) {
                        entityRenderStateShard = shard;
                    }
                } catch (ReflectiveOperationException | LinkageError ignored) {
                    entityRenderStateShard = null;
                }
                try {
                    Class<?> gbufferClass = Class.forName(prefix + ".layer.GbufferPrograms");
                    gbufferEntitiesField = gbufferClass.getDeclaredField("entities");
                    gbufferEntitiesField.setAccessible(true);
                    gbufferBlockEntitiesField = gbufferClass.getDeclaredField("blockEntities");
                    gbufferBlockEntitiesField.setAccessible(true);
                    gbufferOutlineField = gbufferClass.getDeclaredField("outline");
                    gbufferOutlineField.setAccessible(true);
                } catch (ReflectiveOperationException | LinkageError ignored) {
                    gbufferEntitiesField = null;
                    gbufferBlockEntitiesField = null;
                    gbufferOutlineField = null;
                }
                return;
            } catch (ReflectiveOperationException | LinkageError ignored) {
                irisEntityFormat = null;
                blockRenderingSettings = null;
                shouldUseExtendedFormatMethod = null;
                beginWithoutExtendingMethod = null;
                areShadowsRenderingMethod = null;
                entityRenderStateShard = null;
                gbufferEntitiesField = null;
                gbufferBlockEntitiesField = null;
                gbufferOutlineField = null;
            }
        }
    }
}
