package dev.hoyin1600p.vault_render_optimization.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ConfigSettingStoreTest {
    @Test
    void verifyAndReapplyFixesTransientWatcherOverwrite() {
        Map<String, Object> store = new LinkedHashMap<>();
        store.put("a", false); // Overwritten by concurrent watcher load.
        store.put("b", true);
        Map<String, Object> expected = Map.of("a", true, "b", true);
        AtomicInteger saves = new AtomicInteger();

        List<String> mismatched = ConfigSettingStore.verifyAndReapply(
                expected,
                store::get,
                store::put,
                saves::incrementAndGet,
                2
        );

        assertTrue(mismatched.isEmpty());
        assertEquals(true, store.get("a"));
        assertEquals(true, store.get("b"));
        assertEquals(1, saves.get());
    }

    @Test
    void verifyAndReapplyReportsPersistentMismatchAfterMaxRetries() {
        Map<String, Object> expected = Map.of("a", true);
        AtomicInteger saves = new AtomicInteger();

        List<String> mismatched = ConfigSettingStore.verifyAndReapply(
                expected,
                key -> false,
                (key, value) -> { },
                saves::incrementAndGet,
                2
        );

        assertEquals(List.of("a"), mismatched);
        assertEquals(2, saves.get());
    }
}
