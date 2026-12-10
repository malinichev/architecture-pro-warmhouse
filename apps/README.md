# Smart Home Sensor Management API

Docker Compose stack with three services:

| Service | Description | Host port |
| --- | --- | --- |
| `app` | Go monolith with the sensor REST API | 8080 |
| `temperature-api` | Node.js fake sensor that returns a random temperature | 8081 |
| `postgres` | PostgreSQL 16 with `smart_home/init.sql` run on first start | not published |

The monolith asks `temperature-api` for a fresh value every time it reads a temperature sensor, so `Get All Sensors` shows a different temperature on every call.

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
