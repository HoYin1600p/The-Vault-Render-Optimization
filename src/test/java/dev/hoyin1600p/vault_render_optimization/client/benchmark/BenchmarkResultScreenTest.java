package dev.hoyin1600p.vault_render_optimization.client.benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class BenchmarkResultScreenTest {
    private static final long MS = 1_000_000L;

    @Test
    void relativeGainPercentUsesReplacedStateAsBaseline() {
        // ON=100, OFF=80: recommending ON improves FPS by +25%.
        BenchmarkVerdict onWins = BenchmarkVerdict.from(100, 80, 80, 100);
        assertEquals(25.0, BenchmarkResultScreen.relativeGainPercent(onWins, true), 1e-9);

        // ON=80, OFF=100: recommending OFF replaces ON (80) with OFF (100) -> +25% (not -20%).
        BenchmarkVerdict offWins = BenchmarkVerdict.from(80, 100, 100, 80);
        assertEquals(25.0, BenchmarkResultScreen.relativeGainPercent(offWins, false), 1e-9);

        // Confirmation slower: proposed=90, original=100 -> -10%.
        BenchmarkVerdict confirmSlower = BenchmarkVerdict.from(90, 100, 100, 90);
        assertEquals(-10.0, BenchmarkResultScreen.relativeGainPercent(confirmSlower, true), 1e-9);
    }

    @Test
    void outcomeRequiresPositiveUnnoisyConfirmation() {
        BenchmarkRunner improved = runWithConfirmation(5, 10);
        assertEquals(BenchmarkResultScreen.Outcome.CONFIRMED_IMPROVEMENT,
                BenchmarkResultScreen.outcome(improved, true));

        BenchmarkRunner slower = runWithConfirmation(12, 10);
        assertEquals(BenchmarkResultScreen.Outcome.SLOWER,
                BenchmarkResultScreen.outcome(slower, true));

        BenchmarkRunner flat = runWithConfirmation(10, 10);
        assertEquals(BenchmarkResultScreen.Outcome.INCONCLUSIVE,
                BenchmarkResultScreen.outcome(flat, true));

        assertEquals(BenchmarkResultScreen.Outcome.NO_CHANGE,
                BenchmarkResultScreen.outcome(improved, false));
    }

    private static BenchmarkRunner runWithConfirmation(int confirmOnIntervalMs, int confirmOffIntervalMs) {
        AtomicLong clock = new AtomicLong();
        class FakeToggle implements BenchmarkToggle {
            boolean value;
            public String id() { return "a"; }
            public String displayName() { return "a"; }
            public boolean current() { return value; }
            public void applySession(boolean enabled) { value = enabled; }
            public boolean available() { return true; }
        }
        FakeToggle toggle = new FakeToggle();
        BenchmarkRunner runner = new BenchmarkRunner(
                List.of(toggle), clock::get, new BenchmarkPlan(20 * MS, 40 * MS));
        runner.start();
        for (int i = 0; runner.active() && i < 100; i++) {
            BenchmarkStep step = runner.step();
            int interval;
            if (step.confirm()) {
                interval = step.enabled() ? confirmOnIntervalMs : confirmOffIntervalMs;
            } else if (step.toggleId().equals("ALL")) {
                interval = 10;
            } else {
                interval = step.enabled() ? 5 : 10;
            }
            clock.addAndGet(20 * MS);
            runner.onFrame(clock.get(), true, false);
            for (int ms = 0; ms < 40; ms += interval) {
                clock.addAndGet(interval * MS);
                runner.onFrame(clock.get(), true, false);
            }
        }
        return runner;
    }
}
