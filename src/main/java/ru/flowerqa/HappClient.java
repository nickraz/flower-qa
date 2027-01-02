package ru.flowerqa;

import java.io.IOException;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import java.util.regex.Pattern;

final class HappClient implements AutoCloseable {
    private static final Pattern ROW = Pattern.compile("^\\s*(\\d+)\\s+\\S+\\s+\\S+:\\d+\\s+(.*)$");
    private final Process process;
    private final Server server;
    private final Consumer<String> log;
    private final int port;
    private final Thread shutdown;

    private HappClient(Process process, int port, Server server, Consumer<String> log) {
        this.server = server;
        this.process = process;
        this.log = log;
        this.port = port;
        shutdown = new Thread(process::destroyForcibly, "happ-shutdown");
        Runtime.getRuntime().addShutdownHook(shutdown);
    }

    record Server(String id, String country) {
    }

    String activeCountry() {
        return process.isAlive() ? server.country() : null;
    }

    static List<Server> candidates(String table) {
        var servers = new ArrayList<Server>();
        for (String line : table.lines().toList()) {
            var match = ROW.matcher(line);
            if (match.matches()) {
                String tag = match.group(2).toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
                if (!tag.contains("автовыбор") && !tag.contains("белые списки")) {
                    String country = match.group(2).strip().replaceFirst("(?i)\\s+\\d+(?:\\s+TLS)?$", "");
                    servers.add(new Server(match.group(1), country.isBlank() ? "Страна неизвестна" : country));
                }
            }
        }
        return servers;
    }

    static String executable(String configured, String path, String localAppData) {
        if (configured != null && !configured.isBlank()) {
            return configured;
        }
        if (localAppData != null && !localAppData.isBlank()) {
            Path installed = onPath(path, "happ.exe");
            if (installed != null) {
                return installed.toString();
            }
            Path shim = Path.of(localAppData, "mise", "shims", "happ.exe");
            if (shim.isAbsolute() && Files.isRegularFile(shim)) {
                return shim.toString();
            }
        }
        return "happ";
    }

    private static Path onPath(String path, String file) {
        for (String entry : path == null ? new String[0] : path.split(";")) {
            try {
                Path candidate = Path.of(entry.replace("\"", ""), file);
                if (candidate.isAbsolute() && Files.isRegularFile(candidate)) {
                    return candidate;
                }
            } catch (InvalidPathException ignored) {
                // Ignore malformed entries in the inherited PATH.
            }
        }
        return null;
    }

    static String resolveShim(String exe, String path, Path home, Consumer<String> log)
            throws IOException, InterruptedException, ExecutionException {
        Path shim = Path.of(exe);
        if (!shim.endsWith(Path.of("mise", "shims", "happ.exe"))) {
            return exe;
        }
        Path mise = onPath(path, "mise.exe");
        if (mise == null) {
            mise = home.resolve(".local/bin/mise.exe");
        }
        if (Files.isRegularFile(mise)) {
            var command = new ProcessBuilder(mise.toString(), "which", "happ");
            String output = capture(command, "mise which happ");
            for (String line : output.lines().toList()) {
                try {
                    Path client = Path.of(line.strip());
                    if (client.isAbsolute() && client.getFileName() != null
                            && client.getFileName().toString().equalsIgnoreCase("happ.exe")
                            && Files.isRegularFile(client) && !Files.isSameFile(client, shim)) {
                        log.accept("Клиент найден через mise which happ. Запускаем happ.exe напрямую.");
                        return client.toString();
                    }
                } catch (InvalidPathException ignored) {
                    // mise can also print warnings to stderr.
                }
            }
            throw new IOException("mise which happ не вернул путь к клиенту. Задайте HAPP_EXE.");
        }
        Path latest = shim.getParent().getParent().resolve("installs/github-genka-ok-happ-cli/latest/happ.exe");
        if (Files.isRegularFile(latest)) {
            log.accept("Запускаем happ.exe из установки mise напрямую.");
            return latest.toString();
        }
        return exe;
    }

    static HappClient connect(Consumer<String> log) {
        try {
            log.accept("Получаем серверы активной подписки.");
            String path = System.getenv("PATH");
            String exe = executable(System.getenv("HAPP_EXE"), path, System.getenv("LOCALAPPDATA"));
            exe = resolveShim(exe, path, Path.of(System.getProperty("user.home")), log);
            var servers = candidates(list(new ProcessBuilder(exe, "list")));
            Collections.shuffle(servers);
            log.accept("Подходящих серверов: " + servers.size());
            for (Server server : servers) {
                String id = server.id();
                log.accept("Подключаемся к серверу №" + id);
                HappClient client = launch(exe, server, log);
                boolean ready = false;
                try {
                    ready = client.awaitReady();
                    if (ready) {
                        log.accept("Проверка соединения пройдена.");
                        return client;
                    }
                    log.accept("Сервер №" + id + " недоступен.");
                } finally {
                    if (!ready) {
                        client.close();
                    }
                }
            }
            log.accept("Нет доступных серверов VPN.");
        } catch (IOException e) {
            log.accept(diagnostic(e.getMessage()));
        } catch (ExecutionException e) {
            log.accept("Не удалось прочитать вывод happ: " + diagnostic(e.getCause().toString()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.accept("Подключение прервано.");
        }
        throw new IllegalStateException("Не удалось подключиться к VPN. См. журнал HAPP.");
    }

    private static String diagnostic(String message) {
        String safe = String.valueOf(message).replaceAll("\\S+://\\S+", "[URL]").strip();
        return safe.substring(0, Math.min(500, safe.length()));
    }

    static String list(ProcessBuilder command) throws IOException, InterruptedException, ExecutionException {
        return capture(command, "happ list");
    }

    private static String capture(ProcessBuilder command, String name)
            throws IOException, InterruptedException, ExecutionException {
        Process process;
        try {
            process = command.redirectErrorStream(true).start();
        } catch (IOException e) {
            throw new IOException("Не удалось запустить " + name + ". Проверьте PATH или задайте HAPP_EXE. "
                    + e.getMessage(), e);
        }
        var output = new StringBuilder();
        var done = read(process, line -> output.append(line).append('\n'));
        try {
            if (!process.waitFor(10, TimeUnit.SECONDS)) {
                throw new IOException(name + " не завершился за 10 секунд.");
            }
            done.get(2, TimeUnit.SECONDS);
            if (process.exitValue() != 0) {
                String reason = diagnostic(output.toString());
                if (reason.contains("no subscription specified and none is active")) {
                    reason = "Нет активной подписки. Проверьте happ sub list под пользователем сервиса.";
                }
                throw new IOException(name + " завершился с кодом " + process.exitValue() + ". " + reason);
            }
            return output.toString();
        } catch (TimeoutException e) {
            throw new IOException("Истекло время чтения вывода " + name + ".", e);
        } finally {
            process.destroyForcibly();
        }
    }

    private static HappClient launch(String exe, Server server, Consumer<String> log) throws IOException {
        int socks;
        int http;
        try (var first = new ServerSocket(0); var second = new ServerSocket(0)) {
            socks = first.getLocalPort();
            http = second.getLocalPort();
        }
        Process process = new ProcessBuilder(exe, "connect", server.id(), "--mode", "proxy",
                "--system-proxy=false", "--auto-update=false", "--health-check",
                "--socks", String.valueOf(socks), "--http", String.valueOf(http))
                .redirectErrorStream(true).start();
        return new HappClient(process, socks, server, log);
    }

    private static CompletableFuture<Void> read(Process process, Consumer<String> sink) {
        var done = new CompletableFuture<Void>();
        Thread reader = new Thread(() -> {
            try (var input = process.inputReader(StandardCharsets.UTF_8)) {
                String line;
                while ((line = input.readLine()) != null) {
                    sink.accept(line.stripTrailing());
                }
                done.complete(null);
            } catch (IOException | RuntimeException e) {
                done.completeExceptionally(e);
            }
        }, "happ-output");
        reader.setDaemon(true);
        reader.start();
        return done;
    }

    private boolean awaitReady() throws InterruptedException, ExecutionException {
        var ready = new CompletableFuture<Boolean>();
        read(process, line -> {
            // happ prints this only after the startup health check succeeds.
            if (line.equals("Press Ctrl+C to disconnect.")) {
                ready.complete(true);
            } else if (!line.isBlank()) {
                log.accept(diagnostic(line));
            }
        }).whenComplete((ignored, error) -> ready.complete(false));
        try {
            return ready.get(20, TimeUnit.SECONDS) && process.isAlive();
        } catch (TimeoutException e) {
            log.accept("Истекло время проверки соединения.");
            return false;
        }
    }

    String proxy() {
        if (!process.isAlive()) {
            throw new IllegalStateException("HAPP завершился до запуска браузера.");
        }
        return "socks5://127.0.0.1:" + port;
    }

    @Override
    public void close() {
        process.destroy();
        try {
            if (!process.waitFor(3, TimeUnit.SECONDS)) {
                process.destroyForcibly();
            }
        } catch (InterruptedException e) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
        }
        Runtime.getRuntime().removeShutdownHook(shutdown);
        log.accept("Процесс HAPP остановлен.");
    }
}
