package ru.warmhouse.telemetry;

/** Источник свежих показаний (в MVP — имитация датчика temperature-api). */
public interface TemperatureSource {

    TelemetryReading read(DeviceRef device) throws Exception;
}
