package ru.flowerqa;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HappClientTest {
    @Test
    void keepsOriginalIndicesAndChecksWholeTag() {
        String table = """
                #   PROTOCOL              ADDRESS          TAG
                1   vless                 test:443         🇩🇪 Германия
                2   vmess                 test:443         ⚡ АВТОвыбор RU
                3   trojan                test:80          🇷🇺 Белые   СПИСКИ 1
                4   other (unsupported)   test:80          Europe
                15  vless                 [::1]:443        🇫🇮 Финляндия
                """;
        assertEquals(List.of("1", "15"), HappClient.candidates(table));
    }

    @Test
    void noFallbackForEmptyOrExcludedList() {
        assertTrue(HappClient.candidates("1 vless test:80 Автовыбор").isEmpty());
        assertTrue(HappClient.candidates("No servers.").isEmpty());
    }

    @Test
    void reportsMissingExecutable() {
        var error = assertThrows(IOException.class,
                () -> HappClient.list(new ProcessBuilder("missing-happ-test-executable", "list")));
        assertTrue(error.getMessage().contains("HAPP_EXE"));
    }

    @Test
    void reportsExitCodeAndRedactsSubscriptionUrl() {
        String java = ProcessHandle.current().info().command().orElseThrow();
        String classes = Path.of("target", "test-classes").toAbsolutePath().toString();
        var command = new ProcessBuilder(java, "-cp", classes, FailedList.class.getName());
        var error = assertThrows(IOException.class, () -> HappClient.list(command));
        assertTrue(error.getMessage().contains("кодом 7"));
        assertTrue(error.getMessage().contains("invalid subscription"));
        assertFalse(error.getMessage().contains("secret"));
    }

    static class FailedList {
        public static void main(String[] args) {
            System.err.println("invalid subscription https://example.test/secret");
            System.exit(7);
        }
    }
}
