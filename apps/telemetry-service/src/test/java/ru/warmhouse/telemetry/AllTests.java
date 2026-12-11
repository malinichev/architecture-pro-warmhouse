package ru.warmhouse.telemetry;

/** Точка входа тестов: запускает все наборы и возвращает код выхода. */
public final class AllTests {

    private AllTests() {
    }

    public static void main(String[] args) {
        TestRunner runner = new TestRunner();

        JsonTest.run(runner);
        InMemoryReadingStoreTest.run(runner);
        TelemetryServiceTest.run(runner);
        TelemetryApiTest.run(runner);

        int exitCode = runner.summary();
        if (exitCode != 0) {
            System.exit(exitCode);
        }
    }
}
