package ru.flowerqa;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
}
