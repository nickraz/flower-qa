package ru.flowerqa;

import java.util.Locale;
import java.util.random.RandomGenerator;

record OrderContacts(String customer, String recipient, String email, OrderPhones phones) {
    static OrderContacts generate(OrderPhones configured, RandomGenerator random) {
        var phones = configured.resolve(random);
        String buyer = OrderNames.MALE.get(random.nextInt(OrderNames.MALE.size()));
        String recipient = OrderNames.FEMALE.get(random.nextInt(OrderNames.FEMALE.size()));
        String email = String.format(Locale.ROOT, "yulka-shpulka%03d@yandex.ru", random.nextInt(1000));
        return new OrderContacts(buyer, recipient, email, phones);
    }
}
