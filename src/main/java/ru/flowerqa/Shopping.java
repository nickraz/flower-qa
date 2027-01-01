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
    private final List<String> names = new ArrayList<>();
    private int subtotal;

    Shopping(Page page, Consumer<String> log, PagePause pause) {
        this.pause = pause;
        this.page = page;
        this.log = log;
    }

    private Locator text(String value) {
        return page.getByText(value, new Page.GetByTextOptions().setExact(true)).first();
    }

    private static int amount(String value) {
        return Integer.parseInt(value.replaceAll("[,.]00", "").replaceAll("\\D", ""));
    }

    private void add() {
        page.locator("a[href='#order']:visible:not(.t-store__prod-popup__btn_disabled)").first().click();
        page.locator(".t706__carticon-wrapper:visible").waitFor();
        if (!names.isEmpty()) {
            assertThat(page.locator(".js-carticon-counter").first()).hasText(Integer.toString(names.size()));
        }
    }

    void navigate(String path) {
        page.navigate(SITE + path, new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED));
        pause.after("Страница " + path);
    }

    void back() {
        page.goBack(new Page.GoBackOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED));
        pause.after("Возврат в каталог");
    }

    void selectFirst() {
        text("Заказать").click();
        page.locator("a[href='#order']:visible").first().waitFor();
        pause.after("Карточка товара");
        add();
    }

    void visit(String section, String menu) {
        if (!menu.isEmpty()) {
            text(menu).hover();
        }
        page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName(section).setExact(true)).first().click();
        pause.after(section);
    }

    void select(int position, boolean buy) {
        product(page.locator(CARDS).nth(position - 1), buy);
    }

    void gift(String name, String menu, String fallback) {
        Locator cards = page.locator(CARDS).filter(new Locator.FilterOptions().setHasText(name));
        if (!tryProduct(cards.first(), true)) {
            log.accept("Запасной раздел — " + fallback);
            visit(fallback, menu);
            select(1, true);
        }
    }

    private void product(Locator card, boolean buy) {
        if (!tryProduct(card, buy)) {
            throw new IllegalStateException("Нет в наличии. Заказ не отправлен.");
        }
    }

    private boolean tryProduct(Locator card, boolean buy) {
        String name = card.locator(".js-product-name").innerText().strip();
        int price = amount(card.locator(".js-product-price").innerText());
        card.locator(".js-store-prod-btn").click();
        Locator action = page.locator("a[href='#order']:visible").first();
        page.locator("a[href='#order']:visible:not(.t-store__prod-popup__btn_disabled), "
                + "a[href='#order']:visible:has-text('Нет в наличии')").first().waitFor();
        pause.after("Карточка товара");
        if (action.innerText().contains("Нет в наличии")) {
            log.accept(name + " — нет в наличии.");
            return false;
        }
        assertThat(page.locator(".t-store__prod-popup__name:visible").first()).hasText(name);
        if (amount(page.locator(".t-store__prod-popup__price-value:visible").first().innerText()) != price) {
            throw new IllegalStateException("Цена в карточке отличается от каталога: " + name);
        }
        log.accept(name + " — " + price + " руб.");
        if (buy) {
            names.add(name);
            subtotal += price;
            add();
        }
        return true;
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
        if (names.isEmpty()) {
            return;
        }
        var cart = page.locator(".t706__sidebar:visible");
        assertThat(cart.locator(".t706__product")).hasCount(names.size());
        for (String name : names) {
            assertThat(cart.locator(".t706__product-title").filter(new Locator.FilterOptions()
                    .setHasText(name))).hasCount(1);
        }
        checkAmount(cart.locator(".t706__cartwin-prodamount-price:visible").last(), subtotal);
    }

    void checkDelivery(Locator radio, int fee) {
        if (Integer.parseInt(radio.getAttribute("data-delivery-price").strip()) != fee) {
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
