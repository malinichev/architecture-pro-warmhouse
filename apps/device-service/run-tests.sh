#!/bin/sh
# Локальный прогон тестов сервиса устройств (без Docker).
set -e
cd "$(dirname "$0")"
python3 -m unittest discover -s tests -t .
