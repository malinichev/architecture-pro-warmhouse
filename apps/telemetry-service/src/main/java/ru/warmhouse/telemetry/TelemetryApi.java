package ru.warmhouse.telemetry;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** HTTP-контракт сервиса телеметрии. */
public final class TelemetryApi {

    private static final Pattern LATEST_PATH =
            Pattern.compile("^/api/v1/telemetry/(?<deviceId>[^/]+)/latest$");
    private static final Pattern HISTORY_PATH =
            Pattern.compile("^/api/v1/telemetry/(?<deviceId>[^/]+)$");
    private static final int DEFAULT_LIMIT = 100;

    /** Результат обработки запроса. */
    public record Response(int status, Map<String, Object> body) {
    }

    private final TelemetryService service;

    public TelemetryApi(TelemetryService service) {
        this.service = service;
    }

    public Response handle(
            String method,
            String path,
            Map<String, String> query,
            String body) {
        String normalizedPath = normalize(path);
        String normalizedMethod = method == null ? "GET" : method.toUpperCase();
        Map<String, String> parameters = query == null ? Map.of() : query;

        try {
            return route(normalizedMethod, normalizedPath, parameters, body);
        } catch (ServiceException error) {
            return new Response(error.getStatus(), error.toProblem());
        } catch (RuntimeException error) {
            return new Response(500, problem(
                    500, "INTERNAL_ERROR", "Внутренняя ошибка", String.valueOf(error.getMessage())));
        }
    }

    private Response route(
            String method,
            String path,
            Map<String, String> query,
            String body) throws ServiceException {

        if (path.equals("/health")) {
            if (!method.equals("GET")) {
                return methodNotAllowed();
            }
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("status", "ok");
            payload.put("service", "telemetry-service");
            payload.put("readings", (long) service.readingsCount());
            return new Response(200, payload);
        }

        Matcher latest = LATEST_PATH.matcher(path);
        if (latest.matches()) {
            if (!method.equals("GET")) {
                return methodNotAllowed();
            }
            TelemetryReading reading = service.latest(latest.group("deviceId"));
            return new Response(200, reading.toMap());
        }

        Matcher history = HISTORY_PATH.matcher(path);
        if (history.matches()) {
            if (!method.equals("GET")) {
                return methodNotAllowed();
            }
            String deviceId = history.group("deviceId");
            int limit = parseLimit(query.get("limit"));
            List<TelemetryReading> points = service.history(deviceId, limit);

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("deviceId", deviceId);
            payload.put("metric", "temperature");
            payload.put("unit", points.isEmpty() ? "°C" : points.get(points.size() - 1).getUnit());
            List<Map<String, Object>> serialisedPoints = new ArrayList<>();
            for (TelemetryReading point : points) {
                serialisedPoints.add(point.toMap());
            }
            payload.put("points", serialisedPoints);
            payload.put("total", (long) points.size());
            return new Response(200, payload);
        }

        if (path.equals("/api/v1/telemetry")) {
            if (!method.equals("POST")) {
                return methodNotAllowed();
            }
            return new Response(201, record(body).toMap());
        }

        return new Response(404, problem(
                404, "NOT_FOUND", "Ресурс не найден",
                "Маршрут не описан в API сервиса телеметрии"));
    }

    private TelemetryReading record(String body) throws BadRequestException {
        if (body == null || body.isBlank()) {
            throw new BadRequestException("Тело запроса обязательно");
        }
        Map<String, Object> payload;
        try {
            payload = Json.asObject(Json.parse(body));
        } catch (IllegalArgumentException error) {
            throw new BadRequestException("Тело запроса не является корректным JSON");
        }
        try {
            return service.record(TelemetryReading.fromMap(payload));
        } catch (IllegalArgumentException error) {
            throw new BadRequestException(error.getMessage());
        }
    }

    private int parseLimit(String rawLimit) throws BadRequestException {
        if (rawLimit == null || rawLimit.isBlank()) {
            return DEFAULT_LIMIT;
        }
        try {
            return Integer.parseInt(rawLimit);
        } catch (NumberFormatException error) {
            throw new BadRequestException("limit должен быть целым числом");
        }
    }

    private static Response methodNotAllowed() {
        return new Response(405, problem(
                405, "METHOD_NOT_ALLOWED", "Метод не поддерживается",
                "Для этого маршрута используется другой HTTP-метод"));
    }

    private static Map<String, Object> problem(
            int status, String code, String title, String detail) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", "https://docs.warmhouse.ru/errors/"
                + code.toLowerCase().replace('_', '-'));
        payload.put("title", title);
        payload.put("status", status);
        payload.put("detail", detail);
        payload.put("code", code);
        return payload;
    }

    private static String normalize(String path) {
        if (path == null || path.isEmpty()) {
            return "/";
        }
        if (path.length() > 1 && path.endsWith("/")) {
            return path.substring(0, path.length() - 1);
        }
        return path;
    }
}
