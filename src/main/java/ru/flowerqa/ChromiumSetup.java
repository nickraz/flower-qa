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

final class ChromiumSetup {
    private ChromiumSetup() {
    }

    static Path location(Path expected, String localAppData) {
        if (Files.isRegularFile(expected) || localAppData == null || localAppData.isBlank()) {
            return expected;
        }
        // Keep Playwright's exact revision and platform-specific executable name.
        Path revision = expected.getParent().getParent();
        if (!revision.getFileName().toString().startsWith("chromium-")) {
            return expected;
        }
        return Path.of(localAppData, "ms-playwright").resolve(revision.getParent().relativize(expected));
    }

    static Path prepare(BrowserType chromium, Consumer<String> log) {
        Path expected = Path.of(chromium.executablePath());
        Path file = location(expected, System.getenv("LOCALAPPDATA"));
        if (Files.isRegularFile(file)) {
            log.accept(file.equals(expected) ? "Chromium найден." : "Chromium найден в профиле пользователя.");
            return file;
        }
        String skip = System.getenv("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD");
        if (Boolean.parseBoolean(skip) || "1".equals(skip)) {
            throw new IllegalStateException("Chromium не найден: " + file
                    + ". Загрузка отключена. Проверьте комплектность сборки и PLAYWRIGHT_BROWSERS_PATH.");
        }
        log.accept("Устанавливаем Chromium. Ход загрузки виден в консоли приложения.");
        Path cache = file.getParent().getParent().getParent();
        install(cache);
        if (!Files.isRegularFile(file)) {
            throw new IllegalStateException("После установки не найден Chromium: " + file);
        }
        log.accept("Chromium установлен.");
        return file;
    }

    private static void install(Path cache) {
        // Use the bundled CLI like Playwright's Java entry point, without its System.exit().
        ProcessBuilder cli = Driver.ensureDriverInstalled(Map.of(), false).createProcessBuilder();
        cli.command().addAll(List.of("install", "chromium", "--no-shell"));
        cli.environment().put("PLAYWRIGHT_BROWSERS_PATH", cache.toString());
        cli.environment().remove("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD");
        try {
            Process process = cli.inheritIO().start();
            try {
                if (!process.waitFor(5, TimeUnit.MINUTES)) {
                    throw new IllegalStateException("Установка Chromium не завершилась за 5 минут.");
                }
                if (process.exitValue() != 0) {
                    throw new IllegalStateException("Не удалось установить Chromium в " + cache
                            + ". Подробности в консоли приложения.");
                }
            } finally {
                if (process.isAlive()) {
                    process.destroyForcibly();
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Не удалось запустить установщик Chromium: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Установка Chromium прервана.", e);
        }
    }
}
