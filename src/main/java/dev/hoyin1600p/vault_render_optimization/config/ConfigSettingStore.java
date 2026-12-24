package dev.hoyin1600p.vault_render_optimization.config;

import dev.hoyin1600p.vault_render_optimization.VaultRenderOptimization;
import dev.hoyin1600p.vault_render_optimization.compat.immediatelyfast.VroImmediatelyFast;
import dev.hoyin1600p.vault_render_optimization.compat.immediatelyfast.VroImmediatelyFastConfig;
import dev.hoyin1600p.vault_render_optimization.config.ConfigSettingCatalog.Setting;
import dev.hoyin1600p.vault_render_optimization.config.ConfigSettingCatalog.Storage;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Reads, defaults and writes catalog settings. Writing goes through the Forge spec values (or the
 * ImmediatelyFast JSON), checks write results, verifies TOML values against concurrent watcher
 * reloads, re-bakes every live field, and then runs the existing setters whose side effects (cache
 * clears, renderer reloads) matter.
 */
public final class ConfigSettingStore {
    private static final int MAX_REAPPLY_ATTEMPTS = 2;

    public record SaveResult(
            boolean success,
            List<Setting> restartRequired,
            List<Setting> failedSettings,
            String error
    ) {
        public static SaveResult ok(List<Setting> restartRequired) {
            return new SaveResult(true, List.copyOf(restartRequired), List.of(), null);
        }

        public static SaveResult failed(List<Setting> failedSettings, String error) {
            return new SaveResult(false, List.of(), List.copyOf(failedSettings), error);
        }
    }

    private ConfigSettingStore() {
    }

    public static Object defaultValue(Setting setting) {
        if (setting.storage() == Storage.IMMEDIATELY_FAST_JSON) {
            return readJsonField(new VroImmediatelyFastConfig(), setting);
        }
        return valueSpec(setting).getDefault();
    }

    /** Inclusive {min, max} for integer settings, or null when the value is not a ranged integer. */
    public static int[] intRange(Setting setting) {
        if (setting.storage() != Storage.CLIENT_TOML) {
            return null;
        }
        ForgeConfigSpec.Range<?> range = valueSpec(setting).getRange();
        if (range == null || !(range.getMin() instanceof Integer min) || !(range.getMax() instanceof Integer max)) {
            return null;
        }
        return new int[] {min, max};
    }

    /** Current saved values of every setting; the ImmediatelyFast JSON is read from disk once. */
    public static Map<Setting, Object> currentValues() {
        VroImmediatelyFastConfig json = VroImmediatelyFast.readConfigFile();
        Map<Setting, Object> values = new LinkedHashMap<>();
        for (Setting setting : ConfigSettingCatalog.all()) {
            values.put(setting, setting.storage() == Storage.IMMEDIATELY_FAST_JSON
                    ? readJsonField(json, setting)
                    : configValue(setting).get());
        }
        return values;
    }

    /**
     * Boolean settings that ship off, outside Diagnostics and the explicit exclusions: what the
     * Experimental button turns on.
     */
    public static List<Setting> experimentalTargets() {
        return ConfigSettingCatalog.all().stream()
                .filter(setting -> !setting.diagnostics())
                .filter(setting -> !ConfigSettingCatalog.EXPERIMENTAL_EXCLUSIONS.contains(setting.id()))
                .filter(setting -> Boolean.FALSE.equals(defaultValue(setting)))
                .toList();
    }

    /** Experimental targets that are currently off, i.e. the ones Experimental would change. */
    public static List<Setting> experimentalChanges(Map<Setting, Object> current) {
        return experimentalTargets().stream()
                .filter(setting -> !Boolean.TRUE.equals(current.get(setting)))
                .toList();
    }

    public static Map<Setting, Object> defaults() {
        Map<Setting, Object> values = new LinkedHashMap<>();
        for (Setting setting : ConfigSettingCatalog.all()) {
            values.put(setting, defaultValue(setting));
        }
        return values;
    }

    /**
     * Writes the requested values, saves and applies them. Returns the changed settings that need
     * a restart (or rejoin) before they take effect.
     */
    public static List<Setting> apply(Map<Setting, Object> requested) {
        return applyWithResult(requested).restartRequired();
    }

    /**
     * Writes the requested values, checks JSON and TOML write outcomes, verifies and reapplies any
     * TOML value overwritten by a concurrent watcher reload, and returns a structured result.
     */
    public static SaveResult applyWithResult(Map<Setting, Object> requested) {
        Map<Setting, Object> current = currentValues();
        Map<Setting, Object> changed = new LinkedHashMap<>();
        requested.forEach((setting, value) -> {
            if (value != null && !Objects.equals(current.get(setting), value)) {
                changed.put(setting, value);
            }
        });
        if (changed.isEmpty()) {
            return SaveResult.ok(List.of());
        }

        Map<Setting, Object> jsonChanged = new LinkedHashMap<>();
        Map<Setting, Object> tomlChanged = new LinkedHashMap<>();
        for (Map.Entry<Setting, Object> entry : changed.entrySet()) {
            if (entry.getKey().storage() == Storage.IMMEDIATELY_FAST_JSON) {
                jsonChanged.put(entry.getKey(), entry.getValue());
            } else {
                tomlChanged.put(entry.getKey(), entry.getValue());
            }
        }

        List<Setting> failed = new ArrayList<>();
        StringBuilder errorBuilder = new StringBuilder();

        if (!jsonChanged.isEmpty()) {
            VroImmediatelyFastConfig json = VroImmediatelyFast.readConfigFile();
            jsonChanged.forEach((setting, value) -> writeJsonField(json, setting, (Boolean) value));
            if (!VroImmediatelyFast.writeConfigFile(json)) {
                failed.addAll(jsonChanged.keySet());
                appendError(errorBuilder, "Could not write " + VroImmediatelyFast.CONFIG_FILE);
            }
        }

        Map<Setting, Object> tomlPrevious = new LinkedHashMap<>();
        if (!tomlChanged.isEmpty()) {
            tomlChanged.keySet().forEach(setting -> tomlPrevious.put(setting, current.get(setting)));
            try {
                tomlChanged.forEach(ConfigSettingStore::setConfigValue);
                ClientOptimizationConfig.SPEC.save();
                List<Setting> mismatched = verifyAndReapply(
                        tomlChanged,
                        setting -> configValue(setting).get(),
                        ConfigSettingStore::setConfigValue,
                        ClientOptimizationConfig.SPEC::save,
                        MAX_REAPPLY_ATTEMPTS
                );
                if (!mismatched.isEmpty()) {
                    failed.addAll(mismatched);
                    appendError(errorBuilder,
                            "A concurrent config reload reverted " + mismatched.size() + " setting(s).");
                }
            } catch (RuntimeException failure) {
                VaultRenderOptimization.LOGGER.error("Failed to save client configuration TOML", failure);
                // Restore previous in-memory values so retrying the same draft re-attempts persistence.
                tomlPrevious.forEach((setting, prev) -> {
                    if (prev != null) {
                        try {
                            setConfigValue(setting, prev);
                        } catch (RuntimeException restoreFailure) {
                            VaultRenderOptimization.LOGGER.debug(
                                    "Failed to restore previous in-memory value for {}", setting.id(), restoreFailure);
                        }
                    }
                });
                failed.addAll(tomlChanged.keySet());
                String detail = failure.getMessage();
                appendError(errorBuilder, detail == null || detail.isBlank()
                        ? failure.getClass().getSimpleName()
                        : detail);
            }
            try {
                ClientOptimizationConfig.applySavedValues();
            } catch (RuntimeException failure) {
                VaultRenderOptimization.LOGGER.error("Failed to re-bake client configuration values", failure);
            }
            // After the bake, so side effects such as a Create renderer reload see the persisted values.
            tomlChanged.forEach((setting, value) -> {
                if (!failed.contains(setting) && setting.liveSetter() != null) {
                    try {
                        setting.liveSetter().accept(value);
                    } catch (RuntimeException failure) {
                        VaultRenderOptimization.LOGGER.error("Failed to apply live setting {}", setting.id(), failure);
                        failed.add(setting);
                        String detail = failure.getMessage();
                        appendError(errorBuilder, setting.id() + ": " + (detail == null || detail.isBlank()
                                ? failure.getClass().getSimpleName()
                                : detail));
                    }
                }
            });
        }

        if (!failed.isEmpty()) {
            VaultRenderOptimization.LOGGER.warn(
                    "Settings screen failed to save {} of {} changed setting(s): {}",
                    failed.size(), changed.size(), errorBuilder);
            return SaveResult.failed(failed, errorBuilder.toString());
        }

        List<Setting> restart = new ArrayList<>();
        changed.keySet().stream().filter(Setting::restartRequired).forEach(restart::add);
        VaultRenderOptimization.LOGGER.info("Settings screen saved {} changed setting(s)", changed.size());
        return SaveResult.ok(restart);
    }

    /** Re-reads expected values after a save and reapplies any mismatch caused by a watcher race. */
    static <K> List<K> verifyAndReapply(
            Map<K, Object> expected,
            Function<K, Object> reader,
            BiConsumer<K, Object> writer,
            Runnable saver,
            int maxRetries
    ) {
        List<K> mismatched = new ArrayList<>();
        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            mismatched.clear();
            for (Map.Entry<K, Object> entry : expected.entrySet()) {
                if (!Objects.equals(reader.apply(entry.getKey()), entry.getValue())) {
                    mismatched.add(entry.getKey());
                }
            }
            if (mismatched.isEmpty() || attempt == maxRetries) {
                break;
            }
            for (K key : mismatched) {
                writer.accept(key, expected.get(key));
            }
            saver.run();
        }
        return List.copyOf(mismatched);
    }

    private static void appendError(StringBuilder target, String message) {
        if (target.length() > 0) {
            target.append(' ');
        }
        target.append(message);
    }

    private static ForgeConfigSpec.ValueSpec valueSpec(Setting setting) {
        Object spec = ClientOptimizationConfig.SPEC.getSpec().get(setting.path());
        if (!(spec instanceof ForgeConfigSpec.ValueSpec valueSpec)) {
            throw new IllegalStateException("No config value at " + String.join(".", setting.path()));
        }
        return valueSpec;
    }

    static ForgeConfigSpec.ConfigValue<?> configValue(Setting setting) {
        Object value = ClientOptimizationConfig.SPEC.getValues().get(setting.path());
        if (!(value instanceof ForgeConfigSpec.ConfigValue<?> configValue)) {
            throw new IllegalStateException("No config value at " + String.join(".", setting.path()));
        }
        return configValue;
    }

    @SuppressWarnings("unchecked")
    private static void setConfigValue(Setting setting, Object value) {
        ((ForgeConfigSpec.ConfigValue<Object>) configValue(setting)).set(value);
    }

    private static Field jsonField(Setting setting) {
        try {
            return VroImmediatelyFastConfig.class.getField(setting.path().get(0));
        } catch (NoSuchFieldException missing) {
            throw new IllegalStateException("No ImmediatelyFast option " + setting.path().get(0), missing);
        }
    }

    private static Boolean readJsonField(VroImmediatelyFastConfig config, Setting setting) {
        try {
            return jsonField(setting).getBoolean(config);
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static void writeJsonField(VroImmediatelyFastConfig config, Setting setting, boolean value) {
        try {
            jsonField(setting).setBoolean(config, value);
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException(failure);
        }
    }
}
