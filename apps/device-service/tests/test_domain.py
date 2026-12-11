"""Тесты доменной модели сервиса устройств."""

import unittest
from datetime import datetime, timezone

from device_service.domain import (
    Capability,
    Command,
    Device,
    InvalidCommand,
    UnsupportedCapability,
    device_from_sensor,
    normalise_value,
)


class CapabilityTest(unittest.TestCase):
    def test_temperature_sensor_gets_temperature_capability(self):
        device = device_from_sensor(
            {
                "id": 1,
                "name": "Living Room Temperature",
                "type": "temperature",
                "location": "Living Room",
                "unit": "°C",
                "value": 21.5,
                "status": "active",
            }
        )

        self.assertEqual(device.capabilities, (Capability.TEMPERATURE,))
        self.assertEqual(device.desired, {"temperature": 21.5})
        self.assertEqual(device.reported, {"temperature": 21.5})

    def test_unknown_sensor_type_has_no_capabilities(self):
        device = device_from_sensor({"id": 9, "type": "smoke", "name": "Smoke"})

        self.assertEqual(device.capabilities, ())
        self.assertEqual(device.desired, {})


class NormaliseValueTest(unittest.TestCase):
    def test_switch_accepts_on_and_off(self):
        self.assertEqual(normalise_value(Capability.SWITCH, "on"), "on")
        self.assertEqual(normalise_value(Capability.SWITCH, "off"), "off")

    def test_switch_rejects_other_values(self):
        with self.assertRaises(InvalidCommand):
            normalise_value(Capability.SWITCH, "maybe")

    def test_dim_accepts_numbers_in_range(self):
        self.assertEqual(normalise_value(Capability.DIM, 0), 0)
        self.assertEqual(normalise_value(Capability.DIM, 100), 100)

    def test_dim_rejects_out_of_range(self):
        for value in (-1, 101, True, "50"):
            with self.subTest(value=value), self.assertRaises(InvalidCommand):
                normalise_value(Capability.DIM, value)

    def test_temperature_accepts_number(self):
        self.assertEqual(normalise_value(Capability.TEMPERATURE, 22), 22.0)
        self.assertEqual(normalise_value(Capability.TEMPERATURE, 21.5), 21.5)

    def test_temperature_rejects_non_number(self):
        for value in ("22", True, None):
            with self.subTest(value=value), self.assertRaises(InvalidCommand):
                normalise_value(Capability.TEMPERATURE, value)

    def test_lock_accepts_locked_and_unlocked(self):
        self.assertEqual(normalise_value(Capability.LOCK, "locked"), "locked")
        with self.assertRaises(InvalidCommand):
            normalise_value(Capability.LOCK, "open")


class SerialisationTest(unittest.TestCase):
    def test_device_is_serialised_in_camel_case(self):
        device = Device(
            id="1",
            name="Living Room Temperature",
            sensor_type="temperature",
            location="Living Room",
            unit="°C",
            status="active",
            capabilities=(Capability.TEMPERATURE,),
            desired={"temperature": 21.5},
            reported={"temperature": 21.5},
            legacy_sensor_id=1,
            created_at=datetime(2026, 1, 15, 9, 0, tzinfo=timezone.utc),
            updated_at=datetime(2026, 1, 15, 9, 0, tzinfo=timezone.utc),
        )

        payload = device.to_dict()

        self.assertEqual(payload["id"], "1")
        self.assertEqual(payload["capabilities"], ["temperature"])
        self.assertEqual(payload["state"]["desired"], {"temperature": 21.5})
        self.assertEqual(payload["legacySensorId"], 1)
        self.assertEqual(payload["createdAt"], "2026-01-15T09:00:00+00:00")

    def test_command_is_serialised_with_status(self):
        accepted_at = datetime(2026, 1, 15, 9, 35, 10, tzinfo=timezone.utc)
        command = Command(
            id="4d3c2b1a-0f9e-4d8c-7b6a-5e4d3c2b1a09",
            device_id="1",
            capability=Capability.SWITCH,
            value="on",
            status="COMPLETED",
            accepted_at=accepted_at,
            deadline_at=accepted_at,
        )

        payload = command.to_dict()

        self.assertEqual(payload["commandId"], command.id)
        self.assertEqual(payload["deviceId"], "1")
        self.assertEqual(payload["capability"], "switch")
        self.assertEqual(payload["value"], "on")
        self.assertEqual(payload["status"], "COMPLETED")


if __name__ == "__main__":
    unittest.main()
