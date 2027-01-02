package ru.flowerqa;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HappClientTest {
    @Test
    void keepsOriginalIndicesAndChecksWholeTag() {
        String table = """
                #   PROTOCOL              ADDRESS          TAG
                1   vless                 test:443         🇩🇪 Германия 2 TLS
                2   vmess                 test:443         ⚡ АВТОвыбор RU
                3   trojan                test:80          🇷🇺 Белые   СПИСКИ 1
                4   other (unsupported)   test:80          Europe
                15  vless                 [::1]:443        🇫🇮 Финляндия 3
                """;
        assertEquals(List.of(new HappClient.Server("1", "🇩🇪 Германия"),
                new HappClient.Server("15", "🇫🇮 Финляндия")), HappClient.candidates(table));
    }

    @Test
    void noFallbackForEmptyOrExcludedList() {
        assertTrue(HappClient.candidates("1 vless test:80 Автовыбор").isEmpty());
        assertTrue(HappClient.candidates("No servers.").isEmpty());
    }

    @Test
    void findsMiseOutsideIdePathAndRespectsOverrides(@TempDir Path home) throws IOException {
        Path local = home.resolve("App Data");
        Path shims = Files.createDirectories(local.resolve("mise/shims"));
        Path shim = Files.createFile(shims.resolve("happ.exe"));
        assertEquals(shim.toString(), HappClient.executable(null, "", local.toString()));
        Path bin = Files.createDirectories(home.resolve("bin"));
        Path installed = Files.createFile(bin.resolve("happ.exe"));
        assertEquals(installed.toString(), HappClient.executable(null, "missing;" + bin, local.toString()));
        assertEquals("custom.exe", HappClient.executable("custom.exe", bin.toString(), local.toString()));
        assertEquals("happ", HappClient.executable(null, null, null));
    }

    @Test
    void bypassesShimWhenMiseIsMissingFromIde(@TempDir Path home) throws Exception {
        Path root = home.resolve("App Data/mise");
        Path shim = Files.createFile(Files.createDirectories(root.resolve("shims")).resolve("happ.exe"));
        Path latest = Files.createDirectories(root.resolve("installs/github-genka-ok-happ-cli/latest"));
        Path client = Files.createFile(latest.resolve("happ.exe"));
        assertEquals(client.toString(), HappClient.resolveShim(shim.toString(), "", home, ignored -> { }));
        assertEquals("custom.exe", HappClient.resolveShim("custom.exe", "", home, ignored -> { }));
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
