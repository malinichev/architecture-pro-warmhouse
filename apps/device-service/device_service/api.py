"""HTTP-слой сервиса устройств.

Роутинг вынесен из обработчика `http.server`, чтобы тесты могли
проверять контракт без сокетов, а сервер оставался тонкой обвязкой.
"""

from __future__ import annotations

import json
import re
from typing import Any
from .domain import DeviceError, InvalidCommand
from .service import DeviceService

DEVICE_PATH = re.compile(r"^/api/v1/devices/(?P<device_id>[^/]+)$")
COMMANDS_PATH = re.compile(r"^/api/v1/devices/(?P<device_id>[^/]+)/commands$")


def _not_found() -> dict[str, Any]:
    return {
        "type": "https://docs.warmhouse.ru/errors/not-found",
        "title": "Ресурс не найден",
        "status": 404,
        "detail": "Маршрут не описан в API сервиса устройств",
        "code": "NOT_FOUND",
    }


def _method_not_allowed() -> dict[str, Any]:
    return {
        "type": "https://docs.warmhouse.ru/errors/method-not-allowed",
        "title": "Метод не поддерживается",
        "status": 405,
        "detail": "Для этого маршрута используется другой HTTP-метод",
        "code": "METHOD_NOT_ALLOWED",
    }


class DeviceApi:
    """Диспетчер запросов: метод + путь -> статус и JSON-ответ."""

    def __init__(self, service: DeviceService) -> None:
        self.service = service

    def dispatch(
        self,
        method: str,
        path: str,
        query: dict[str, list[str]] | None = None,
        body: bytes = b"",
        headers: dict[str, str] | None = None,
    ) -> tuple[int, dict[str, Any]]:
        query = query or {}
        try:
            return self._route(
                method.upper(),
                path.rstrip("/") or "/",
                query,
                body,
                headers or {},
            )
        except DeviceError as error:
            return error.status, error.to_problem()

    def _route(
        self,
        method: str,
        path: str,
        query: dict[str, list[str]],
        body: bytes,
        headers: dict[str, str],
    ) -> tuple[int, dict[str, Any]]:
        if path == "/health":
            if method != "GET":
                return 405, _method_not_allowed()
            return 200, {
                "status": "ok",
                "service": "device-service",
                "devices": self.service.repository.count(),
            }

        if path == "/api/v1/devices":
            if method != "GET":
                return 405, _method_not_allowed()
            devices = [device.to_dict() for device in self.service.list_devices()]
            return 200, {"devices": devices, "total": len(devices)}

        if path == "/api/v1/devices/sync":
            if method != "POST":
                return 405, _method_not_allowed()
            summary = self.service.sync_from_monolith()
            return 200, {**summary, "source": "monolith"}

        device_match = DEVICE_PATH.match(path)
        if device_match:
            if method != "GET":
                return 405, _method_not_allowed()
            device = self.service.get_device(device_match.group("device_id"))
            return 200, device.to_dict()

        command_match = COMMANDS_PATH.match(path)
        if command_match:
            if method != "POST":
                return 405, _method_not_allowed()
            return self._create_command(
                command_match.group("device_id"), body, headers
            )

        return 404, _not_found()

    def _create_command(
        self, device_id: str, body: bytes, headers: dict[str, str]
    ) -> tuple[int, dict[str, Any]]:
        payload = _parse_body(body)

        capability = payload.get("capability")
        if not isinstance(capability, str) or not capability:
            raise InvalidCommand("Поле capability обязательно")

        if "value" not in payload:
            raise InvalidCommand("Поле value обязательно")

        ttl_seconds = payload.get("ttlSeconds", 30)
        if isinstance(ttl_seconds, bool) or not isinstance(ttl_seconds, int):
            raise InvalidCommand("ttlSeconds должен быть целым числом")

        idempotency_key = headers.get("Idempotency-Key") or headers.get(
            "idempotency-key"
        )
        command = self.service.send_command(
            device_id=device_id,
            capability=capability,
            value=payload["value"],
            idempotency_key=idempotency_key,
            ttl_seconds=ttl_seconds,
        )
        return 202, command.to_dict()


def _parse_body(body: bytes) -> dict[str, Any]:
    if not body:
        return {}
    try:
        payload = json.loads(body.decode("utf-8"))
    except (UnicodeDecodeError, json.JSONDecodeError) as error:
        raise InvalidCommand("Тело запроса не является корректным JSON") from error

    if not isinstance(payload, dict):
        raise InvalidCommand("Тело запроса должно быть JSON-объектом")
    return payload
