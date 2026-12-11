# Тесты выполняются на этапе сборки: образ не соберётся, если поведение
# сервиса сломано. Отдельный слой позволяет не тащить тесты в runtime.
FROM python:3.12-alpine AS test

WORKDIR /app

COPY device_service ./device_service
COPY tests ./tests

RUN python -m unittest discover -s tests -t .

FROM python:3.12-alpine

WORKDIR /app

COPY --from=test /app/device_service ./device_service

RUN addgroup -S app && adduser -S -G app app && chown -R app:app /app

USER app

ENV PORT=8082 \
    PYTHONUNBUFFERED=1 \
    PYTHONDONTWRITEBYTECODE=1

EXPOSE 8082

CMD ["python", "-m", "device_service.server"]
