package ru.flowerqa;

import java.util.ArrayList;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InputAndPauseTest {
    @Test
    void countryCodeIsTypedOnlyWhenTheMaskExpectsIt() {
        var phone = new RussianPhone("+7 900 0000001");
        assertEquals("9000000001", phone.keys("+7 (999) 999-99-99"));
        assertEquals("79000000001", phone.keys("+9 (999) 999-99-99"));
        assertThrows(IllegalArgumentException.class, () -> phone.keys("999"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0000000000", "+7 000 0000000", "+7 900 123456", "+7 910 12345678", "+1 900 0000000"})
    void rejectsMalformedPhones(String text) {
        assertThrows(IllegalArgumentException.class, () -> new RussianPhone(text));
    }

    @Test
    void pausesUseWholeSecondsAndKeepSeededChoicesStable() {
        var enabled = new Random(172);
        var disabled = new Random(172);
        var waits = new ArrayList<Double>();
        var messages = new ArrayList<String>();
        var on = new PagePause(true, enabled, messages::add, waits::add);
        var off = new PagePause(false, disabled, messages::add, waits::add);
        for (int i = 0; i < 100; i++) {
            on.after("Корзина");
            off.after("Корзина");
        }
        assertEquals(100, messages.size());
        assertEquals(100, waits.size());
        assertTrue(waits.stream().allMatch(ms -> ms >= 10000 && ms <= 30000 && ms % 1000 == 0));
        assertEquals(enabled.nextInt(), disabled.nextInt());
    }
}
