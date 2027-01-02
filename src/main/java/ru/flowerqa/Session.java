package ru.flowerqa;

import java.util.Random;
import java.util.function.Consumer;
import java.util.function.Supplier;

import com.microsoft.playwright.Page;
import org.springframework.util.function.SingletonSupplier;

/** One instance per run. Page objects are only created when their steps are used. */
final class Session {
    private final Page page;
    private final Random random;
    private final Supplier<Fixture> fixture;
    private final Supplier<Shopping> shop;
    private final Supplier<CatalogSelection> catalog;
    private final Supplier<LiveOrders> orders;

    Session(String id, Page page, String base, Random random, boolean delays, Consumer<String> log,
                 CheckoutConfirmation confirmation) {
        this.page = page;
        this.random = random;
        var pause = new PagePause(delays, random, log, ms -> page.waitForTimeout(ms));
        fixture = SingletonSupplier.of(() -> new Fixture(page, base, random, pause, log));
        shop = SingletonSupplier.of(() -> new Shopping(page, log, pause));
        catalog = SingletonSupplier.of(() -> new CatalogSelection(page, shop()));
        orders = SingletonSupplier.of(() -> new LiveOrders(id, page, log, shop(), pause, confirmation));
    }

    String address(String city) {
        return DeliveryAddress.generate(city, random);
    }

    OrderContacts contacts(OrderPhones configured) {
        return OrderContacts.generate(configured, random);
    }

    Page page() {
        return page;
    }

    Fixture fixture() {
        return fixture.get();
    }

    CatalogSelection catalog() {
        return catalog.get();
    }

    Shopping shop() {
        return shop.get();
    }

    LiveOrders orders() {
        return orders.get();
    }
}
