package ru.flowerqa;

import org.springframework.stereotype.Component;

import static ru.flowerqa.Scenario.Target.LOCAL;

@Component
final class FixtureSteps implements StepModule {
    @Override
    public void register(StepRegistry registry) {
        registry.add(LOCAL, "openShop", a -> s -> s.fixture().openShop());
        registry.add(LOCAL, "search", a -> {
            String query = a.text("query");
            int limit = a.number("limit", 1, 100);
            return s -> s.fixture().searchToShop(query, limit);
        });
        registry.add(LOCAL, "scroll", a -> {
            double fraction = a.number("percent", 0, 100) / 100.0;
            return s -> s.fixture().scroll(fraction);
        });
        registry.add(LOCAL, "browse", a -> {
            int min = a.number("min", 1, 100);
            int max = a.number("max", min, 100);
            return s -> s.fixture().browse(min, max);
        });
        registry.add(LOCAL, "openProduct", a -> s -> s.fixture().openProduct());
        registry.add(LOCAL, "addAndOpenCart", a -> s -> s.fixture().addAndOpenCart());
        registry.add(LOCAL, "quantity", a -> {
            int count = a.number("count", 1, 99);
            return s -> s.fixture().quantity(count);
        });
        registry.add(LOCAL, "remove", a -> s -> s.fixture().remove());
        registry.add(LOCAL, "openForm", a -> s -> s.fixture().openForm());
        registry.add(LOCAL, "fillForm", a -> s -> s.fixture().fillForm());
        registry.add(LOCAL, "consent", a -> {
            boolean privacy = a.flag("privacy");
            boolean terms = a.flag("terms");
            return s -> s.fixture().consent(privacy, terms);
        });
        registry.add(LOCAL, "expectBlocked", a -> {
            String message = a.text("message");
            return s -> s.fixture().assertBlocked(message);
        });
        registry.add(LOCAL, "submitOrder", a -> s -> s.fixture().submitOrder());
    }
}
