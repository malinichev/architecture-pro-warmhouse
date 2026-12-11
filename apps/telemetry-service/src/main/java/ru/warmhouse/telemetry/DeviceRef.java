package ru.warmhouse.telemetry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Устройство в том виде, в каком его отдаёт сервис устройств. */
public final class DeviceRef {

    private final String id;
    private final String name;
    private final String type;
    private final String location;
    private final List<String> capabilities;

    public DeviceRef(
            String id,
            String name,
            String type,
            String location,
            List<String> capabilities) {
        this.id = id;
        this.name = name;
        this.type = type;
        this.location = location;
        this.capabilities = capabilities == null
                ? List.of()
                : Collections.unmodifiableList(new ArrayList<>(capabilities));
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getType() {
        return type;
    }

    public String getLocation() {
        return location;
    }

    public List<String> getCapabilities() {
        return capabilities;
    }

    public boolean hasCapability(String capability) {
        return capabilities.contains(capability);
    }

    public static DeviceRef fromMap(Map<String, Object> payload) {
        Object rawId = payload.get("id");
        if (rawId == null) {
            throw new IllegalArgumentException("У устройства отсутствует id");
        }

        List<String> capabilities = new ArrayList<>();
        Object rawCapabilities = payload.get("capabilities");
        if (rawCapabilities instanceof List<?> items) {
            for (Object item : items) {
                if (item instanceof String capability) {
                    capabilities.add(capability);
                }
            }
        }

        return new DeviceRef(
                String.valueOf(rawId),
                stringOr(payload, "name", ""),
                stringOr(payload, "type", "unknown"),
                stringOr(payload, "location", ""),
                capabilities);
    }

    private static String stringOr(Map<String, Object> payload, String key, String fallback) {
        Object value = payload.get(key);
        return value instanceof String text ? text : fallback;
    }
}
