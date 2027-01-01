package ru.flowerqa;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
final class ScenarioController {
    private final ScenarioCatalog catalog;

    ScenarioController(ScenarioCatalog catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/api/scenarios")
    List<Scenario.Info> list() {
        return catalog.list();
    }
}
