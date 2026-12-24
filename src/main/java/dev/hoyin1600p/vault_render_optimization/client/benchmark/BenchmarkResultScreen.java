package dev.hoyin1600p.vault_render_optimization.client.benchmark;

import dev.hoyin1600p.vault_render_optimization.config.ConfigSettingCatalog;
import dev.hoyin1600p.vault_render_optimization.config.ConfigSettingCatalog.Category;
import dev.hoyin1600p.vault_render_optimization.config.ConfigSettingCatalog.Setting;
import dev.hoyin1600p.vault_render_optimization.config.ConfigSettingStore;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.network.chat.TranslatableComponent;

/** The dialog shown when a GPU benchmark finishes. Its recommended changes are saved only on Apply. */
public final class BenchmarkResultScreen {
    enum Outcome {
        NO_CHANGE,
        CONFIRMED_IMPROVEMENT,
        SLOWER,
        INCONCLUSIVE
    }

    private BenchmarkResultScreen() {
    }

    public static Screen create(BenchmarkRunner runner) {
        Map<Setting, Object> changes = changes(runner.recommendations());
        Component title = new TranslatableComponent("vro.benchmark.result.title");
        Outcome outcome = outcome(runner, !changes.isEmpty());
        return switch (outcome) {
            case NO_CHANGE -> new AlertScreen(BenchmarkResultScreen::close, title,
                    new TranslatableComponent("vro.benchmark.result.none"));
            case SLOWER -> new AlertScreen(BenchmarkResultScreen::close, title,
                    new TranslatableComponent("vro.benchmark.result.slower",
                            percent(relativeGainPercent(runner.confirmation(), true))));
            case INCONCLUSIVE -> new AlertScreen(BenchmarkResultScreen::close, title,
                    new TranslatableComponent("vro.benchmark.result.inconclusive",
                            runner.confirmation() == null
                                    ? "N/A"
                                    : percent(relativeGainPercent(runner.confirmation(), true))));
            case CONFIRMED_IMPROVEMENT -> new ConfirmScreen(apply -> {
                if (apply) {
                    ConfigSettingStore.SaveResult saved = ConfigSettingStore.applyWithResult(changes);
                    if (!saved.success()) {
                        Minecraft.getInstance().setScreen(new AlertScreen(
                                BenchmarkResultScreen::close,
                                new TranslatableComponent("vro.config.dialog.save_failed.title"),
                                new TextComponent(saved.error() == null ? "Failed to save settings." : saved.error())));
                        return;
                    }
                }
                close();
            }, title, message(runner, changes), new TranslatableComponent("vro.benchmark.result.apply"),
                    new TranslatableComponent("vro.benchmark.result.keep"));
        };
    }

    static Outcome outcome(BenchmarkRunner runner, boolean hasChanges) {
        if (!hasChanges || runner.noChangeRecommended()) {
            return Outcome.NO_CHANGE;
        }
        BenchmarkVerdict confirmation = runner.confirmation();
        if (confirmation == null) {
            return Outcome.INCONCLUSIVE;
        }
        if (confirmation.recommendation() == BenchmarkVerdict.Recommendation.OFF) {
            return Outcome.SLOWER;
        }
        if (!confirmation.noisy() && confirmation.recommendation() == BenchmarkVerdict.Recommendation.ON) {
            return Outcome.CONFIRMED_IMPROVEMENT;
        }
        return Outcome.INCONCLUSIVE;
    }

    /** Gain percentage relative to the state being replaced (OFF when recommending ON, ON when recommending OFF). */
    static double relativeGainPercent(BenchmarkVerdict verdict, boolean recommendedEnabled) {
        double baseline = recommendedEnabled ? verdict.medianFpsOff() : verdict.medianFpsOn();
        double target = recommendedEnabled ? verdict.medianFpsOn() : verdict.medianFpsOff();
        return (target / baseline - 1.0) * 100.0;
    }

    /** Each recommended GPU switch whose saved value differs from the recommendation. */
    static Map<Setting, Object> changes(BenchmarkRecommendations.Resolved recommendations) {
        Map<Setting, Object> changes = new LinkedHashMap<>();
        if (recommendations == null) return changes;
        Map<Setting, Object> saved = ConfigSettingStore.currentValues();
        recommendations.states().forEach((id, enabled) -> {
            for (Setting setting : ConfigSettingCatalog.in(Category.GPU)) {
                if (setting.id().equals(id) && !Objects.equals(saved.get(setting), enabled)) {
                    changes.put(setting, enabled);
                }
            }
        });
        return changes;
    }

    private static Component message(BenchmarkRunner runner, Map<Setting, Object> changes) {
        MutableComponent text = new TranslatableComponent("vro.benchmark.result.changes");
        changes.forEach((setting, enabled) -> {
            boolean recommendedEnabled = Boolean.TRUE.equals(enabled);
            text.append("\n- ").append(new TranslatableComponent(setting.labelKey())).append(": ")
                    .append(recommendedEnabled ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF);
            for (BenchmarkRunner.ToggleResult result : runner.results()) {
                if (result.id().equals(setting.id())) {
                    text.append(" (" + percent(relativeGainPercent(result.verdict(), recommendedEnabled)) + ")");
                }
            }
        });
        if (runner.confirmation() != null) {
            text.append("\n\n").append(new TranslatableComponent("vro.benchmark.result.together",
                    percent(relativeGainPercent(runner.confirmation(), true))));
        }
        return text;
    }

    private static String percent(double gainPercent) {
        return String.format(Locale.ROOT, "%+.0f%% FPS", gainPercent);
    }

    private static void close() {
        Minecraft.getInstance().setScreen(null);
    }
}
