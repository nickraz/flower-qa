package ru.flowerqa;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.function.Consumer;
import java.util.regex.Pattern;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.options.AriaRole;

final class LiveOrders {
    static void execute(String scenario, Page page, Consumer<String> log) {
        page.setDefaultTimeout(30000);
        page.setDefaultNavigationTimeout(45000);
        var shopping = new Shopping(page, log);
        int delivery = 0;
        switch (scenario) {
            case "live-filter" -> shopping.filter();
            case "live-gift" -> shopping.gift();
            case "live-region" -> delivery = shopping.region();
            case "live-roses" -> shopping.direct("/roses");
            case "live-card" -> shopping.direct("/bukety");
            case "live-quantity" -> shopping.direct("/vitrina");
            default -> throw new IllegalArgumentException(scenario);
        }
        shopping.openCart();
        if (scenario.equals("live-quantity")) {
            page.locator(".t706__product-plus:visible").first().click();
            page.waitForFunction("() => [...document.querySelectorAll('.t706__product-quantity')]"
                    + ".some(e => e.offsetWidth && e.textContent.trim() === '2')");
        }
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(Pattern.compile("Оформить заказ")))
                .first()
                .click();
        Locator form = page.locator("form:has(input[name=Email]:visible)");
        form.locator("[name=Name]").fill("Тест " + scenario);
        form.locator("[name=Email]").fill("test@test.ru");
        for (String field : new String[]{"Phone", "Phone_2"}) {
            form.locator("[name=" + field + "]").pressSequentially("0000000000");
        }
        String city = scenario.equals("live-region") ? "Ессентуки" : "Пятигорск";
        var radio = form.locator("input[name=Доставка][value^=" + city + "]");
        radio.locator("xpath=ancestor::label[1]").click();
        if (scenario.equals("live-region")) {
            shopping.checkDelivery(radio, delivery);
        }
        String tomorrow = LocalDate.now(ZoneId.of("Europe/Moscow")).plusDays(1)
                .format(DateTimeFormatter.ofPattern("dd-MM-yyyy"));
        form.locator("[name=Дата]").fill(tomorrow);
        form.locator("[name=Дата]").press("Tab");
        form.locator("[name=Name_2]").fill("Тест магазина");
        String address = city.equals("Ессентуки") ? city : "Пятигорск, Первомайская 172";
        String markedAddress = address + ". Тест, не доставлять.";
        form.locator("textarea").fill(markedAddress);
        if (scenario.equals("live-card") || scenario.equals("live-gift")) {
            form.locator("input[name^='Текст к бесплатной открытке']").fill("Проверка открытки");
        }
        for (Locator checkbox : form.getByRole(AriaRole.CHECKBOX).all()) {
            if (!checkbox.isChecked()) {
                checkbox.locator("xpath=ancestor::label[1]").locator(".t-checkbox__indicator").click();
                if (!checkbox.isChecked()) {
                    throw new IllegalStateException("Не удалось отметить согласие");
                }
            }
        }
        if (!markedAddress.equals(form.locator("textarea").inputValue()) || !radio.isChecked()) {
            throw new IllegalStateException("Проверьте город и пометку «Тест, не доставлять.»");
        }
        log.accept("Отправляем один заказ " + scenario + " с test@test.ru");
        form.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName(Pattern.compile("Оформить заказ")))
                .click();
        Locator success = page.locator(".js-successbox:visible, .t-form-success-popup:visible").first();
        try {
            success.waitFor();
            log.accept(success.innerText());
        } catch (PlaywrightException e) {
            throw new IllegalStateException("Заказ отправлен на проверку. Подтверждение не получено. "
                    + "Проверьте test@test.ru в панели магазина перед повтором.", e);
        }
    }
}
