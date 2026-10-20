package dev.danilosantos.bookkeeper.auth;

import dev.danilosantos.bookkeeper.auth.dto.LoginRequest;
import dev.danilosantos.bookkeeper.auth.dto.LogoutRequest;
import dev.danilosantos.bookkeeper.auth.dto.RefreshRequest;
import dev.danilosantos.bookkeeper.auth.dto.TokenResponse;
import dev.danilosantos.bookkeeper.user.entity.User;
import dev.danilosantos.bookkeeper.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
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
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
class AuthControllerTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String userEmail;

    @BeforeEach
    void seedUser() {
        userEmail = "auth-user-" + System.nanoTime() + "@example.com";
        User user = new User();
        user.setName("Auth User");
        user.setEmail(userEmail);
        user.setPassword(passwordEncoder.encode("correct-password"));
        userRepository.save(user);
    }

    private TokenResponse login(String email, String password) {
        ResponseEntity<TokenResponse> response = restTemplate.postForEntity(
                "/auth/login", new LoginRequest(email, password), TokenResponse.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return response.getBody();
    }

    @Test
    void loginReturnsTokenPairForValidCredentials() {
        TokenResponse response = login(userEmail, "correct-password");

        assertThat(response.accessToken()).isNotBlank();
        assertThat(response.refreshToken()).isNotBlank();
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresIn()).isGreaterThan(0);
    }

    @Test
    void loginIssuedTokenCanAccessOwnProfile() {
        TokenResponse tokens = login(userEmail, "correct-password");

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(tokens.accessToken());

        ResponseEntity<String> response = restTemplate.exchange(
                "/users/me", HttpMethod.GET, new HttpEntity<>(headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void loginFailsWithWrongPassword() {
        ResponseEntity<String> response = restTemplate.postForEntity(
                "/auth/login", new LoginRequest(userEmail, "wrong-password"), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void loginFailsForUnknownEmail() {
        ResponseEntity<String> response = restTemplate.postForEntity(
                "/auth/login", new LoginRequest("unknown@example.com", "any-password"), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void refreshIssuesNewAccessTokenAndRotatesRefreshToken() {
        TokenResponse initial = login(userEmail, "correct-password");

        ResponseEntity<TokenResponse> refreshResponse = restTemplate.postForEntity(
                "/auth/refresh", new RefreshRequest(initial.refreshToken()), TokenResponse.class);

        assertThat(refreshResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        TokenResponse refreshed = refreshResponse.getBody();
        assertThat(refreshed.accessToken()).isNotBlank();
        assertThat(refreshed.refreshToken()).isNotEqualTo(initial.refreshToken());

        ResponseEntity<String> reuseOldToken = restTemplate.postForEntity(
                "/auth/refresh", new RefreshRequest(initial.refreshToken()), String.class);
        assertThat(reuseOldToken.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void refreshFailsForUnknownToken() {
        ResponseEntity<String> response = restTemplate.postForEntity(
                "/auth/refresh", new RefreshRequest("not-a-real-token"), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void logoutRevokesRefreshTokenPreventingFutureRefresh() {
        TokenResponse initial = login(userEmail, "correct-password");

        ResponseEntity<Void> logoutResponse = restTemplate.exchange(
                "/auth/logout", HttpMethod.POST,
                new HttpEntity<>(new LogoutRequest(initial.refreshToken())), Void.class);
        assertThat(logoutResponse.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        ResponseEntity<String> refreshAfterLogout = restTemplate.postForEntity(
                "/auth/refresh", new RefreshRequest(initial.refreshToken()), String.class);
        assertThat(refreshAfterLogout.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void logoutIsIdempotentForUnknownToken() {
        ResponseEntity<Void> response = restTemplate.exchange(
                "/auth/logout", HttpMethod.POST,
                new HttpEntity<>(new LogoutRequest("not-a-real-token")), Void.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }
}
