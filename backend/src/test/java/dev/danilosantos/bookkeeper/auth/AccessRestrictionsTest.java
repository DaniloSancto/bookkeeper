package dev.danilosantos.bookkeeper.auth;

import dev.danilosantos.bookkeeper.auth.dto.LoginRequest;
import dev.danilosantos.bookkeeper.user.dto.CreateUserRequest;
import dev.danilosantos.bookkeeper.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The settings production runs with: registration closed and few login attempts. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "bookkeeper.auth.registration-enabled=false", "bookkeeper.auth.login-max-attempts=2"})
@AutoConfigureTestRestTemplate
class AccessRestrictionsTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private UserRepository userRepository;

    @Test
    void refusesNewUsersWhileRegistrationIsClosed() {
        ResponseEntity<Map> response = restTemplate.postForEntity("/users",
                new CreateUserRequest("Stranger", "closed-registration@example.com", "password123"), Map.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).containsEntry("code", "REGISTRATION_CLOSED");
        assertThat(userRepository.existsByEmail("closed-registration@example.com")).isFalse();
    }

    @Test
    void stopsCheckingPasswordsAfterTooManyAttempts() {
        LoginRequest guess = new LoginRequest("nobody-to-guess@example.com", "guess");
        for (int i = 0; i < 2; i++) {
            assertThat(restTemplate.postForEntity("/auth/login", guess, Map.class).getStatusCode())
                    .isEqualTo(HttpStatus.UNAUTHORIZED);
        }

        ResponseEntity<Map> response = restTemplate.postForEntity("/auth/login", guess, Map.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(response.getBody()).containsEntry("code", "TOO_MANY_LOGIN_ATTEMPTS");
        assertThat(Long.parseLong(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER))).isBetween(1L, 900L);
    }
}
