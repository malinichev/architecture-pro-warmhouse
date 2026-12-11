package ru.warmhouse.telemetry;

/** Устройство или показание не найдены. */
public final class NotFoundException extends ServiceException {

    public NotFoundException(String detail) {
        super(404, "NOT_FOUND", "Не найдено", detail);
    }
}
