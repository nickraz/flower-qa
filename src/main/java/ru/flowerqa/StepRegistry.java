package ru.flowerqa;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

final class StepRegistry {
    private record Definition(boolean sendsOrder, Function<Arguments, Consumer<Session>> factory) {
    }

    private final Map<String, Definition> factories = new HashMap<>();

    void add(String name, Function<Arguments, Consumer<Session>> factory) {
        register(name, new Definition(false, factory));
    }

    void addOrderSubmission(String name, Consumer<Session> submit) {
        register(name, new Definition(true, args -> submit));
    }

    private void register(String key, Definition definition) {
        if (factories.putIfAbsent(key, definition) != null) {
            throw new IllegalArgumentException("Повторная регистрация шага " + key);
        }
    }

    Scenario.Step compile(Object raw) {
        String name;
        Arguments args;
        if (raw instanceof String simple) {
            name = simple;
            args = new Arguments(Map.of());
        } else {
            args = new Arguments(raw);
            name = args.text("action");
        }
        var definition = factories.get(name);
        if (definition == null) {
            throw new IllegalArgumentException("Неизвестный шаг " + name);
        }
        var action = definition.factory().apply(args);
        args.finish();
        return new Scenario.Step(name, definition.sendsOrder(), action);
    }
}
