package ru.flowerqa;

import java.util.Collections;
import java.util.HashSet;
import java.util.Random;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrderContactsTest {
    @Test
    void hasFiftyDistinctNamesPerRole() {
        assertEquals(50, OrderNames.MALE.size());
        assertEquals(50, OrderNames.FEMALE.size());
        assertEquals(50, new HashSet<>(OrderNames.MALE).size());
        assertEquals(50, new HashSet<>(OrderNames.FEMALE).size());
        assertTrue(Collections.disjoint(OrderNames.MALE, OrderNames.FEMALE));
    }

    @Test
    void generatesFirstNamesAndThreeDigitMailboxSuffixes() {
        var random = new Random(172);
        var config = new OrderPhones(null, null);
        var emails = new HashSet<String>();
        var customers = new HashSet<String>();
        var recipients = new HashSet<String>();
        for (int i = 0; i < 1500; i++) {
            var contacts = OrderContacts.generate(config, random);
            assertTrue(contacts.email().matches("yulka-shpulka[0-9]{3}@yandex[.]ru"));
            assertTrue(contacts.customer().matches("[А-ЯЁ][а-яё]+"));
            assertTrue(contacts.recipient().matches("[А-ЯЁ][а-яё]+"));
            assertNotEquals(contacts.customer(), contacts.recipient());
            emails.add(contacts.email());
            customers.add(contacts.customer());
            recipients.add(contacts.recipient());
        }
        assertTrue(emails.size() > 1);
        assertTrue(emails.stream().anyMatch(email -> email.startsWith("yulka-shpulka0")));
        assertEquals(new HashSet<>(OrderNames.MALE), customers);
        assertEquals(new HashSet<>(OrderNames.FEMALE), recipients);
    }
}
