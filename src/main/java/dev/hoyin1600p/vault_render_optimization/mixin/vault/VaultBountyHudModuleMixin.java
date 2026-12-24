package dev.hoyin1600p.vault_render_optimization.mixin.vault;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.hoyin1600p.vault_render_optimization.client.hud.VaultHudCacheCleanup;
import dev.hoyin1600p.vault_render_optimization.config.ClientOptimizationConfig;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Caches {@code BountyHudModule.collectLines} per player game tick (and GUI dimensions) instead of
 * re-splitting bounty text and allocating Streams 5 times per render frame across {@code baseWidth},
 * {@code baseHeight}, and {@code renderModule}.
 */
@Pseudo
@Mixin(targets = "iskallia.vault.client.render.hud.module.BountyHudModule", remap = false)
public abstract class VaultBountyHudModuleMixin {
    @Unique
    private static final AtomicBoolean VRO$CLEANUP_REGISTERED = new AtomicBoolean();

    @Unique
    private static final AtomicInteger VRO$CLEAR_EPOCH = new AtomicInteger();

    @Unique
    private static Class<?> vro$contextClass;

    @Unique
    private static Method vro$isEditingMethod;

    @Unique
    private List<?> vro$cachedLines;

    @Unique
    private int vro$cachedTick = Integer.MIN_VALUE;

    @Unique
    private int vro$cachedGuiWidth;

    @Unique
    private int vro$cachedGuiHeight;

    @Unique
    private int vro$seenEpoch = -1;

    @Unique
    private WeakReference<Player> vro$cachedPlayer = new WeakReference<>(null);

    @Unique
    private static void vro$ensureCleanupRegistered() {
        if (VRO$CLEANUP_REGISTERED.compareAndSet(false, true)) {
            VaultHudCacheCleanup.register(VRO$CLEAR_EPOCH::incrementAndGet);
        }
    }

    @Unique
    private void vro$clearIfStaleEpoch() {
        int epoch = VRO$CLEAR_EPOCH.get();
        if (vro$seenEpoch != epoch) {
            vro$clearInstanceCache();
            vro$seenEpoch = epoch;
        }
    }

    @Unique
    private void vro$clearInstanceCache() {
        vro$cachedLines = null;
        vro$cachedTick = Integer.MIN_VALUE;
        if (vro$cachedPlayer.get() != null) {
            vro$cachedPlayer = new WeakReference<>(null);
        }
    }

    @Unique
    private static Boolean vro$isEditing(Object context) {
        if (context == null) {
            return null;
        }
        try {
            Class<?> cls = context.getClass();
            if (cls != vro$contextClass) {
                Method method = cls.getMethod("isEditing");
                method.setAccessible(true);
                vro$contextClass = cls;
                vro$isEditingMethod = method;
            }
            if (vro$isEditingMethod == null) {
                return null;
            }
            Object result = vro$isEditingMethod.invoke(context);
            return result instanceof Boolean b ? b : null;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return null;
        }
    }

    @Inject(method = "collectLines", at = @At("HEAD"), cancellable = true, require = 0)
    private void vro$reuseCollectedLines(@Coerce Object context, CallbackInfoReturnable<List<?>> cir) {
        vro$ensureCleanupRegistered();
        if (!RenderSystem.isOnRenderThread()) {
            return;
        }
        vro$clearIfStaleEpoch();
        if (!ClientOptimizationConfig.optimizationsEnabled()
                || !ClientOptimizationConfig.vaultHudDataCaches) {
            vro$clearInstanceCache();
            return;
        }
        Boolean editing = vro$isEditing(context);
        if (editing == null || editing) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null) {
            vro$clearInstanceCache();
            return;
        }
        int tick = player.tickCount;
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();
        if (vro$cachedLines != null
                && tick == vro$cachedTick
                && player == vro$cachedPlayer.get()
                && w == vro$cachedGuiWidth
                && h == vro$cachedGuiHeight) {
            cir.setReturnValue(vro$cachedLines);
        }
    }

    @Inject(method = "collectLines", at = @At("RETURN"), require = 0)
    private void vro$storeCollectedLines(@Coerce Object context, CallbackInfoReturnable<List<?>> cir) {
        vro$ensureCleanupRegistered();
        if (!RenderSystem.isOnRenderThread()) {
            return;
        }
        vro$clearIfStaleEpoch();
        if (!ClientOptimizationConfig.optimizationsEnabled()
                || !ClientOptimizationConfig.vaultHudDataCaches) {
            vro$clearInstanceCache();
            return;
        }
        Boolean editing = vro$isEditing(context);
        if (editing == null || editing) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null) {
            vro$clearInstanceCache();
            return;
        }
        vro$cachedLines = cir.getReturnValue();
        vro$cachedTick = player.tickCount;
        vro$cachedPlayer = new WeakReference<>(player);
        vro$cachedGuiWidth = mc.getWindow().getGuiScaledWidth();
        vro$cachedGuiHeight = mc.getWindow().getGuiScaledHeight();
    }
}
