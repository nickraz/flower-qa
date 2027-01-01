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

final class Fixture {
    private static final String DOMAIN = "pervomai-172.ru";
    private static final ZoneId SHOP_ZONE = ZoneId.of("Europe/Moscow");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd-MM-uuuu");
    private static final List<String> NAMES = List.of("Анна", "Николай", "Валерий");
    private static final List<String> STREETS = List.of("Нежнова", "Пестова", "Козлова");

    private final Page page;
    private final String base;
    private final Random random;
    private final PagePause pause;
    private final Consumer<String> log;
    private final AtomicInteger orderPosts = new AtomicInteger();

    Fixture(Page page, String base, Random random, PagePause pause, Consumer<String> log) {
        this.page = page;
        this.base = base;
        this.random = random;
        this.pause = pause;
        this.log = log;
        page.onRequest(request -> {
            if (request.url().equals(base + "/fixture-api/orders") && "POST".equals(request.method())) {
                orderPosts.incrementAndGet();
            }
        });
    }

    private Locator field(String id) {
        return page.getByTestId(id);
    }

    void browse(int min, int max) {
        int count = min + random.nextInt(max - min + 1);
        for (int i = 0; i < count; i++) {
            visitMenu();
            scroll(1);
        }
    }

    void quantity(int count) {
        int unit = amount("unit-price");
        require(unit > 0, "Цена товара должна быть положительной");
        assertThat(field("quantity")).hasValue("1");
        assertThat(field("total")).hasText(Integer.toString(unit));
        String value = Integer.toString(count);
        KeyboardInput.type(field("quantity"), value);
        assertThat(field("quantity")).hasValue(value);
        assertThat(field("total")).hasText(Integer.toString(Math.multiplyExact(unit, count)));
        log.accept("Корзина пересчитала сумму для количества " + count);
    }

    void remove() {
        field("remove").click();
        assertThat(field("cart-empty")).isVisible();
        require(!field("checkout").isVisible() || !field("checkout").isEnabled(),
                "Оформление из пустой корзины осталось доступным");
        log.accept("Товар удалён; оформление пустой корзины недоступно.");
    }

    void consent(boolean privacy, boolean terms) {
        field("privacy").setChecked(privacy);
        field("terms").setChecked(terms);
    }

    void assertBlocked(String expected) {
        field("place-order").click();
        assertThat(field("order-error")).isVisible();
        assertThat(field("order-error")).containsText(expected);
        assertThat(field("form")).isVisible();
        assertThat(field("order-success")).isHidden();
        require(orderPosts.get() == 0, "Запрос оформления отправлен без обязательного согласия");
        log.accept("Форма отклонена. Проверено сообщение про " + expected);
    }

    void openShop() {
        page.navigate(base + "/fixture.html?view=shop");
        assertThat(field("shop")).isVisible();
        log.accept("Открыта локальная витрина.");
        pause.after("Витрина");
    }

    void searchToShop(String query, int limit) {
        page.navigate(base + "/fixture.html");
        field("query").waitFor();
        pause.after("Поиск");
        KeyboardInput.type(field("query"), query);
        field("search-submit").click();
        assertThat(field("results")).isVisible();
        for (int i = 1; i <= limit; i++) {
            assertThat(field("results")).containsText(query);
            log.accept("Локальная выдача, страница " + i);
            pause.after("Результаты поиска");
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
                pause.after("Витрина");
                return;
            }
            Locator next = field("next");
            if (i == limit || !next.isVisible() || !next.isEnabled()) {
                break;
            }
            next.click();
        }
        throw new IllegalStateException("Домен " + DOMAIN
                + " не найден в локальной выдаче за " + limit + " страниц.");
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
        pause.after("Раздел каталога");
    }

    void scroll(double fraction) {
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
        log.accept("Плавная прокрутка до " + Math.round(fraction * 100) + "% страницы.");
    }

    void openProduct() {
        Locator products = field("product");
        assertThat(products.first()).isVisible();
        products.nth(random.nextInt(products.count())).click();
        assertThat(field("product-detail")).isVisible();
        log.accept("Открыта карточка тестового товара.");
        pause.after("Карточка товара");
    }

    void addAndOpenCart() {
        field("add").click();
        field("cart-icon").click();
        assertThat(field("cart")).isVisible();
        log.accept("Товар добавлен; открыта корзина.");
        pause.after("Корзина");
    }

    void openForm() {
        field("checkout").click();
        assertThat(field("form")).isVisible();
        pause.after("Оформление");
    }

    void fillForm() {
        KeyboardInput.type(field("name"), choose(NAMES));
        KeyboardInput.type(field("email"), "qa-" + Integer.toUnsignedString(random.nextInt(), 36) + "@example.invalid");
        KeyboardInput.type(field("phone"), phone());
        chooseOption("delivery", true);
        String tomorrow = LocalDate.now(SHOP_ZONE).plusDays(1).format(DATE);
        KeyboardInput.type(field("date"), tomorrow);
        chooseOption("time", false);
        KeyboardInput.type(field("recipient"), choose(NAMES));
        KeyboardInput.type(field("recipient-phone"), phone());
        KeyboardInput.type(field("address"), choose(STREETS) + " " + (1 + random.nextInt(100)));
        assertThat(field("card")).hasValue("");
        log.accept("Форма заполнена локальными тестовыми данными. Дата доставки: " + tomorrow + ".");
    }

    private String phone() {
        return String.format(Locale.ROOT, "+7 9%02d %07d", random.nextInt(100), random.nextInt(10000000));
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

    void submitOrder() {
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
