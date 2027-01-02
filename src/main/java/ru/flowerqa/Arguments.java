package ru.flowerqa;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Consumes validated fields once, leaving misspellings visible to finish(). */
final class Arguments {
    private final Map<?, ?> values;

    Arguments(Object raw) {
        if (!(raw instanceof Map<?, ?> map)) {
            throw new IllegalArgumentException("Ожидался набор полей");
        }
        values = new LinkedHashMap<>(map);
    }

    String text(String key) {
        if (values.remove(key) instanceof String value && !value.isBlank()) {
            return value.strip();
        }
        throw new IllegalArgumentException("Нужна непустая строка " + key);
    }

    String optional(String key, String fallback) {
        return values.containsKey(key) ? text(key) : fallback;
    }

    int number(String key, int min, int max) {
        if (values.remove(key) instanceof Integer value && value >= min && value <= max) {
            return value;
        }
        throw new IllegalArgumentException(key + " должен быть целым числом от " + min + " до " + max);
    }

    int numberOr(String key, int min, int max, int fallback) {
        return values.containsKey(key) ? number(key, min, max) : fallback;
    }

    boolean flag(String key) {
        if (values.remove(key) instanceof Boolean flag) {
            return flag;
        }
        throw new IllegalArgumentException("Нужно логическое значение " + key);
    }

    List<?> steps() {
        if (values.remove("steps") instanceof List<?> steps && !steps.isEmpty()) {
            return steps;
        }
        throw new IllegalArgumentException("Нужен непустой список steps");
    }

    void finish() {
        if (!values.isEmpty()) {
            throw new IllegalArgumentException("Неизвестные поля " + values.keySet());
        }
    }
}
