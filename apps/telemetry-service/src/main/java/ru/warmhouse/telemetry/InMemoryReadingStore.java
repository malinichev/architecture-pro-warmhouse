package ru.warmhouse.telemetry;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Потокобезопасное хранилище в памяти с ограничением на устройство.
 *
 * <p>Ограничение защищает процесс от роста памяти: MVP хранит только
 * последние показания, история за длительный период — задача PostgreSQL
 * из целевой архитектуры.
 */
public final class InMemoryReadingStore implements ReadingStore {

    private final int maxPerDevice;
    private final Map<String, Deque<TelemetryReading>> byDevice = new ConcurrentHashMap<>();

    public InMemoryReadingStore(int maxPerDevice) {
        if (maxPerDevice < 1) {
            throw new IllegalArgumentException("maxPerDevice must be positive");
        }
        this.maxPerDevice = maxPerDevice;
    }

    @Override
    public synchronized void add(TelemetryReading reading) {
        Deque<TelemetryReading> readings = byDevice.computeIfAbsent(
                reading.getDeviceId(), key -> new ArrayDeque<>());
        readings.addLast(reading);
        while (readings.size() > maxPerDevice) {
            readings.removeFirst();
        }
    }

    @Override
    public synchronized List<TelemetryReading> history(String deviceId, int limit) {
        Deque<TelemetryReading> readings = byDevice.get(deviceId);
        if (readings == null || readings.isEmpty()) {
            return List.of();
        }
        int skip = Math.max(0, readings.size() - limit);
        List<TelemetryReading> result = new ArrayList<>(Math.min(limit, readings.size()));
        int position = 0;
        for (TelemetryReading reading : readings) {
            if (position++ >= skip) {
                result.add(reading);
            }
        }
        return result;
    }

    @Override
    public synchronized Optional<TelemetryReading> last(String deviceId) {
        Deque<TelemetryReading> readings = byDevice.get(deviceId);
        if (readings == null || readings.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(readings.peekLast());
    }

    @Override
    public synchronized int size() {
        int total = 0;
        for (Deque<TelemetryReading> readings : byDevice.values()) {
            total += readings.size();
        }
        return total;
    }
}
