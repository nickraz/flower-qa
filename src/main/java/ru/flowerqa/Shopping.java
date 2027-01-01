package ru.flowerqa;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Pattern;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.WaitUntilState;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

final class Shopping {
    private static final String SITE = "https://pervomai-172.ru";
    private static final String CARDS = ".t-store__card:visible";
    private final Page page;
    private final Consumer<String> log;
    private final List<String> names = new ArrayList<>();
    private int subtotal;

    Shopping(Page page, Consumer<String> log) {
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

    void direct(String path) {
        page.navigate(SITE + path);
        text("Заказать").click();
        add();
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

    void filter() {
        page.navigate(SITE, new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED));
        text("Популярные товары").scrollIntoViewIfNeeded();
        text("Розы").click();
        text("Количество цветов").click();
        text("15 шт.").click();
        page.locator(".js-store-filter-chosen-item").first().waitFor();
        page.locator("select[name=sort]").selectOption("price:asc");
        waitForRoses();
        var cards = page.locator(CARDS);
        product(cards.nth(1), false);
        checkRoses();
        page.goBack(new Page.GoBackOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED));
        waitForRoses();
        product(cards.first(), true);
        checkRoses();
    }

    private void waitForRoses() {
        page.waitForFunction("""
                () => {
                    const cards = [...document.querySelectorAll('.t-store__card')].filter(c => c.offsetWidth);
                    const prices = cards.map(c => Number(c.querySelector('.js-product-price')
                        .innerText.replace(/\\D/g, '')));
                    return document.querySelector('select[name=sort]')?.value === 'price:asc'
                        && cards.length >= 2 && cards.every((c, i) =>
                            /15\\s*(шт|роз|вет)/i.test(c.innerText) && prices[i] > 0
                            && (!i || prices[i] >= prices[i - 1]));
                }
                """);
        log.accept("Проверены фильтр на 15 цветов и сортировка по цене.");
    }

    private void checkRoses() {
        assertThat(page.locator("body")).containsText(Pattern.compile("Количество цветов:\\s*15 шт"));
    }

    void gift() {
        page.navigate(SITE, new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED));
        text("Букеты").click();
        product(page.locator(CARDS).first(), true);
        text("Подарки").hover();
        text("Конфеты").click();
        Locator candy = page.locator(CARDS).filter(new Locator.FilterOptions().setHasText("Raffaello"));
        if (!tryProduct(candy.first(), true)) {
            log.accept("Вместо Raffaello выбираем мягкую игрушку.");
            text("Подарки").hover();
            text("Игрушки").click();
            product(page.locator(CARDS).first(), true);
        }
    }

    int region() {
        page.navigate(SITE, new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED));
        var next = page.locator("button[aria-label='Следующий слайд']:visible").first();
        next.click();
        next.click();
        text("Возможно ли заказать цветы с доставкой в другие города?").click();
        page.getByText(Pattern.compile("Наша курьерская служба.*Ессентукам")).first().waitFor();
        text("Доставка и оплата").click();
        var tariff = Pattern.compile("Ессентуки[^0-9\\n]+([0-9]+)\\s*руб");
        page.getByText(tariff).first().waitFor();
        var match = tariff.matcher(page.locator("body").innerText());
        if (!match.find()) {
            throw new IllegalStateException("Тариф для Ессентуков не найден");
        }
        int fee = Integer.parseInt(match.group(1));
        log.accept("Доставка в Ессентуки — " + fee + " руб.");
        text("Витрина").click();
        product(page.locator(CARDS).first(), true);
        return fee;
    }

    void openCart() {
        page.locator(".t706__carticon-wrapper:visible").click();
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
