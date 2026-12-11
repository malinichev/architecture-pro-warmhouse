package ru.warmhouse.telemetry;

/** Внешний сервис недоступен и запасного значения нет. */
public final class UpstreamUnavailableException extends ServiceException {

    public UpstreamUnavailableException(String detail) {
        super(503, "UPSTREAM_UNAVAILABLE", "Внешний сервис недоступен", detail);
    }
}
