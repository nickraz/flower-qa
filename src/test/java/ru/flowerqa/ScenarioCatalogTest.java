package ru.flowerqa;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScenarioCatalogTest {
    private static final String HEADER = """
            id: extra
            title: Проверка корзины
            description: Тест
            order: 5
            target: LIVE
            """;
    private final List<StepModule> modules = List.of(new LiveSteps());

    private ScenarioCatalog load(String... files) throws IOException {
        return new ScenarioCatalog(resources(files), modules);
    }

    private PathMatchingResourcePatternResolver resources(String... files) {
        return new PathMatchingResourcePatternResolver() {
            @Override
            public Resource[] getResources(String pattern) {
                return Arrays.stream(files).map(text -> new ByteArrayResource(text.getBytes(StandardCharsets.UTF_8)))
                        .toArray(Resource[]::new);
            }
        };
    }

    @Test
    void discoversBundledScenarios() throws IOException {
        var catalog = new ScenarioCatalog(new PathMatchingResourcePatternResolver(), modules);
        assertTrue(catalog.list().stream().allMatch(info -> info.target() == Scenario.Target.LIVE));
        for (String id : List.of("live-roses", "live-card", "live-quantity", "live-filter",
                "live-gift", "live-region")) {
            var scenario = catalog.find(id);
            assertTrue(scenario.info().sendsOrder());
            assertEquals("submitOrder", scenario.steps().get(scenario.steps().size() - 1).name());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"strawberry", "premium", "rose-options", "hatbox", "discount",
        "sweets", "cart-edit", "load-more", "three-items", "pickup"})
    void newLiveRoutesUseSharedCheckoutExactlyOnce(String route) throws IOException {
        var catalog = new ScenarioCatalog(new PathMatchingResourcePatternResolver(), modules);
        var scenario = catalog.find("live-" + route);
        assertEquals(Scenario.Target.LIVE, scenario.info().target());
        assertTrue(scenario.info().sendsOrder());
        var steps = scenario.steps();
        var actions = steps.stream().map(Scenario.Step::name).toList();
        assertEquals(1, steps.stream().filter(Scenario.Step::sendsOrder).count());
        assertEquals(1, actions.stream().filter("openCart"::equals).count());
        assertEquals(List.of("openForm", "fillForm", "consent", "submitOrder"),
                actions.subList(actions.size() - 4, actions.size()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{action: selectLoaded, position: 0, buy: true}", "{action: filterBy, field: Цвет}",
        "{action: selectFirst, required: 0}",
        "{action: selectNamed, name: Набор, buy: true, fallbackPath: /gifts}",
        "{action: selectNamed, name: Набор, buy: true, fallbackPath: //outside, fallbackName: Другой}",
        "{action: selectNamed, name: Букет}", "{action: changeVariant, from: 7 роз}",
        "{action: removeProduct, position: -1}", "{action: fillForm, city: Пятигорск, time: 12}"})
    void rejectsInvalidLiveSteps(String step) {
        assertThrows(IllegalArgumentException.class, () -> load(HEADER + "steps: [" + step + "]"));
    }

    @Test
    void acceptsNewIdsAndPreservesOrder() throws IOException {
        var extra = HEADER
                + "steps: [{action: navigate, path: /roses}, selectFirst, openCart, {action: quantity, count: 4}]";
        var preview = HEADER.replace("extra", "preview").replace("5", "1")
                + "steps: [{action: navigate, path: /roses}]";
        var catalog = load(extra, preview);
        assertEquals(List.of("preview", "extra"), catalog.list().stream().map(Scenario.Info::id).toList());
        assertFalse(catalog.find("preview").info().sendsOrder());
        assertEquals(List.of("navigate", "selectFirst", "openCart", "quantity"),
                catalog.find("extra").steps().stream().map(Scenario.Step::name).toList());
    }

    @ParameterizedTest
    @ValueSource(strings = {"steps: []", "steps: [typo]", "steps: [openShop]", "steps: [quantity]",
        "steps: [{action: quantity, count: -1}]", "steps: [{action: openCart, typo: x}]",
        "steps: [openCart]\nid: again", "steps: [openCart]\nunknown: true", "steps: [openCart]\n---\nx: 1"})
    void rejectsMalformedDefinitions(String yaml) {
        assertThrows(IllegalArgumentException.class, () -> load(HEADER + yaml));
    }

    @Test
    void newModuleRunsInYamlOrderAndStopsOnFailure() throws IOException {
        var seen = new ArrayList<String>();
        StepModule extra = registry -> registry.add("record", args -> {
            String value = args.text("value");
            return session -> {
                if (value.equals("fail")) {
                    throw new IllegalStateException(value);
                }
                seen.add(value);
            };
        });
        String yaml = HEADER + """
                steps:
                  - {action: record, value: first}
                  - {action: record, value: second}
                  - {action: record, value: fail}
                  - {action: record, value: unreachable}
                """;
        var catalog = new ScenarioCatalog(resources(yaml), List.of(extra));
        var scenario = catalog.find("extra");
        assertThrows(IllegalStateException.class, () -> scenario.execute(null, new Random(0), false, seen::add,
                new CheckoutConfirmation(false, waiting -> { })));
        assertEquals(List.of("Шаг 1 / 4 · record", "first", "Шаг 2 / 4 · record", "second",
                "Шаг 3 / 4 · record"), seen);
    }

    @Test
    void rejectsLocalTarget() {
        var local = HEADER.replace("LIVE", "LOCAL") + "steps: [openCart]";
        assertThrows(IllegalArgumentException.class, () -> load(local));
    }

    @Test
    void rejectsDuplicateIds() {
        var file = HEADER + "steps: [openCart]";
        assertThrows(IllegalArgumentException.class, () -> load(file, file));
    }

    @Test
    void rejectsRepeatedSubmissionAndExternalUrls() {
        assertThrows(IllegalArgumentException.class, () -> load(HEADER + "steps: [submitOrder, submitOrder]"));
        assertThrows(IllegalArgumentException.class, () ->
                load(HEADER + "steps: [{action: navigate, path: https://x}]"));
    }
}
