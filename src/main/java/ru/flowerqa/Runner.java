package ru.flowerqa;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.options.ServiceWorkerPolicy;
import jakarta.annotation.PreDestroy;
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
    private final Map<UUID, Run> runs = new LinkedHashMap<>();
    private final AtomicBoolean busy = new AtomicBoolean();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();

    public Runner(ScenarioCatalog catalog) {
        this.catalog = catalog;
    }

    @GetMapping
    public synchronized List<Result> history() {
        var items = new ArrayList<>(runs.values());
        Collections.reverse(items);
        return items.stream().map(Run::snapshot).toList();
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public synchronized ResponseEntity<Result> start(@RequestBody Start input) {
        if (input.scenario() == null || catalog.find(input.scenario()) == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Неверный сценарий");
        }
        if (!busy.compareAndSet(false, true)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Дождитесь окончания текущего прогона");
        }
        int seed = ThreadLocalRandom.current().nextInt(Integer.MAX_VALUE);
        var run = new Run(UUID.randomUUID(), input.scenario(), seed, input.useVpn(), input.browser().resolve());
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
        run.start();
        String status = "PASSED";
        String outcome = "Все проверки пройдены.";
        try (Playwright playwright = run.createPlaywright();
             HappClient vpn = run.prepare(playwright);
             Browser browser = run.browser.type(playwright).launch(run.options(input.showBrowser(), vpn));
             BrowserContext context = browser.newContext(new Browser.NewContextOptions()
                     .setServiceWorkers(ServiceWorkerPolicy.BLOCK).setLocale("ru-RU").setTimezoneId("Europe/Moscow")
                     .setViewportSize(1280, 900))) {
            run.log(run.browser.label + " запущен. Открываем вкладку.");
            var scenario = catalog.find(run.scenario);
            Page page = context.newPage();
            page.setDefaultTimeout(30000);
            page.setDefaultNavigationTimeout(45000);
            try {
                scenario.execute(page, new Random(run.seed), run::log,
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
            if (message.contains("Executable doesn't exist")) {
                message = run.browser.label + " не найден. Установите его по инструкции в README. " + message;
            }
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

    @PreDestroy
    public void stop() {
        worker.shutdownNow();
    }

    public enum BrowserChoice {
        CHROMIUM("Chromium"), FIREFOX("Firefox"), RANDOM("Случайный");

        final String label;

        BrowserChoice(String label) {
            this.label = label;
        }

        BrowserChoice resolve() {
            if (this == RANDOM) {
                return ThreadLocalRandom.current().nextBoolean() ? CHROMIUM : FIREFOX;
            }
            return this;
        }

        BrowserType type(Playwright playwright) {
            return switch (this) {
                case CHROMIUM -> playwright.chromium();
                case FIREFOX -> playwright.firefox();
                case RANDOM -> throw new IllegalStateException("Браузер ещё не выбран");
            };
        }
    }

    public record Start(String scenario, boolean showBrowser, boolean useVpn, BrowserChoice browser) {
        public Start {
            browser = browser == null ? BrowserChoice.CHROMIUM : browser;
        }
    }

    public record Event(Instant time, String message) {
    }

    public record Result(UUID id, String scenario, int seed, String status, List<Event> events,
                         Instant startedAt, Instant finishedAt, boolean screenshot,
                         boolean useVpn, List<Event> happEvents, String vpnCountry, BrowserChoice browser) {
    }

    private static final class Run {
        final UUID id;
        final String scenario;
        final int seed;
        final List<Event> events = new ArrayList<>();
        final boolean useVpn;
        final List<Event> happEvents = new ArrayList<>();
        String status = "QUEUED";
        Instant startedAt;
        Instant finishedAt;
        volatile byte[] png;
        final BrowserChoice browser;
        Path executable;
        private volatile HappClient activeVpn;

        Run(UUID id, String scenario, int seed, boolean useVpn, BrowserChoice browser) {
            this.browser = browser;
            this.useVpn = useVpn;
            this.id = id;
            this.scenario = scenario;
            this.seed = seed;
        }

        synchronized void log(String message) {
            events.add(new Event(Instant.now(), message));
        }

        synchronized void happLog(String message) {
            if (happEvents.size() >= 200) {
                happEvents.remove(0);
            }
            happEvents.add(new Event(Instant.now(), message));
        }

        synchronized void start() {
            status = "RUNNING";
            startedAt = Instant.now();
            log("Инициализируем Playwright для " + browser.label + ".");
        }

        HappClient prepare(Playwright playwright) {
            executable = BrowserSetup.prepare(browser.type(playwright), this::log);
            if (!useVpn) {
                return null;
            }
            log("Подключаем VPN. Ход проверки серверов виден в журнале HAPP.");
            activeVpn = HappClient.connect(this::happLog);
            return activeVpn;
        }

        Playwright createPlaywright() {
            return Playwright.create(new Playwright.CreateOptions()
                    .setEnv(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1")));
        }

        BrowserType.LaunchOptions options(boolean showBrowser, HappClient vpn) {
            var options = new BrowserType.LaunchOptions().setExecutablePath(executable).setHeadless(!showBrowser);
            if (browser == BrowserChoice.CHROMIUM) {
                options.setChannel("chromium");
            }
            if (vpn != null) {
                options.setProxy(vpn.proxy());
                log("Проверка VPN пройдена.");
            }
            log("Запускаем " + browser.label + (showBrowser ? " с окном" : " без окна"));
            return options;
        }

        synchronized void captcha(boolean waiting) {
            status = waiting ? "WAITING_CAPTCHA" : "RUNNING";
            log(waiting ? "Пройдите капчу в браузере Playwright в течение 5 минут."
                    : "Капча закрылась. Ждём подтверждения заказа.");
        }

        synchronized void finish(String state, String message) {
            log(message);
            activeVpn = null;
            finishedAt = Instant.now();
            status = state;
        }

        synchronized Result snapshot() {
            return new Result(id, scenario, seed, status, List.copyOf(events), startedAt, finishedAt, png != null,
                    useVpn, List.copyOf(happEvents), activeVpn == null ? null : activeVpn.activeCountry(), browser);
        }
    }
}
