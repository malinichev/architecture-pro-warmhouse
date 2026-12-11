package ru.warmhouse.telemetry;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Map;

/** Опрашивает temperature-api и превращает ответ в показание. */
public final class HttpTemperatureSource implements TemperatureSource {

    private final HttpClient client;
    private final String baseUrl;
    private final Duration timeout;
    private final Clock clock;

    public HttpTemperatureSource(
            HttpClient client, String baseUrl, Duration timeout, Clock clock) {
        this.client = client;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.timeout = timeout;
        this.clock = clock;
    }

    @Override
    public TelemetryReading read(DeviceRef device) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create(baseUrl + "/temperature/" + device.getId()))
                .timeout(timeout)
                .GET()
                .build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException(
                    "temperature-api responded with status " + response.statusCode());
        }

        Map<String, Object> payload = Json.asObject(Json.parse(response.body()));
        Object rawValue = payload.get("value");
        if (!(rawValue instanceof Number number)) {
            throw new IOException("temperature-api returned no numeric value");
        }

        String unit = payload.get("unit") instanceof String text ? text : "°C";
        Instant recordedAt = parseTimestamp(payload.get("timestamp"));

        return new TelemetryReading(
                device.getId(),
                "temperature",
                number.doubleValue(),
                unit,
                recordedAt,
                device.getLocation(),
                "temperature-api");
    }

    private Instant parseTimestamp(Object rawTimestamp) {
        if (rawTimestamp instanceof String text) {
            try {
                return Instant.parse(text);
            } catch (DateTimeParseException ignored) {
                // Падение формата не должно ломать сбор показаний.
            }
        }
        return Instant.now(clock);
    }
}
