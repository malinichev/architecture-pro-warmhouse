# API

Контракты экосистемы: клиентский REST через API Gateway и асинхронные события
между сервисами и устройствами. Подробное обоснование — в
[README.md](https://github.com/malinichev/architecture-pro-warmhouse/blob/warmhouse/README.md#задание-4-создание-и-документирование-api).

## Документы

| Документ | Формат | Что описывает |
| --- | --- | --- |
| [openapi.yaml](api/openapi.yaml) | OpenAPI 3.0.3 | Пять REST-эндпоинтов, схемы, коды ответов, примеры |
| [openapi.html](api/openapi.html) | Redoc | Тот же контракт в читаемом виде в браузере |
| [asyncapi.yaml](api/asyncapi.yaml) | AsyncAPI 2.6.0 | Очереди RabbitMQ, MQTT-топики, сообщения и примеры |

## REST-эндпоинты

| Метод и путь | Сервис | Сценарий | Успех |
| --- | --- | --- | --- |
| `POST /v1/auth/login` | `auth-service` | Вход и выдача JWT с домами пользователя | `200` |
| `POST /v1/households/{householdId}/devices/claim` | `device-service` | Самостоятельное подключение по claim-коду | `201` |
| `POST /v1/devices/{deviceId}/commands` | `device-service` | Команда устройству, идемпотентно по `Idempotency-Key` | `202` |
| `GET /v1/devices/{deviceId}/telemetry` | `telemetry-service` | История показаний и агрегаты | `200` |
| `POST /v1/households/{householdId}/rules` | `automation-service` | Создание сценария «если — то» | `201` |

Общие правила: JWT в `Authorization`, `X-Request-Id` для трассировки, ошибки в
формате RFC 7807 (`application/problem+json`), лимит 100 запросов в минуту.

## Асинхронные каналы

| Канал | Тип | Публикует | Читает |
| --- | --- | --- | --- |
| `device.command` | очередь AMQP | сервис устройств | MQTT-транспорт |
| `device.result` | очередь AMQP | MQTT-транспорт | сервис устройств |
| `device.telemetry` | очередь AMQP | MQTT-транспорт | сервис телеметрии |
| `device.state-changed` | fanout-exchange AMQP | сервис устройств и сервис телеметрии | gateway и сервис сценариев |
| `home/{householdId}/{deviceId}/cmd` | MQTT-топик | MQTT-транспорт | устройство |
| `home/{householdId}/{deviceId}/state` | MQTT-топик | устройство | MQTT-транспорт |

## Проверка контрактов

```bash
make contracts
```

Или напрямую из корня репозитория:

```bash
npx @redocly/cli lint docs/api/openapi.yaml
npx @asyncapi/cli validate docs/api/asyncapi.yaml
```

Обе команды должны завершиться без ошибок. Предупреждения AsyncAPI о
`messageId` — особенность валидатора при описании сообщений через `$ref`.

## Просмотр

- OpenAPI — [Swagger Editor](https://editor.swagger.io) (`File → Import file`) или
  [openapi.html](api/openapi.html) в браузере.
- AsyncAPI — [AsyncAPI Studio](https://studio.asyncapi.com) (`Import`).
