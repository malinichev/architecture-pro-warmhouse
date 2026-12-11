package ru.warmhouse.telemetry;

import java.util.List;
import java.util.Optional;

/** Хранилище показаний. В MVP — в памяти, далее — PostgreSQL. */
public interface ReadingStore {

    void add(TelemetryReading reading);

    List<TelemetryReading> history(String deviceId, int limit);

    Optional<TelemetryReading> last(String deviceId);

    int size();
}
