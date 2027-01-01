package ru.flowerqa;

import java.util.List;
import java.util.Locale;
import java.util.random.RandomGenerator;

record OrderContacts(String customer, String recipient, String email, OrderPhones phones) {
    private static final List<String> NAMES = List.of(
            "Анна", "Валерия", "Мария", "София", "Юлия", "Дарья", "Елена", "Алиса", "Ольга", "Вера",
            "Иван", "Николай", "Александр", "Максим", "Илья", "Егор", "Павел", "Дмитрий", "Олег", "Роман");

    static OrderContacts generate(OrderPhones configured, RandomGenerator random) {
        var phones = configured.resolve(random);
        int buyer = random.nextInt(NAMES.size());
        int recipient = (buyer + 1 + random.nextInt(NAMES.size() - 1)) % NAMES.size();
        String email = String.format(Locale.ROOT, "yulka-shpulka%03d@yandex.ru", random.nextInt(1000));
        return new OrderContacts(NAMES.get(buyer), NAMES.get(recipient), email, phones);
    }
}
