package ru.flowerqa;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ChromiumSetupTest {
    @Test
    void keepsExactRevisionWhenFallingBackToUserCache(@TempDir Path root) throws IOException {
        Path relative = Path.of("chromium-1200/chrome-win64/chrome.exe");
        Path expected = root.resolve("Program Files/ms-playwright").resolve(relative);
        Path local = root.resolve("AppData/Local");
        Path fallback = local.resolve("ms-playwright").resolve(relative);
        assertEquals(fallback, ChromiumSetup.location(expected, local.toString()));
        assertEquals(expected, ChromiumSetup.location(expected, null));
        Files.createDirectories(fallback.getParent());
        Files.createFile(fallback);
        assertEquals(fallback, ChromiumSetup.location(expected, local.toString()));
        Files.createDirectories(expected.getParent());
        Files.createFile(expected);
        assertEquals(expected, ChromiumSetup.location(expected, local.toString()));
    }
}
