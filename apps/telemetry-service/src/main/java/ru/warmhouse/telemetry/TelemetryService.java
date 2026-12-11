package ru.warmhouse.telemetry;

import java.time.Clock;
import java.util.List;
import java.util.Optional;

/** Сценарии телеметрии: свежее значение, история, приём показаний. */
public final class TelemetryService {

    private final ReadingStore store;
    private final DeviceDirectory directory;
    private final TemperatureSource source;
    private final Clock clock;

    public TelemetryService(
            ReadingStore store,
            DeviceDirectory directory,
            TemperatureSource source,
            Clock clock) {
        this.store = store;
        this.directory = directory;
        this.source = source;
        this.clock = clock;
    }

    /**
     * Возвращает свежее показание устройства.
     *
     * <p>Сначала пробует прочитать датчик, чтобы два последовательных
     * запроса не возвращали одно и то же значение. Если датчик недоступен,
     * отдаёт последнее сохранённое показание — так монолит не теряет
     * данные при сбое имитации датчика.
     */
    public TelemetryReading latest(String deviceId) throws ServiceException {
        DeviceRef device = findDevice(deviceId);

        try {
            TelemetryReading reading = source.read(device);
            store.add(reading);
            return reading;
        } catch (Exception error) {
            Optional<TelemetryReading> stored = store.last(deviceId);
            if (stored.isPresent()) {
                return stored.get();
            }
            throw new UpstreamUnavailableException(
                    "Не удалось получить показание устройства " + deviceId + ": "
                            + error.getMessage());
        }
    }

    public List<TelemetryReading> history(String deviceId, int limit) throws ServiceException {
        findDevice(deviceId);
        if (limit < 1 || limit > 1000) {
            throw new BadRequestException("limit должен быть от 1 до 1000");
        }
        return store.history(deviceId, limit);
    }

    public TelemetryReading record(TelemetryReading reading) {
        store.add(reading);
        return reading;
    }

    /** Опрашивает все устройства; сбой одного датчика не останавливает сбор. */
    public int collectAll() {
        List<DeviceRef> devices;
        try {
            devices = directory.listDevices();
        } catch (Exception error) {
            System.out.println("telemetry-service: cannot read devices: " + error.getMessage());
            return 0;
        }

        int saved = 0;
        for (DeviceRef device : devices) {
            if (!device.hasCapability("temperature")) {
                continue;
            }
            try {
                store.add(source.read(device));
                saved++;
            } catch (Exception error) {
                System.out.println("telemetry-service: cannot read device "
                        + device.getId() + ": " + error.getMessage());
            }
        }
        return saved;
    }

    public int readingsCount() {
        return store.size();
    }

    public Clock clock() {
        return clock;
    }

    private DeviceRef findDevice(String deviceId) throws ServiceException {
        List<DeviceRef> devices;
        try {
            devices = directory.listDevices();
        } catch (Exception error) {
            throw new UpstreamUnavailableException(
                    "Сервис устройств недоступен: " + error.getMessage());
        }

        for (DeviceRef device : devices) {
            if (device.getId().equals(deviceId)) {
                return device;
            }
        }
        throw new NotFoundException("Устройство " + deviceId + " не найдено");
    }
}
