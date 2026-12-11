#!/bin/bash

# Exit on any error
set -e

# Always run from the directory containing this script (and docker-compose.yml)
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"

# Prefer the Compose v2 plugin, fall back to the legacy docker-compose binary
if docker compose version > /dev/null 2>&1; then
  COMPOSE=(docker compose)
elif command -v docker-compose > /dev/null 2>&1; then
  COMPOSE=(docker-compose)
else
  echo "Error: neither 'docker compose' nor 'docker-compose' is available." >&2
  exit 1
fi

echo "Starting the Smart Home Sensor API..."
echo "Building and starting containers..."
"${COMPOSE[@]}" up --build -d

echo "Waiting for services to be ready..."
# Wait for PostgreSQL to be ready
for i in {1..30}; do
  if docker exec smarthome-postgres pg_isready -U postgres -d postgres > /dev/null 2>&1; then
    echo "PostgreSQL is ready!"
    break
  fi
  echo "Waiting for PostgreSQL to start... ($i/30)"
  sleep 1
done

# Check if PostgreSQL is ready
if ! docker exec smarthome-postgres pg_isready -U postgres -d postgres > /dev/null 2>&1; then
  echo "Error: PostgreSQL did not start within the expected time."
  exit 1
fi

# Wait for the temperature API
for i in {1..30}; do
  if curl -fsS http://localhost:8081/health > /dev/null 2>&1; then
    echo "Temperature API is ready!"
    break
  fi
  echo "Waiting for the temperature API to start... ($i/30)"
  sleep 1
done

if ! curl -fsS http://localhost:8081/health > /dev/null 2>&1; then
  echo "Error: temperature API did not start within the expected time."
  exit 1
fi

# Wait for the smart_home API
for i in {1..30}; do
  if curl -fsS http://localhost:8080/health > /dev/null 2>&1; then
    echo "Smart Home API is ready!"
    break
  fi
  echo "Waiting for the Smart Home API to start... ($i/30)"
  sleep 1
done

if ! curl -fsS http://localhost:8080/health > /dev/null 2>&1; then
  echo "Error: Smart Home API did not start within the expected time."
  echo "Check the logs with: ${COMPOSE[*]} logs app"
  exit 1
fi

# Wait for the device service (MVP, task 6)
for i in {1..30}; do
  if curl -fsS http://localhost:8082/health > /dev/null 2>&1; then
    echo "Device service is ready!"
    break
  fi
  echo "Waiting for the device service to start... ($i/30)"
  sleep 1
done

if ! curl -fsS http://localhost:8082/health > /dev/null 2>&1; then
  echo "Error: the device service did not start within the expected time."
  echo "Check the logs with: ${COMPOSE[*]} logs device-service"
  exit 1
fi

# Wait for the telemetry service (MVP, task 6)
for i in {1..30}; do
  if curl -fsS http://localhost:8083/health > /dev/null 2>&1; then
    echo "Telemetry service is ready!"
    break
  fi
  echo "Waiting for the telemetry service to start... ($i/30)"
  sleep 1
done

if ! curl -fsS http://localhost:8083/health > /dev/null 2>&1; then
  echo "Error: the telemetry service did not start within the expected time."
  echo "Check the logs with: ${COMPOSE[*]} logs telemetry-service"
  exit 1
fi

echo "All services are up and running!"
echo "The API is available at http://localhost:8080"
echo "The temperature API is available at http://localhost:8081"
echo "The device service is available at http://localhost:8082"
echo "The telemetry service is available at http://localhost:8083"
echo ""
echo "To view logs, run: ${COMPOSE[*]} logs -f"
echo "To stop the services, run: ${COMPOSE[*]} down"
