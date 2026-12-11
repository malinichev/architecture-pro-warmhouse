"""Тесты сценариев сервиса устройств."""

import unittest

from device_service.domain import (
    Capability,
    DeviceNotFound,
    InvalidCommand,
    MonolithUnavailable,
    UnsupportedCapability,
)
from device_service.repository import InMemoryDeviceRepository
from device_service.service import DeviceService


class FakeMonolithClient:
    """Подменяет монолит: отдаёт заранее заданные датчики."""

    def __init__(self, sensors=None, error=None):
        self.sensors = sensors or []
        self.error = error
        self.calls = 0

    def fetch_sensors(self):
        self.calls += 1
        if self.error is not None:
            raise self.error
        return self.sensors


def sensor(sensor_id=1, name="Living Room Temperature", value=21.5, status="active"):
    return {
        "id": sensor_id,
        "name": name,
        "type": "temperature",
        "location": "Living Room",
        "unit": "°C",
        "value": value,
        "status": status,
    }


def make_service(sensors=None, error=None):
    client = FakeMonolithClient(sensors, error)
    return DeviceService(InMemoryDeviceRepository(), client), client


class SyncTest(unittest.TestCase):
    def test_sync_imports_sensors_as_devices(self):
        service, client = make_service([sensor(1), sensor(2, name="Bedroom Temperature")])

        summary = service.sync_from_monolith()

        self.assertEqual(summary, {"imported": 2, "updated": 0, "total": 2})
        self.assertEqual(client.calls, 1)
        self.assertEqual([device.id for device in service.list_devices()], ["1", "2"])

    def test_repeated_sync_updates_without_duplicating(self):
        service, _ = make_service([sensor(1)])
        service.sync_from_monolith()

        service.monolith_client = FakeMonolithClient([sensor(1, name="Renamed", value=19.0)])
        summary = service.sync_from_monolith()

        self.assertEqual(summary, {"imported": 0, "updated": 1, "total": 1})
        device = service.get_device("1")
        self.assertEqual(device.name, "Renamed")
        self.assertEqual(device.reported["temperature"], 19.0)

    def test_sync_keeps_devices_when_monolith_returns_nothing(self):
        service, _ = make_service([sensor(1)])
        service.sync_from_monolith()

        service.monolith_client = FakeMonolithClient([])
        summary = service.sync_from_monolith()

        self.assertEqual(summary["total"], 1)

    def test_sync_reports_monolith_failure(self):
        service, _ = make_service(error=MonolithUnavailable("no connection"))

        with self.assertRaises(MonolithUnavailable):
            service.sync_from_monolith()


class CommandTest(unittest.TestCase):
    def setUp(self):
        self.service, _ = make_service([sensor(1)])
        self.service.sync_from_monolith()

    def test_unknown_device_is_not_found(self):
        with self.assertRaises(DeviceNotFound):
            self.service.get_device("999")

    def test_command_updates_desired_and_reported_state(self):
        command = self.service.send_command("1", "temperature", 22.5)

        device = self.service.get_device("1")
        self.assertEqual(device.desired["temperature"], 22.5)
        self.assertEqual(device.reported["temperature"], 22.5)
        self.assertEqual(command.status, "COMPLETED")
        self.assertEqual(command.device_id, "1")

    def test_unknown_capability_is_rejected(self):
        with self.assertRaises(UnsupportedCapability):
            self.service.send_command("1", "switch", "on")

    def test_invalid_value_is_rejected(self):
        with self.assertRaises(InvalidCommand):
            self.service.send_command("1", "temperature", "warm")

    def test_same_idempotency_key_returns_same_command(self):
        first = self.service.send_command("1", "temperature", 22.0, idempotency_key="key-1")
        second = self.service.send_command("1", "temperature", 23.0, idempotency_key="key-1")

        self.assertEqual(first.id, second.id)
        self.assertEqual(self.service.get_device("1").reported["temperature"], 22.0)

    def test_different_idempotency_keys_create_new_commands(self):
        first = self.service.send_command("1", "temperature", 22.0, idempotency_key="key-1")
        second = self.service.send_command("1", "temperature", 23.0, idempotency_key="key-2")

        self.assertNotEqual(first.id, second.id)

    def test_switch_device_supports_switch_capability(self):
        service, _ = make_service(
            [
                {
                    "id": 3,
                    "name": "Gate",
                    "type": "gate",
                    "location": "Yard",
                    "unit": "",
                    "value": 0,
                    "status": "active",
                }
            ]
        )
        service.sync_from_monolith()

        command = service.send_command("3", "switch", "on")

        self.assertEqual(command.capability, Capability.SWITCH)
        self.assertEqual(service.get_device("3").reported["switch"], "on")


if __name__ == "__main__":
    unittest.main()
