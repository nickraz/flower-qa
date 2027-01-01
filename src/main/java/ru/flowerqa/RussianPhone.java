package ru.flowerqa;

import com.microsoft.playwright.Locator;

record RussianPhone(String formatted) {
    static final String FORMAT = "\\+7 9[0-9]{2} [0-9]{7}";

    RussianPhone {
        if (!formatted.matches(FORMAT)) {
            throw new IllegalArgumentException("Нужен мобильный номер в формате +7 9XX XXXXXXX");
        }
    }

    String keys(String mask) {
        String digits = formatted.replaceAll("\\D", "");
        return switch (mask) {
            case "+7 (999) 999-99-99" -> digits.substring(1);
            case "+9 (999) 999-99-99" -> digits;
            default -> throw new IllegalArgumentException("Неизвестная маска телефона " + mask);
        };
    }

    void type(Locator field) {
        String mask = field.getAttribute("data-tilda-mask");
        if (mask == null) {
            KeyboardInput.type(field, formatted);
        } else {
            String expected = formatted.replaceFirst("\\+7 (\\d{3}) (\\d{3})(\\d{2})(\\d{2})", "+7 ($1) $2-$3-$4");
            KeyboardInput.masked(field, keys(mask), expected);
        }
        if (field.locator("xpath=ancestor::div[contains(@class,'t-input-group')][1]")
                .locator(".t-input-error:visible").count() > 0) {
            throw new IllegalStateException("Форма отклонила номер телефона " + field.getAttribute("name"));
        }
    }
}
