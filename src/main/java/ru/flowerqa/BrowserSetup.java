package ru.flowerqa;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.impl.driver.Driver;

final class BrowserSetup {
    private BrowserSetup() {
    }

    static Path location(Path expected, String localAppData) {
        if (Files.isRegularFile(expected) || localAppData == null || localAppData.isBlank()) {
            return expected;
        }
        // Keep Playwright's exact revision and platform-specific executable name.
        Path revision = expected.getParent().getParent();
        if (!revision.getFileName().toString().matches("(chromium|firefox)-[0-9]+")) {
            return expected;
        }
        return Path.of(localAppData, "ms-playwright").resolve(revision.getParent().relativize(expected));
    }

    static Path prepare(BrowserType browser, Consumer<String> log) {
        String label = browser.name().equals("firefox") ? "Firefox" : "Chromium";
        Path expected = Path.of(browser.executablePath());
        Path file = location(expected, System.getenv("LOCALAPPDATA"));
        if (Files.isRegularFile(file)) {
            log.accept(label + (file.equals(expected) ? " найден." : " найден в профиле пользователя."));
            return file;
        }
        String skip = System.getenv("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD");
        if (Boolean.parseBoolean(skip) || "1".equals(skip)) {
            throw new IllegalStateException(label + " не найден: " + file
                    + ". Загрузка отключена. Проверьте комплектность сборки и PLAYWRIGHT_BROWSERS_PATH.");
        }
        log.accept("Устанавливаем " + label + ". Ход загрузки виден в консоли приложения.");
        Path cache = file.getParent().getParent().getParent();
        install(cache, browser.name(), label);
        if (!Files.isRegularFile(file)) {
            throw new IllegalStateException("После установки не найден " + label + ": " + file);
        }
        log.accept(label + " установлен.");
        return file;
    }

    private static void install(Path cache, String name, String label) {
        // Use the bundled CLI like Playwright's Java entry point, without its System.exit().
        ProcessBuilder cli = Driver.ensureDriverInstalled(Map.of(), false).createProcessBuilder();
        cli.command().addAll(List.of("install", name));
        if (name.equals("chromium")) {
            cli.command().add("--no-shell");
        }
        cli.environment().put("PLAYWRIGHT_BROWSERS_PATH", cache.toString());
        cli.environment().remove("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD");
        try {
            Process process = cli.inheritIO().start();
            try {
                if (!process.waitFor(5, TimeUnit.MINUTES)) {
                    throw new IllegalStateException("Установка " + label + " не завершилась за 5 минут.");
                }
                if (process.exitValue() != 0) {
                    throw new IllegalStateException("Не удалось установить " + label + " в " + cache
                            + ". Подробности в консоли приложения.");
                }
            } finally {
                if (process.isAlive()) {
                    process.destroyForcibly();
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Не удалось запустить установщик " + label + ": " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Установка " + label + " прервана.", e);
        }
    }
}
