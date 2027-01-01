package ru.flowerqa;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.Route;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CheckoutConfirmationTest {
    @Test
    void requiresAnHttpsPaymentHost() {
        assertTrue(CheckoutConfirmation.isPayment("https://auth.robokassa.ru/Merchant/Index.aspx"));
        assertFalse(CheckoutConfirmation.isPayment("https://auth.robokassa.ru.example.org/"));
        assertFalse(CheckoutConfirmation.isPayment("https://shop.example/?next=https://pay.robokassa.ru"));
        assertFalse(CheckoutConfirmation.isPayment("http://pay.robokassa.ru/"));
        assertFalse(CheckoutConfirmation.isPayment("https://auth.robokassa.ru@example.org/"));
    }

    @Test
    @EnabledIfSystemProperty(named = "checkout.browser", matches = "true")
    void observesLocalCheckoutPagesWithoutSubmittingOrders() {
        try (var playwright = Playwright.create();
             var browser = playwright.chromium().launch(new BrowserType.LaunchOptions().setChannel("chromium"))) {
            var page = browser.newPage();
            page.route("**/*", route -> route.fulfill(new Route.FulfillOptions()
                    .setContentType("text/html").setBody("<p>Local payment fixture</p>")));
            var states = new ArrayList<Boolean>();
            var hidden = new CheckoutConfirmation(false, states::add);
            page.setContent("<iframe title='Yandex SmartCaptcha'></iframe>");
            var error = assertThrows(IllegalStateException.class, () -> hidden.await(page, "qa@example.invalid"));
            assertTrue(error.getMessage().contains("Показывать браузер"));
            assertTrue(states.isEmpty());

            var visible = new CheckoutConfirmation(true, states::add);
            var timeout = assertThrows(IllegalStateException.class, () ->
                    visible.observe(page, "", Duration.ofSeconds(2), Duration.ofMillis(350)));
            assertTrue(timeout.getMessage().contains("истекло"));
            assertEquals(List.of(true), states);

            states.clear();
            page.setContent("<p>Поставьте галочку, кликнув на квадратик, чтобы мы знали, что вы не робот</p>");
            var checkout = new CheckoutConfirmation(true, waiting -> {
                states.add(waiting);
                page.setContent(waiting ? "<p>Processing</p>" : "<div class='js-successbox'>OK</div>");
            });
            assertTrue(checkout.await(page, "qa@example.invalid").contains("подтверждение"));
            assertEquals(List.of(true, false), states);

            page.navigate("https://auth.robokassa.ru/Merchant/Index.aspx");
            assertTrue(hidden.await(page, "qa@example.invalid").contains("Robokassa"));
        }
    }
}
