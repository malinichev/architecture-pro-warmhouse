"""Клиент монолита.

Пока монолит остаётся источником истины по датчикам, сервис устройств
читает их через существующий REST API. Когда монолит выведут из
эксплуатации, этот класс заменится на репозиторий устройств.
"""

from __future__ import annotations

import json
import urllib.error
import urllib.request
from typing import Any

from .domain import MonolithUnavailable


class MonolithClient:
    """Читает датчики из монолита по HTTP."""

    def __init__(self, base_url: str, timeout: float = 10.0) -> None:
        self.base_url = base_url.rstrip("/")
        self.timeout = timeout

    def fetch_sensors(self) -> list[dict[str, Any]]:
        url = f"{self.base_url}/api/v1/sensors"
        try:
            with urllib.request.urlopen(url, timeout=self.timeout) as response:
                payload = json.loads(response.read().decode("utf-8"))
        except (urllib.error.URLError, OSError, ValueError) as error:
            raise MonolithUnavailable(
                f"Не удалось прочитать датчики из монолита: {error}"
            ) from error

        if not isinstance(payload, list):
            raise MonolithUnavailable("Монолит вернул неожиданный ответ")

        return [
            sensor
            for sensor in payload
            if isinstance(sensor, dict) and sensor.get("id") is not None
        ]
