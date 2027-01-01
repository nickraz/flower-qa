package ru.flowerqa;

import java.util.Locale;
import java.util.random.RandomGenerator;

record OrderPhones(RussianPhone customer, RussianPhone recipient) {
    static OrderPhones from(Arguments args) {
        return new OrderPhones(configured(args, "phone"), configured(args, "recipientPhone"));
    }

    private static RussianPhone configured(Arguments args, String key) {
        String value = args.optional(key, null);
        return value == null ? null : new RussianPhone(value);
    }

    OrderPhones resolve(RandomGenerator random) {
        RussianPhone buyer = customer == null ? generate(random, recipient) : customer;
        return new OrderPhones(buyer, recipient == null ? generate(random, buyer) : recipient);
    }

    private static RussianPhone generate(RandomGenerator random, RussianPhone excluded) {
        RussianPhone number;
        do {
            number = new RussianPhone(String.format(Locale.ROOT, "+7 9%02d %07d",
                    random.nextInt(100), random.nextInt(10_000_000)));
        } while (number.equals(excluded));
        return number;
    }
}
