package ru.flowerqa;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

import org.springframework.core.io.ClassPathResource;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

final class DeliveryAddress {
    private static final Map<String, List<String>> STREETS = load();

    private DeliveryAddress() {
    }

    private static Map<String, List<String>> load() {
        var options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        try (var stream = new ClassPathResource("streets.yml").getInputStream()) {
            return new Yaml(new SafeConstructor(options)).load(stream);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    static List<String> streets(String city) {
        var streets = STREETS.get(city);
        if (streets == null || streets.isEmpty()) {
            throw new IllegalArgumentException("Нет улиц для города " + city + " в streets.yml");
        }
        return List.copyOf(streets);
    }

    static String generate(String city, RandomGenerator random) {
        var names = streets(city);
        String street = names.get(random.nextInt(names.size()));
        return city + ", ул. " + street + ", д. " + random.nextInt(1, 201);
    }

    static boolean validFor(String city, String address) {
        if (address == null || !address.startsWith(city + ", ул. ")) {
            return false;
        }
        String[] parts = address.substring((city + ", ул. ").length()).split(", д[.] ", -1);
        return parts.length == 2 && streets(city).contains(parts[0])
                && parts[1].matches("[1-9][0-9]?|1[0-9]{2}|200");
    }
}
