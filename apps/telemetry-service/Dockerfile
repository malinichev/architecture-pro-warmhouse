# Сборка и тесты в одном этапе: javac компилирует сервис и тесты,
# затем прогоняется набор проверок. В runtime попадают только классы.
FROM eclipse-temurin:21-jdk-alpine AS build

WORKDIR /src

COPY src ./src

RUN mkdir -p /out/classes /out/test-classes \
    && javac --release 21 -encoding UTF-8 -d /out/classes \
        $(find src/main/java -name '*.java') \
    && javac --release 21 -encoding UTF-8 -cp /out/classes -d /out/test-classes \
        $(find src/test/java -name '*.java') \
    && java -cp /out/classes:/out/test-classes ru.warmhouse.telemetry.AllTests

FROM eclipse-temurin:21-jre-alpine

WORKDIR /app

COPY --from=build /out/classes ./classes

RUN addgroup -S app && adduser -S -G app app && chown -R app:app /app

USER app

ENV PORT=8083

EXPOSE 8083

CMD ["java", "-cp", "/app/classes", "ru.warmhouse.telemetry.Main"]
