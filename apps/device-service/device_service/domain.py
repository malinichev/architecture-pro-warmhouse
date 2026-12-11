"""Доменная модель сервиса устройств.

Модуль не знает ни про HTTP, ни про монолит: только устройства,
их возможности и команды. Это позволяет тестировать бизнес-правила
без поднятия сервера и подменять инфраструктуру в тестах.
"""

from __future__ import annotations

from dataclasses import dataclass, field
from datetime import datetime, timezone
from enum import Enum
from typing import Any, Mapping
from uuid import uuid4


def utcnow() -> datetime:
    """Текущее время в UTC — единственный источник времени в сервисе."""

    return datetime.now(timezone.utc)


class Capability(str, Enum):
    """Возможность устройства, а не его тип.

    Отопление, свет и ворота различаются набором возможностей,
    поэтому новый тип устройства не требует нового микросервиса.
    """

    TEMPERATURE = "temperature"
    SWITCH = "switch"
    DIM = "dim"
    LOCK = "lock"


# Тип датчика из монолита -> возможности устройства.
CAPABILITIES_BY_SENSOR_TYPE: dict[str, tuple[Capability, ...]] = {
    "temperature": (Capability.TEMPERATURE,),
    "heating": (Capability.SWITCH,),
    "light": (Capability.SWITCH, Capability.DIM),
    "gate": (Capability.SWITCH,),
    "lock": (Capability.LOCK,),
}


class DeviceError(Exception):
    """Базовая ошибка домена: превращается в RFC 7807-ответ HTTP-слоем."""

    code = "DEVICE_ERROR"
    status = 500
    title = "Ошибка сервиса устройств"

    def __init__(self, detail: str = "") -> None:
        super().__init__(detail or self.title)
        self.detail = detail or self.title

    def to_problem(self) -> dict[str, Any]:
        return {
            "type": f"https://docs.warmhouse.ru/errors/{self.code.lower().replace('_', '-')}",
            "title": self.title,
            "status": self.status,
            "detail": self.detail,
            "code": self.code,
        }


class DeviceNotFound(DeviceError):
    code = "DEVICE_NOT_FOUND"
    status = 404
    title = "Устройство не найдено"


class UnsupportedCapability(DeviceError):
    code = "UNSUPPORTED_CAPABILITY"
    status = 422
    title = "Устройство не поддерживает команду"


class InvalidCommand(DeviceError):
    code = "INVALID_COMMAND"
    status = 400
    title = "Некорректная команда"


class MonolithUnavailable(DeviceError):
    code = "MONOLITH_UNAVAILABLE"
    status = 503
    title = "Монолит недоступен"


def normalise_value(capability: Capability, value: Any) -> Any:
    """Проверяет значение команды и приводит его к каноническому виду."""

    if capability is Capability.SWITCH:
        if not isinstance(value, str) or value not in ("on", "off"):
            raise InvalidCommand("Для switch допустимы значения on и off")
        return value

    if capability is Capability.LOCK:
        if not isinstance(value, str) or value not in ("locked", "unlocked"):
            raise InvalidCommand("Для lock допустимы значения locked и unlocked")
        return value

    if isinstance(value, bool) or not isinstance(value, (int, float)):
        raise InvalidCommand(f"Для {capability.value} требуется число")

    if capability is Capability.DIM:
        if not 0 <= value <= 100:
            raise InvalidCommand("Для dim допустимы значения от 0 до 100")
        return int(value)

    return float(value)


@dataclass
class Device:
    """Устройство: паспорт, возможности и желаемое/фактическое состояние."""

    id: str
    name: str
    sensor_type: str
    location: str
    unit: str
    status: str
    capabilities: tuple[Capability, ...]
    desired: dict[str, Any] = field(default_factory=dict)
    reported: dict[str, Any] = field(default_factory=dict)
    source: str = "monolith"
    legacy_sensor_id: int | None = None
    created_at: datetime = field(default_factory=utcnow)
    updated_at: datetime = field(default_factory=utcnow)

    def to_dict(self) -> dict[str, Any]:
        return {
            "id": self.id,
            "name": self.name,
            "type": self.sensor_type,
            "location": self.location,
            "unit": self.unit,
            "status": self.status,
            "capabilities": [capability.value for capability in self.capabilities],
            "state": {
                "desired": dict(self.desired),
                "reported": dict(self.reported),
                "updatedAt": self.updated_at.isoformat(),
            },
            "source": self.source,
            "legacySensorId": self.legacy_sensor_id,
            "createdAt": self.created_at.isoformat(),
            "updatedAt": self.updated_at.isoformat(),
        }


@dataclass
class Command:
    """Принятая команда устройству."""

    id: str
    device_id: str
    capability: Capability
    value: Any
    status: str
    accepted_at: datetime
    deadline_at: datetime
    idempotency_key: str | None = None

    @classmethod
    def create(
        cls,
        device_id: str,
        capability: Capability,
        value: Any,
        accepted_at: datetime,
        ttl_seconds: int = 30,
        idempotency_key: str | None = None,
    ) -> "Command":
        from datetime import timedelta

        return cls(
            id=str(uuid4()),
            device_id=device_id,
            capability=capability,
            value=value,
            status="COMPLETED",
            accepted_at=accepted_at,
            deadline_at=accepted_at + timedelta(seconds=ttl_seconds),
            idempotency_key=idempotency_key,
        )

    def to_dict(self) -> dict[str, Any]:
        return {
            "commandId": self.id,
            "deviceId": self.device_id,
            "capability": self.capability.value,
            "value": self.value,
            "status": self.status,
            "acceptedAt": self.accepted_at.isoformat(),
            "deadlineAt": self.deadline_at.isoformat(),
        }


def device_from_sensor(sensor: Mapping[str, Any]) -> Device:
    """Строит устройство из датчика монолита (переходный период)."""

    sensor_type = str(sensor.get("type") or "unknown")
    capabilities = CAPABILITIES_BY_SENSOR_TYPE.get(sensor_type, ())
    state: dict[str, Any] = {}

    if Capability.TEMPERATURE in capabilities:
        value = sensor.get("value")
        if isinstance(value, (int, float)) and not isinstance(value, bool):
            state[Capability.TEMPERATURE.value] = float(value)

    sensor_id = str(sensor["id"])
    legacy_id = sensor.get("id")
    now = utcnow()

    return Device(
        id=sensor_id,
        name=str(sensor.get("name") or f"Device {sensor_id}"),
        sensor_type=sensor_type,
        location=str(sensor.get("location") or ""),
        unit=str(sensor.get("unit") or ""),
        status=str(sensor.get("status") or "inactive"),
        capabilities=capabilities,
        desired=dict(state),
        reported=dict(state),
        source="monolith",
        legacy_sensor_id=legacy_id if isinstance(legacy_id, int) else None,
        created_at=now,
        updated_at=now,
    )
