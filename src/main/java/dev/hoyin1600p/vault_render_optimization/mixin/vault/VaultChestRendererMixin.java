package dev.hoyin1600p.vault_render_optimization.mixin.vault;

import dev.hoyin1600p.vault_render_optimization.config.ClientOptimizationConfig;
import net.minecraft.client.renderer.blockentity.BrightnessCombiner;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Reuses a single stateless {@link BrightnessCombiner} instance across all Vault Chest renders
 * instead of allocating a new one for every chest on every frame.
 */
@Pseudo
@Mixin(targets = "iskallia.vault.block.render.VaultChestRenderer", remap = false)
public abstract class VaultChestRendererMixin {
    @Unique
    private static final BrightnessCombiner<ChestBlockEntity> VRO$BRIGHTNESS_COMBINER = new BrightnessCombiner<>();

    @Redirect(
            method = "customRender",
            at = @At(value = "NEW", target = "net/minecraft/client/renderer/blockentity/BrightnessCombiner"),
            require = 0
    )
    private BrightnessCombiner<?> vro$reuseBrightnessCombiner() {
        return ClientOptimizationConfig.optimizationsEnabled()
                && ClientOptimizationConfig.vaultBlockEntityCaches
                ? VRO$BRIGHTNESS_COMBINER
                : new BrightnessCombiner<>();
    }
}
