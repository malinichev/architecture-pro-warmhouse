package ru.warmhouse.telemetry;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;

/** Одно показание телеметрии. */
public final class TelemetryReading {

    private final String deviceId;
    private final String metric;
    private final double value;
    private final String unit;
    private final Instant recordedAt;
    private final String location;
    private final String source;

    public TelemetryReading(
            String deviceId,
            String metric,
            double value,
            String unit,
            Instant recordedAt,
            String location,
            String source) {
        if (deviceId == null || deviceId.isBlank()) {
            throw new IllegalArgumentException("deviceId обязателен");
        }
        this.deviceId = deviceId;
        this.metric = (metric == null || metric.isBlank()) ? "temperature" : metric;
        this.value = value;
        this.unit = unit == null ? "" : unit;
        this.recordedAt = recordedAt == null ? Instant.now() : recordedAt;
        this.location = location == null ? "" : location;
        this.source = source == null ? "unknown" : source;
    }

    public String getDeviceId() {
        return deviceId;
    }

    public String getMetric() {
        return metric;
    }

    public double getValue() {
        return value;
    }

    public String getUnit() {
        return unit;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }

    public String getLocation() {
        return location;
    }

    public String getSource() {
        return source;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("deviceId", deviceId);
        payload.put("metric", metric);
        payload.put("value", value);
        payload.put("unit", unit);
        payload.put("recordedAt", recordedAt.toString());
        payload.put("location", location);
        payload.put("source", source);
        return payload;
    }

    /** Строит показание из JSON-объекта, пришедшего в POST /telemetry. */
    public static TelemetryReading fromMap(Map<String, Object> payload) {
        Object rawDeviceId = payload.get("deviceId");
        if (!(rawDeviceId instanceof String deviceId) || deviceId.isBlank()) {
            throw new IllegalArgumentException("deviceId обязателен");
        }

        Object rawValue = payload.get("value");
        if (!(rawValue instanceof Number number)) {
            throw new IllegalArgumentException("value должен быть числом");
        }

        String metric = optionalString(payload, "metric", "temperature");
        String unit = optionalString(payload, "unit", "");
        String location = optionalString(payload, "location", "");
        String source = optionalString(payload, "source", "api");
        Instant recordedAt = parseInstant(optionalString(payload, "recordedAt", null));

        return new TelemetryReading(
                deviceId, metric, number.doubleValue(), unit, recordedAt, location, source);
    }

    private static String optionalString(Map<String, Object> payload, String key, String fallback) {
        Object value = payload.get(key);
        return value instanceof String text ? text : fallback;
    }

    private static Instant parseInstant(String raw) {
        if (raw == null || raw.isBlank()) {
            return Instant.now();
        }
        try {
            return Instant.parse(raw);
        } catch (DateTimeParseException error) {
            throw new IllegalArgumentException("recordedAt должен быть в формате ISO 8601", error);
        }
    }
}
