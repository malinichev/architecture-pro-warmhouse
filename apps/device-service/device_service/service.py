"""Сценарии сервиса устройств.

Сервис — единственное место, где сходятся репозиторий, монолит и правила
команд. HTTP-слой и клиенты остаются тонкими адаптерами.
"""

from __future__ import annotations

import threading
from typing import Any, Callable

from .domain import (
    Capability,
    Command,
    Device,
    DeviceNotFound,
    InvalidCommand,
    UnsupportedCapability,
    device_from_sensor,
    normalise_value,
    utcnow,
)
from .repository import DeviceRepository


class DeviceService:
    """Реестр устройств и конвейер команд."""

    def __init__(
        self,
        repository: DeviceRepository,
        monolith_client: Any,
        clock: Callable[[], Any] = utcnow,
    ) -> None:
        self.repository = repository
        self.monolith_client = monolith_client
        self._clock = clock
        self._commands: dict[tuple[str, str], Command] = {}
        self._lock = threading.Lock()

    # --- реестр ---------------------------------------------------------

    def sync_from_monolith(self) -> dict[str, int]:
        """Импортирует датчики монолита в реестр устройств.

        Идемпотентна: повторный вызов обновляет существующие устройства,
        а не создаёт дубликаты.
        """

        sensors = self.monolith_client.fetch_sensors()
        imported = 0
        updated = 0

        for sensor in sensors:
            device = device_from_sensor(sensor)
            existing = self.repository.get(device.id)
            if existing is None:
                imported += 1
            else:
                device.created_at = existing.created_at
                updated += 1
            self.repository.upsert(device)

        return {
            "imported": imported,
            "updated": updated,
            "total": self.repository.count(),
        }

    def list_devices(self) -> list[Device]:
        return sorted(self.repository.list(), key=_device_sort_key)

    def get_device(self, device_id: str) -> Device:
        device = self.repository.get(str(device_id))
        if device is None:
            raise DeviceNotFound(f"Устройство {device_id} не зарегистрировано")
        return device

    # --- команды --------------------------------------------------------

    def send_command(
        self,
        device_id: str,
        capability: str,
        value: Any,
        idempotency_key: str | None = None,
        ttl_seconds: int = 30,
    ) -> Command:
        """Проверяет команду и применяет её к состоянию устройства.

        MVP имитирует исполнительное устройство: подтверждение приходит
        сразу, поэтому команда завершается в момент приёма. В целевой
        архитектуре здесь была бы публикация в `device.command` и
        асинхронное подтверждение от устройства.
        """

        if not isinstance(capability, str) or not capability:
            raise InvalidCommand("Поле capability обязательно")
        if not isinstance(ttl_seconds, int) or not 1 <= ttl_seconds <= 60:
            raise InvalidCommand("ttlSeconds должен быть целым числом от 1 до 60")

        device = self.get_device(device_id)

        try:
            capability_enum = Capability(capability)
        except ValueError as error:
            raise UnsupportedCapability(
                f"Возможность {capability} не поддерживается"
            ) from error

        if capability_enum not in device.capabilities:
            raise UnsupportedCapability(
                f"Устройство {device.id} не поддерживает {capability_enum.value}"
            )

        normalised = normalise_value(capability_enum, value)
        key = (device.id, idempotency_key) if idempotency_key else None

        with self._lock:
            if key is not None and key in self._commands:
                return self._commands[key]

            command = Command.create(
                device_id=device.id,
                capability=capability_enum,
                value=normalised,
                accepted_at=self._clock(),
                ttl_seconds=ttl_seconds,
                idempotency_key=idempotency_key,
            )

            device.desired[capability_enum.value] = normalised
            device.reported[capability_enum.value] = normalised
            device.updated_at = command.accepted_at
            self.repository.upsert(device)

            if key is not None:
                self._commands[key] = command

            return command


def _device_sort_key(device: Device) -> tuple[int, str]:
    """Сортирует числовые id как числа: 1, 2, 10, а не 1, 10, 2."""

    try:
        return (0, f"{int(device.id):020d}")
    except ValueError:
        return (1, device.id)
