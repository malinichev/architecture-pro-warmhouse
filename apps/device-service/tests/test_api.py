"""Тесты HTTP-слоя сервиса устройств."""

import json
import threading
import unittest
import urllib.error
import urllib.request

from device_service.api import DeviceApi
from device_service.domain import MonolithUnavailable
from device_service.repository import InMemoryDeviceRepository
from device_service.server import create_server
from device_service.service import DeviceService


class FakeMonolithClient:
    def __init__(self, sensors=None, error=None):
        self.sensors = sensors or []
        self.error = error

    def fetch_sensors(self):
        if self.error is not None:
            raise self.error
        return self.sensors


SENSORS = [
    {
        "id": 1,
        "name": "Living Room Temperature",
        "type": "temperature",
        "location": "Living Room",
        "unit": "°C",
        "value": 21.5,
        "status": "active",
    }
]


class DeviceApiTest(unittest.TestCase):
    def setUp(self):
        self.service = DeviceService(
            InMemoryDeviceRepository(), FakeMonolithClient(SENSORS)
        )
        self.service.sync_from_monolith()
        self.api = DeviceApi(self.service)
        self.server = create_server(self.api, "127.0.0.1", 0)
        self.port = self.server.server_address[1]
        self.thread = threading.Thread(target=self.server.serve_forever, daemon=True)
        self.thread.start()

    def tearDown(self):
        self.server.shutdown()
        self.server.server_close()
        self.thread.join(timeout=5)

    def request(self, method, path, body=None, headers=None):
        data = None
        request_headers = dict(headers or {})
        if body is not None:
            data = json.dumps(body).encode("utf-8")
            request_headers.setdefault("Content-Type", "application/json")
        request = urllib.request.Request(
            f"http://127.0.0.1:{self.port}{path}",
            data=data,
            headers=request_headers,
            method=method,
        )
        try:
            with urllib.request.urlopen(request, timeout=5) as response:
                return response.status, json.loads(response.read().decode("utf-8"))
        except urllib.error.HTTPError as error:
            return error.code, json.loads(error.read().decode("utf-8"))

    def test_health(self):
        status, payload = self.request("GET", "/health")

        self.assertEqual(status, 200)
        self.assertEqual(payload["status"], "ok")
        self.assertEqual(payload["devices"], 1)

    def test_list_devices(self):
        status, payload = self.request("GET", "/api/v1/devices")

        self.assertEqual(status, 200)
        self.assertEqual(payload["total"], 1)
        self.assertEqual(payload["devices"][0]["id"], "1")

    def test_get_device(self):
        status, payload = self.request("GET", "/api/v1/devices/1")

        self.assertEqual(status, 200)
        self.assertEqual(payload["name"], "Living Room Temperature")

    def test_get_unknown_device_returns_problem(self):
        status, payload = self.request("GET", "/api/v1/devices/999")

        self.assertEqual(status, 404)
        self.assertEqual(payload["code"], "DEVICE_NOT_FOUND")

    def test_command_updates_state(self):
        status, payload = self.request(
            "POST",
            "/api/v1/devices/1/commands",
            {"capability": "temperature", "value": 23.0},
        )

        self.assertEqual(status, 202)
        self.assertEqual(payload["status"], "COMPLETED")
        _, device = self.request("GET", "/api/v1/devices/1")
        self.assertEqual(device["state"]["desired"]["temperature"], 23.0)

    def test_command_with_idempotency_key_is_replayed(self):
        status, first = self.request(
            "POST",
            "/api/v1/devices/1/commands",
            {"capability": "temperature", "value": 23.0},
            {"Idempotency-Key": "key-1"},
        )
        status2, second = self.request(
            "POST",
            "/api/v1/devices/1/commands",
            {"capability": "temperature", "value": 24.0},
            {"Idempotency-Key": "key-1"},
        )

        self.assertEqual((status, status2), (202, 202))
        self.assertEqual(first["commandId"], second["commandId"])

    def test_command_for_unsupported_capability_returns_422(self):
        status, payload = self.request(
            "POST",
            "/api/v1/devices/1/commands",
            {"capability": "switch", "value": "on"},
        )

        self.assertEqual(status, 422)
        self.assertEqual(payload["code"], "UNSUPPORTED_CAPABILITY")

    def test_command_with_invalid_body_returns_400(self):
        status, payload = self.request(
            "POST", "/api/v1/devices/1/commands", {"value": 23.0}
        )

        self.assertEqual(status, 400)
        self.assertEqual(payload["code"], "INVALID_COMMAND")

    def test_invalid_json_returns_400(self):
        request = urllib.request.Request(
            f"http://127.0.0.1:{self.port}/api/v1/devices/1/commands",
            data=b"{not json",
            headers={"Content-Type": "application/json"},
            method="POST",
        )
        with self.assertRaises(urllib.error.HTTPError) as context:
            urllib.request.urlopen(request, timeout=5)

        self.assertEqual(context.exception.code, 400)

    def test_sync_imports_devices_from_monolith(self):
        self.service.monolith_client = FakeMonolithClient(
            SENSORS + [{**SENSORS[0], "id": 2, "name": "Bedroom Temperature"}]
        )

        status, payload = self.request("POST", "/api/v1/devices/sync")

        self.assertEqual(status, 200)
        self.assertEqual(payload["imported"], 1)
        self.assertEqual(payload["total"], 2)

    def test_sync_reports_unavailable_monolith(self):
        self.service.monolith_client = FakeMonolithClient(
            error=MonolithUnavailable("down")
        )

        status, payload = self.request("POST", "/api/v1/devices/sync")

        self.assertEqual(status, 503)
        self.assertEqual(payload["code"], "MONOLITH_UNAVAILABLE")

    def test_unknown_route_returns_404(self):
        status, payload = self.request("GET", "/api/v1/unknown")

        self.assertEqual(status, 404)
        self.assertEqual(payload["code"], "NOT_FOUND")


if __name__ == "__main__":
    unittest.main()
