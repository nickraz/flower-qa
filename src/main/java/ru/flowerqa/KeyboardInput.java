package ru.flowerqa;

import com.microsoft.playwright.Locator;

final class KeyboardInput {
    private static final int INTERVAL_MS = 334;

    private KeyboardInput() {
    }

    static void type(Locator field, String text) {
        enter(field, text, text);
    }

    static void masked(Locator field, String digits, String expected) {
        enter(field, digits, expected);
    }

    private static void enter(Locator field, String keys, String expected) {
        field.click();
        if (field.getAttribute("data-tilda-mask") != null) {
            // Tilda initializes the caret asynchronously on focus.
            field.page().waitForTimeout(600);
            field.press("Home");
        } else if (!field.inputValue().isEmpty()) {
            field.selectText();
        }
        for (int offset = 0; offset < keys.length();) {
            int next = keys.offsetByCodePoints(offset, 1);
            field.pressSequentially(keys.substring(offset, next));
            field.page().waitForTimeout(INTERVAL_MS);
            offset = next;
        }
        field.press("Tab");
        if (!expected.equals(field.inputValue())) {
            throw new IllegalStateException("Поле " + field.getAttribute("name") + " не сохранило введённое значение");
        }
    }
}
