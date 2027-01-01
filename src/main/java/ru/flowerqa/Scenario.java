package ru.flowerqa;

import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

import com.microsoft.playwright.Page;

record Scenario(Info info, List<Step> steps) {
    enum Target {
        LOCAL, LIVE
    }

    record Info(String id, String title, String description, int order, Target target, boolean sendsOrder) {
    }

    record Step(String name, boolean sendsOrder, Consumer<Session> action) {
    }

    void execute(Page page, String base, Random random, boolean delays, Consumer<String> log,
                 CheckoutConfirmation confirmation) {
        var session = new Session(info.id(), page, base, random, delays, log, confirmation);
        int index = 0;
        for (Step step : steps) {
            log.accept("Шаг " + (++index) + " / " + steps.size() + " · " + step.name());
            step.action().accept(session);
        }
    }
}
