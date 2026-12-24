package dev.hoyin1600p.vault_render_optimization.client;

import dev.hoyin1600p.vault_render_optimization.VaultRenderOptimization;
import dev.hoyin1600p.vault_render_optimization.client.chunk.terrain.RegionDrawBatchCacheRegistry;
import dev.hoyin1600p.vault_render_optimization.client.chunk.terrain.ShadowChunkGraphCache;
import dev.hoyin1600p.vault_render_optimization.client.create.CreateContraptionWorldCleanup;
import dev.hoyin1600p.vault_render_optimization.client.create.FlywheelGpuCleanup;
import dev.hoyin1600p.vault_render_optimization.client.hud.VaultHudCacheCleanup;
import dev.hoyin1600p.vault_render_optimization.client.staticvbo.StaticVboRegistry;
import dev.hoyin1600p.vault_render_optimization.mixin.CreateAdditionEnergyNetworkManagerAccessor;
import dev.hoyin1600p.vault_render_optimization.mixin.PowahCableNetAccessor;
import dev.hoyin1600p.vault_render_optimization.mixin.VaultLootBeamsCacheAccessor;
import dev.hoyin1600p.vault_render_optimization.util.ModIds;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;

@Mod.EventBusSubscriber(modid = VaultRenderOptimization.MOD_ID, value = Dist.CLIENT)
public final class LevelStateCleanup {
    public static volatile Object cachedLearnedAbilities;

    private LevelStateCleanup() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onWorldUnload(WorldEvent.Unload event) {
        LevelAccessor world = event.getWorld();
        if (world == null || !world.isClientSide()) {
            return;
        }

        cachedLearnedAbilities = null;
        StaticVboRegistry.onLevelUnload();
        RegionDrawBatchCacheRegistry.clearAll();
        ShadowChunkGraphCache.invalidateAll();
        VaultHudCacheCleanup.onWorldUnload();

        if (FlywheelGpuCleanup.shouldFixFlywheelLeaks() && ModList.get().isLoaded(ModIds.CREATE)) {
            CreateContraptionWorldCleanup.clearFallbackMeshesOnUnload();
        }


        if (ModList.get().isLoaded(ModIds.CREATE_ADDITION)) {
            removeWorld(CreateAdditionEnergyNetworkManagerAccessor.vaultRenderOptimization$getInstances(), world,
                    "Create Addition energy networks");
        }

        if (ModList.get().isLoaded(ModIds.POWAH)) {
            removeWorld(PowahCableNetAccessor.vaultRenderOptimization$getLoadedCables(), world,
                    "Powah cable networks");
        }

        if (ModList.get().isLoaded(ModIds.VAULT_LOOT_BEAMS) && !ModList.get().isLoaded(ModIds.UNOBTAINIUM)) {
            Map<?, ?> tooltipCache = VaultLootBeamsCacheAccessor.vaultRenderOptimization$getTooltipCache();
            if (tooltipCache != null && !tooltipCache.isEmpty()) {
                int entries = tooltipCache.size();
                tooltipCache.clear();
                VaultRenderOptimization.LOGGER.debug(
                        "Released {} Vault Loot Beams tooltip entries for an unloaded world", entries);
            }
        }
    }

    private static void removeWorld(Map<Object, Object> worlds, Object world, String description) {
        if (worlds != null && worlds.remove(world) != null) {
            VaultRenderOptimization.LOGGER.debug("Released {} for an unloaded world", description);
        }
    }
}
