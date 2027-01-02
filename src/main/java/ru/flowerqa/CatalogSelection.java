package ru.flowerqa;

import java.util.List;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

final class CatalogSelection {
    private final Page page;
    private final Shopping shop;
    private final Locator cards;
    private List<String> loaded = List.of();
    private String variant;

    CatalogSelection(Page page, Shopping shop) {
        this.page = page;
        this.shop = shop;
        cards = page.locator(".t-store__card:visible");
    }

    private Locator named(String name) {
        return cards.filter(new Locator.FilterOptions().setHas(
                page.getByText(name, new Page.GetByTextOptions().setExact(true))));
    }

    void selectNamed(String name, boolean buy) {
        selectNamed(name, buy, null, null);
    }

    void selectNamed(String name, boolean buy, String fallbackPath, String fallbackName) {
        if (!buy) {
            shop.view(named(name).first());
        } else if (fallbackPath == null) {
            shop.purchase(cards, 1, name, 1, false);
        } else if (!shop.choose(cards, 1, name, 1, false)) {
            shop.fallback(fallbackPath);
            shop.purchase(cards, 1, fallbackName, 1, false);
        }
    }

    void filter(String field, String value) {
        var exact = new Locator.GetByTextOptions().setExact(true);
        var filters = page.locator(".js-store-filter-item").filter(
                new Locator.FilterOptions().setHas(page.getByText(field, new Page.GetByTextOptions().setExact(true))));
        var chosen = page.locator(".js-store-filter-chosen-item:visible")
                .filter(new Locator.FilterOptions().setHasText(value)).first();
        cards.first().waitFor();
        if (!chosen.isVisible()) {
            var option = filters.getByText(value, exact);
            if (!option.isVisible()) {
                filters.getByText(field, exact).click();
            }
            option.click();
            chosen.waitFor();
        }
        cards.first().waitFor();
    }

    void sortExpensiveFirst() {
        page.locator("select[name=sort]").selectOption("price:desc");
        page.waitForFunction("""
                () => {
                    const prices = [...document.querySelectorAll('.t-store__card')]
                        .filter(c => c.offsetWidth)
                        .map(c => Number(c.querySelector('.js-product-price').innerText.replace(/\\D/g, '')));
                    return prices.length >= 3 && prices.every((n,i) => n > 0 && (!i || prices[i-1] >= n));
                }
                """);
    }

    void buyDiscounted() {
        var discounted = page.locator(".t-store__card:visible:has(.js-store-prod-price-old-val:visible)");
        shop.purchase(discounted, 1, null, 1, true);
    }

    void loadMore() {
        var titles = cards.locator(".js-product-name");
        titles.first().waitFor();
        var before = titles.allInnerTexts();
        expand(before.size());
        loaded = titles.allInnerTexts().stream().filter(name -> !before.contains(name)).toList();
    }

    private void expand(int size) {
        page.getByText("Загрузить ещё", new Page.GetByTextOptions().setExact(true)).first().click();
        cards.nth(size).waitFor();
    }

    void selectLoaded(int position, boolean buy) {
        if (position > loaded.size()) {
            throw new IllegalStateException("В загруженной группе нет товара №" + position);
        }
        String name = loaded.get(position - 1);
        cards.first().waitFor();
        if (!named(name).first().isVisible()) {
            expand(cards.count());
        }
        if (buy) {
            shop.purchaseLoaded(cards, loaded, name);
        } else {
            shop.view(named(name).first());
        }
    }

    void changeVariant(String from, String to) {
        var options = page.locator(".js-product-edition-option:visible");
        var selected = options.locator(".t-product__option-item_active");
        assertThat(selected).hasText(from);
        var price = page.locator(".t-store__prod-popup__price-value:visible").first();
        String previous = price.innerText();
        options.locator(".t-product__option-item").getByText(to, new Locator.GetByTextOptions()
                .setExact(true)).click();
        assertThat(selected).hasText(to);
        assertThat(price).not().hasText(previous);
        if (Shopping.amount(price.innerText()) <= Shopping.amount(previous)) {
            throw new IllegalStateException("Цена не выросла при увеличении количества");
        }
        variant = to;
    }

    void addVariant() {
        if (variant == null) {
            throw new IllegalStateException("Сначала выберите вариант товара");
        }
        assertThat(page.locator(".t-product__option-item_active:visible")).hasText(variant);
        shop.buyCurrent(variant);
    }
}
