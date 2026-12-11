package ru.warmhouse.telemetry;

import com.sun.net.httpserver.HttpServer;

import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Точка входа сервиса телеметрии.
 *
 * <p>Конфигурация — только переменные окружения: PORT, HOST,
 * DEVICE_SERVICE_URL, TEMPERATURE_API_URL, POLL_INTERVAL_SECONDS,
 * HTTP_TIMEOUT_SECONDS, MAX_READINGS_PER_DEVICE.
 */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) throws Exception {
        String host = env("HOST", "0.0.0.0");
        int port = Integer.parseInt(env("PORT", "8083"));
        String deviceServiceUrl = env("DEVICE_SERVICE_URL", "http://device-service:8082");
        String temperatureApiUrl = env("TEMPERATURE_API_URL", "http://temperature-api:8081");
        int pollIntervalSeconds = Integer.parseInt(env("POLL_INTERVAL_SECONDS", "15"));
        int timeoutSeconds = Integer.parseInt(env("HTTP_TIMEOUT_SECONDS", "5"));
        int maxReadings = Integer.parseInt(env("MAX_READINGS_PER_DEVICE", "1000"));

        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(timeoutSeconds))
                .build();

        TelemetryService service = new TelemetryService(
                new InMemoryReadingStore(maxReadings),
                new HttpDeviceDirectory(client, deviceServiceUrl, Duration.ofSeconds(timeoutSeconds)),
                new HttpTemperatureSource(
                        client, temperatureApiUrl, Duration.ofSeconds(timeoutSeconds), Clock.systemUTC()),
                Clock.systemUTC());

        HttpServer server = TelemetryHttpServer.create(new TelemetryApi(service), host, port);
        server.start();
        log("telemetry-service listening on http://" + host + ":" + port);
        log("device-service: " + deviceServiceUrl + ", temperature-api: " + temperatureApiUrl);

        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
        scheduler.scheduleWithFixedDelay(
                () -> {
                    int saved = service.collectAll();
                    if (saved > 0) {
                        log("collected " + saved + " readings, total " + service.readingsCount());
                    }
                },
                pollIntervalSeconds,
                pollIntervalSeconds,
                TimeUnit.SECONDS);

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            log("telemetry-service is shutting down");
            scheduler.shutdownNow();
            server.stop(0);
        }));
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }

    private static void log(String message) {
        System.out.println(message);
    }
}
