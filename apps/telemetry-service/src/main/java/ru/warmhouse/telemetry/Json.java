package ru.warmhouse.telemetry;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Минимальный JSON-парсер и сериализатор.
 *
 * <p>Сервис намеренно не тянет внешние библиотеки: JDK даёт HTTP-сервер и
 * HTTP-клиент, а JSON-обмен в MVP состоит из простых объектов и массивов.
 */
public final class Json {

    private final String source;
    private int index;

    private Json(String source) {
        this.source = source;
    }

    /** Разбирает JSON-текст в Map/List/String/Long/Double/Boolean/null. */
    public static Object parse(String text) {
        if (text == null) {
            throw new IllegalArgumentException("JSON text is null");
        }
        Json parser = new Json(text);
        Object value = parser.readValue();
        parser.skipWhitespace();
        if (parser.index != text.length()) {
            throw new IllegalArgumentException(
                    "Unexpected trailing data at position " + parser.index);
        }
        return value;
    }

    /** Приводит разобранное значение к JSON-объекту. */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> asObject(Object value) {
        if (!(value instanceof Map<?, ?>)) {
            throw new IllegalArgumentException("Expected JSON object");
        }
        return (Map<String, Object>) value;
    }

    /** Приводит разобранное значение к JSON-массиву. */
    @SuppressWarnings("unchecked")
    public static List<Object> asArray(Object value) {
        if (!(value instanceof List<?>)) {
            throw new IllegalArgumentException("Expected JSON array");
        }
        return (List<Object>) value;
    }

    /** Сериализует Map/List/скаляры в JSON-текст. */
    public static String write(Object value) {
        StringBuilder builder = new StringBuilder();
        writeValue(value, builder);
        return builder.toString();
    }

    // --- разбор ---------------------------------------------------------

    private Object readValue() {
        skipWhitespace();
        if (index >= source.length()) {
            throw new IllegalArgumentException("Unexpected end of JSON");
        }
        char current = source.charAt(index);
        return switch (current) {
            case '{' -> readObject();
            case '[' -> readArray();
            case '"' -> readString();
            case 't' -> {
                expect("true");
                yield Boolean.TRUE;
            }
            case 'f' -> {
                expect("false");
                yield Boolean.FALSE;
            }
            case 'n' -> {
                expect("null");
                yield null;
            }
            default -> {
                if (current == '-' || (current >= '0' && current <= '9')) {
                    yield readNumber();
                }
                throw new IllegalArgumentException(
                        "Unexpected character '" + current + "' at position " + index);
            }
        };
    }

    private Map<String, Object> readObject() {
        Map<String, Object> result = new LinkedHashMap<>();
        index++; // {
        skipWhitespace();
        if (peek() == '}') {
            index++;
            return result;
        }
        while (true) {
            skipWhitespace();
            if (peek() != '"') {
                throw new IllegalArgumentException(
                        "Expected object key at position " + index);
            }
            String key = readString();
            skipWhitespace();
            expect(":");
            result.put(key, readValue());
            skipWhitespace();
            char next = peek();
            if (next == ',') {
                index++;
                continue;
            }
            expect("}");
            return result;
        }
    }

    private List<Object> readArray() {
        List<Object> result = new ArrayList<>();
        index++; // [
        skipWhitespace();
        if (peek() == ']') {
            index++;
            return result;
        }
        while (true) {
            result.add(readValue());
            skipWhitespace();
            char next = peek();
            if (next == ',') {
                index++;
                continue;
            }
            expect("]");
            return result;
        }
    }

    private String readString() {
        expect("\"");
        StringBuilder builder = new StringBuilder();
        while (index < source.length()) {
            char current = source.charAt(index++);
            if (current == '"') {
                return builder.toString();
            }
            if (current != '\\') {
                builder.append(current);
                continue;
            }
            if (index >= source.length()) {
                break;
            }
            char escaped = source.charAt(index++);
            switch (escaped) {
                case '"' -> builder.append('"');
                case '\\' -> builder.append('\\');
                case '/' -> builder.append('/');
                case 'b' -> builder.append('\b');
                case 'f' -> builder.append('\f');
                case 'n' -> builder.append('\n');
                case 'r' -> builder.append('\r');
                case 't' -> builder.append('\t');
                case 'u' -> builder.append(readUnicodeEscape());
                default -> throw new IllegalArgumentException(
                        "Invalid escape sequence \\" + escaped);
            }
        }
        throw new IllegalArgumentException("Unterminated string");
    }

    private char readUnicodeEscape() {
        if (index + 4 > source.length()) {
            throw new IllegalArgumentException("Truncated unicode escape");
        }
        String hex = source.substring(index, index + 4);
        index += 4;
        try {
            return (char) Integer.parseInt(hex, 16);
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException("Invalid unicode escape \\u" + hex, error);
        }
    }

    private Object readNumber() {
        int start = index;
        while (index < source.length() && isNumberCharacter(source.charAt(index))) {
            index++;
        }
        String token = source.substring(start, index);
        try {
            if (token.indexOf('.') >= 0 || token.indexOf('e') >= 0 || token.indexOf('E') >= 0) {
                return Double.parseDouble(token);
            }
            return Long.parseLong(token);
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException("Invalid number " + token, error);
        }
    }

    private static boolean isNumberCharacter(char value) {
        return (value >= '0' && value <= '9')
                || value == '-'
                || value == '+'
                || value == '.'
                || value == 'e'
                || value == 'E';
    }

    private char peek() {
        if (index >= source.length()) {
            throw new IllegalArgumentException("Unexpected end of JSON");
        }
        return source.charAt(index);
    }

    private void expect(String literal) {
        if (!source.startsWith(literal, index)) {
            throw new IllegalArgumentException(
                    "Expected '" + literal + "' at position " + index);
        }
        index += literal.length();
    }

    private void skipWhitespace() {
        while (index < source.length() && Character.isWhitespace(source.charAt(index))) {
            index++;
        }
    }

    // --- сериализация ---------------------------------------------------

    private static void writeValue(Object value, StringBuilder builder) {
        if (value == null) {
            builder.append("null");
        } else if (value instanceof String text) {
            builder.append(quote(text));
        } else if (value instanceof Boolean flag) {
            builder.append(flag);
        } else if (value instanceof Double number) {
            writeFloating(number, builder);
        } else if (value instanceof Float number) {
            writeFloating(number.doubleValue(), builder);
        } else if (value instanceof Number number) {
            builder.append(number);
        } else if (value instanceof Map<?, ?> map) {
            writeObject(map, builder);
        } else if (value instanceof Iterable<?> iterable) {
            writeArray(iterable, builder);
        } else {
            throw new IllegalArgumentException(
                    "Unsupported JSON value: " + value.getClass().getName());
        }
    }

    private static void writeFloating(double number, StringBuilder builder) {
        if (Double.isNaN(number) || Double.isInfinite(number)) {
            throw new IllegalArgumentException("JSON does not support NaN or Infinity");
        }
        if (number == Math.rint(number) && Math.abs(number) < 1e15) {
            builder.append((long) number);
        } else {
            builder.append(number);
        }
    }

    private static void writeObject(Map<?, ?> map, StringBuilder builder) {
        builder.append('{');
        boolean first = true;
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (!(entry.getKey() instanceof String key)) {
                throw new IllegalArgumentException("JSON object keys must be strings");
            }
            if (!first) {
                builder.append(',');
            }
            first = false;
            builder.append(quote(key)).append(':');
            writeValue(entry.getValue(), builder);
        }
        builder.append('}');
    }

    private static void writeArray(Iterable<?> iterable, StringBuilder builder) {
        builder.append('[');
        boolean first = true;
        for (Object item : iterable) {
            if (!first) {
                builder.append(',');
            }
            first = false;
            writeValue(item, builder);
        }
        builder.append(']');
    }

    /** Экранирует строку для JSON. */
    public static String quote(String value) {
        StringBuilder builder = new StringBuilder(value.length() + 2);
        builder.append('"');
        for (int i = 0; i < value.length(); i++) {
            char current = value.charAt(i);
            switch (current) {
                case '"' -> builder.append("\\\"");
                case '\\' -> builder.append("\\\\");
                case '\b' -> builder.append("\\b");
                case '\f' -> builder.append("\\f");
                case '\n' -> builder.append("\\n");
                case '\r' -> builder.append("\\r");
                case '\t' -> builder.append("\\t");
                default -> {
                    if (current < 0x20) {
                        builder.append(String.format("\\u%04x", (int) current));
                    } else {
                        builder.append(current);
                    }
                }
            }
        }
        builder.append('"');
        return builder.toString();
    }
}
