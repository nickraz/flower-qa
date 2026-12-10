package ru.flowerqa;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class FixtureOrders {
    private static final Set<String> NAMES = Set.of("Анна", "Николай", "Валерий");

    @PostMapping(path = "/fixture-api/orders", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<Map<String, String>> create(@RequestBody Map<String, String> form) {
        String date = LocalDate.now(ZoneId.of("Europe/Moscow")).plusDays(1)
                .format(DateTimeFormatter.ofPattern("dd-MM-uuuu"));
        if (!NAMES.contains(Objects.toString(form.get("name"), ""))
                || !NAMES.contains(Objects.toString(form.get("recipient"), ""))
                || !matches(form, "email", "[a-z0-9._%+-]+@example\\.invalid")
                || !matches(form, "phone", "\\+7-000-[0-9]{3}-[0-9]{2}-[0-9]{2}")
                || !matches(form, "recipient-phone", "\\+7-000-[0-9]{3}-[0-9]{2}-[0-9]{2}")
                || !matches(form, "address", "(Нежнова|Пестова|Козлова)(,)? (100|[1-9][0-9]?)")
                || !date.equals(form.get("date"))
                || !matches(form, "delivery", "city|region")
                || !matches(form, "time", "morning|day|evening")
                || !"".equals(form.get("card"))
                || !"on".equals(form.get("privacy"))
                || !"on".equals(form.get("terms"))) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Тестовые данные не прошли проверку");
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("id", "TEST-" + UUID.randomUUID()));
    }

    private static boolean matches(Map<String, String> form, String key, String expression) {
        String value = form.get(key);
        return value != null && value.matches(expression);
    }
}
