package ru.warmhouse.telemetry;

import static ru.warmhouse.telemetry.TestRunner.assertEquals;
import static ru.warmhouse.telemetry.TestRunner.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

/** Проверяет HTTP-контракт сервиса телеметрии. */
public final class TelemetryApiTest {

    private TelemetryApiTest() {
    }

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-01-15T09:35:00Z"), ZoneOffset.UTC);

    private static final class FakeDirectory implements DeviceDirectory {
        @Override
        public List<DeviceRef> listDevices() {
            return List.of(new DeviceRef("1", "Living Room", "temperature", "Living Room", List.of("temperature")));
        }
    }

    private static final class FakeSource implements TemperatureSource {
        @Override
        public TelemetryReading read(DeviceRef device) throws IOException {
            return new TelemetryReading(
                    device.getId(), "temperature", 21.5, "°C",
                    Instant.parse("2026-01-15T09:34:58Z"), device.getLocation(), "temperature-api");
        }
    }

    private static TelemetryApi api(InMemoryReadingStore store) {
        TelemetryService service = new TelemetryService(
                store, new FakeDirectory(), new FakeSource(), CLOCK);
        return new TelemetryApi(service);
    }

    public static void run(TestRunner runner) {
        runner.test("GET /health reports the service and reading count", () -> {
            InMemoryReadingStore store = new InMemoryReadingStore(100);
            TelemetryApi.Response response = api(store).handle("GET", "/health", Map.of(), "");

            assertEquals(200, response.status());
            assertEquals("ok", response.body().get("status"));
            assertEquals("telemetry-service", response.body().get("service"));
            assertEquals(0L, response.body().get("readings"));
        });

        runner.test("GET latest returns the current reading", () -> {
            TelemetryApi.Response response = api(new InMemoryReadingStore(100))
                    .handle("GET", "/api/v1/telemetry/1/latest", Map.of(), "");

            assertEquals(200, response.status());
            assertEquals("1", response.body().get("deviceId"));
            assertEquals(21.5, ((Number) response.body().get("value")).doubleValue(), 0.0001);
            assertEquals("°C", response.body().get("unit"));
        });

        runner.test("GET latest returns 404 for an unknown device", () -> {
            TelemetryApi.Response response = api(new InMemoryReadingStore(100))
                    .handle("GET", "/api/v1/telemetry/999/latest", Map.of(), "");

            assertEquals(404, response.status());
            assertEquals("NOT_FOUND", response.body().get("code"));
        });

        runner.test("GET history returns points and total", () -> {
            InMemoryReadingStore store = new InMemoryReadingStore(100);
            store.add(new TelemetryReading("1", "temperature", 20.0, "°C",
                    Instant.parse("2026-01-15T09:00:00Z"), "Living Room", "test"));
            store.add(new TelemetryReading("1", "temperature", 21.0, "°C",
                    Instant.parse("2026-01-15T09:01:00Z"), "Living Room", "test"));

            TelemetryApi.Response response = api(store)
                    .handle("GET", "/api/v1/telemetry/1", Map.of("limit", "1"), "");

            assertEquals(200, response.status());
            assertEquals("1", response.body().get("deviceId"));
            assertEquals(1L, response.body().get("total"));
            assertEquals(1, ((List<?>) response.body().get("points")).size());
        });

        runner.test("GET history rejects an invalid limit", () -> {
            TelemetryApi.Response response = api(new InMemoryReadingStore(100))
                    .handle("GET", "/api/v1/telemetry/1", Map.of("limit", "0"), "");

            assertEquals(400, response.status());
            assertEquals("BAD_REQUEST", response.body().get("code"));
        });

        runner.test("POST telemetry stores a pushed reading", () -> {
            InMemoryReadingStore store = new InMemoryReadingStore(100);
            String body = "{\"deviceId\":\"1\",\"value\":22.5,\"unit\":\"°C\","
                    + "\"recordedAt\":\"2026-01-15T09:40:00Z\"}";

            TelemetryApi.Response response = api(store)
                    .handle("POST", "/api/v1/telemetry", Map.of(), body);

            assertEquals(201, response.status());
            assertEquals("1", response.body().get("deviceId"));
            assertEquals(22.5, ((Number) response.body().get("value")).doubleValue(), 0.0001);
            assertEquals(1, store.size());
        });

        runner.test("POST telemetry rejects a malformed body", () -> {
            TelemetryApi.Response response = api(new InMemoryReadingStore(100))
                    .handle("POST", "/api/v1/telemetry", Map.of(), "{not json");

            assertEquals(400, response.status());
            assertEquals("BAD_REQUEST", response.body().get("code"));
        });

        runner.test("POST telemetry rejects a missing value", () -> {
            TelemetryApi.Response response = api(new InMemoryReadingStore(100))
                    .handle("POST", "/api/v1/telemetry", Map.of(), "{\"deviceId\":\"1\"}");

            assertEquals(400, response.status());
            assertEquals("BAD_REQUEST", response.body().get("code"));
        });

        runner.test("unknown route returns 404", () -> {
            TelemetryApi.Response response = api(new InMemoryReadingStore(100))
                    .handle("GET", "/api/v1/unknown", Map.of(), "");

            assertEquals(404, response.status());
            assertEquals("NOT_FOUND", response.body().get("code"));
        });

        runner.test("unsupported method returns 405", () -> {
            TelemetryApi.Response response = api(new InMemoryReadingStore(100))
                    .handle("DELETE", "/api/v1/telemetry/1/latest", Map.of(), "");

            assertEquals(405, response.status());
            assertEquals("METHOD_NOT_ALLOWED", response.body().get("code"));
        });

        runner.test("HTTP server serves the same contract over a socket", () -> {
            InMemoryReadingStore store = new InMemoryReadingStore(100);
            var server = TelemetryHttpServer.create(api(store), "127.0.0.1", 0);
            server.start();
            try {
                int port = server.getAddress().getPort();
                HttpClient client = HttpClient.newHttpClient();
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create("http://127.0.0.1:" + port + "/api/v1/telemetry/1/latest"))
                        .GET()
                        .build();
                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

                assertEquals(200, response.statusCode());
                assertTrue(response.body().contains("\"deviceId\":\"1\""), "response must contain deviceId");
                assertTrue(response.headers().firstValue("Content-Type").orElse("").contains("application/json"),
                        "response must be JSON");
            } finally {
                server.stop(0);
            }
        });
    }
}
