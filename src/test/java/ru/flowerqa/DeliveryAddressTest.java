package ru.flowerqa;

import java.util.HashSet;
import java.util.Random;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeliveryAddressTest {
    @Test
    void pyatigorskHasOneHundredDistinctStreets() {
        var streets = DeliveryAddress.streets("Пятигорск");
        assertEquals(100, streets.size());
        assertEquals(100, new HashSet<>(streets).size());
        assertThrows(IllegalArgumentException.class, () -> DeliveryAddress.streets("Неизвестный город"));
    }

    @Test
    void generatedAddressContainsOnlyCityStreetAndHouse() {
        for (String city : new String[] {"Пятигорск", "Ессентуки"}) {
            var random = new Random(172);
            var replay = new Random(172);
            var houses = new HashSet<Integer>();
            for (int i = 0; i < 3000; i++) {
                String address = DeliveryAddress.generate(city, random);
                assertEquals(address, DeliveryAddress.generate(city, replay));
                assertTrue(DeliveryAddress.validFor(city, address));
                assertFalse(address.contains("Тест"));
                houses.add(Integer.parseInt(address.substring(address.lastIndexOf(' ') + 1)));
            }
            assertEquals(200, houses.size());
            assertTrue(houses.contains(1));
            assertTrue(houses.contains(200));
        }
    }

    @Test
    void rejectsWrongCityAndInvalidHouseNumbers() {
        String prefix = "Пятигорск, ул. Первомайская, д. ";
        assertFalse(DeliveryAddress.validFor("Ессентуки", prefix + "7"));
        assertFalse(DeliveryAddress.validFor("Пятигорск", prefix + "0"));
        assertFalse(DeliveryAddress.validFor("Пятигорск", prefix + "201"));
        assertFalse(DeliveryAddress.validFor("Пятигорск", prefix + "7. Тест"));
    }
}
