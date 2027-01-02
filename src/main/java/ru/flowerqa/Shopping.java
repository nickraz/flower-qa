package ru.flowerqa;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Pattern;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.WaitUntilState;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

final class Shopping {
    private static final String SITE = "https://pervomai-172.ru";
    private static final String CARDS = ".t-store__card:visible";
    private final Page page;
    private final PagePause pause;
    private final Consumer<String> log;

    private record Item(String name, int price, String variant) {
    }

    private final List<Item> items = new ArrayList<>();
    private int subtotal;

    Shopping(Page page, Consumer<String> log, PagePause pause) {
        this.pause = pause;
        this.page = page;
        this.log = log;
    }

    private Locator text(String value) {
        return page.getByText(value, new Page.GetByTextOptions().setExact(true)).first();
    }

    static int amount(String value) {
        return Integer.parseInt(value.replaceAll("[,.]00", "").replaceAll("\\D", ""));
    }

    private void add(Item item) {
        Locator counter = page.locator(".js-carticon-counter").first();
        if (!items.isEmpty()) {
            // After navigation the store restores the existing cart asynchronously.
            assertThat(counter).hasText(Integer.toString(items.size()));
        }
        Locator action = page.locator("a[href='#order']:visible").first();
        if (unavailable(action)) {
            throw new IllegalStateException("Выбранного варианта нет в наличии. Заказ не отправлен.");
        }
        action.click();
        page.locator(".t706__carticon-wrapper:visible").waitFor();
        assertThat(counter).hasText(Integer.toString(items.size() + 1));
        items.add(item);
        subtotal += item.price();
    }

    void navigate(String path) {
        page.navigate(SITE + path, new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED));
        pause.after("Страница " + path);
    }

    void back() {
        page.goBack(new Page.GoBackOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED));
        pause.after("Возврат в каталог");
    }

    void visit(String section, String menu) {
        if (!menu.isEmpty()) {
            text(menu).hover();
        }
        page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName(section).setExact(true)).first().click();
        pause.after(section);
    }

    void select(int position, boolean buy, int required) {
        Locator cards = page.locator(CARDS);
        if (!buy) {
            view(cards.nth(position - 1));
            return;
        }
        purchase(cards, position, null, required, false);
    }

    void gift(String name, String menu, String fallback) {
        Locator cards = page.locator(CARDS);
        cards.first().waitFor();
        Locator gifts = cards.filter(new Locator.FilterOptions().setHasText(name));
        if (gifts.count() == 0 || !choose(gifts, 1, null, 1, false)) {
            log.accept("Запасной раздел — " + fallback);
            visit(fallback, menu);
            select(1, true, 1);
        }
    }

    void view(Locator card) {
        tryProduct(card, false);
    }

    void purchase(Locator cards, int position, String preferred, int required, boolean discount) {
        if (!choose(cards, position, preferred, required, discount)) {
            throw new IllegalStateException("Нет в наличии подходящих товаров. Заказ не отправлен.");
        }
    }

    void fallback(String path) {
        log.accept("В текущей выборке нет подходящих товаров. Запасной раздел — " + path);
        navigate(path);
    }

    void purchaseLoaded(Locator cards, List<String> loaded, String name) {
        if (!tryNames(cards, loaded, loaded.indexOf(name), 1, false)) {
            throw new IllegalStateException("Нет в наличии товаров из загруженной группы. Заказ не отправлен.");
        }
    }

    boolean choose(Locator cards, int position, String preferred, int required, boolean discount) {
        cards.first().waitFor();
        List<String> names = cards.locator(".js-product-name").allInnerTexts().stream().map(String::strip).toList();
        int start = preferred == null ? position - 1 : names.indexOf(preferred);
        if (start < 0 || start >= names.size()) {
            log.accept("В каталоге нет " + (preferred == null ? "позиции №" + position : preferred)
                    + ". Ищем замену.");
            start = 0;
        }
        return tryNames(cards, names, start, required, discount);
    }

    private boolean tryNames(Locator cards, List<String> names, int start, int required, boolean discount) {
        boolean returnToList = false;
        for (int i = 0; i < names.size(); i++) {
            String name = names.get((start + i) % names.size());
            if (items.stream().anyMatch(item -> item.name().equals(name))) {
                continue;
            }
            if (returnToList) {
                back();
                returnToList = false;
            }
            Locator card = cards.filter(new Locator.FilterOptions().setHas(
                    page.getByText(name, new Page.GetByTextOptions().setExact(true)))).first();
            String stock = card.getAttribute("data-product-inv");
            if (stock != null && !stock.isBlank() && Integer.parseInt(stock) < required) {
                log.accept(name + " — недостаточно товара. Остаток " + stock + ", нужно " + required + ".");
                continue;
            }
            if (discount) {
                int old = amount(card.locator(".js-store-prod-price-old-val").innerText());
                int current = amount(card.locator(".js-product-price").innerText());
                if (current <= 0 || current >= old) {
                    throw new IllegalStateException("Нет снижения цены");
                }
            }
            if (tryProduct(card, true)) {
                return true;
            }
            returnToList = true;
        }
        return false;
    }

    private boolean unavailable(Locator action) {
        return action.innerText().contains("Нет в наличии") || action.isDisabled()
                || "true".equals(action.getAttribute("aria-disabled"))
                || action.locator("xpath=self::*[contains(@class,'t-store__prod-popup__btn_disabled')]").count() > 0;
    }

    private boolean tryProduct(Locator card, boolean buy) {
        String name = card.locator(".js-product-name").innerText().strip();
        int price = amount(card.locator(".js-product-price").innerText());
        card.locator(".js-store-prod-btn").click();
        Locator action = page.locator("a[href='#order']:visible").first();
        page.locator("a[href='#order']:visible:not(.t-store__prod-popup__btn_disabled), "
                + "a[href='#order']:visible:has-text('Нет в наличии')").first().waitFor();
        pause.after("Карточка товара");
        assertThat(page.locator(".t-store__prod-popup__name:visible").first()).hasText(name);
        if (amount(page.locator(".t-store__prod-popup__price-value:visible").first().innerText()) != price) {
            throw new IllegalStateException("Цена в карточке отличается от каталога: " + name);
        }
        if (unavailable(action)) {
            log.accept(name + " — нет в наличии.");
            return !buy;
        }
        log.accept(name + " — " + price + " руб.");
        if (buy) {
            add(new Item(name, price, null));
        }
        return true;
    }

    void buyCurrent(String variant) {
        String name = page.locator(".t-store__prod-popup__name:visible").first().innerText().strip();
        int price = amount(page.locator(".t-store__prod-popup__price-value:visible").first().innerText());
        add(new Item(name, price, variant));
    }

    void filter(int count) {
        text("Количество цветов").click();
        text(count + " шт.").click();
        page.locator(".js-store-filter-chosen-item").first().waitFor();
    }

    void waitForRoses(int count) {
        page.waitForFunction("""
                count => {
                    const cards = [...document.querySelectorAll('.t-store__card')].filter(c => c.offsetWidth);
                    const prices = cards.map(c => Number(c.querySelector('.js-product-price')
                        .innerText.replace(/\\D/g, '')));
                    return document.querySelector('select[name=sort]')?.value === 'price:asc'
                        && cards.length >= 2 && cards.every((c, i) =>
                            new RegExp('(?:^|[^0-9])' + count + '\\\\s*(шт|роз|вет)', 'i').test(c.innerText)
                            && prices[i] > 0
                            && (!i || prices[i] >= prices[i - 1]));
                }
                """, count);
        log.accept("Проверены фильтр на " + count + " цветов и сортировка по цене.");
    }

    void checkRoses(int count) {
        assertThat(page.locator("body")).containsText(Pattern.compile("Количество цветов:\\s*" + count + " шт"));
    }

    void reviews(int count) {
        var next = page.locator("button[aria-label='Следующий слайд']:visible").first();
        for (int i = 0; i < count; i++) {
            next.click();
        }
    }

    void faq(String question, String answer) {
        text(question).click();
        page.getByText(answer).first().waitFor();
    }

    int tariff(String city) {
        var tariff = Pattern.compile(Pattern.quote(city) + "[^0-9\\n]+([0-9]+)\\s*руб");
        page.getByText(city).first().waitFor();
        var match = tariff.matcher(page.locator("body").innerText());
        if (!match.find()) {
            throw new IllegalStateException("Нет тарифа для города " + city);
        }
        int fee = Integer.parseInt(match.group(1));
        log.accept("Доставка в " + city + " — " + fee + " руб.");
        return fee;
    }

    void openCart() {
        page.locator(".t706__carticon-wrapper:visible").click();
        page.locator(".t706__sidebar:visible").waitFor();
        pause.after("Корзина");
        if (items.isEmpty()) {
            return;
        }
        checkCart();
    }

    private void checkCart() {
        var cart = page.locator(".t706__sidebar:visible");
        assertThat(cart.locator(".t706__product")).hasCount(items.size());
        for (Item item : items) {
            var title = cart.locator(".t706__product-title").filter(new Locator.FilterOptions()
                    .setHasText(item.name()));
            assertThat(title).hasCount(1);
            if (item.variant() != null) {
                assertThat(title).containsText(item.variant());
            }
        }
        checkAmount(cart.locator(".t706__cartwin-prodamount-price:visible").last(), subtotal);
    }

    void remove(int position) {
        if (items.size() < 2 || position > items.size()) {
            throw new IllegalStateException("Нельзя удалить указанную позицию");
        }
        var item = items.get(position - 1);
        var row = page.locator(".t706__sidebar:visible .t706__product")
                .filter(new Locator.FilterOptions().setHasText(item.name()));
        row.locator(".t706__product-del").click();
        items.remove(position - 1);
        subtotal -= item.price();
        checkCart();
    }

    void checkQuantity(int count) {
        if (items.size() == 1) {
            subtotal = count * items.get(0).price();
            checkCart();
        }
    }

    void checkDelivery(Locator radio, int fee) {
        String price = radio.getAttribute("data-delivery-price").strip();
        if ((price.isEmpty() ? 0 : Integer.parseInt(price)) != fee) {
            throw new IllegalStateException("Тариф в форме отличается от страницы доставки");
        }
        checkAmount(page.locator(".t706__cartwin-totalamount:visible"), subtotal + fee);
    }

    private void checkAmount(Locator field, int expected) {
        int actual = amount(field.innerText());
        if (actual != expected) {
            throw new IllegalStateException("Сумма " + actual + " руб., ожидалось " + expected);
        }
        log.accept("Проверена сумма " + actual + " руб.");
    }
}
