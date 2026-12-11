package ru.warmhouse.telemetry;

import java.util.LinkedHashMap;
import java.util.Map;

/** Ошибка сценария, которую HTTP-слой превращает в RFC 7807-ответ. */
public class ServiceException extends Exception {

    private final int status;
    private final String code;
    private final String title;

    protected ServiceException(int status, String code, String title, String detail) {
        super(detail);
        this.status = status;
        this.code = code;
        this.title = title;
    }

    public int getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

    public String getTitle() {
        return title;
    }

    public Map<String, Object> toProblem() {
        Map<String, Object> problem = new LinkedHashMap<>();
        problem.put("type", "https://docs.warmhouse.ru/errors/"
                + code.toLowerCase().replace('_', '-'));
        problem.put("title", title);
        problem.put("status", status);
        problem.put("detail", getMessage());
        problem.put("code", code);
        return problem;
    }
}
