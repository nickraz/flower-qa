package ru.flowerqa;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class BrowserSetupTest {
    @Test
    void defaultsToChromiumAndResolvesRandomChoice() {
        assertEquals(Runner.BrowserChoice.CHROMIUM, new Runner.Start("test", false, false, null).browser());
        for (var choice : Runner.BrowserChoice.values()) {
            var resolved = choice.resolve();
            assertEquals(resolved, resolved.resolve());
            assertNotEquals(Runner.BrowserChoice.RANDOM, resolved);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"chromium-1200/chrome-win64/chrome.exe", "firefox-1497/firefox/firefox.exe"})
    void keepsExactRevisionWhenFallingBackToUserCache(String executable, @TempDir Path root) throws IOException {
        Path relative = Path.of(executable);
        Path expected = root.resolve("Program Files/ms-playwright").resolve(relative);
        Path local = root.resolve("AppData/Local");
        Path fallback = local.resolve("ms-playwright").resolve(relative);
        assertEquals(fallback, BrowserSetup.location(expected, local.toString()));
        assertEquals(expected, BrowserSetup.location(expected, null));
        Files.createDirectories(fallback.getParent());
        Files.createFile(fallback);
        assertEquals(fallback, BrowserSetup.location(expected, local.toString()));
        Files.createDirectories(expected.getParent());
        Files.createFile(expected);
        assertEquals(expected, BrowserSetup.location(expected, local.toString()));
    }
}
