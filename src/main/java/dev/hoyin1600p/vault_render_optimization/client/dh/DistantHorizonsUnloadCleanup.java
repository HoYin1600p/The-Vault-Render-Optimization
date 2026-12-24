package dev.hoyin1600p.vault_render_optimization.client.dh;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.hoyin1600p.vault_render_optimization.VaultRenderOptimization;
import dev.hoyin1600p.vault_render_optimization.config.ClientOptimizationConfig;
import dev.hoyin1600p.vault_render_optimization.util.ModIds;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Reflection-only cleanup bridge for Distant Horizons 3.x (zero compile-time dependency on DH).
 * Fixes two dimension-unload GPU memory issues:
 * 1. {@code ClientLevelModule.close()} never closes {@code genericRendererRegister}'s
 *    {@code RenderableBoxGroup} vertex containers (1,815+ raw VBOs from clouds/beacons per Overworld load).
 * 2. When entering dimensions where DH rendering is disabled (e.g. Vault Hunters vaults),
 *    {@code RenderThreadTaskHandler} falls back to a 1 Hz timer; ticking it briefly after close
 *    drains queued {@code LodBufferContainer Close} / {@code GLBuffer destroyAsync} deletes promptly.
 */
@Mod.EventBusSubscriber(modid = VaultRenderOptimization.MOD_ID, value = Dist.CLIENT)
public final class DistantHorizonsUnloadCleanup {
    private static final String RENDER_THREAD_TASK_HANDLER_CLASS =
            "com.seibel.distanthorizons.core.render.RenderThreadTaskHandler";
    private static final String UPDATING_DATA_STATE = "UPDATING_DATA";
    private static final int DRAIN_TICKS_AFTER_CLOSE = 120; // ~6 seconds at 20 TPS

    private static final AtomicInteger pendingDrainTicks = new AtomicInteger(0);
    private static final ConcurrentLinkedQueue<DeferredBoxGroup> deferredBoxGroups = new ConcurrentLinkedQueue<>();

    private static volatile boolean reflectionInitialized;
    private static volatile boolean reflectionAvailable;
    private static volatile boolean uploadMethodLookupInitialized;
    private static volatile Object dhUploadMethodDataEnum;
    private static Field genericRendererRegisterField;
    private static Field boxGroupByIdField;
    private static Field vertexBufferContainerField;
    private static Field altVertexBufferContainerField;
    private static Method containerGetStateMethod;
    private static Object renderThreadTaskHandlerInstance;
    private static Method runRenderThreadTasksMethod;
    private static Collection<?> renderThreadQueue;

    private DistantHorizonsUnloadCleanup() {
    }

    public static void onClientLevelModuleCloseHead(Object clientLevelModule) {
        if (!ClientOptimizationConfig.distantHorizonsUnloadCleanup || clientLevelModule == null) {
            return;
        }
        if (!ensureReflection(clientLevelModule.getClass())) {
            return;
        }
        try {
            Object genericHandler = genericRendererRegisterField.get(clientLevelModule);
            if (genericHandler == null) {
                return;
            }
            Object rawMap = boxGroupByIdField.get(genericHandler);
            if (!(rawMap instanceof Map<?, ?> boxGroupMap) || boxGroupMap.isEmpty()) {
                return;
            }
            // Detach groups from rendering/future updates without nulling container fields while
            // DH async workers may still be reading altVertexBufferContainer.
            List<Object> detachedGroups = new ArrayList<>(boxGroupMap.values());
            boxGroupMap.clear();
            if (!detachedGroups.isEmpty()) {
                Runnable closeAll = () -> closeOrDeferGroupsOnRenderThread(detachedGroups);
                if (RenderSystem.isOnRenderThread()) {
                    closeAll.run();
                } else {
                    RenderSystem.recordRenderCall(closeAll::run);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException failure) {
            VaultRenderOptimization.LOGGER.warn("Failed to clean Distant Horizons generic render containers on close",
                    failure);
        }
    }

    public static void onClientLevelModuleCloseTail() {
        if (!ClientOptimizationConfig.distantHorizonsUnloadCleanup) {
            return;
        }
        // Queue a short burst of client-tick drains so queued LodBufferContainer / GLBuffer deletes
        // finish promptly even when the destination dimension disables DH rendering (such as a Vault).
        pendingDrainTicks.set(DRAIN_TICKS_AFTER_CLOSE);
    }

    /**
     * Resolves {@code EDhApiGpuUploadMethod.DATA} reflectively when {@code distant_horizons_mutable_buffer_upload}
     * is enabled and the current method is {@code BUFFER_STORAGE}. Returns {@code null} to keep DH's choice.
     */
    public static Object resolveMutableUploadMethodOverride(Object currentMethod) {
        if (!ClientOptimizationConfig.distantHorizonsMutableBufferUpload || currentMethod == null) {
            return null;
        }
        if (!(currentMethod instanceof Enum<?> enumValue) || !"BUFFER_STORAGE".equals(enumValue.name())) {
            return null;
        }
        if (!uploadMethodLookupInitialized) {
            synchronized (DistantHorizonsUnloadCleanup.class) {
                if (!uploadMethodLookupInitialized) {
                    try {
                        @SuppressWarnings("unchecked")
                        Class<? extends Enum<?>> enumClass = (Class<? extends Enum<?>>) enumValue.getDeclaringClass();
                        for (Enum<?> constant : enumClass.getEnumConstants()) {
                            if ("DATA".equals(constant.name())) {
                                dhUploadMethodDataEnum = constant;
                                break;
                            }
                        }
                    } catch (RuntimeException failure) {
                        VaultRenderOptimization.LOGGER.debug("Could not resolve DH EDhApiGpuUploadMethod.DATA", failure);
                    }
                    uploadMethodLookupInitialized = true;
                }
            }
        }
        return dhUploadMethodDataEnum;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        int remaining = pendingDrainTicks.get();
        boolean hasDeferredGroups = !deferredBoxGroups.isEmpty();
        if (remaining <= 0 && !hasDeferredGroups) {
            return;
        }
        if (!ClientOptimizationConfig.distantHorizonsUnloadCleanup || !isDistantHorizonsLoaded()) {
            pendingDrainTicks.set(0);
            if (hasDeferredGroups) {
                dispatchOnRenderThread(() -> drainDeferredBoxGroupsOnRenderThread(true));
            }
            return;
        }
        if (hasDeferredGroups) {
            dispatchOnRenderThread(() -> drainDeferredBoxGroupsOnRenderThread(false));
        }
        if (remaining <= 0) {
            return;
        }
        if (!ensureTaskHandlerReflection()) {
            pendingDrainTicks.set(0);
            return;
        }
        pendingDrainTicks.decrementAndGet();
        if (renderThreadQueue != null && renderThreadQueue.isEmpty()) {
            return;
        }
        dispatchOnRenderThread(DistantHorizonsUnloadCleanup::drainRenderThreadTasksSafely);
    }

    private static void dispatchOnRenderThread(Runnable task) {
        if (RenderSystem.isOnRenderThread()) {
            task.run();
        } else {
            RenderSystem.recordRenderCall(task::run);
        }
    }

    private static void closeOrDeferGroupsOnRenderThread(List<Object> groups) {
        int closed = 0;
        int deferred = 0;
        Set<AutoCloseable> closedSet = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Object group : groups) {
            if (group == null) {
                continue;
            }
            if (isAltContainerUpdating(group)) {
                deferredBoxGroups.add(new DeferredBoxGroup(group));
                deferred++;
                continue;
            }
            closed += closeGroupContainers(group, closedSet);
        }
        if (deferred > 0) {
            pendingDrainTicks.accumulateAndGet(DRAIN_TICKS_AFTER_CLOSE, Math::max);
        }
        if (closed > 0) {
            VaultRenderOptimization.LOGGER.debug(
                    "Closed {} Distant Horizons generic render vertex containers on level unload", closed);
        }
    }

    private static void drainDeferredBoxGroupsOnRenderThread(boolean forceClose) {
        int batchSize = deferredBoxGroups.size();
        if (batchSize == 0) {
            return;
        }
        int closed = 0;
        Set<AutoCloseable> closedSet = Collections.newSetFromMap(new IdentityHashMap<>());
        for (int i = 0; i < batchSize; i++) {
            DeferredBoxGroup entry = deferredBoxGroups.poll();
            if (entry == null) {
                break;
            }
            if (!forceClose && entry.attempts < DRAIN_TICKS_AFTER_CLOSE && isAltContainerUpdating(entry.group)) {
                entry.attempts++;
                deferredBoxGroups.add(entry);
                continue;
            }
            closed += closeGroupContainers(entry.group, closedSet);
        }
        if (closed > 0) {
            VaultRenderOptimization.LOGGER.debug(
                    "Closed {} deferred Distant Horizons generic render vertex containers after async prep", closed);
        }
    }

    private static boolean isAltContainerUpdating(Object boxGroup) {
        if (boxGroup == null || altVertexBufferContainerField == null || containerGetStateMethod == null) {
            return false;
        }
        try {
            Object container = altVertexBufferContainerField.get(boxGroup);
            if (container == null) {
                return false;
            }
            Object state = containerGetStateMethod.invoke(container);
            return state instanceof Enum<?> stateEnum && UPDATING_DATA_STATE.equals(stateEnum.name());
        } catch (ReflectiveOperationException | RuntimeException failure) {
            VaultRenderOptimization.LOGGER.debug("Could not inspect DH altVertexBufferContainer state", failure);
            return false;
        }
    }

    private static int closeGroupContainers(Object boxGroup, Set<AutoCloseable> closedSet) {
        int closed = 0;
        closed += closeContainerField(boxGroup, vertexBufferContainerField, closedSet);
        closed += closeContainerField(boxGroup, altVertexBufferContainerField, closedSet);
        return closed;
    }

    private static int closeContainerField(Object boxGroup, Field field, Set<AutoCloseable> closedSet) {
        if (boxGroup == null || field == null) {
            return 0;
        }
        try {
            Object container = field.get(boxGroup);
            if (container instanceof AutoCloseable closeable && closedSet.add(closeable)) {
                closeable.close();
                return 1;
            }
        } catch (Exception failure) {
            VaultRenderOptimization.LOGGER.debug("Failed to close Distant Horizons generic container", failure);
        }
        return 0;
    }

    private static final class DeferredBoxGroup {
        final Object group;
        int attempts;

        DeferredBoxGroup(Object group) {
            this.group = group;
        }
    }

    private static void drainRenderThreadTasksSafely() {
        if (renderThreadTaskHandlerInstance == null || runRenderThreadTasksMethod == null) {
            return;
        }
        try {
            runRenderThreadTasksMethod.invoke(renderThreadTaskHandlerInstance);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            VaultRenderOptimization.LOGGER.debug("Failed to drain Distant Horizons render-thread tasks", failure);
            pendingDrainTicks.set(0);
        }
    }

    private static boolean ensureReflection(Class<?> clientLevelModuleClass) {
        if (reflectionInitialized) {
            return reflectionAvailable;
        }
        synchronized (DistantHorizonsUnloadCleanup.class) {
            if (reflectionInitialized) {
                return reflectionAvailable;
            }
            try {
                ClassLoader loader = clientLevelModuleClass.getClassLoader();
                genericRendererRegisterField = clientLevelModuleClass.getDeclaredField("genericRendererRegister");
                genericRendererRegisterField.setAccessible(true);

                Class<?> genericHandlerClass = Class.forName(
                        "com.seibel.distanthorizons.core.render.renderer.GenericRenderHandler", false, loader);
                boxGroupByIdField = genericHandlerClass.getDeclaredField("boxGroupById");
                boxGroupByIdField.setAccessible(true);

                Class<?> boxGroupClass = Class.forName(
                        "com.seibel.distanthorizons.core.render.renderer.RenderableBoxGroup", false, loader);
                vertexBufferContainerField = boxGroupClass.getDeclaredField("vertexBufferContainer");
                vertexBufferContainerField.setAccessible(true);
                altVertexBufferContainerField = boxGroupClass.getDeclaredField("altVertexBufferContainer");
                altVertexBufferContainerField.setAccessible(true);
                try {
                    containerGetStateMethod = altVertexBufferContainerField.getType().getMethod("getState");
                } catch (ReflectiveOperationException ignored) {
                    containerGetStateMethod = null;
                }

                initTaskHandlerReflection(loader);
                reflectionAvailable = true;
            } catch (ReflectiveOperationException | RuntimeException failure) {
                VaultRenderOptimization.LOGGER.debug(
                        "Distant Horizons unload cleanup reflection unavailable for this DH version", failure);
                reflectionAvailable = false;
            }
            reflectionInitialized = true;
            return reflectionAvailable;
        }
    }

    private static boolean ensureTaskHandlerReflection() {
        if (renderThreadTaskHandlerInstance != null && runRenderThreadTasksMethod != null) {
            return true;
        }
        synchronized (DistantHorizonsUnloadCleanup.class) {
            if (renderThreadTaskHandlerInstance != null && runRenderThreadTasksMethod != null) {
                return true;
            }
            try {
                initTaskHandlerReflection(DistantHorizonsUnloadCleanup.class.getClassLoader());
                return renderThreadTaskHandlerInstance != null && runRenderThreadTasksMethod != null;
            } catch (ReflectiveOperationException | RuntimeException failure) {
                return false;
            }
        }
    }

    private static void initTaskHandlerReflection(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> taskHandlerClass = Class.forName(RENDER_THREAD_TASK_HANDLER_CLASS, false, loader);
        Field instanceField = taskHandlerClass.getDeclaredField("INSTANCE");
        instanceField.setAccessible(true);
        renderThreadTaskHandlerInstance = instanceField.get(null);

        runRenderThreadTasksMethod = taskHandlerClass.getDeclaredMethod("runRenderThreadTasks");
        runRenderThreadTasksMethod.setAccessible(true);

        Field queueField = taskHandlerClass.getDeclaredField("RENDER_THREAD_RUNNABLE_QUEUE");
        queueField.setAccessible(true);
        Object rawQueue = queueField.get(null);
        if (rawQueue instanceof Collection<?> collection) {
            renderThreadQueue = collection;
        }
    }

    private static boolean isDistantHorizonsLoaded() {
        ModList modList = ModList.get();
        return modList != null && modList.isLoaded(ModIds.DISTANT_HORIZONS);
    }

    /** Package-private test hook for deterministic unit testing of drain state. */
    static int pendingDrainTicksForTest() {
        return pendingDrainTicks.get();
    }

    /** Package-private test hook for verifying deferred group cleanup without DH classes. */
    static void closeOrDeferGroupsForTest(
            List<Object> groups,
            Field primaryField,
            Field altField,
            Method getStateMethod
    ) {
        vertexBufferContainerField = primaryField;
        altVertexBufferContainerField = altField;
        containerGetStateMethod = getStateMethod;
        closeOrDeferGroupsOnRenderThread(groups);
    }

    /** Package-private test hook for advancing deferred group cleanup. */
    static void drainDeferredGroupsForTest(boolean forceClose) {
        drainDeferredBoxGroupsOnRenderThread(forceClose);
    }

    /** Package-private test hook for inspecting queued deferred groups. */
    static int deferredGroupCountForTest() {
        return deferredBoxGroups.size();
    }

    /** Package-private test hook for resetting state between unit tests. */
    static void resetForTest() {
        pendingDrainTicks.set(0);
        deferredBoxGroups.clear();
        vertexBufferContainerField = null;
        altVertexBufferContainerField = null;
        containerGetStateMethod = null;
    }
}
