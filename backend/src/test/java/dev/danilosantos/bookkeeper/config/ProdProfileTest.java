package dev.danilosantos.bookkeeper.config;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Production must never fall back to a value that is in the repository. */
class ProdProfileTest {

    private StandardEnvironment prod(Map<String, Object> variables) throws Exception {
        StandardEnvironment environment = new StandardEnvironment();
        // Only the given variables, not whatever this machine has set.
        environment.getPropertySources().forEach(s -> environment.getPropertySources().remove(s.getName()));
        environment.getPropertySources().addLast(new MapPropertySource("variables", variables));
        new YamlPropertySourceLoader().load("prod", new ClassPathResource("application-prod.yml"))
                .forEach(environment.getPropertySources()::addLast);
        return environment;
    }

    @ParameterizedTest
    @CsvSource({
            "spring.datasource.url, DB_HOST",
            "spring.datasource.username, DB_USER",
            "spring.datasource.password, DB_PASSWORD",
            "bookkeeper.auth.private-key-location, JWT_PRIVATE_KEY_LOCATION"})
    void hasNoFallbackFor(String property, String variable) throws Exception {
        assertThatThrownBy(() -> prod(Map.of("DB_NAME", "x")).getProperty(property))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(variable);
    }

    @Test
    void registrationIsClosedUnlessOpenedOnPurpose() throws Exception {
        String property = "bookkeeper.auth.registration-enabled";

        assertThat(prod(Map.of()).getProperty(property)).isEqualTo("false");
        assertThat(prod(Map.of("REGISTRATION_ENABLED", "true")).getProperty(property)).isEqualTo("true");
    }
}
