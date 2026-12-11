package ru.warmhouse.telemetry;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Executors;

/** Обвязка JDK HttpServer вокруг {@link TelemetryApi}. */
public final class TelemetryHttpServer {

    private TelemetryHttpServer() {
    }

    public static HttpServer create(TelemetryApi api, String host, int port) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(host, port), 0);
        server.createContext("/", exchange -> handle(api, exchange));
        server.setExecutor(Executors.newFixedThreadPool(8, runnable -> {
            Thread thread = new Thread(runnable, "telemetry-http");
            thread.setDaemon(true);
            return thread;
        }));
        return server;
    }

    private static void handle(TelemetryApi api, HttpExchange exchange) {
        try {
            String body = new String(
                    exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());

            TelemetryApi.Response response = api.handle(
                    exchange.getRequestMethod(),
                    exchange.getRequestURI().getPath(),
                    query,
                    body);

            byte[] data = Json.write(response.body()).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set(
                    "Content-Type", "application/json; charset=utf-8");
            exchange.sendResponseHeaders(response.status(), data.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(data);
            }
        } catch (Exception error) {
            writeInternalError(exchange, error);
        } finally {
            exchange.close();
        }
    }

    private static void writeInternalError(HttpExchange exchange, Exception error) {
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("type", "https://docs.warmhouse.ru/errors/internal-error");
            payload.put("title", "Внутренняя ошибка");
            payload.put("status", 500);
            payload.put("detail", String.valueOf(error.getMessage()));
            payload.put("code", "INTERNAL_ERROR");

            byte[] data = Json.write(payload).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set(
                    "Content-Type", "application/json; charset=utf-8");
            exchange.sendResponseHeaders(500, data.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(data);
            }
        } catch (IOException ignored) {
            // Ответ уже начат или соединение закрыто — писать некуда.
        }
    }

    private static Map<String, String> parseQuery(String rawQuery) {
        Map<String, String> query = new LinkedHashMap<>();
        if (rawQuery == null || rawQuery.isBlank()) {
            return query;
        }
        for (String pair : rawQuery.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int separator = pair.indexOf('=');
            String key = separator < 0 ? pair : pair.substring(0, separator);
            String value = separator < 0 ? "" : pair.substring(separator + 1);
            query.put(
                    URLDecoder.decode(key, StandardCharsets.UTF_8),
                    URLDecoder.decode(value, StandardCharsets.UTF_8));
        }
        return query;
    }
}
