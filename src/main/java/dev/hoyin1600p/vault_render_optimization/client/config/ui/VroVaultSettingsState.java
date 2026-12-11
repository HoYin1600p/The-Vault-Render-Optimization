package dev.hoyin1600p.vault_render_optimization.client.config.ui;

import dev.hoyin1600p.vault_render_optimization.config.ConfigSettingCatalog;
import dev.hoyin1600p.vault_render_optimization.config.ConfigSettingCatalog.Category;
import dev.hoyin1600p.vault_render_optimization.config.ConfigSettingCatalog.Setting;
import dev.hoyin1600p.vault_render_optimization.config.ConfigSettingStore;
import dev.hoyin1600p.vault_render_optimization.util.ConfigKeys;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * Pure-Java, headless-testable state model for {@link VroVaultSettingsScreen}.
 *
 * <p>Tracks saved vs. draft values, search filtering, expanded descriptions, numeric input
 * validation, defaults/experimental actions, arena restart detection, and GPU benchmark
 * unsaved-edit gating.</p>
 */
final class VroVaultSettingsState {
    static final int SLIDER_MAX_SPAN = 64;

    enum BenchmarkAction {
        NO_WORLD,
        PROMPT_UNSAVED,
        CONFIRM_DIRECT
    }

    record SearchableText(String categoryTitle, String label, String summary, String tooltip) {
    }

    record ValidationResult(boolean valid, Integer parsedValue, int min, int max) {
        static ValidationResult valid(int value, int min, int max) {
            return new ValidationResult(true, value, min, max);
        }

        static ValidationResult invalid(int min, int max) {
            return new ValidationResult(false, null, min, max);
        }
    }

    private final List<Setting> catalog;
    private final Map<Setting, Object> defaultValues;
    private final Map<Setting, int[]> intRanges;
    private final Map<Setting, Object> savedValues = new LinkedHashMap<>();
    private final Map<Setting, Object> draftValues = new LinkedHashMap<>();
    private final Map<Setting, String> numericText = new HashMap<>();
    private final Set<Setting> invalidSettings = new HashSet<>();
    private final Set<Setting> expandedSettings = new HashSet<>();

    private Category activeCategory = Category.GPU;
    private String searchQuery = "";

    VroVaultSettingsState(
            List<Setting> catalog,
            Map<Setting, Object> saved,
            Map<Setting, Object> defaults,
            Map<Setting, int[]> intRanges
    ) {
        this.catalog = List.copyOf(catalog);
        this.defaultValues = Collections.unmodifiableMap(new LinkedHashMap<>(defaults));
        Map<Setting, int[]> rangesCopy = new HashMap<>();
        intRanges.forEach((setting, range) -> {
            if (range != null && range.length >= 2) {
                rangesCopy.put(setting, new int[] {range[0], range[1]});
            }
        });
        this.intRanges = Collections.unmodifiableMap(rangesCopy);
        markSaved(saved);
    }

    static VroVaultSettingsState fromLiveStore() {
        List<Setting> all = ConfigSettingCatalog.all();
        Map<Setting, Object> current = ConfigSettingStore.currentValues();
        Map<Setting, Object> defaults = ConfigSettingStore.defaults();
        Map<Setting, int[]> ranges = new HashMap<>();
        for (Setting setting : all) {
            int[] range = ConfigSettingStore.intRange(setting);
            if (range != null) {
                ranges.put(setting, range);
            }
        }
        return new VroVaultSettingsState(all, current, defaults, ranges);
    }

    Category activeCategory() {
        return activeCategory;
    }

    void setActiveCategory(Category category) {
        if (category != null) {
            this.activeCategory = category;
        }
    }

    String searchQuery() {
        return searchQuery;
    }

    void setSearchQuery(String query) {
        this.searchQuery = query == null ? "" : query;
    }

    boolean isSearching() {
        return !searchQuery.isBlank();
    }

    List<Setting> visibleSettings(Function<Setting, SearchableText> textLookup) {
        String trimmed = searchQuery.trim().toLowerCase(Locale.ROOT);
        if (trimmed.isEmpty()) {
            List<Setting> out = new ArrayList<>();
            for (Setting setting : catalog) {
                if (setting.category() == activeCategory) {
                    out.add(setting);
                }
            }
            return out;
        }
        String[] tokens = trimmed.split("\\s+");
        List<Setting> out = new ArrayList<>();
        for (Setting setting : catalog) {
            SearchableText text = textLookup.apply(setting);
            String haystack = buildHaystack(setting, text);
            boolean matchesAll = true;
            for (String token : tokens) {
                if (!haystack.contains(token)) {
                    matchesAll = false;
                    break;
                }
            }
            if (matchesAll) {
                out.add(setting);
            }
        }
        return out;
    }

    Map<Category, Integer> dirtyCountsByCategory() {
        EnumMap<Category, Integer> counts = new EnumMap<>(Category.class);
        for (Category category : Category.values()) {
            counts.put(category, 0);
        }
        for (Setting setting : catalog) {
            if (isModified(setting)) {
                counts.merge(setting.category(), 1, Integer::sum);
            }
        }
        return counts;
    }

    private static String buildHaystack(Setting setting, SearchableText text) {
        StringBuilder sb = new StringBuilder();
        sb.append(setting.id()).append(' ')
                .append(setting.category().id()).append(' ');
        if (text != null) {
            if (text.categoryTitle() != null) sb.append(text.categoryTitle()).append(' ');
            if (text.label() != null) sb.append(text.label()).append(' ');
            if (text.summary() != null) sb.append(text.summary()).append(' ');
            if (text.tooltip() != null) sb.append(text.tooltip()).append(' ');
        }
        return sb.toString().toLowerCase(Locale.ROOT);
    }

    Object savedValue(Setting setting) {
        return savedValues.get(setting);
    }

    Object draftValue(Setting setting) {
        return draftValues.get(setting);
    }

    Object defaultValue(Setting setting) {
        return defaultValues.get(setting);
    }

    int[] intRange(Setting setting) {
        int[] range = intRanges.get(setting);
        return range == null ? null : new int[] {range[0], range[1]};
    }

    static boolean usesSlider(int[] range) {
        return range != null && range.length >= 2 && (range[1] - range[0]) <= SLIDER_MAX_SPAN;
    }

    static double sliderFraction(int value, int min, int max) {
        if (max <= min) {
            return 0.0;
        }
        double clamped = Math.max(min, Math.min(max, value));
        return (clamped - min) / (double) (max - min);
    }

    static int sliderValueFromFraction(double fraction, int min, int max) {
        if (max <= min) {
            return min;
        }
        double clamped = Math.max(0.0, Math.min(1.0, fraction));
        return min + (int) Math.round(clamped * (max - min));
    }

    boolean isModified(Setting setting) {
        return invalidSettings.contains(setting)
                || !Objects.equals(draftValues.get(setting), savedValues.get(setting));
    }

    boolean isNonDefault(Setting setting) {
        return invalidSettings.contains(setting)
                || !Objects.equals(draftValues.get(setting), defaultValues.get(setting));
    }

    boolean isInvalid(Setting setting) {
        return invalidSettings.contains(setting);
    }

    boolean hasInvalidInputs() {
        return !invalidSettings.isEmpty();
    }

    int dirtyCount() {
        int count = 0;
        for (Setting setting : catalog) {
            if (isModified(setting)) {
                count++;
            }
        }
        return count;
    }

    boolean isDirty() {
        for (Setting setting : catalog) {
            if (isModified(setting)) {
                return true;
            }
        }
        return false;
    }

    boolean canSave() {
        return isDirty() && !hasInvalidInputs();
    }

    Map<Setting, Object> changedValues() {
        Map<Setting, Object> changed = new LinkedHashMap<>();
        for (Setting setting : catalog) {
            Object draft = draftValues.get(setting);
            if (!invalidSettings.contains(setting)
                    && draft != null
                    && !Objects.equals(draft, savedValues.get(setting))) {
                changed.put(setting, draft);
            }
        }
        return changed;
    }

    Map<Setting, Object> defaultPreset() {
        return new LinkedHashMap<>(defaultValues);
    }

    List<Setting> experimentalChanges() {
        return ConfigSettingStore.experimentalChanges(savedValues);
    }

    void toggleBoolean(Setting setting) {
        Object current = draftValues.get(setting);
        boolean next = !(current instanceof Boolean b && b);
        draftValues.put(setting, next);
    }

    void setBoolean(Setting setting, boolean value) {
        draftValues.put(setting, value);
    }

    void cycleEnum(Setting setting, int step) {
        Object def = defaultValues.get(setting);
        if (!(def instanceof Enum<?> defaultEnum)) {
            return;
        }
        Enum<?>[] constants = defaultEnum.getDeclaringClass().getEnumConstants();
        if (constants == null || constants.length == 0) {
            return;
        }
        Object current = draftValues.get(setting);
        int idx = 0;
        for (int i = 0; i < constants.length; i++) {
            if (constants[i] == current) {
                idx = i;
                break;
            }
        }
        int nextIdx = Math.floorMod(idx + step, constants.length);
        draftValues.put(setting, constants[nextIdx]);
    }

    void setInt(Setting setting, int value) {
        int[] range = intRanges.get(setting);
        int clamped = range == null ? value : Math.max(range[0], Math.min(range[1], value));
        draftValues.put(setting, clamped);
        numericText.put(setting, Integer.toString(clamped));
        invalidSettings.remove(setting);
    }

    void stepInt(Setting setting, int delta) {
        Object current = draftValues.get(setting);
        int base = current instanceof Integer i ? i : (defaultValues.get(setting) instanceof Integer d ? d : 0);
        setInt(setting, base + delta);
    }

    String numericInputText(Setting setting) {
        String raw = numericText.get(setting);
        if (raw != null) {
            return raw;
        }
        Object val = draftValues.get(setting);
        return val == null ? "" : val.toString();
    }

    ValidationResult setNumericText(Setting setting, String raw) {
        String text = raw == null ? "" : raw;
        numericText.put(setting, text);
        int[] range = intRanges.get(setting);
        int min = range == null ? Integer.MIN_VALUE : range[0];
        int max = range == null ? Integer.MAX_VALUE : range[1];
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            invalidSettings.add(setting);
            return ValidationResult.invalid(min, max);
        }
        try {
            int parsed = Integer.parseInt(trimmed);
            if (parsed < min || parsed > max) {
                invalidSettings.add(setting);
                return ValidationResult.invalid(min, max);
            }
            draftValues.put(setting, parsed);
            invalidSettings.remove(setting);
            return ValidationResult.valid(parsed, min, max);
        } catch (NumberFormatException bad) {
            invalidSettings.add(setting);
            return ValidationResult.invalid(min, max);
        }
    }

    void resetToDefault(Setting setting) {
        Object def = defaultValues.get(setting);
        if (def != null) {
            draftValues.put(setting, def);
            if (def instanceof Integer) {
                numericText.put(setting, def.toString());
            } else {
                numericText.remove(setting);
            }
            invalidSettings.remove(setting);
        }
    }

    void discardChanges() {
        draftValues.clear();
        draftValues.putAll(savedValues);
        numericText.clear();
        invalidSettings.clear();
    }

    void markSaved(Map<Setting, Object> freshSaved) {
        savedValues.clear();
        savedValues.putAll(freshSaved);
        draftValues.clear();
        draftValues.putAll(freshSaved);
        numericText.clear();
        invalidSettings.clear();
    }

    boolean isExpanded(Setting setting) {
        return expandedSettings.contains(setting);
    }

    void toggleExpanded(Setting setting) {
        if (!expandedSettings.add(setting)) {
            expandedSettings.remove(setting);
        }
    }

    /**
     * Enforces the Opus review rule for the GPU Benchmark action:
     * never silently drop unsaved edits before starting a benchmark.
     */
    BenchmarkAction benchmarkAction(boolean inWorld) {
        if (!inWorld) {
            return BenchmarkAction.NO_WORLD;
        }
        if (isDirty()) {
            return BenchmarkAction.PROMPT_UNSAVED;
        }
        return BenchmarkAction.CONFIRM_DIRECT;
    }

    /** The two arena sizes are captured per arena on its first growth, so they need a world rejoin too. */
    static boolean isArenaSetting(Setting setting) {
        List<String> path = setting.path();
        if (path.isEmpty()) {
            return false;
        }
        String key = path.get(path.size() - 1);
        return key.equals(ConfigKeys.ASYNC_ARENA_GROWTH_DIVISOR)
                || key.equals(ConfigKeys.ASYNC_ARENA_MAX_HEADROOM_MIB);
    }

    static boolean requiresArenaMessage(List<Setting> restartSettings) {
        return restartSettings.stream().anyMatch(VroVaultSettingsState::isArenaSetting);
    }
}
