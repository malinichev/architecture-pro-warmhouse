"""HTTP-сервер сервиса устройств и точка входа.

Конфигурация — только через переменные окружения (12-факторное
приложение): PORT, HOST, MONOLITH_URL, MONOLITH_TIMEOUT_SECONDS,
SYNC_ON_START, SYNC_ATTEMPTS, SYNC_DELAY_SECONDS.
"""

from __future__ import annotations

import json
import os
import sys
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse

from .api import DeviceApi
from .domain import MonolithUnavailable
from .monolith_client import MonolithClient
from .repository import InMemoryDeviceRepository
from .service import DeviceService


class DeviceRequestHandler(BaseHTTPRequestHandler):
    """Тонкая обвязка: читает запрос, вызывает API, пишет JSON."""

    api: DeviceApi
    server_version = "device-service/1.0"

    def do_GET(self) -> None:  # noqa: N802 - имя задано http.server
        self._dispatch("GET")

    def do_POST(self) -> None:  # noqa: N802
        self._dispatch("POST")

    def do_PUT(self) -> None:  # noqa: N802
        self._dispatch("PUT")

    def do_PATCH(self) -> None:  # noqa: N802
        self._dispatch("PATCH")

    def do_DELETE(self) -> None:  # noqa: N802
        self._dispatch("DELETE")

    def _dispatch(self, method: str) -> None:
        parsed = urlparse(self.path)
        length = int(self.headers.get("Content-Length") or 0)
        body = self.rfile.read(length) if length > 0 else b""

        status, payload = self.api.dispatch(
            method,
            parsed.path,
            parse_qs(parsed.query),
            body,
            dict(self.headers.items()),
        )

        data = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def log_message(self, format: str, *args: object) -> None:  # noqa: A002
        # Логи — в stdout, как требует 12-факторное приложение.
        sys.stdout.write(
            "%s - %s\n" % (self.address_string(), format % args)
        )
        sys.stdout.flush()


def create_server(
    api: DeviceApi, host: str = "0.0.0.0", port: int = 8082
) -> ThreadingHTTPServer:
    """Создаёт сервер с привязанным API (удобно для тестов на порту 0)."""

    handler = type(
        "BoundDeviceRequestHandler",
        (DeviceRequestHandler,),
        {"api": api},
    )
    return ThreadingHTTPServer((host, port), handler)


def build_service() -> DeviceService:
    monolith_url = os.getenv("MONOLITH_URL", "http://localhost:8080")
    timeout = float(os.getenv("MONOLITH_TIMEOUT_SECONDS", "10"))
    return DeviceService(
        InMemoryDeviceRepository(),
        MonolithClient(monolith_url, timeout=timeout),
    )


def sync_with_retries(service: DeviceService) -> None:
    attempts = int(os.getenv("SYNC_ATTEMPTS", "15"))
    delay = float(os.getenv("SYNC_DELAY_SECONDS", "2"))

    for attempt in range(1, attempts + 1):
        try:
            summary = service.sync_from_monolith()
            print(
                "device-service: imported {imported} devices from monolith, "
                "updated {updated}, total {total}".format(**summary),
                flush=True,
            )
            return
        except MonolithUnavailable as error:
            print(
                f"device-service: monolith is not ready "
                f"({attempt}/{attempts}): {error}",
                flush=True,
            )
            time.sleep(delay)

    print(
        "device-service: starting without imported devices; "
        "call POST /api/v1/devices/sync later",
        flush=True,
    )


def main() -> None:
    host = os.getenv("HOST", "0.0.0.0")
    port = int(os.getenv("PORT", "8082"))
    service = build_service()

    if os.getenv("SYNC_ON_START", "true").lower() in ("1", "true", "yes"):
        sync_with_retries(service)

    server = create_server(DeviceApi(service), host, port)
    print(f"device-service listening on http://{host}:{port}", flush=True)

    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
