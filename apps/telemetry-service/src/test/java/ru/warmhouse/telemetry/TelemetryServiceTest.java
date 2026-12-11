package ru.warmhouse.telemetry;

import static ru.warmhouse.telemetry.TestRunner.assertEquals;
import static ru.warmhouse.telemetry.TestRunner.assertThrows;
import static ru.warmhouse.telemetry.TestRunner.assertTrue;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

/** Проверяет сценарии телеметрии на подменённых внешних сервисах. */
public final class TelemetryServiceTest {

    private TelemetryServiceTest() {
    }

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-01-15T09:35:00Z"), ZoneOffset.UTC);

    private static final class FakeDirectory implements DeviceDirectory {
        private final List<DeviceRef> devices;
        private final RuntimeException error;

        FakeDirectory(List<DeviceRef> devices, RuntimeException error) {
            this.devices = devices;
            this.error = error;
        }

        @Override
        public List<DeviceRef> listDevices() {
            if (error != null) {
                throw error;
            }
            return devices;
        }
    }

    private static final class FakeSource implements TemperatureSource {
        private final double value;
        private boolean failing;
        private String failingDeviceId;
        private int calls;

        FakeSource(double value, boolean failing) {
            this.value = value;
            this.failing = failing;
        }

        void failFor(String deviceId) {
            this.failingDeviceId = deviceId;
        }

        @Override
        public TelemetryReading read(DeviceRef device) throws IOException {
            calls++;
            if (failing || device.getId().equals(failingDeviceId)) {
                throw new IOException("temperature-api is down");
            }
            return new TelemetryReading(
                    device.getId(), "temperature", value, "°C",
                    Instant.parse("2026-01-15T09:34:58Z"), device.getLocation(), "temperature-api");
        }
    }

    private static DeviceRef device(String id) {
        return new DeviceRef(id, "Device " + id, "temperature", "Living Room", List.of("temperature"));
    }

    private static TelemetryService service(
            List<DeviceRef> devices,
            FakeSource source,
            InMemoryReadingStore store,
            RuntimeException directoryError) {
        return new TelemetryService(
                store,
                new FakeDirectory(devices, directoryError),
                source,
                CLOCK);
    }

    public static void run(TestRunner runner) {
        runner.test("latest fetches a fresh reading and stores it", () -> {
            FakeSource source = new FakeSource(21.5, false);
            InMemoryReadingStore store = new InMemoryReadingStore(100);
            TelemetryService service = service(List.of(device("1")), source, store, null);

            TelemetryReading reading = service.latest("1");

            assertEquals(21.5, reading.getValue(), 0.0001);
            assertEquals(1, source.calls);
            assertEquals(1, store.size());
        });

        runner.test("latest returns the stored reading when the sensor is unavailable", () -> {
            InMemoryReadingStore store = new InMemoryReadingStore(100);
            store.add(new TelemetryReading(
                    "1", "temperature", 19.0, "°C",
                    Instant.parse("2026-01-15T09:00:00Z"), "Living Room", "temperature-api"));
            FakeSource source = new FakeSource(21.5, true);
            TelemetryService service = service(List.of(device("1")), source, store, null);

            TelemetryReading reading = service.latest("1");

            assertEquals(19.0, reading.getValue(), 0.0001);
        });

        runner.test("latest fails when there is nothing to fall back to", () -> {
            FakeSource source = new FakeSource(21.5, true);
            TelemetryService service = service(
                    List.of(device("1")), source, new InMemoryReadingStore(100), null);

            assertThrows(UpstreamUnavailableException.class, () -> service.latest("1"));
        });

        runner.test("latest returns not found for an unknown device", () -> {
            FakeSource source = new FakeSource(21.5, false);
            TelemetryService service = service(
                    List.of(device("1")), source, new InMemoryReadingStore(100), null);

            assertThrows(NotFoundException.class, () -> service.latest("999"));
        });

        runner.test("latest reports unavailable device directory", () -> {
            FakeSource source = new FakeSource(21.5, false);
            TelemetryService service = service(
                    List.of(), source, new InMemoryReadingStore(100),
                    new IllegalStateException("device-service is down"));

            assertThrows(UpstreamUnavailableException.class, () -> service.latest("1"));
        });

        runner.test("history validates the limit", () -> {
            TelemetryService service = service(
                    List.of(device("1")), new FakeSource(21.5, false),
                    new InMemoryReadingStore(100), null);

            assertThrows(BadRequestException.class, () -> service.history("1", 0));
            assertThrows(BadRequestException.class, () -> service.history("1", 1001));
        });

        runner.test("history returns the last readings for a known device", () -> {
            InMemoryReadingStore store = new InMemoryReadingStore(100);
            store.add(new TelemetryReading("1", "temperature", 20.0, "°C",
                    Instant.parse("2026-01-15T09:00:00Z"), "Living Room", "test"));
            store.add(new TelemetryReading("1", "temperature", 21.0, "°C",
                    Instant.parse("2026-01-15T09:01:00Z"), "Living Room", "test"));
            TelemetryService service = service(
                    List.of(device("1")), new FakeSource(21.5, false), store, null);

            assertEquals(2, service.history("1", 10).size());
        });

        runner.test("record stores an externally pushed reading", () -> {
            InMemoryReadingStore store = new InMemoryReadingStore(100);
            TelemetryService service = service(
                    List.of(device("1")), new FakeSource(21.5, false), store, null);
            TelemetryReading pushed = new TelemetryReading(
                    "1", "temperature", 23.0, "°C",
                    Instant.parse("2026-01-15T09:40:00Z"), "Living Room", "mqtt");

            TelemetryReading stored = service.record(pushed);

            assertEquals(23.0, stored.getValue(), 0.0001);
            assertEquals(1, store.size());
        });

        runner.test("collectAll reads every device and survives a failing sensor", () -> {
            FakeSource source = new FakeSource(21.5, false);
            List<DeviceRef> devices = new ArrayList<>(List.of(device("1"), device("2")));
            source.failFor("2");
            TelemetryService service = service(devices, source, new InMemoryReadingStore(100), null);

            int saved = service.collectAll();

            assertEquals(1, saved);
            assertTrue(source.calls == 2, "expected two sensor reads");
        });
    }
}
