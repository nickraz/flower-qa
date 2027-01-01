package ru.flowerqa;

import java.net.URI;
import java.time.Duration;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;

record CheckoutConfirmation(boolean showBrowser, Consumer<Boolean> captchaStatus) {
    private static final Set<String> PAYMENT_HOSTS = Set.of(
            "auth.robokassa.ru", "pay.robokassa.ru", "payment.robokassa.ru", "robokassa.ru");
    private static final Pattern PROMPT = Pattern.compile("Поставьте галочку.*вы не робот", Pattern.CASE_INSENSITIVE
            | Pattern.DOTALL);
    private static final String CAPTCHA = "iframe[src*='captcha' i]:visible, "
            + "iframe[title*='smartcaptcha' i]:visible, .smart-captcha:visible";

    static boolean isPayment(String url) {
        URI uri = URI.create(url);
        return "https".equals(uri.getScheme()) && uri.getHost() != null
                && PAYMENT_HOSTS.contains(uri.getHost()) && uri.getUserInfo() == null;
    }

    String await(Page page, String email) {
        String check = " Проверьте " + email + " в панели магазина перед повтором.";
        try {
            return observe(page, check, Duration.ofSeconds(30), Duration.ofMinutes(5));
        } catch (PlaywrightException e) {
            throw new IllegalStateException("Не удалось проверить результат отправки." + check, e);
        }
    }

    String observe(Page page, String check, Duration normal, Duration manual) {
        var success = page.locator(".js-successbox:visible, .t-form-success-popup:visible").first();
        var challenge = page.locator(CAPTCHA).or(page.getByText(PROMPT)).first();
        long deadline = System.nanoTime() + normal.toNanos();
        long manualDeadline = 0;
        boolean waiting = false;
        while (System.nanoTime() < deadline) {
            if (isPayment(page.url())) {
                return "Открылась Robokassa. Переход к оплате подтверждён. Оплата не выполнялась.";
            }
            if (success.isVisible()) {
                return "Магазин показал подтверждение заказа.";
            }
            boolean visible = challenge.isVisible();
            if (visible && !showBrowser) {
                throw new IllegalStateException("Нужна капча. Для ручного прохождения включите "
                        + "«Показывать браузер Playwright» перед запуском." + check);
            }
            if (visible != waiting) {
                waiting = visible;
                if (waiting && manualDeadline == 0) {
                    manualDeadline = System.nanoTime() + manual.toNanos();
                    page.bringToFront();
                }
                deadline = waiting ? manualDeadline : System.nanoTime() + normal.toNanos();
                captchaStatus.accept(waiting);
            }
            page.waitForTimeout(250);
        }
        throw new IllegalStateException((waiting ? "Время на прохождение капчи истекло."
                : "Подтверждение заказа не получено.") + check);
    }
}
