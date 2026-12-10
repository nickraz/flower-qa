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
        String path = switch (scenario) {
            case "live-roses" -> "/roses";
            case "live-card" -> "/bukety";
            case "live-quantity" -> "/vitrina";
            default -> throw new IllegalArgumentException(scenario);
        };
        page.navigate("https://pervomai-172.ru" + path);
        page.getByText("Заказать", new Page.GetByTextOptions().setExact(true)).first().click();
        page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Добавить в корзину")).click();
        page.locator(".t706__carticon-wrapper:visible").click();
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
        form.locator("label:has(input[name=Доставка][value^=Пятигорск])").click();
        String tomorrow = LocalDate.now(ZoneId.of("Europe/Moscow")).plusDays(1)
                .format(DateTimeFormatter.ofPattern("dd-MM-yyyy"));
        form.locator("[name=Дата]").fill(tomorrow);
        form.locator("[name=Дата]").press("Tab");
        form.locator("[name=Name_2]").fill("Тест магазина");
        form.locator("textarea").fill("Пятигорск, Первомайская 172. Тест, не доставлять.");
        if (scenario.equals("live-card")) {
            form.locator("input[name^='Текст к бесплатной открытке']").fill("Проверка открытки");
        }
        for (Locator checkbox : form.getByRole(AriaRole.CHECKBOX).all()) {
            if (!checkbox.isChecked()) {
                checkbox.locator("xpath=ancestor::label[1]").click();
            }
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
