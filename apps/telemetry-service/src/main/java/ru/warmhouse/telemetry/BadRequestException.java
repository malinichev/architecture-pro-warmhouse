package ru.warmhouse.telemetry;

/** Запрос не соответствует контракту. */
public final class BadRequestException extends ServiceException {

    public BadRequestException(String detail) {
        super(400, "BAD_REQUEST", "Некорректный запрос", detail);
    }
}
