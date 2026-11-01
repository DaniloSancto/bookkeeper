package dev.danilosantos.bookkeeper.common;

import dev.danilosantos.bookkeeper.auth.dto.LoginRequest;
import dev.danilosantos.bookkeeper.auth.dto.TokenResponse;
import dev.danilosantos.bookkeeper.user.dto.CreateUserRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every error the API returns follows one shape (RFC 9457 problem details plus a stable {@code code}),
 * so clients parse a single type instead of a plain string here and a custom record there.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
class ApiErrorContractTest {

    @Autowired
    private TestRestTemplate restTemplate;

    private String registerAndLogin(String email) {
        restTemplate.postForEntity("/users", new CreateUserRequest("Contract User", email, "password123"),
                Void.class);
        return restTemplate.postForEntity("/auth/login", new LoginRequest(email, "password123"), TokenResponse.class)
                .getBody().accessToken();
    }

    private HttpHeaders jsonAuthHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    @SuppressWarnings("unchecked")
    private ResponseEntity<Map<String, Object>> exchange(String url, HttpMethod method, HttpEntity<?> entity) {
        return (ResponseEntity<Map<String, Object>>) (ResponseEntity<?>) restTemplate.exchange(
                url, method, entity, Map.class);
    }

    private void assertProblem(ResponseEntity<Map<String, Object>> response, HttpStatus status, String code) {
        assertThat(response.getStatusCode()).isEqualTo(status);
        assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(response.getBody())
                .containsEntry("status", status.value())
                .containsEntry("code", code)
                .containsKeys("title", "detail");
    }

    @Test
    void domainNotFoundIsAProblemWithAStableCode() {
        String token = registerAndLogin("contract-not-found@example.com");

        ResponseEntity<Map<String, Object>> response = exchange(
                "/expenses/999999", HttpMethod.GET, new HttpEntity<>(jsonAuthHeaders(token)));

        assertProblem(response, HttpStatus.NOT_FOUND, "EXPENSE_NOT_FOUND");
        assertThat(response.getBody().get("detail")).isEqualTo("Expense not found with id: 999999");
    }

    @Test
    void domainConflictIsAProblemWithAStableCode() {
        String token = registerAndLogin("contract-conflict@example.com");
        HttpEntity<String> body = new HttpEntity<>("{\"name\":\"Mercado\"}", jsonAuthHeaders(token));
        exchange("/categories", HttpMethod.POST, body);

        assertProblem(exchange("/categories", HttpMethod.POST, body), HttpStatus.CONFLICT, "CATEGORY_NAME_IN_USE");
    }

    @Test
    void invalidCredentialsIsAProblem() {
        ResponseEntity<Map<String, Object>> response = exchange("/auth/login", HttpMethod.POST,
                new HttpEntity<>(new LoginRequest("nobody-contract@example.com", "x")));

        assertProblem(response, HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");
    }

    @Test
    void malformedBodyIsAProblem() {
        String token = registerAndLogin("contract-malformed@example.com");

        ResponseEntity<Map<String, Object>> response = exchange("/expenses", HttpMethod.POST,
                new HttpEntity<>("{\"paidAt\":\"2026-10-31\"}", jsonAuthHeaders(token)));

        assertProblem(response, HttpStatus.BAD_REQUEST, "MALFORMED_REQUEST");
    }

    @Test
    void invalidParameterIsAProblem() {
        String token = registerAndLogin("contract-bad-param@example.com");

        ResponseEntity<Map<String, Object>> response = exchange("/expenses/not-a-number",
                HttpMethod.GET, new HttpEntity<>(jsonAuthHeaders(token)));

        assertProblem(response, HttpStatus.BAD_REQUEST, "INVALID_PARAMETER");
    }
}
