package ru.flowerqa;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

import ru.flowerqa.Scenario.Target;

final class StepRegistry {
    private record Key(Target target, String name) {
    }

    private record Definition(boolean sendsOrder, Function<Arguments, Consumer<Session>> factory) {
    }

    private final Map<Key, Definition> factories = new HashMap<>();

    void add(Target target, String name, Function<Arguments, Consumer<Session>> factory) {
        register(new Key(target, name), new Definition(false, factory));
    }

    void addOrderSubmission(String name, Consumer<Session> submit) {
        register(new Key(Target.LIVE, name), new Definition(true, args -> submit));
    }

    private void register(Key key, Definition definition) {
        if (factories.putIfAbsent(key, definition) != null) {
            throw new IllegalArgumentException("Повторная регистрация шага " + key.name());
        }
    }

    Scenario.Step compile(Target target, Object raw) {
        String name;
        Arguments args;
        if (raw instanceof String simple) {
            name = simple;
            args = new Arguments(Map.of());
        } else {
            args = new Arguments(raw);
            name = args.text("action");
        }
        var definition = factories.get(new Key(target, name));
        if (definition == null) {
            throw new IllegalArgumentException("Неизвестный шаг " + name + " для " + target);
        }
        var action = definition.factory().apply(args);
        args.finish();
        return new Scenario.Step(name, definition.sendsOrder(), action);
    }
}
