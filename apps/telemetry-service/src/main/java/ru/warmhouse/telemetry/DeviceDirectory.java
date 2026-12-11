package ru.warmhouse.telemetry;

import java.util.List;

/** Источник списка устройств (сервис устройств). */
public interface DeviceDirectory {

    List<DeviceRef> listDevices() throws Exception;
}
