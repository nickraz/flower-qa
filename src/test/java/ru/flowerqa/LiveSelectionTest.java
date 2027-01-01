package ru.flowerqa;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Playwright;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnabledIfSystemProperty(named = "checkout.browser", matches = "true")
class LiveSelectionTest {
    @Test
    void strawberryCheckoutChoosesEveningAndUsesSharedEmail() throws Exception {
        var catalog = new ScenarioCatalog(new PathMatchingResourcePatternResolver(),
                List.of(new FixtureSteps(), new LiveSteps()));
        var form = catalog.find("live-strawberry").steps().stream()
                .filter(step -> step.name().equals("fillForm")).findFirst().orElseThrow();
        try (var playwright = Playwright.create();
             var browser = playwright.chromium().launch(new BrowserType.LaunchOptions().setChannel("chromium"))) {
            var page = browser.newPage();
            page.setContent("""
                    <form>
                      <input name="Name"><input name="Email"><input name="Phone">
                      <label><input type="radio" name="Доставка" value="Пятигорск">Город</label>
                      <input name="Дата">
                      <select name="Время"><option>10:00 - 13:00</option><option>16:00 - 19:00</option></select>
                      <input name="Name_2"><input name="Phone_2"><textarea></textarea>
                    </form>
                    """);
            var log = new ArrayList<String>();
            var session = new Session("live-strawberry", page, "", new Random(172), false,
                    log::add, new CheckoutConfirmation(false, waiting -> { }));
            form.action().accept(session);
            assertEquals("16:00 - 19:00", page.locator("select").inputValue());
            assertTrue(page.locator("[name=Email]").inputValue().matches("yulka-shpulka[0-9]{3}@yandex[.]ru"));
        }
    }

    @Test
    void unavailableProductCanBeViewedButCannotBeBought() {
        try (var playwright = Playwright.create();
             var browser = playwright.chromium().launch(new BrowserType.LaunchOptions().setChannel("chromium"))) {
            var page = browser.newPage();
            page.setContent("""
                    <div class="t-store__card">
                      <span class="js-product-name">Конфеты</span><span class="js-product-price">950</span>
                      <button class="js-store-prod-btn">Подробнее</button>
                    </div>
                    <div class="t-store__prod-popup__name">Конфеты</div>
                    <div class="t-store__prod-popup__price-value">950</div>
                    <a href="#order" class="t-store__prod-popup__btn_disabled">Нет в наличии</a>
                    """);
            var log = new ArrayList<String>();
            var session = new Session("catalog", page, "", new Random(172), false,
                    log::add, new CheckoutConfirmation(false, waiting -> { }));
            session.catalog().selectNamed("Конфеты", false);
            var error = assertThrows(IllegalStateException.class, () -> session.catalog().selectNamed("Конфеты", true));
            assertTrue(error.getMessage().contains("Нет в наличии"));
            assertEquals("about:blank", page.url());
        }
    }
}
