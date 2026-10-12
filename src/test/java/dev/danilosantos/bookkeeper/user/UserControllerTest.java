package dev.danilosantos.bookkeeper.user;

import dev.danilosantos.bookkeeper.auth.dto.LoginRequest;
import dev.danilosantos.bookkeeper.auth.dto.TokenResponse;
import dev.danilosantos.bookkeeper.user.dto.CreateUserRequest;
import dev.danilosantos.bookkeeper.user.dto.UpdateUserRequest;
import dev.danilosantos.bookkeeper.user.dto.UserResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
class UserControllerTest {

    @Autowired
    private TestRestTemplate restTemplate;

    private UserResponse register(String email, String password) {
        CreateUserRequest request = new CreateUserRequest("Test User", email, password);
        ResponseEntity<UserResponse> response = restTemplate.postForEntity("/users", request, UserResponse.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return response.getBody();
    }

    private String login(String email, String password) {
        ResponseEntity<TokenResponse> response = restTemplate.postForEntity(
                "/auth/login", new LoginRequest(email, password), TokenResponse.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return response.getBody().accessToken();
    }

    private HttpHeaders authHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return headers;
    }

    @Test
    void createsUserPubliclyWithoutToken() {
        UserResponse created = register("created@example.com", "password123");

        assertThat(created.id()).isNotNull();
        assertThat(created.name()).isEqualTo("Test User");
        assertThat(created.email()).isEqualTo("created@example.com");
    }

    @Test
    void rejectsDuplicateEmailOnCreate() {
        register("duplicate@example.com", "password123");

        ResponseEntity<String> response = restTemplate.postForEntity(
                "/users", new CreateUserRequest("Another User", "duplicate@example.com", "password456"), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void rejectsSelfEndpointsWithoutToken() {
        ResponseEntity<String> response = restTemplate.getForEntity("/users/me", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void findsOwnProfileAfterLogin() {
        register("self-profile@example.com", "password123");
        String token = login("self-profile@example.com", "password123");

        ResponseEntity<UserResponse> response = restTemplate.exchange(
                "/users/me", HttpMethod.GET, new HttpEntity<>(authHeaders(token)), UserResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().email()).isEqualTo("self-profile@example.com");
    }

    @Test
    void updatesOwnProfile() {
        register("update-self@example.com", "password123");
        String token = login("update-self@example.com", "password123");

        UpdateUserRequest updateRequest = new UpdateUserRequest("New Name", "update-self@example.com", null);
        ResponseEntity<UserResponse> response = restTemplate.exchange(
                "/users/me", HttpMethod.PUT, new HttpEntity<>(updateRequest, authHeaders(token)), UserResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().name()).isEqualTo("New Name");
    }

    @Test
    void deletesOwnAccountAndBecomesInaccessible() {
        register("delete-self@example.com", "password123");
        String token = login("delete-self@example.com", "password123");

        ResponseEntity<Void> deleteResponse = restTemplate.exchange(
                "/users/me", HttpMethod.DELETE, new HttpEntity<>(authHeaders(token)), Void.class);
        assertThat(deleteResponse.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        ResponseEntity<String> getAfterDelete = restTemplate.exchange(
                "/users/me", HttpMethod.GET, new HttpEntity<>(authHeaders(token)), String.class);
        assertThat(getAfterDelete.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }
}
