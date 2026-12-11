package ru.warmhouse.telemetry;

import static ru.warmhouse.telemetry.TestRunner.assertEquals;
import static ru.warmhouse.telemetry.TestRunner.assertThrows;
import static ru.warmhouse.telemetry.TestRunner.assertTrue;

import java.util.List;
import java.util.Map;

/** Проверяет разбор и сериализацию JSON без сторонних библиотек. */
public final class JsonTest {

    private JsonTest() {
    }

    public static void run(TestRunner runner) {
        runner.test("Json parses object with scalars", () -> {
            Map<String, Object> object = Json.asObject(
                    Json.parse("{\"a\":1,\"b\":\"x\",\"c\":true,\"d\":null}"));

            assertEquals(1L, object.get("a"));
            assertEquals("x", object.get("b"));
            assertEquals(Boolean.TRUE, object.get("c"));
            assertTrue(object.containsKey("d") && object.get("d") == null, "d must be null");
        });

        runner.test("Json parses nested objects and arrays", () -> {
            Map<String, Object> object = Json.asObject(
                    Json.parse("{\"devices\":[{\"id\":\"1\"},{\"id\":\"2\"}],\"total\":2}"));

            List<?> devices = (List<?>) object.get("devices");
            assertEquals(2, devices.size());
            assertEquals("2", Json.asObject(devices.get(1)).get("id"));
            assertEquals(2L, object.get("total"));
        });

        runner.test("Json parses escapes", () -> {
            Object value = Json.parse("\"a\\\"b\\n\\u00e9\"");

            assertEquals("a\"b\n\u00e9", value);
        });

        runner.test("Json writes and reads back the same structure", () -> {
            Map<String, Object> object = Json.asObject(Json.parse(
                    "{\"value\":21.5,\"unit\":\"°C\",\"ok\":true,\"items\":[1,2]}"));

            String written = Json.write(object);
            Map<String, Object> parsed = Json.asObject(Json.parse(written));

            assertEquals(21.5, ((Number) parsed.get("value")).doubleValue(), 0.0001);
            assertEquals("°C", parsed.get("unit"));
            assertEquals(Boolean.TRUE, parsed.get("ok"));
        });

        runner.test("Json rejects malformed input", () -> {
            assertThrows(IllegalArgumentException.class, () -> Json.parse("{not json"));
            assertThrows(IllegalArgumentException.class, () -> Json.parse("{\"a\":1} trailing"));
        });
    }
}
