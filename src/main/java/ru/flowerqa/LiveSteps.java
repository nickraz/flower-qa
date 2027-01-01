package ru.flowerqa;

import org.springframework.stereotype.Component;

import static ru.flowerqa.Scenario.Target.LIVE;

@Component
final class LiveSteps implements StepModule {
    @Override
    public void register(StepRegistry registry) {
        registry.add(LIVE, "navigate", a -> {
            String path = a.text("path");
            if (!path.matches("/[a-zA-Z0-9/_-]*")) {
                throw new IllegalArgumentException("Нужен путь магазина, например /roses");
            }
            return s -> s.shop().navigate(path);
        });
        registry.add(LIVE, "scrollTo", a -> {
            String text = a.text("text");
            return s -> s.page().getByText(text).first().scrollIntoViewIfNeeded();
        });
        registry.add(LIVE, "visit", a -> {
            String section = a.text("section");
            String menu = a.optional("menu", "");
            return s -> s.shop().visit(section, menu);
        });
        registry.add(LIVE, "back", a -> s -> s.shop().back());
        registerProducts(registry);
        registerCheckout(registry);
    }

    private void registerProducts(StepRegistry registry) {
        registry.add(LIVE, "selectFirst", a -> s -> s.shop().selectFirst());
        registry.add(LIVE, "selectProduct", a -> {
            int position = a.number("position", 1, 1000);
            boolean buy = a.flag("buy");
            return s -> s.shop().select(position, buy);
        });
        registry.add(LIVE, "selectGift", a -> {
            String name = a.text("name");
            String menu = a.text("menu");
            String fallback = a.text("fallback");
            return s -> s.shop().gift(name, menu, fallback);
        });
        registry.add(LIVE, "filterFlowers", a -> {
            int count = a.number("count", 1, 999);
            return s -> s.shop().filter(count);
        });
        registry.add(LIVE, "sortByPrice", a -> s -> s.page().locator("select[name=sort]").selectOption("price:asc"));
        registry.add(LIVE, "expectSortedFlowers", a -> {
            int count = a.number("count", 1, 999);
            return s -> s.shop().waitForRoses(count);
        });
        registry.add(LIVE, "expectFlowerCount", a -> {
            int count = a.number("count", 1, 999);
            return s -> s.shop().checkRoses(count);
        });
        registry.add(LIVE, "reviews", a -> {
            int count = a.number("count", 1, 100);
            return s -> s.shop().reviews(count);
        });
        registry.add(LIVE, "faq", a -> {
            String question = a.text("question");
            String answer = a.text("answer");
            return s -> s.shop().faq(question, answer);
        });
    }

    private void registerCheckout(StepRegistry registry) {
        registry.add(LIVE, "readTariff", a -> {
            String city = a.text("city");
            return s -> s.orders().readTariff(city);
        });
        registry.add(LIVE, "openCart", a -> s -> s.shop().openCart());
        registry.add(LIVE, "quantity", a -> {
            int count = a.number("count", 2, 99);
            return s -> s.orders().quantity(count);
        });
        registry.add(LIVE, "openForm", a -> s -> s.orders().openForm());
        registry.add(LIVE, "fillForm", a -> {
            String city = a.text("city");
            String address = a.optional("address", null);
            if (address == null) {
                DeliveryAddress.streets(city);
            }
            var configured = OrderPhones.from(a);
            return s -> s.orders().fillForm(city, address == null ? s.address(city) : address, s.contacts(configured));
        });
        registry.add(LIVE, "card", a -> {
            String text = a.text("text");
            return s -> s.orders().card(text);
        });
        registry.add(LIVE, "consent", a -> s -> s.orders().consent());
        registry.addOrderSubmission("submitOrder", s -> s.orders().submit());
    }
}
