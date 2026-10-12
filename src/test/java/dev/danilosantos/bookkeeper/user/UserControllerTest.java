package dev.danilosantos.bookkeeper.user;

import dev.danilosantos.bookkeeper.user.dto.CreateUserRequest;
import dev.danilosantos.bookkeeper.user.dto.UpdateUserRequest;
import dev.danilosantos.bookkeeper.user.dto.UserResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
class UserControllerTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Value("${bookkeeper.oauth2.client-id}")
    private String clientId;

    @Value("${bookkeeper.oauth2.client-secret}")
    private String clientSecret;

    private String obtainAccessToken(String scope) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        org.springframework.util.MultiValueMap<String, String> body = new org.springframework.util.LinkedMultiValueMap<>();
        body.add("grant_type", "client_credentials");
        body.add("scope", scope);

        ResponseEntity<Map<String, Object>> response = restTemplate
                .withBasicAuth(clientId, clientSecret)
                .exchange(
                        "/oauth2/token",
                        HttpMethod.POST,
                        new HttpEntity<>(body, headers),
                        new org.springframework.core.ParameterizedTypeReference<Map<String, Object>>() {
                        });

        assertThat(response.getStatusCode()).as("token response body: %s", response.getBody()).isEqualTo(HttpStatus.OK);
        return (String) response.getBody().get("access_token");
    }

    private HttpHeaders authHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    @Test
    void rejectsRequestsWithoutToken() {
        ResponseEntity<String> response = restTemplate.getForEntity("/users", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void rejectsWriteRequestsWithReadOnlyScope() {
        String token = obtainAccessToken("users.read");
        CreateUserRequest request = new CreateUserRequest("Forbidden User", "forbidden@example.com", "password123");

        ResponseEntity<String> response = restTemplate.exchange(
                "/users", HttpMethod.POST, new HttpEntity<>(request, authHeaders(token)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void createsUserAndFindsItById() {
        String writeToken = obtainAccessToken("users.write");
        String readToken = obtainAccessToken("users.read");
        CreateUserRequest request = new CreateUserRequest("Danilo Santos", "created@example.com", "password123");

        ResponseEntity<UserResponse> createResponse = restTemplate.exchange(
                "/users", HttpMethod.POST, new HttpEntity<>(request, authHeaders(writeToken)), UserResponse.class);

        assertThat(createResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(createResponse.getHeaders().getLocation()).isNotNull();
        UserResponse created = createResponse.getBody();
        assertThat(created.name()).isEqualTo("Danilo Santos");
        assertThat(created.email()).isEqualTo("created@example.com");
        assertThat(created.id()).isNotNull();

        ResponseEntity<UserResponse> getResponse = restTemplate.exchange(
                "/users/" + created.id(), HttpMethod.GET, new HttpEntity<>(authHeaders(readToken)), UserResponse.class);

        assertThat(getResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(getResponse.getBody().email()).isEqualTo("created@example.com");
    }

    @Test
    void rejectsDuplicateEmailOnCreate() {
        String writeToken = obtainAccessToken("users.write");
        CreateUserRequest request = new CreateUserRequest("First User", "duplicate@example.com", "password123");
        restTemplate.exchange("/users", HttpMethod.POST, new HttpEntity<>(request, authHeaders(writeToken)), UserResponse.class);

        CreateUserRequest duplicate = new CreateUserRequest("Second User", "duplicate@example.com", "password456");
        ResponseEntity<String> response = restTemplate.exchange(
                "/users", HttpMethod.POST, new HttpEntity<>(duplicate, authHeaders(writeToken)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void returnsNotFoundForMissingUser() {
        String readToken = obtainAccessToken("users.read");

        ResponseEntity<String> response = restTemplate.exchange(
                "/users/999999", HttpMethod.GET, new HttpEntity<>(authHeaders(readToken)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void listsAllUsers() {
        String writeToken = obtainAccessToken("users.write");
        String readToken = obtainAccessToken("users.read");
        CreateUserRequest request = new CreateUserRequest("List User", "list-user@example.com", "password123");
        restTemplate.exchange("/users", HttpMethod.POST, new HttpEntity<>(request, authHeaders(writeToken)), UserResponse.class);

        ResponseEntity<List<UserResponse>> response = restTemplate.exchange(
                "/users", HttpMethod.GET, new HttpEntity<>(authHeaders(readToken)),
                new org.springframework.core.ParameterizedTypeReference<List<UserResponse>>() {
                });

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody())
                .extracting(UserResponse::email)
                .contains("list-user@example.com");
    }

    @Test
    void updatesUser() {
        String writeToken = obtainAccessToken("users.write");
        CreateUserRequest createRequest = new CreateUserRequest("Old Name", "update-user@example.com", "password123");
        UserResponse created = restTemplate.exchange(
                "/users", HttpMethod.POST, new HttpEntity<>(createRequest, authHeaders(writeToken)), UserResponse.class).getBody();

        UpdateUserRequest updateRequest = new UpdateUserRequest("New Name", "update-user@example.com", null);
        ResponseEntity<UserResponse> updateResponse = restTemplate.exchange(
                "/users/" + created.id(), HttpMethod.PUT, new HttpEntity<>(updateRequest, authHeaders(writeToken)), UserResponse.class);

        assertThat(updateResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(updateResponse.getBody().name()).isEqualTo("New Name");
    }

    @Test
    void deletesUser() {
        String writeToken = obtainAccessToken("users.write");
        String readToken = obtainAccessToken("users.read");
        CreateUserRequest createRequest = new CreateUserRequest("To Delete", "delete-user@example.com", "password123");
        UserResponse created = restTemplate.exchange(
                "/users", HttpMethod.POST, new HttpEntity<>(createRequest, authHeaders(writeToken)), UserResponse.class).getBody();

        ResponseEntity<Void> deleteResponse = restTemplate.exchange(
                "/users/" + created.id(), HttpMethod.DELETE, new HttpEntity<>(authHeaders(writeToken)), Void.class);
        assertThat(deleteResponse.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        ResponseEntity<String> getResponse = restTemplate.exchange(
                "/users/" + created.id(), HttpMethod.GET, new HttpEntity<>(authHeaders(readToken)), String.class);
        assertThat(getResponse.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }
}
