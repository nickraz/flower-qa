package ru.flowerqa;

import java.io.IOException;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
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
    private final Consumer<String> log;
    private final int port;
    private final Thread shutdown;

    private HappClient(Process process, int port, Consumer<String> log) {
        this.process = process;
        this.log = log;
        this.port = port;
        shutdown = new Thread(process::destroyForcibly, "happ-shutdown");
        Runtime.getRuntime().addShutdownHook(shutdown);
    }

    static List<String> candidates(String table) {
        var ids = new ArrayList<String>();
        for (String line : table.lines().toList()) {
            var match = ROW.matcher(line);
            if (match.matches()) {
                String tag = match.group(2).toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
                if (!tag.contains("автовыбор") && !tag.contains("белые списки")) {
                    ids.add(match.group(1));
                }
            }
        }
        return ids;
    }

    static HappClient connect(Consumer<String> log) {
        try {
            log.accept("Получаем серверы активной подписки.");
            var ids = candidates(list());
            Collections.shuffle(ids);
            log.accept("Подходящих серверов: " + ids.size());
            for (String id : ids) {
                log.accept("Подключаемся к серверу №" + id);
                HappClient client = launch(id, log);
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
        } catch (IOException | ExecutionException e) {
            log.accept("Ошибка запуска или чтения happ. Проверьте PATH и подписку.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.accept("Подключение прервано.");
        }
        throw new IllegalStateException("Не удалось подключиться к VPN. См. журнал HAPP.");
    }

    private static String list() throws IOException, InterruptedException, ExecutionException {
        Process list = new ProcessBuilder("happ", "list").redirectErrorStream(true).start();
        var output = new StringBuilder();
        var done = read(list, line -> output.append(line).append('\n'));
        try {
            if (!list.waitFor(10, TimeUnit.SECONDS) || list.exitValue() != 0) {
                throw new IOException("happ list failed");
            }
            done.get();
            return output.toString();
        } finally {
            list.destroyForcibly();
        }
    }

    private static HappClient launch(String id, Consumer<String> log) throws IOException {
        int socks;
        int http;
        try (var first = new ServerSocket(0); var second = new ServerSocket(0)) {
            socks = first.getLocalPort();
            http = second.getLocalPort();
        }
        Process process = new ProcessBuilder("happ", "connect", id, "--mode", "proxy",
                "--system-proxy=false", "--auto-update=false", "--health-check",
                "--socks", String.valueOf(socks), "--http", String.valueOf(http))
                .redirectErrorStream(true).start();
        return new HappClient(process, socks, log);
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
                String safe = line.replaceAll("\\S+://\\S+", "[URL]");
                log.accept(safe.substring(0, Math.min(500, safe.length())));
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
