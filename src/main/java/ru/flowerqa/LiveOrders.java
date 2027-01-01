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
    private final String scenario;
    private final Page page;
    private final Consumer<String> log;
    private final Shopping shopping;
    private final Locator form;
    private String tariffCity;
    private int delivery;
    private String markedAddress;
    private Locator radio;

    LiveOrders(String scenario, Page page, Consumer<String> log, Shopping shopping) {
        this.scenario = scenario;
        this.page = page;
        this.log = log;
        this.shopping = shopping;
        this.form = page.locator("form:has(input[name=Email]:visible)");
    }

    void quantity(int count) {
        for (int i = 1; i < count; i++) {
            page.locator(".t706__product-plus:visible").first().click();
            page.waitForFunction("n => [...document.querySelectorAll('.t706__product-quantity')]"
                    + ".some(e => e.offsetWidth && e.textContent.trim() === String(n))", i + 1);
        }
    }

    void readTariff(String city) {
        tariffCity = city;
        delivery = shopping.tariff(city);
    }

    void openForm() {
        page.locator(".t706__sidebar:visible").getByRole(AriaRole.BUTTON,
                new Locator.GetByRoleOptions().setName(Pattern.compile("Оформить заказ")))
                .first()
                .click();
    }

    void fillForm(String city, String address) {
        form.locator("[name=Name]").fill("Тест " + scenario);
        form.locator("[name=Email]").fill("test@test.ru");
        for (String field : new String[]{"Phone", "Phone_2"}) {
            form.locator("[name=" + field + "]").pressSequentially("0000000000");
        }
        radio = form.locator("input[name=Доставка][value^='" + city + "']");
        radio.locator("xpath=ancestor::label[1]").click();
        if (tariffCity != null) {
            if (!tariffCity.equals(city)) {
                throw new IllegalStateException("Город доставки не совпадает с тарифом");
            }
            shopping.checkDelivery(radio, delivery);
        }
        String tomorrow = LocalDate.now(ZoneId.of("Europe/Moscow")).plusDays(1)
                .format(DateTimeFormatter.ofPattern("dd-MM-yyyy"));
        form.locator("[name=Дата]").fill(tomorrow);
        form.locator("[name=Дата]").press("Tab");
        form.locator("[name=Name_2]").fill("Тест магазина");
        markedAddress = address + ". Тест, не доставлять.";
        form.locator("textarea").fill(markedAddress);
    }

    void card(String text) {
        form.locator("input[name^='Текст к бесплатной открытке']").fill(text);
    }

    void consent() {
        for (Locator checkbox : form.getByRole(AriaRole.CHECKBOX).all()) {
            if (!checkbox.isChecked()) {
                checkbox.locator("xpath=ancestor::label[1]").locator(".t-checkbox__indicator").click();
                if (!checkbox.isChecked()) {
                    throw new IllegalStateException("Не удалось отметить согласие");
                }
            }
        }
    }

    void submit() {
        if (markedAddress == null || !markedAddress.equals(form.locator("textarea").inputValue())
                || !radio.isChecked()) {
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
