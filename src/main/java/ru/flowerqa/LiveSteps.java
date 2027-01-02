package ru.flowerqa;

import org.springframework.stereotype.Component;

@Component
final class LiveSteps implements StepModule {
    @Override
    public void register(StepRegistry registry) {
        registry.add("navigate", a -> {
            String path = a.text("path");
            if (!path.matches("/[a-zA-Z0-9/_-]*")) {
                throw new IllegalArgumentException("Нужен путь магазина, например /roses");
            }
            return s -> s.shop().navigate(path);
        });
        registry.add("scrollTo", a -> {
            String text = a.text("text");
            return s -> s.page().getByText(text).first().scrollIntoViewIfNeeded();
        });
        registry.add("visit", a -> {
            String section = a.text("section");
            String menu = a.optional("menu", "");
            return s -> s.shop().visit(section, menu);
        });
        registry.add("back", a -> s -> s.shop().back());
        registerSelection(registry);
        registerProducts(registry);
        registerCheckout(registry);
    }

    private void registerSelection(StepRegistry registry) {
        registry.add("filterBy", a -> {
            String field = a.text("field");
            String value = a.text("value");
            return s -> s.catalog().filter(field, value);
        });
        registry.add("sortExpensiveFirst", a -> s -> s.catalog().sortExpensiveFirst());
        registry.add("buyDiscounted", a -> s -> s.catalog().buyDiscounted());
        registry.add("selectNamed", a -> {
            String name = a.text("name");
            boolean buy = a.flag("buy");
            String fallback = a.optional("fallbackPath", null);
            if (fallback != null && (!buy || !fallback.matches("/[a-zA-Z0-9_-]+(/[a-zA-Z0-9_-]+)*"))) {
                throw new IllegalArgumentException("Для запасного раздела нужны buy: true и путь магазина");
            }
            String fallbackName = fallback == null ? null : a.text("fallbackName");
            return s -> s.catalog().selectNamed(name, buy, fallback, fallbackName);
        });
        registry.add("loadMore", a -> s -> s.catalog().loadMore());
        registry.add("selectLoaded", a -> {
            int position = a.number("position", 1, 1000);
            boolean buy = a.flag("buy");
            return s -> s.catalog().selectLoaded(position, buy);
        });
        registry.add("changeVariant", a -> {
            String from = a.text("from");
            String to = a.text("to");
            return s -> s.catalog().changeVariant(from, to);
        });
        registry.add("addVariant", a -> s -> s.catalog().addVariant());
    }

    private void registerProducts(StepRegistry registry) {
        registry.add("selectFirst", a -> {
            int required = a.numberOr("required", 1, 99, 1);
            return s -> s.shop().select(1, true, required);
        });
        registry.add("selectProduct", a -> {
            int position = a.number("position", 1, 1000);
            boolean buy = a.flag("buy");
            int required = a.numberOr("required", 1, 99, 1);
            return s -> s.shop().select(position, buy, required);
        });
        registry.add("selectGift", a -> {
            String name = a.text("name");
            String menu = a.text("menu");
            String fallback = a.text("fallback");
            return s -> s.shop().gift(name, menu, fallback);
        });
        registry.add("filterFlowers", a -> {
            int count = a.number("count", 1, 999);
            return s -> s.shop().filter(count);
        });
        registry.add("sortByPrice", a -> s -> s.page().locator("select[name=sort]").selectOption("price:asc"));
        registry.add("expectSortedFlowers", a -> {
            int count = a.number("count", 1, 999);
            return s -> s.shop().waitForRoses(count);
        });
        registry.add("expectFlowerCount", a -> {
            int count = a.number("count", 1, 999);
            return s -> s.shop().checkRoses(count);
        });
        registry.add("reviews", a -> {
            int count = a.number("count", 1, 100);
            return s -> s.shop().reviews(count);
        });
        registry.add("faq", a -> {
            String question = a.text("question");
            String answer = a.text("answer");
            return s -> s.shop().faq(question, answer);
        });
    }

    private void registerCheckout(StepRegistry registry) {
        registry.add("readTariff", a -> {
            String city = a.text("city");
            return s -> s.orders().readTariff(city);
        });
        registry.add("openCart", a -> s -> s.shop().openCart());
        registry.add("removeProduct", a -> {
            int position = a.number("position", 1, 1000);
            return s -> s.shop().remove(position);
        });
        registry.add("quantity", a -> {
            int count = a.number("count", 2, 99);
            return s -> s.orders().quantity(count);
        });
        registry.add("openForm", a -> s -> s.orders().openForm());
        registry.add("fillForm", a -> {
            String city = a.text("city");
            String address = a.optional("address", null);
            if (address == null) {
                DeliveryAddress.streets(city);
            }
            String time = a.optional("time", null);
            var configured = OrderPhones.from(a);
            return s -> s.orders().fillForm(city, address == null ? s.address(city) : address,
                    s.contacts(configured), time);
        });
        registry.add("card", a -> {
            String text = a.text("text");
            return s -> s.orders().card(text);
        });
        registry.add("consent", a -> s -> s.orders().consent());
        registry.addOrderSubmission("submitOrder", s -> s.orders().submit());
    }
}
