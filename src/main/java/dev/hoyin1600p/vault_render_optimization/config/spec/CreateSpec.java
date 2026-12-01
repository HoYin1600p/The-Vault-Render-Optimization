package dev.hoyin1600p.vault_render_optimization.config.spec;

import dev.hoyin1600p.vault_render_optimization.util.ConfigKeys;
import dev.hoyin1600p.vault_render_optimization.util.ConfigSections;
import net.minecraftforge.common.ForgeConfigSpec;

/** Defines the Create rendering settings. Called once, in order, by {@code ClientOptimizationConfig}. */
public final class CreateSpec {
    public final ForgeConfigSpec.BooleanValue createEmptyBufferFlushSkip;
    public final ForgeConfigSpec.BooleanValue createBlockEntityCulling;
    public final ForgeConfigSpec.BooleanValue createActorCulling;
    public final ForgeConfigSpec.BooleanValue createSectionedContraptionMeshes;
    public final ForgeConfigSpec.IntValue createSectionedMeshThreshold;
    public final ForgeConfigSpec.BooleanValue createSmartRenderBounds;
    public final ForgeConfigSpec.BooleanValue createFlywheelAutoEnable;
    public final ForgeConfigSpec.BooleanValue createFlywheelShaderCompat;
    public final ForgeConfigSpec.BooleanValue createFlywheelGpuLeakFixes;
    public final ForgeConfigSpec.BooleanValue createFlywheelDynamicBufferUpdates;

    public CreateSpec(ForgeConfigSpec.Builder builder) {
        builder.push(ConfigSections.CREATE_RENDERING);
        this.createEmptyBufferFlushSkip = builder
                .comment("Avoid flushing Minecraft's shared render buffers for Create contraptions that rendered no special block entities.")
                .define("skip_empty_contraption_buffer_flush", true);
        this.createBlockEntityCulling = builder
                .comment("Frustum-cull special block entities inside visible Create contraptions.")
                .define("contraption_block_entity_culling", true);
        this.createActorCulling = builder
                .comment("Frustum-cull movement actors inside visible Create contraptions.")
                .define("contraption_actor_culling", true);
        this.createSectionedContraptionMeshes = builder
                .comment(
                        "Split large Create contraption meshes into local 16-block sections for frustum culling.",
                        "This is geometric culling only; it does not reduce detail or render distance."
                )
                .define("sectioned_contraption_meshes", true);
        this.createSectionedMeshThreshold = builder
                .comment("Minimum rendered block count before a contraption uses sectioned meshes.")
                .defineInRange("sectioned_mesh_block_threshold", 512, 128, 16384);
        this.createSmartRenderBounds = builder
                .comment("Use directional cached render bounds for supported Create machinery.")
                .define("smart_machinery_render_bounds", true);
        this.createFlywheelAutoEnable = builder
                .comment(
                        "Turns on Flywheel's instancing renderer for this session when the pack has it set to OFF.",
                        "Flywheel's own config file is never changed; turning this off returns to the pack's setting",
                        "immediately. Unsupported GPUs and shader integration failures still fall back safely."
                )
                .define("auto_enable_flywheel_instancing", true);
        this.createFlywheelShaderCompat = builder
                .comment(
                        "Keep Flywheel's instancing backend available with Oculus shaders.",
                        "Tested with Oculus 1.6.x, Rubidium/Embeddium, and Flywheel 0.6.11.",
                        "Unsupported or incomplete mod stacks ignore this option."
                )
                .define("flywheel_shader_compat", true);
        this.createFlywheelGpuLeakFixes = builder
                .comment(
                        "Only with Flywheel/Create installed: delete Flywheel instance worlds, contraption worlds,",
                        "ModelPool VBOs, and ArrayModelRenderer VAOs when dimensions unload, renderers reload,",
                        "or contraptions expire. This is a leak fix and stays active in Compare Mode."
                )
                .define(ConfigKeys.CREATE_FLYWHEEL_GPU_LEAK_FIXES, true);
        this.createFlywheelDynamicBufferUpdates = builder
                .comment(
                        "Only with Flywheel installed: allocate animated instance VBOs as DYNAMIC_DRAW and orphan-rewrite",
                        "with GL_MAP_INVALIDATE_BUFFER_BIT instead of synchronous in-place GL_MAP_WRITE_BIT mapping.",
                        "Prevents severe CPU/GPU stalls and driver shared-memory buildup on NVIDIA GPUs."
                )
                .define(ConfigKeys.CREATE_FLYWHEEL_DYNAMIC_BUFFER_UPDATES, true);
        builder.pop();
    }
}
