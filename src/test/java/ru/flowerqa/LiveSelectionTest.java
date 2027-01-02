package ru.flowerqa;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.Route;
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
                List.of(new LiveSteps()));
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
            var session = new Session("live-strawberry", page, new Random(172), false,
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
            var session = new Session("catalog", page, new Random(172), false,
                    log::add, new CheckoutConfirmation(false, waiting -> { }));
            session.catalog().selectNamed("Конфеты", false);
            var error = assertThrows(IllegalStateException.class, () -> session.catalog().selectNamed("Конфеты", true));
            assertTrue(error.getMessage().contains("Нет в наличии"));
            assertEquals("about:blank", page.url());
        }
    }

    @Test
    void skipsMissingSoldOutInsufficientAndAlreadyAddedProducts() {
        try (var playwright = Playwright.create();
             var browser = playwright.chromium().launch(new BrowserType.LaunchOptions().setChannel("chromium"))) {
            var page = browser.newPage();
            page.setContent("""
                    <div class="t-store__prod-popup__name" id="product"></div>
                    <div class="t-store__prod-popup__price-value">1000</div>
                    <a href="#order" id="add">Заказать</a>
                    <button class="t706__carticon-wrapper js-carticon-counter" id="counter">0</button>
                    <script>
                      window.opened = [];
                      for (const [name, stock] of [['Нет',0],['Один',1],['Два',2],['Без лимита','']]) {
                        const card = document.createElement('div');
                        card.className = 't-store__card';
                        card.dataset.productInv = stock;
                        card.innerHTML = '<span class="js-product-name">'+name+'</span>'
                            + '<span class="js-product-price">1000</span>'
                            + '<button class="js-store-prod-btn">Подробнее</button>';
                        card.onclick = () => {product.textContent=name; opened.push(name);};
                        document.body.append(card);
                      }
                      add.onclick = () => {counter.textContent=Number(counter.textContent)+1; return false;};
                    </script>
                    """);
            var session = new Session("stock", page, new Random(1), false, line -> { },
                    new CheckoutConfirmation(false, waiting -> { }));
            session.shop().select(1, true, 2);
            session.catalog().selectNamed("Два", true);
            session.catalog().selectNamed("Удалён", true);
            assertEquals(List.of("Два", "Без лимита", "Один"), page.evaluate("window.opened"));
            assertThrows(IllegalStateException.class, () -> session.shop().select(1, true, 1));
            assertEquals("3", page.locator("#counter").innerText());
        }
    }

    @Test
    void soldOutStrawberriesUseConfiguredGiftSection() throws Exception {
        var catalog = new ScenarioCatalog(new PathMatchingResourcePatternResolver(), List.of(new LiveSteps()));
        var choice = catalog.find("live-strawberry").steps().stream()
                .filter(step -> step.name().equals("selectNamed")).findFirst().orElseThrow();
        try (var playwright = Playwright.create();
             var browser = playwright.chromium().launch(new BrowserType.LaunchOptions().setChannel("chromium"))) {
            var page = browser.newPage();
            page.setDefaultTimeout(2500);
            page.route("**/*", route -> {
                if (!route.request().url().endsWith("/cvety-i-sladosti")) {
                    route.abort();
                    return;
                }
                route.fulfill(new Route.FulfillOptions().setContentType("text/html; charset=utf-8").setBody("""
                        <div class="t-store__card" data-product-inv="2">
                          <span class="js-product-name">Подарочный набор 07</span>
                          <span class="js-product-price">4200</span>
                          <button class="js-store-prod-btn">Подробнее</button>
                        </div>
                        <div class="t-store__prod-popup__name">Подарочный набор 07</div>
                        <div class="t-store__prod-popup__price-value">4200</div>
                        <a href="#order" onclick="counter.textContent='1';return false">Добавить</a>
                        <button class="t706__carticon-wrapper js-carticon-counter" id="counter">0</button>
                        """));
            });
            page.setContent("""
                    <div class="t-store__card" data-product-inv="0">
                      <span class="js-product-name">Ягодное искушение</span>
                    </div>
                    """);
            var log = new ArrayList<String>();
            var session = new Session("live-strawberry", page, new Random(1), false, log::add,
                    new CheckoutConfirmation(false, waiting -> { }));
            choice.action().accept(session);
            assertEquals("1", page.locator("#counter").innerText());
            assertTrue(log.contains("Подарочный набор 07 — 4200 руб."));
        }
    }

    @Test
    void threeItemsRouteChecksTheSubtotalBeforeCheckout() throws Exception {
        var catalog = new ScenarioCatalog(new PathMatchingResourcePatternResolver(),
                List.of(new LiveSteps()));
        var route = catalog.find("live-three-items");
        try (var playwright = Playwright.create();
             var browser = playwright.chromium().launch(new BrowserType.LaunchOptions().setChannel("chromium"))) {
            var page = browser.newPage();
            page.setContent("""
                    <div id="cards"></div>
                    <div class="t-store__prod-popup__name" id="product"></div>
                    <div class="t-store__prod-popup__price-value" id="price"></div>
                    <a href="#order" id="add">Добавить</a>
                    <button class="t706__carticon-wrapper js-carticon-counter" id="counter">0</button>
                    <div class="t706__sidebar">
                      <div id="rows"></div>
                      <span class="t706__cartwin-prodamount-price" id="total">6 150</span>
                    </div>
                    <script>
                      for (const [name, cost] of [['Сумочка 01',2800],['Зайка',2400],
                          ['Конфеты Ferrero Rocher (200 гр.)',950]]) {
                        const card = document.createElement('div');
                        card.className = 't-store__card';
                        card.innerHTML = '<span class="js-product-name">'+name+'</span>'
                            + '<span class="js-product-price">'+cost+'</span>'
                            + '<button class="js-store-prod-btn">Подробнее</button>';
                        card.onclick = () => {product.textContent=name; price.textContent=cost;};
                        cards.append(card);
                      }
                      add.onclick = () => {
                        rows.innerHTML += '<div class="t706__product"><span class="t706__product-title">'
                            + product.textContent + '</span></div>';
                        counter.textContent = rows.childElementCount;
                        return false;
                      };
                    </script>
                    """);
            var log = new ArrayList<String>();
            var session = new Session(route.info().id(), page, new Random(172), false,
                    log::add, new CheckoutConfirmation(false, waiting -> { }));
            route.steps().stream().filter(step -> List.of("selectProduct", "selectNamed", "openCart")
                    .contains(step.name())).forEach(step -> step.action().accept(session));
            assertEquals(3, page.locator(".t706__product").count());
            assertTrue(log.contains("Проверена сумма 6150 руб."));
            page.locator("#total").evaluate("el => el.textContent = '6 151'");
            var error = assertThrows(IllegalStateException.class, session.shop()::openCart);
            assertTrue(error.getMessage().contains("ожидалось 6150"));
        }
    }
}
