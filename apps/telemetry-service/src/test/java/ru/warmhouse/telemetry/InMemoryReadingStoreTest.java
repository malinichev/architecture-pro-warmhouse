package ru.warmhouse.telemetry;

import static ru.warmhouse.telemetry.TestRunner.assertEquals;
import static ru.warmhouse.telemetry.TestRunner.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Проверяет хранилище показаний. */
public final class InMemoryReadingStoreTest {

    private InMemoryReadingStoreTest() {
    }

    private static TelemetryReading reading(String deviceId, String timestamp, double value) {
        return new TelemetryReading(
                deviceId, "temperature", value, "°C", Instant.parse(timestamp), "Living Room", "test");
    }

    public static void run(TestRunner runner) {
        runner.test("store keeps the last reading per device", () -> {
            InMemoryReadingStore store = new InMemoryReadingStore(100);

            store.add(reading("1", "2026-01-15T09:00:00Z", 20.0));
            store.add(reading("1", "2026-01-15T09:01:00Z", 21.0));

            Optional<TelemetryReading> last = store.last("1");
            assertTrue(last.isPresent(), "last reading must be present");
            assertEquals(21.0, last.get().getValue(), 0.0001);
            assertEquals(2, store.size());
        });

        runner.test("store returns history in chronological order", () -> {
            InMemoryReadingStore store = new InMemoryReadingStore(100);
            store.add(reading("1", "2026-01-15T09:00:00Z", 20.0));
            store.add(reading("1", "2026-01-15T09:01:00Z", 21.0));
            store.add(reading("1", "2026-01-15T09:02:00Z", 22.0));

            List<TelemetryReading> history = store.history("1", 2);

            assertEquals(2, history.size());
            assertEquals(21.0, history.get(0).getValue(), 0.0001);
            assertEquals(22.0, history.get(1).getValue(), 0.0001);
        });

        runner.test("store isolates devices from each other", () -> {
            InMemoryReadingStore store = new InMemoryReadingStore(100);
            store.add(reading("1", "2026-01-15T09:00:00Z", 20.0));
            store.add(reading("2", "2026-01-15T09:00:00Z", 30.0));

            assertEquals(20.0, store.last("1").orElseThrow().getValue(), 0.0001);
            assertEquals(30.0, store.last("2").orElseThrow().getValue(), 0.0001);
        });

        runner.test("store drops the oldest reading above the limit", () -> {
            InMemoryReadingStore store = new InMemoryReadingStore(2);
            store.add(reading("1", "2026-01-15T09:00:00Z", 20.0));
            store.add(reading("1", "2026-01-15T09:01:00Z", 21.0));
            store.add(reading("1", "2026-01-15T09:02:00Z", 22.0));

            List<TelemetryReading> history = store.history("1", 10);

            assertEquals(2, history.size());
            assertEquals(21.0, history.get(0).getValue(), 0.0001);
            assertEquals(2, store.size());
        });
    }
}
