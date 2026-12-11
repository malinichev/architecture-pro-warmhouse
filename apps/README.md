# Smart Home Sensor Management API

Docker Compose stack with five services:

| Service | Description | Host port |
| --- | --- | --- |
| `app` | Go monolith with the sensor REST API and device proxy | 8080 |
| `temperature-api` | Node.js fake sensor that returns a random temperature | 8081 |
| `device-service` | Python device registry and command pipeline (MVP, task 6) | 8082 |
| `telemetry-service` | Java telemetry history and fresh readings (MVP, task 6) | 8083 |
| `postgres` | PostgreSQL 16 with `smart_home/init.sql` run on first start | not published |

The monolith asks `telemetry-service` for a fresh value every time it reads a temperature sensor (and falls back to `temperature-api` when the service is unavailable), so `Get All Sensors` shows a different temperature on every call.

`device-service` imports sensors from the monolith at startup and on demand, exposes them as devices with capabilities, and accepts commands. `telemetry-service` keeps a history of readings and polls every temperature device in the background. The monolith proxies the new device endpoints, so clients keep using port 8080.

## Prerequisites

- Docker and Docker Compose

## Getting Started

### Option 1: Using Docker Compose (Recommended)

The easiest way to start the application is to use Docker Compose:

```bash
./init.sh
```

This script will:

1. Build and start the PostgreSQL, `temperature-api` and application containers
2. Wait for the services to be ready
3. Display information about how to access the API

Alternatively, you can run Docker Compose directly:

```bash
docker compose up --build -d
```

The API will be available at http://localhost:8080 and the temperature API at http://localhost:8081.

The database schema is created by `smart_home/init.sql`, which PostgreSQL executes only when the data volume is empty. To re-run it after changing the script, recreate the volume:

```bash
docker compose down -v
docker compose up --build -d
```

### Option 2: Manual setup

If you prefer to run the application without Docker:

1. Start the PostgreSQL database:

```bash
docker compose up -d postgres
```

2. Build and run the application:

```bash
go build -o smarthome
./smarthome
```

## API Testing

A Postman collection is provided for testing the API. Import the `smarthome-api.postman_collection.json` file into Postman to get started.

To check the temperature integration:

1. Run **Create Sensor** — `POST /api/v1/sensors` with `{"name": "Living Room Temperature", "type": "temperature", "location": "Living Room", "unit": "°C"}`. The new sensor is stored with `value: 0` and `status: "inactive"`.
2. Run **Get All Sensors** twice — the `value` and `last_updated` of every temperature sensor change between calls, because the monolith fetches a fresh random value from `temperature-api` on each read.

The value returned by `Get All Sensors` is not persisted: PostgreSQL keeps the last value written to it, while the live reading is only substituted into the response.

## API Endpoints

- `GET /health` - Health check
- `GET /api/v1/sensors` - Get all sensors
- `GET /api/v1/sensors/:id` - Get a specific sensor
- `POST /api/v1/sensors` - Create a new sensor
- `PUT /api/v1/sensors/:id` - Update a sensor
- `DELETE /api/v1/sensors/:id` - Delete a sensor
- `PATCH /api/v1/sensors/:id/value` - Update a sensor's value and status
- `GET /api/v1/sensors/temperature/:location` - Get the current temperature for a room

## temperature-api

A tiny Node.js service (standard library only, no npm dependencies) that imitates a remote sensor. It returns a random temperature between 18.0 and 24.0 °C, rounded to 0.01, on every request. Consecutive readings for the same sensor always differ: the service keeps the last value per sensor in memory and shifts a repeated value by one step.

| Endpoint | Description |
| --- | --- |
| `GET /health` | Returns `{"status":"ok"}` |
| `GET /temperature?location=Bedroom` | Temperature for a room |
| `GET /temperature?sensorId=2` | Temperature for a sensor (`sensor_id` is accepted as an alias) |
| `GET /temperature/2` | Same as above, sensor id in the path — this is how the monolith calls it |

Room and sensor id are resolved from each other using the mapping from the assignment: `1` → `Living Room`, `2` → `Bedroom`, `3` → `Kitchen`, anything else → `Unknown` / `0`.

```bash
curl "http://localhost:8081/temperature?location=Bedroom"
```

```json
{
  "value": 18.02,
  "unit": "°C",
  "timestamp": "2026-12-10T15:22:39.128Z",
  "location": "Bedroom",
  "status": "active",
  "sensor_id": "2",
  "sensor_type": "temperature",
  "description": "Random temperature for Bedroom"
}
```

Run the service tests without Docker:

```bash
cd temperature-api
npm test
```

The port defaults to `8081` and can be overridden with the `PORT` environment variable.

## device-service (Python)

A small OOP service with no third-party dependencies: `device_service/domain.py` holds the model, `repository.py` an in-memory repository behind an abstract interface, `service.py` the scenarios, `api.py` the routes and `server.py` the HTTP server.

| Endpoint | Description |
| --- | --- |
| `GET /health` | `{"status":"ok","service":"device-service","devices":N}` |
| `GET /api/v1/devices` | Device registry |
| `GET /api/v1/devices/{id}` | One device |
| `POST /api/v1/devices/{id}/commands` | Command, idempotent by the `Idempotency-Key` header |
| `POST /api/v1/devices/sync` | Re-import sensors from the monolith |

Capabilities come from the sensor type: `temperature` → `temperature`, `heating`/`gate` → `switch`, `light` → `switch` + `dim`, `lock` → `lock`. An unknown type gets no capabilities, so a new sensor type is a single line in `CAPABILITIES_BY_SENSOR_TYPE`.

```bash
curl -s http://localhost:8082/api/v1/devices
curl -s -X POST http://localhost:8082/api/v1/devices/2/commands \
  -H 'Content-Type: application/json' -H 'Idempotency-Key: demo-1' \
  -d '{"capability":"temperature","value":23.5}'
```

Configuration: `PORT` (8082), `MONOLITH_URL` (http://app:8080), `SYNC_ON_START` (true), `SYNC_ATTEMPTS`, `SYNC_DELAY_SECONDS`.

Tests: `./run-tests.sh` (34 `unittest` checks).

## telemetry-service (Java)

A JDK-only service: `TelemetryReading`, `ReadingStore`/`InMemoryReadingStore`, `DeviceDirectory`/`HttpDeviceDirectory`, `TemperatureSource`/`HttpTemperatureSource`, `TelemetryService`, `TelemetryApi`, `TelemetryHttpServer`, `Main`.

| Endpoint | Description |
| --- | --- |
| `GET /health` | `{"status":"ok","service":"telemetry-service","readings":N}` |
| `GET /api/v1/telemetry/{deviceId}/latest` | Fresh reading, stored in history |
| `GET /api/v1/telemetry/{deviceId}?limit=N` | History, default 100, max 1000 |
| `POST /api/v1/telemetry` | Accept a reading from a device or another service |

`latest` reads the sensor first so two consecutive calls differ; if the sensor is down it returns the last stored reading. A background poller reads every temperature device every `POLL_INTERVAL_SECONDS` (15 by default).

```bash
curl -s http://localhost:8083/api/v1/telemetry/2/latest
curl -s 'http://localhost:8083/api/v1/telemetry/2?limit=3'
```

Configuration: `PORT` (8083), `DEVICE_SERVICE_URL`, `TEMPERATURE_API_URL`, `POLL_INTERVAL_SECONDS`, `HTTP_TIMEOUT_SECONDS`, `MAX_READINGS_PER_DEVICE`.

Tests: `./run-tests.sh` (29 checks; the Dockerfile runs them during the build).

## Integration with the monolith

| Flow | Protocol | Purpose |
| --- | --- | --- |
| `device-service` → `app` | HTTP | Import sensors at startup and on `POST /api/v1/devices/sync` |
| `app` → `telemetry-service` | HTTP | Fresh temperature for `Get All Sensors` and `Get Sensor` |
| `app` → `temperature-api` | HTTP | Fallback when telemetry is unavailable |
| `app` → `device-service` | HTTP proxy | Device endpoints under the monolith's `/api/v1` |
| `telemetry-service` → `device-service` | HTTP | Device list for polling and validation |
| `telemetry-service` → `temperature-api` | HTTP | Fresh readings for history |

Switch the integration with `TELEMETRY_SERVICE_URL` and `DEVICE_SERVICE_URL` in `docker-compose.yml`: an empty value makes the monolith behave exactly as before, so a rollback needs no release.
