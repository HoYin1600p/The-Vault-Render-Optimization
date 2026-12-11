package dev.hoyin1600p.vault_render_optimization.client.config.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.hoyin1600p.vault_render_optimization.client.config.ui.VroVaultSettingsState.BenchmarkAction;
import dev.hoyin1600p.vault_render_optimization.client.config.ui.VroVaultSettingsState.SearchableText;
import dev.hoyin1600p.vault_render_optimization.client.config.ui.VroVaultSettingsState.ValidationResult;
import dev.hoyin1600p.vault_render_optimization.client.update.UpdateNoticeService;
import dev.hoyin1600p.vault_render_optimization.config.ConfigSettingCatalog;
import dev.hoyin1600p.vault_render_optimization.config.ConfigSettingCatalog.Category;
import dev.hoyin1600p.vault_render_optimization.config.ConfigSettingCatalog.Setting;
import dev.hoyin1600p.vault_render_optimization.config.ConfigSettingStore;
import dev.hoyin1600p.vault_render_optimization.config.model.ParticleBillboardOwner;
import dev.hoyin1600p.vault_render_optimization.config.model.UpdateNotice;
import java.util.HashMap;
import java.util.IllegalFormatException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;

class VroVaultSettingsScreenStateTest {
    private static VroVaultSettingsState createDefaultState() {
        List<Setting> all = ConfigSettingCatalog.all();
        Map<Setting, Object> defaults = ConfigSettingStore.defaults();
        Map<Setting, int[]> ranges = new HashMap<>();
        for (Setting setting : all) {
            int[] range = ConfigSettingStore.intRange(setting);
            if (range != null) {
                ranges.put(setting, range);
            }
        }
        return new VroVaultSettingsState(all, defaults, defaults, ranges);
    }

    private static Setting find(String id) {
        return ConfigSettingCatalog.all().stream()
                .filter(s -> s.id().equals(id))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing setting " + id));
    }

    @Test
    void searchFilteringMatchesAcrossCategoriesAndTokens() {
        VroVaultSettingsState state = createDefaultState();
        state.setActiveCategory(Category.GPU);

        // Blank search shows only the active category.
        List<Setting> gpuOnly = state.visibleSettings(s -> new SearchableText(s.category().id(), s.id(), "", ""));
        assertEquals(ConfigSettingCatalog.in(Category.GPU), gpuOnly);

        // Multi-token search filters across all categories.
        state.setSearchQuery("vertical distance");
        List<Setting> verticalMatches = state.visibleSettings(
                s -> new SearchableText(s.category().id(), s.id().replace('_', ' '), "terrain distance", ""));
        assertTrue(verticalMatches.stream().anyMatch(s -> s.id().equals("vertical_distance")));

        // No match returns empty list.
        state.setSearchQuery("zzzz_nonexistent_setting_xyz");
        assertTrue(state.visibleSettings(s -> new SearchableText(s.category().id(), s.id(), "", "")).isEmpty());
    }

    @Test
    void dirtyTrackingEnumCyclingAndPerRowResetWorkCorrectly() {
        VroVaultSettingsState state = createDefaultState();
        assertFalse(state.isDirty());
        assertEquals(0, state.dirtyCount());
        assertFalse(state.canSave());

        Setting gpuModels = find("gpu_entity_models");
        state.toggleBoolean(gpuModels);
        assertTrue(state.isDirty());
        assertTrue(state.isModified(gpuModels));
        assertTrue(state.isNonDefault(gpuModels));
        assertEquals(1, state.dirtyCount());
        assertTrue(state.canSave());
        assertEquals(Map.of(gpuModels, true), state.changedValues());

        // Toggling back clears dirty state.
        state.toggleBoolean(gpuModels);
        assertFalse(state.isDirty());

        // Enum forward & backward wrap-around.
        Setting owner = find("particle_billboard_owner");
        assertEquals(ParticleBillboardOwner.AUTO, state.draftValue(owner));
        state.cycleEnum(owner, 1);
        assertEquals(ParticleBillboardOwner.RENDERER, state.draftValue(owner));
        assertTrue(state.isModified(owner));
        state.cycleEnum(owner, -1);
        assertEquals(ParticleBillboardOwner.AUTO, state.draftValue(owner));
        assertFalse(state.isModified(owner));

        // Reset to default and discard changes.
        state.setBoolean(gpuModels, true);
        state.cycleEnum(owner, -1);
        assertEquals(ParticleBillboardOwner.VRO, state.draftValue(owner));
        assertEquals(2, state.dirtyCount());

        state.resetToDefault(owner);
        assertEquals(ParticleBillboardOwner.AUTO, state.draftValue(owner));
        assertEquals(1, state.dirtyCount());

        state.discardChanges();
        assertFalse(state.isDirty());
        assertEquals(false, state.draftValue(gpuModels));
    }

    @Test
    void numericValidationBlocksSaveUntilInRange() {
        VroVaultSettingsState state = createDefaultState();
        Setting vertical = find("vertical_distance");
        Setting maxRetained = find("vertex_buffer_max_retained_mib");

        assertTrue(VroVaultSettingsState.usesSlider(state.intRange(vertical)));
        assertFalse(VroVaultSettingsState.usesSlider(state.intRange(maxRetained)));

        // Invalid inputs block saving while marking dirty.
        ValidationResult empty = state.setNumericText(maxRetained, "");
        assertFalse(empty.valid());
        assertTrue(state.isInvalid(maxRetained));
        assertTrue(state.hasInvalidInputs());
        assertTrue(state.isDirty());
        assertFalse(state.canSave());

        ValidationResult alpha = state.setNumericText(maxRetained, "12a");
        assertFalse(alpha.valid());
        assertTrue(state.hasInvalidInputs());

        ValidationResult tooLow = state.setNumericText(maxRetained, "0");
        assertFalse(tooLow.valid());
        assertTrue(state.hasInvalidInputs());

        ValidationResult tooHigh = state.setNumericText(maxRetained, "9999");
        assertFalse(tooHigh.valid());
        assertTrue(state.hasInvalidInputs());

        // Valid in-range value clears invalid state and enables save.
        ValidationResult ok = state.setNumericText(maxRetained, "64");
        assertTrue(ok.valid());
        assertEquals(64, ok.parsedValue());
        assertFalse(state.hasInvalidInputs());
        assertTrue(state.canSave());
        assertEquals(64, state.draftValue(maxRetained));

        // Slider conversion round-trip.
        int sliderVal = VroVaultSettingsState.sliderValueFromFraction(0.5, 1, 64);
        assertTrue(sliderVal >= 1 && sliderVal <= 64);
        assertEquals(0.0, VroVaultSettingsState.sliderFraction(1, 1, 64), 0.0001);
        assertEquals(1.0, VroVaultSettingsState.sliderFraction(64, 1, 64), 0.0001);
    }

    @Test
    void defaultsAndExperimentalPresetsReflectCatalog() {
        VroVaultSettingsState state = createDefaultState();
        assertEquals(ConfigSettingCatalog.all().size(), state.defaultPreset().size());

        List<Setting> expFromDefaults = state.experimentalChanges();
        assertFalse(expFromDefaults.isEmpty());
        assertEquals(ConfigSettingStore.experimentalTargets(), expFromDefaults);

        // Once all experimental settings are saved as true, no further experimental changes remain.
        Map<Setting, Object> allExpOn = new LinkedHashMap<>(state.defaultPreset());
        for (Setting s : ConfigSettingStore.experimentalTargets()) {
            allExpOn.put(s, true);
        }
        state.markSaved(allExpOn);
        assertTrue(state.experimentalChanges().isEmpty());
    }

    @Test
    void gpuBenchmarkGatingNeverSilentlyDropsUnsavedEdits() {
        VroVaultSettingsState state = createDefaultState();

        // Title screen (not in world) always guards with NO_WORLD, whether clean or dirty.
        assertEquals(BenchmarkAction.NO_WORLD, state.benchmarkAction(false));

        // In-world and clean -> direct benchmark confirm dialog.
        assertEquals(BenchmarkAction.CONFIRM_DIRECT, state.benchmarkAction(true));

        // In-world with unsaved edit -> MUST prompt Save & Run / Discard & Run / Cancel.
        Setting ifSetting = find("hud_batching");
        state.toggleBoolean(ifSetting);
        assertEquals(BenchmarkAction.NO_WORLD, state.benchmarkAction(false));
        assertEquals(BenchmarkAction.PROMPT_UNSAVED, state.benchmarkAction(true));

        // After discarding or saving, direct confirm is restored.
        state.discardChanges();
        assertEquals(BenchmarkAction.CONFIRM_DIRECT, state.benchmarkAction(true));
    }

    @Test
    void arenaSettingRestartNoticeFlagMatchesTheTwoArenaOptions() {
        Setting divisor = find("async_arena_growth_divisor");
        Setting headroom = find("async_arena_max_headroom_mib");
        Setting compare = find("compare_mode");
        Setting gpu = find("gpu_entity_models");

        assertTrue(VroVaultSettingsState.isArenaSetting(divisor));
        assertTrue(VroVaultSettingsState.isArenaSetting(headroom));
        assertFalse(VroVaultSettingsState.isArenaSetting(compare));
        assertFalse(VroVaultSettingsState.isArenaSetting(gpu));

        assertTrue(VroVaultSettingsState.requiresArenaMessage(List.of(compare, divisor)));
        assertTrue(VroVaultSettingsState.requiresArenaMessage(List.of(headroom)));
        assertFalse(VroVaultSettingsState.requiresArenaMessage(List.of(compare, gpu)));
        assertNotEquals(divisor, headroom);
    }

    @Test
    void updateBadgeFormatsCriticalAndNormalNoticesAndValidatesCurseForgeUrls() throws Exception {
        com.google.gson.JsonObject lang;
        try (var stream = VroVaultSettingsScreenStateTest.class.getResourceAsStream(
                "/assets/vault_render_optimization/lang/en_us.json")) {
            lang = com.google.gson.JsonParser.parseReader(
                    new java.io.InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8)
            ).getAsJsonObject();
        }
        java.util.function.BiFunction<String, Object[], String> english = (key, args) -> {
            String template = lang.has(key) ? lang.get(key).getAsString() : key;
            try {
                return String.format(Locale.ROOT, template, args == null ? new Object[0] : args);
            } catch (IllegalFormatException ignored) {
                return "Format error: " + template;
            }
        };

        UpdateNotice critical = new UpdateNotice(
                "vault_render_optimization",
                "Vault Render Optimization",
                "2.1.1",
                UpdateNotice.Severity.CRITICAL,
                "Restores HUD batching on Vault 3.22.4",
                "https://www.curseforge.com/minecraft/mc-mods/the-vault-render-optimization"
        );
        UpdateNotice normal = new UpdateNotice(
                "vault_render_optimization",
                "Vault Render Optimization",
                "2.1.1",
                UpdateNotice.Severity.NORMAL,
                "",
                "https://curseforge.com/minecraft/mc-mods/the-vault-render-optimization"
        );

        assertEquals("Critical Update (v2.1.1) - Restores HUD batching on Vault 3.22.4",
                VroVaultSettingsScreen.formatUpdateBadgeLabel(critical, english));
        assertEquals("Update Available (v2.1.1)",
                VroVaultSettingsScreen.formatUpdateBadgeLabel(normal, english));

        assertTrue(UpdateNoticeService.isSafeDownloadUrl(critical.downloadUrl()));
        assertTrue(UpdateNoticeService.isSafeDownloadUrl(normal.downloadUrl()));
        assertFalse(UpdateNoticeService.isSafeDownloadUrl("http://www.curseforge.com/minecraft/mc-mods/the-vault-render-optimization"));
        assertFalse(UpdateNoticeService.isSafeDownloadUrl("https://example.com/vro"));
        assertFalse(UpdateNoticeService.isSafeDownloadUrl("not a uri"));
        assertFalse(UpdateNoticeService.isSafeDownloadUrl(null));
    }
}
