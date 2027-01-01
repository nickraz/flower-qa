package ru.flowerqa;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.core.io.Resource;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.stereotype.Component;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import ru.flowerqa.Scenario.Info;
import ru.flowerqa.Scenario.Target;

@Component
final class ScenarioCatalog {
    private final Map<String, Scenario> scenarios = new HashMap<>();

    ScenarioCatalog(ResourcePatternResolver resolver, List<StepModule> modules) throws IOException {
        var registry = new StepRegistry();
        modules.forEach(module -> module.register(registry));
        var options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        var yaml = new Yaml(new SafeConstructor(options));
        for (Resource file : resolver.getResources("classpath*:scenarios/*.yml")) {
            try (var stream = file.getInputStream()) {
                Scenario scenario = parse(new Arguments(yaml.load(stream)), registry);
                String id = scenario.info().id();
                if (scenarios.putIfAbsent(id, scenario) != null) {
                    throw new IllegalArgumentException("Повторный id " + id);
                }
            } catch (RuntimeException error) {
                throw new IllegalArgumentException(file + " — " + error.getMessage(), error);
            }
        }
        if (scenarios.isEmpty()) {
            throw new IllegalArgumentException("Нет сценариев в scenarios/*.yml");
        }
    }

    private Scenario parse(Arguments fields, StepRegistry registry) {
        String id = fields.text("id");
        if (!id.matches("[a-z][a-z0-9-]*")) {
            throw new IllegalArgumentException("Некорректный id " + id);
        }
        Target target = Target.valueOf(fields.text("target"));
        var steps = new ArrayList<Scenario.Step>();
        boolean sendsOrder = false;
        for (Object raw : fields.steps()) {
            if (sendsOrder) {
                throw new IllegalArgumentException("Отправка заказа должна быть последним шагом");
            }
            try {
                var step = registry.compile(target, raw);
                steps.add(step);
                sendsOrder = step.sendsOrder();
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("Шаг " + (steps.size() + 1) + " — " + ex.getMessage(), ex);
            }
        }
        var info = new Info(id, fields.text("title"), fields.text("description"),
                fields.number("order", 0, Integer.MAX_VALUE), target, sendsOrder);
        fields.finish();
        return new Scenario(info, List.copyOf(steps));
    }

    Scenario find(String id) {
        return scenarios.get(id);
    }

    List<Info> list() {
        return scenarios.values().stream().map(Scenario::info)
                .sorted(Comparator.comparingInt(Info::order).thenComparing(Info::id)).toList();
    }
}
