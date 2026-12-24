package dev.hoyin1600p.vault_render_optimization.mixin.vault;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.hoyin1600p.vault_render_optimization.client.hud.VaultHudCacheCleanup;
import dev.hoyin1600p.vault_render_optimization.config.ClientOptimizationConfig;
import java.lang.ref.WeakReference;
import java.util.IdentityHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Caches {@code HudWornGear.share(ItemStack)} and {@code usesLeft(ItemStack)} per player game tick
 * (matching {@code HudWornGear.refresh()}'s tick cadence) so worn Vault gear does not re-decode
 * {@code AttributeGearData} / {@code UsesGearData} {@code BitBuffer}s multiple times per render frame.
 */
@Pseudo
@Mixin(targets = "iskallia.vault.client.hud.piece.HudWornGear", remap = false)
public abstract class VaultHudWornGearMixin {
    @Unique
    private static final IdentityHashMap<ItemStack, Float> VRO$SHARE_CACHE = new IdentityHashMap<>(16);

    @Unique
    private static final IdentityHashMap<ItemStack, Integer> VRO$USES_CACHE = new IdentityHashMap<>(16);

    @Unique
    private static final AtomicBoolean VRO$CLEANUP_REGISTERED = new AtomicBoolean();

    @Unique
    private static int vro$cachedTick = Integer.MIN_VALUE;

    @Unique
    private static WeakReference<Player> vro$cachedPlayer = new WeakReference<>(null);

    @Unique
    private static void vro$ensureCleanupRegistered() {
        if (VRO$CLEANUP_REGISTERED.compareAndSet(false, true)) {
            VaultHudCacheCleanup.register(VaultHudWornGearMixin::vro$clearCache);
        }
    }

    @Unique
    private static void vro$clearCache() {
        if (!VRO$SHARE_CACHE.isEmpty()) {
            VRO$SHARE_CACHE.clear();
        }
        if (!VRO$USES_CACHE.isEmpty()) {
            VRO$USES_CACHE.clear();
        }
        vro$cachedTick = Integer.MIN_VALUE;
        if (vro$cachedPlayer.get() != null) {
            vro$cachedPlayer = new WeakReference<>(null);
        }
    }

    @Unique
    private static boolean vro$syncTick() {
        vro$ensureCleanupRegistered();
        if (!ClientOptimizationConfig.optimizationsEnabled()
                || !ClientOptimizationConfig.vaultHudDataCaches
                || !RenderSystem.isOnRenderThread()) {
            if (RenderSystem.isOnRenderThread()) {
                vro$clearCache();
            }
            return false;
        }
        Player player = Minecraft.getInstance().player;
        if (player == null) {
            vro$clearCache();
            return false;
        }
        int tick = player.tickCount;
        if (tick != vro$cachedTick || player != vro$cachedPlayer.get()) {
            VRO$SHARE_CACHE.clear();
            VRO$USES_CACHE.clear();
            vro$cachedTick = tick;
            vro$cachedPlayer = new WeakReference<>(player);
        }
        return true;
    }

    @Inject(method = "share(Lnet/minecraft/world/item/ItemStack;)F", at = @At("HEAD"), cancellable = true, require = 0)
    private static void vro$getCachedShare(ItemStack stack, CallbackInfoReturnable<Float> cir) {
        if (stack == null || !vro$syncTick()) {
            return;
        }
        Float cached = VRO$SHARE_CACHE.get(stack);
        if (cached != null) {
            cir.setReturnValue(cached);
        }
    }

    @Inject(method = "share(Lnet/minecraft/world/item/ItemStack;)F", at = @At("RETURN"), require = 0)
    private static void vro$storeCachedShare(ItemStack stack, CallbackInfoReturnable<Float> cir) {
        if (stack != null && vro$syncTick()) {
            VRO$SHARE_CACHE.put(stack, cir.getReturnValue());
        }
    }

    @Inject(method = "usesLeft(Lnet/minecraft/world/item/ItemStack;)I", at = @At("HEAD"), cancellable = true, require = 0)
    private static void vro$getCachedUsesLeft(ItemStack stack, CallbackInfoReturnable<Integer> cir) {
        if (stack == null || !vro$syncTick()) {
            return;
        }
        Integer cached = VRO$USES_CACHE.get(stack);
        if (cached != null) {
            cir.setReturnValue(cached);
        }
    }

    @Inject(method = "usesLeft(Lnet/minecraft/world/item/ItemStack;)I", at = @At("RETURN"), require = 0)
    private static void vro$storeCachedUsesLeft(ItemStack stack, CallbackInfoReturnable<Integer> cir) {
        if (stack != null && vro$syncTick()) {
            VRO$USES_CACHE.put(stack, cir.getReturnValue());
        }
    }
}
