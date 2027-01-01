package ru.flowerqa;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.options.ServiceWorkerPolicy;
import jakarta.annotation.PreDestroy;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/runs")
public class Runner {
    private final ScenarioCatalog catalog;

    private static final Pattern ALL_REQUESTS = Pattern.compile(".*");
    private final Map<UUID, Run> runs = new LinkedHashMap<>();
    private final AtomicBoolean busy = new AtomicBoolean();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ServletWebServerApplicationContext server;

    public Runner(ServletWebServerApplicationContext server, ScenarioCatalog catalog) {
        this.catalog = catalog;
        this.server = server;
    }

    @GetMapping
    public synchronized List<Result> history() {
        var items = new ArrayList<>(runs.values());
        Collections.reverse(items);
        return items.stream().map(Run::snapshot).toList();
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public synchronized ResponseEntity<Result> start(@RequestBody Start input) {
        if (input.scenario() == null
                || catalog.find(input.scenario()) == null
                || (input.seed() != null && input.seed() < 0)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Неверный сценарий или seed");
        }
        if (!busy.compareAndSet(false, true)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Дождитесь окончания текущего прогона");
        }
        int seed = input.seed() != null ? input.seed() : ThreadLocalRandom.current().nextInt(Integer.MAX_VALUE);
        var run = new Run(UUID.randomUUID(), input.scenario(), seed);
        if (runs.size() >= 25) {
            runs.remove(runs.keySet().iterator().next());
        }
        runs.put(run.id, run);
        var initial = run.snapshot();
        worker.submit(() -> execute(run, input));
        return ResponseEntity.accepted().body(initial);
    }

    @GetMapping(value = "/{id}/screenshot", produces = MediaType.IMAGE_PNG_VALUE)
    public synchronized ResponseEntity<byte[]> screenshot(@PathVariable UUID id) {
        Run run = runs.get(id);
        if (run == null || run.png == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(run.png);
    }

    private void execute(Run run, Start input) {
        String base = "http://127.0.0.1:" + server.getWebServer().getPort();
        run.start(input.showBrowser());
        String status = "PASSED";
        String outcome = "Все проверки пройдены.";
        try (Playwright playwright = Playwright.create();
             Browser browser = playwright.chromium().launch(new BrowserType.LaunchOptions()
                     .setChannel("chromium").setHeadless(!input.showBrowser()));
             BrowserContext context = browser.newContext(new Browser.NewContextOptions()
                     .setServiceWorkers(ServiceWorkerPolicy.BLOCK).setLocale("ru-RU").setTimezoneId("Europe/Moscow")
                     .setViewportSize(1280, 900))) {
            var scenario = catalog.find(run.scenario);
            boolean live = scenario.info().target() == Scenario.Target.LIVE;
            if (!live) {
                context.route(ALL_REQUESTS, route -> {
                    if (allowed(route.request().url(), route.request().method(), base)) {
                        route.resume();
                    } else {
                        route.abort();
                    }
                });
            }
            Page page = context.newPage();
            page.setDefaultTimeout(live ? 30000 : 7000);
            page.setDefaultNavigationTimeout(live ? 45000 : 12000);
            try {
                scenario.execute(page, base, new Random(run.seed), input.realisticDelays(), run::log,
                        new CheckoutConfirmation(input.showBrowser(), run::captcha));
            } catch (RuntimeException | AssertionError problem) {
                try {
                    run.png = page.screenshot(new Page.ScreenshotOptions().setTimeout(3000));
                } catch (RuntimeException ignored) {
                    run.log("Не удалось снять скриншот.");
                }
                throw problem;
            }
        } catch (RuntimeException | AssertionError problem) {
            String message = Objects.toString(problem.getMessage(), problem.getClass().getSimpleName()).strip();
            if (message.length() > 900) {
                message = message.substring(0, 900);
            }
            status = "FAILED";
            outcome = message;
        } finally {
            synchronized (this) {
                run.finish(status, outcome);
                busy.set(false);
            }
        }
    }

    static boolean allowed(String url, String method, String base) {
        try {
            var uri = URI.create(url);
            var expected = URI.create(base);
            if (!"http".equals(uri.getScheme()) || !"127.0.0.1".equals(uri.getHost())
                    || uri.getPort() != expected.getPort() || uri.getUserInfo() != null) {
                return false;
            }
            return ("GET".equals(method)
                    && Set.of("/fixture.html", "/fixture.css", "/fixture.js", "/favicon.ico").contains(uri.getPath()))
                    || ("POST".equals(method) && "/fixture-api/orders".equals(uri.getPath()));
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    @PreDestroy
    public void stop() {
        worker.shutdownNow();
    }

    public record Start(String scenario, Integer seed, boolean realisticDelays, boolean showBrowser) {
    }

    public record Event(Instant time, String message) {
    }

    public record Result(UUID id, String scenario, int seed, String status, List<Event> events,
                         Instant startedAt, Instant finishedAt, boolean screenshot) {
    }

    private static final class Run {
        final UUID id;
        final String scenario;
        final int seed;
        final List<Event> events = new ArrayList<>();
        String status = "QUEUED";
        Instant startedAt;
        Instant finishedAt;
        volatile byte[] png;

        Run(UUID id, String scenario, int seed) {
            this.id = id;
            this.scenario = scenario;
            this.seed = seed;
            log("В очереди");
        }

        synchronized void log(String message) {
            events.add(new Event(Instant.now(), message));
        }

        synchronized void start(boolean showBrowser) {
            status = "RUNNING";
            startedAt = Instant.now();
            log(showBrowser ? "Запускаем Chromium с окном" : "Запускаем Chromium без окна");
        }

        synchronized void captcha(boolean waiting) {
            status = waiting ? "WAITING_CAPTCHA" : "RUNNING";
            log(waiting ? "Пройдите капчу в браузере Playwright в течение 5 минут."
                    : "Капча закрылась. Ждём подтверждения заказа.");
        }

        synchronized void finish(String state, String message) {
            log(message);
            finishedAt = Instant.now();
            status = state;
        }

        synchronized Result snapshot() {
            return new Result(id, scenario, seed, status, List.copyOf(events), startedAt, finishedAt, png != null);
        }
    }
}
