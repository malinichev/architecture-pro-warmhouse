"""Хранилище устройств.

В MVP реестр живёт в памяти процесса: сервис не хранит историю,
а после рестарта заново импортирует устройства из монолита.
Интерфейс репозитория оставляет место для PostgreSQL без изменения
домена и сценариев.
"""

from __future__ import annotations

import threading
from abc import ABC, abstractmethod

from .domain import Device


class DeviceRepository(ABC):
    """Абстрактный репозиторий устройств."""

    @abstractmethod
    def upsert(self, device: Device) -> None:
        """Создаёт устройство или заменяет существующее с тем же id."""

    @abstractmethod
    def get(self, device_id: str) -> Device | None:
        """Возвращает устройство по id или None."""

    @abstractmethod
    def list(self) -> list[Device]:
        """Возвращает все устройства."""

    @abstractmethod
    def count(self) -> int:
        """Возвращает количество устройств."""


class InMemoryDeviceRepository(DeviceRepository):
    """Потокобезопасный репозиторий в памяти."""

    def __init__(self) -> None:
        self._devices: dict[str, Device] = {}
        self._lock = threading.Lock()

    def upsert(self, device: Device) -> None:
        with self._lock:
            self._devices[device.id] = device

    def get(self, device_id: str) -> Device | None:
        with self._lock:
            return self._devices.get(device_id)

    def list(self) -> list[Device]:
        with self._lock:
            return list(self._devices.values())

    def count(self) -> int:
        with self._lock:
            return len(self._devices)
