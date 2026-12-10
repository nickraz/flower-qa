package ru.flowerqa;

import java.net.URI;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.regex.Pattern;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

public final class Scenarios {
    private static final String QUERY = "Доставка цветов Пятигорск";
    private static final String DOMAIN = "pervomai-172.ru";
    private static final int SEARCH_LIMIT = 10;
    private static final ZoneId SHOP_ZONE = ZoneId.of("Europe/Moscow");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd-MM-uuuu");
    private static final List<String> NAMES = List.of("Анна", "Николай", "Валерий");
    private static final List<String> STREETS = List.of("Нежнова", "Пестова", "Козлова");

    private final Page page;
    private final String base;
    private final Random random;
    private final boolean delays;
    private final Consumer<String> log;
    private final AtomicInteger orderPosts = new AtomicInteger();

    private Scenarios(Page page, String base, Random random, boolean delays, Consumer<String> log) {
        this.page = page;
        this.base = base;
        this.random = random;
        this.delays = delays;
        this.log = log;
        page.onRequest(request -> {
            if (request.url().equals(base + "/fixture-api/orders") && "POST".equals(request.method())) {
                orderPosts.incrementAndGet();
            }
        });
    }

    public static void execute(String scenario, Page page, String base, Random random,
                               boolean realisticDelays, Consumer<String> log) {
        var test = new Scenarios(page, base, random, realisticDelays, log);
        switch (scenario) {
            case "checkout" -> test.checkout();
            case "cart" -> test.cart();
            case "consent" -> test.consent();
            default -> throw new IllegalArgumentException("Неизвестный сценарий: " + scenario);
        }
    }

    private Locator field(String id) {
        return page.getByTestId(id);
    }

    private void checkout() {
        searchToShop();
        scroll(1);
        int count = 2 + random.nextInt(3);
        for (int i = 0; i < count; i++) {
            visitMenu();
            scroll(1);
        }
        openProduct();
        scroll(0.5);
        scroll(0);
        addAndOpenCart();
        openForm();
        fillForm();
        field("privacy").check();
        field("terms").check();
        submitOrder();
    }

    private void cart() {
        openShop();
        openProduct();
        addAndOpenCart();
        int unit = amount("unit-price");
        require(unit > 0, "Цена товара должна быть положительной");
        assertThat(field("quantity")).hasValue("1");
        assertThat(field("total")).hasText(Integer.toString(unit));
        field("quantity").fill("3");
        field("quantity").press("Tab");
        assertThat(field("quantity")).hasValue("3");
        assertThat(field("total")).hasText(Integer.toString(Math.multiplyExact(unit, 3)));
        log.accept("Корзина пересчитала сумму для трёх единиц товара.");
        field("remove").click();
        assertThat(field("cart-empty")).isVisible();
        require(!field("checkout").isVisible() || !field("checkout").isEnabled(),
                "Оформление из пустой корзины осталось доступным");
        log.accept("Товар удалён; оформление пустой корзины недоступно.");
    }

    private void consent() {
        openShop();
        openProduct();
        addAndOpenCart();
        openForm();
        fillForm();
        field("privacy").uncheck();
        field("terms").check();
        assertBlocked("обработку персональных данных",
                "Без согласия на обработку данных тестовый заказ не оформляется.");
        field("privacy").check();
        field("terms").uncheck();
        assertBlocked("условиями публичной оферты", "Без согласия с публичной офертой тестовый заказ не оформляется.");
        field("terms").check();
        submitOrder();
    }

    private void assertBlocked(String expected, String message) {
        field("place-order").click();
        assertThat(field("order-error")).isVisible();
        assertThat(field("order-error")).containsText(expected);
        assertThat(field("form")).isVisible();
        assertThat(field("order-success")).isHidden();
        require(orderPosts.get() == 0, "Запрос оформления отправлен без обязательного согласия");
        log.accept(message);
    }

    private void openShop() {
        page.navigate(base + "/fixture.html?view=shop");
        assertThat(field("shop")).isVisible();
        log.accept("Открыта локальная витрина.");
    }

    private void searchToShop() {
        page.navigate(base + "/fixture.html");
        field("query").fill(QUERY);
        field("search-submit").click();
        assertThat(field("results")).isVisible();
        for (int i = 1; i <= SEARCH_LIMIT; i++) {
            assertThat(field("results")).containsText(QUERY);
            int seconds = 10 + random.nextInt(21);
            log.accept("Локальная выдача, страница " + i + (delays ? ": пауза " + seconds + " с." : "."));
            if (delays) {
                page.waitForTimeout(seconds * 1000.0);
            }
            Locator target = field("result-target").and(page.locator("a[data-domain='" + DOMAIN + "']"));
            if (target.isVisible()) {
                URI href = URI.create(page.url()).resolve(target.getAttribute("href"));
                URI origin = URI.create(base);
                require(origin.getScheme().equals(href.getScheme())
                                && origin.getHost().equals(href.getHost()) && origin.getPort() == href.getPort()
                                && href.getUserInfo() == null,
                        "Тестовый результат должен вести только на локальную витрину");
                target.click();
                assertThat(field("shop")).isVisible();
                log.accept("Найден результат " + DOMAIN + "; открыта тестовая витрина.");
                return;
            }
            Locator next = field("next");
            if (i == SEARCH_LIMIT || !next.isVisible() || !next.isEnabled()) {
                break;
            }
            next.click();
        }
        throw new IllegalStateException("Домен " + DOMAIN
                + " не найден в локальной выдаче за " + SEARCH_LIMIT + " страниц.");
    }

    private void visitMenu() {
        Locator menu = field("menu");
        Locator choices = menu.locator("button:not([aria-current='page'])");
        int size = choices.count();
        require(size > 0, "Нет другого раздела верхнего меню");
        Locator button = choices.nth(random.nextInt(size));
        String label = button.innerText().strip();
        button.click();
        assertThat(menu.getByText(label, new Locator.GetByTextOptions().setExact(true)))
                .hasAttribute("aria-current", "page");
        assertThat(field("shop")).isVisible();
        log.accept("Открыт раздел «" + label + "».");
    }

    private void scroll(double fraction) {
        Number delta = (Number) page.evaluate("""
                fraction => new Promise(resolve => {
                    const scroll = document.scrollingElement;
                    const destination = () => Math.round((scroll.scrollHeight - scroll.clientHeight) * fraction);
                    const start = scroll.scrollTop;
                    const started = performance.now();
                    function animate(now) {
                        const t = Math.min(1, (now - started) / 420);
                        const easing = t * t * (3 - 2 * t);
                        const end = destination();
                        window.scrollTo({ top: start + (end - start) * easing, behavior: 'instant' });
                        if (t < 1) requestAnimationFrame(animate);
                        else requestAnimationFrame(() => resolve(Math.abs(scroll.scrollTop - destination())));
                    }
                    requestAnimationFrame(animate);
                })
                """, fraction);
        require(delta.doubleValue() <= 3, "Прокрутка не достигла нужной позиции: " + delta + " px");
        log.accept(switch ((int) (fraction * 2)) {
            case 0 -> "Плавная прокрутка к началу страницы.";
            case 1 -> "Плавная прокрутка до середины страницы.";
            default -> "Плавная прокрутка до конца страницы.";
        });
    }

    private void openProduct() {
        Locator products = field("product");
        assertThat(products.first()).isVisible();
        products.nth(random.nextInt(products.count())).click();
        assertThat(field("product-detail")).isVisible();
        log.accept("Открыта карточка тестового товара.");
    }

    private void addAndOpenCart() {
        field("add").click();
        field("cart-icon").click();
        assertThat(field("cart")).isVisible();
        log.accept("Товар добавлен; открыта корзина.");
    }

    private void openForm() {
        field("checkout").click();
        assertThat(field("form")).isVisible();
    }

    private void fillForm() {
        field("name").fill(choose(NAMES));
        field("email").fill("qa-" + Integer.toUnsignedString(random.nextInt(), 36) + "@example.invalid");
        field("phone").fill(phone());
        chooseOption("delivery", true);
        String tomorrow = LocalDate.now(SHOP_ZONE).plusDays(1).format(DATE);
        field("date").fill(tomorrow);
        chooseOption("time", false);
        field("recipient").fill(choose(NAMES));
        field("recipient-phone").fill(phone());
        field("address").fill(choose(STREETS) + " " + (1 + random.nextInt(100)));
        assertThat(field("card")).hasValue("");
        log.accept("Форма заполнена локальными тестовыми данными. Дата доставки: " + tomorrow + ".");
    }

    private String phone() {
        return String.format(Locale.ROOT, "+7-000-%03d-%02d-%02d",
                random.nextInt(1000), random.nextInt(100), random.nextInt(100));
    }

    private void chooseOption(String id, boolean excludePickup) {
        Locator select = field(id);
        List<String> candidates = new ArrayList<>();
        for (Locator option : select.locator("option").all()) {
            String value = option.getAttribute("value");
            if (value == null || value.isBlank() || !option.isEnabled()) {
                continue;
            }
            if (excludePickup && ("pickup".equalsIgnoreCase(value)
                    || option.textContent().toLowerCase(Locale.ROOT).contains("самовывоз"))) {
                continue;
            }
            candidates.add(value);
        }
        require(!candidates.isEmpty(), "Нет подходящих вариантов для поля " + id);
        String value = choose(candidates);
        select.selectOption(value);
        assertThat(select).hasValue(value);
    }

    private <T> T choose(List<T> values) {
        return values.get(random.nextInt(values.size()));
    }

    private void submitOrder() {
        require(orderPosts.get() == 0, "Обнаружена преждевременная отправка заказа");
        var response = page.waitForResponse(
                r -> r.url().equals(base + "/fixture-api/orders") && "POST".equals(r.request().method()),
                () -> field("place-order").click());
        require(response.ok(), "Локальный обработчик заказа вернул HTTP " + response.status());
        assertThat(field("order-success")).isVisible();
        assertThat(field("order-success")).containsText(Pattern.compile("TEST-"));
        assertThat(field("order-error")).isHidden();
        require(orderPosts.get() == 1, "Тестовый заказ должен отправляться ровно один раз");
        log.accept("Локальная витрина подтвердила тестовое оформление; реальный заказ не создан.");
    }

    private int amount(String id) {
        return Integer.parseInt(field(id).innerText().strip());
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException(message);
        }
    }
}
