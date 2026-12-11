#!/bin/sh
# Локальный прогон тестов сервиса телеметрии: JDK без внешних зависимостей.
set -e
cd "$(dirname "$0")"
BUILD_DIR="build/classes"
rm -rf "$BUILD_DIR"
mkdir -p "$BUILD_DIR"
javac --release 21 -encoding UTF-8 -d "$BUILD_DIR" \
  $(find src/main/java src/test/java -name '*.java')
java -cp "$BUILD_DIR" ru.warmhouse.telemetry.AllTests
