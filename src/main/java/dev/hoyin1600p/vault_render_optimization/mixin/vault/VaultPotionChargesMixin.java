package dev.hoyin1600p.vault_render_optimization.mixin.vault;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.hoyin1600p.vault_render_optimization.client.hud.VaultHudCacheCleanup;
import dev.hoyin1600p.vault_render_optimization.config.ClientOptimizationConfig;
import java.lang.ref.WeakReference;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Caches {@code PotionCharges.extraMaxCharges(Player)} per player game tick on the client render
 * thread so the Vault Potion HUD module does not scan Curios slots and decode trinket NBT on every
 * render frame.
 */
@Pseudo
@Mixin(targets = "iskallia.vault.item.bottle.PotionCharges", remap = false)
public abstract class VaultPotionChargesMixin {
    @Unique
    private static final AtomicBoolean VRO$CLEANUP_REGISTERED = new AtomicBoolean();

    @Unique
    private static WeakReference<Player> vro$cachedPlayer = new WeakReference<>(null);

    @Unique
    private static int vro$cachedTick = Integer.MIN_VALUE;

    @Unique
    private static int vro$cachedExtra;

    @Unique
    private static void vro$ensureCleanupRegistered() {
        if (VRO$CLEANUP_REGISTERED.compareAndSet(false, true)) {
            VaultHudCacheCleanup.register(VaultPotionChargesMixin::vro$clearCache);
        }
    }

    @Unique
    private static void vro$clearCache() {
        if (vro$cachedPlayer.get() != null) {
            vro$cachedPlayer = new WeakReference<>(null);
        }
        vro$cachedTick = Integer.MIN_VALUE;
        vro$cachedExtra = 0;
    }

    @Inject(
            method = "extraMaxCharges(Lnet/minecraft/world/entity/player/Player;)I",
            at = @At("HEAD"),
            cancellable = true,
            require = 0
    )
    private static void vro$getCachedExtraMaxCharges(Player player, CallbackInfoReturnable<Integer> cir) {
        vro$ensureCleanupRegistered();
        if (player == null
                || player.level == null
                || !player.level.isClientSide
                || !RenderSystem.isOnRenderThread()) {
            return;
        }
        if (!ClientOptimizationConfig.optimizationsEnabled()
                || !ClientOptimizationConfig.vaultHudDataCaches) {
            vro$clearCache();
            return;
        }
        if (player == vro$cachedPlayer.get() && player.tickCount == vro$cachedTick) {
            cir.setReturnValue(vro$cachedExtra);
        }
    }

    @Inject(
            method = "extraMaxCharges(Lnet/minecraft/world/entity/player/Player;)I",
            at = @At("RETURN"),
            require = 0
    )
    private static void vro$storeCachedExtraMaxCharges(Player player, CallbackInfoReturnable<Integer> cir) {
        vro$ensureCleanupRegistered();
        if (player == null
                || player.level == null
                || !player.level.isClientSide
                || !RenderSystem.isOnRenderThread()) {
            return;
        }
        if (!ClientOptimizationConfig.optimizationsEnabled()
                || !ClientOptimizationConfig.vaultHudDataCaches) {
            vro$clearCache();
            return;
        }
        vro$cachedPlayer = new WeakReference<>(player);
        vro$cachedTick = player.tickCount;
        vro$cachedExtra = cir.getReturnValueI();
    }
}
