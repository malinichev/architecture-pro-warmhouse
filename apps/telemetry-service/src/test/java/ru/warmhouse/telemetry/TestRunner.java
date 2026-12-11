package ru.warmhouse.telemetry;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Минимальный тест-раннер на JDK: без JUnit и внешних зависимостей. */
public final class TestRunner {

    /** Действие, которое может бросить проверяемое исключение. */
    public interface ThrowingRunnable {
        void run() throws Exception;
    }

    private int passed;
    private final List<String> failures = new ArrayList<>();

    public void test(String name, ThrowingRunnable body) {
        try {
            body.run();
            passed++;
            System.out.println("  ok   " + name);
        } catch (Throwable error) {
            failures.add(name + ": " + error);
            System.out.println("  FAIL " + name + " -> " + error);
        }
    }

    public static void assertEquals(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError("expected <" + expected + "> but was <" + actual + ">");
        }
    }

    public static void assertEquals(double expected, double actual, double delta) {
        if (Math.abs(expected - actual) > delta) {
            throw new AssertionError("expected <" + expected + "> but was <" + actual + ">");
        }
    }

    public static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void assertNotNull(Object value, String message) {
        if (value == null) {
            throw new AssertionError(message);
        }
    }

    public static void assertThrows(Class<? extends Throwable> expected, ThrowingRunnable body) {
        try {
            body.run();
        } catch (Throwable error) {
            if (expected.isInstance(error)) {
                return;
            }
            throw new AssertionError("expected " + expected.getSimpleName() + " but got " + error);
        }
        throw new AssertionError("expected " + expected.getSimpleName() + " but nothing was thrown");
    }

    public int summary() {
        System.out.println();
        System.out.println("Passed: " + passed + ", failed: " + failures.size());
        for (String failure : failures) {
            System.out.println("  FAILED " + failure);
        }
        return failures.isEmpty() ? 0 : 1;
    }
}
