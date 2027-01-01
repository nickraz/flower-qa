package ru.flowerqa;

import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;

import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;

/** Desktop entry point. The regular server and test runner never open the user's browser. */
public final class PortableLauncher {
    private PortableLauncher() {
    }

    public static void main(String[] args) {
        var context = new SpringApplicationBuilder(App.class).headless(false)
                .run("--server.address=127.0.0.1", "--server.port=0");
        var server = (ServletWebServerApplicationContext) context;
        URI panel = URI.create("http://127.0.0.1:" + server.getWebServer().getPort() + "/");
        System.out.println("Flower QA: " + panel);
        if (Desktop.isDesktopSupported()) {
            try {
                Desktop.getDesktop().browse(panel);
            } catch (IOException | UnsupportedOperationException | SecurityException error) {
                System.out.println("Open the address above in your browser.");
            }
        }
    }
}
