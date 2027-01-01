package ru.flowerqa;

import java.util.Random;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

record PagePause(boolean enabled, Random random, Consumer<String> log, DoubleConsumer waitMillis) {
    void after(String view) {
        // Keep seeded data choices identical with and without pauses.
        int seconds = 10 + random.nextInt(21);
        if (enabled) {
            log.accept(view + " — пауза " + seconds + " с.");
            waitMillis.accept(seconds * 1000.0);
        }
    }
}
