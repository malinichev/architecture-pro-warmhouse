# Экосистема «Тёплый дом»

Учебный проект: монолит на Go с PostgreSQL переходит к SaaS-экосистеме умных посёлков — четырём микросервисам, API Gateway и общей шине RabbitMQ (AMQP + MQTT).

## Документация

- [Project_template](Project_template) — ответы по заданиям, основной документ для ревью.
- [docs/index.md](docs/index.md) — сайт архитектуры: C4-модель, ER-модель, API.
- [OpenAPI](docs/api/openapi.html) и [AsyncAPI](docs/api/asyncapi.yaml) — контракты API.
- [apps/README.md](apps/README.md) — запуск монолита и temperature-api.

## Структура

```text
.
├── Project_template       # ответы по заданиям 1–6
├── docs/
│   ├── c4/                # исходники .puml и отрендеренные .svg
│   ├── er/                # ER-диаграммы
│   └── api/               # openapi.yaml, asyncapi.yaml, openapi.html
├── apps/                  # монолит, temperature-api, docker-compose
├── mkdocs.yml
└── Makefile
```

## Запуск

Монолит и temperature-api:

```bash
cd apps && ./init.sh
```

API — `http://localhost:8080`, temperature-api — `http://localhost:8081`.

Сайт документации и проверки (нужны Docker, Node.js и MkDocs 1.6):

```bash
pip install mkdocs==1.6.1
make docs-serve   # http://127.0.0.1:8000
make check        # контракты + актуальность SVG + сборка сайта
```
