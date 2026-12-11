package ru.warmhouse.telemetry;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Читает реестр устройств через REST API сервиса устройств. */
public final class HttpDeviceDirectory implements DeviceDirectory {

    private final HttpClient client;
    private final String baseUrl;
    private final Duration timeout;

    public HttpDeviceDirectory(HttpClient client, String baseUrl, Duration timeout) {
        this.client = client;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.timeout = timeout;
    }

    @Override
    public List<DeviceRef> listDevices() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/api/v1/devices"))
                .timeout(timeout)
                .GET()
                .build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException(
                    "device-service responded with status " + response.statusCode());
        }

        Map<String, Object> payload = Json.asObject(Json.parse(response.body()));
        List<DeviceRef> devices = new ArrayList<>();
        Object rawDevices = payload.get("devices");
        if (rawDevices instanceof List<?> items) {
            for (Object item : items) {
                devices.add(DeviceRef.fromMap(Json.asObject(item)));
            }
        }
        return devices;
    }
}
