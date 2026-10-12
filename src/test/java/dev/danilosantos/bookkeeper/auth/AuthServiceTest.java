package dev.danilosantos.bookkeeper.auth;

import dev.danilosantos.bookkeeper.auth.dto.LoginRequest;
import dev.danilosantos.bookkeeper.auth.dto.LogoutRequest;
import dev.danilosantos.bookkeeper.auth.dto.RefreshRequest;
import dev.danilosantos.bookkeeper.auth.dto.TokenResponse;
import dev.danilosantos.bookkeeper.auth.entity.RefreshToken;
import dev.danilosantos.bookkeeper.auth.exception.InvalidCredentialsException;
import dev.danilosantos.bookkeeper.auth.exception.InvalidRefreshTokenException;
import dev.danilosantos.bookkeeper.auth.repository.RefreshTokenRepository;
import dev.danilosantos.bookkeeper.auth.service.AuthService;
import dev.danilosantos.bookkeeper.user.entity.User;
import dev.danilosantos.bookkeeper.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtEncoder jwtEncoder;

    private AuthService authService() {
        return new AuthService(userRepository, refreshTokenRepository, passwordEncoder, jwtEncoder,
                Duration.ofMinutes(15), Duration.ofDays(7));
    }

    private Jwt fakeJwt(String tokenValue) {
        Instant now = Instant.now();
        return new Jwt(tokenValue, now, now.plusSeconds(900), Map.of("alg", "RS256"), Map.of("sub", "test"));
    }

    private User activeUser(String email, String hashedPassword) {
        User user = new User();
        user.setId(1);
        user.setName("Danilo Santos");
        user.setEmail(email);
        user.setPassword(hashedPassword);
        user.setActive(true);
        return user;
    }

    @Test
    void loginSucceedsWithValidCredentials() {
        AuthService authService = authService();
        User user = activeUser("danilo@example.com", "hashed-password");

        when(userRepository.findByEmail("danilo@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("plain-password", "hashed-password")).thenReturn(true);
        when(jwtEncoder.encode(any(JwtEncoderParameters.class))).thenReturn(fakeJwt("access-token-value"));

        TokenResponse response = authService.login(new LoginRequest("danilo@example.com", "plain-password"));

        assertThat(response.accessToken()).isEqualTo("access-token-value");
        assertThat(response.refreshToken()).isNotBlank();
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresIn()).isEqualTo(Duration.ofMinutes(15).toSeconds());

        verify(refreshTokenRepository).save(any(RefreshToken.class));
    }

    @Test
    void loginFailsWithWrongPassword() {
        AuthService authService = authService();
        User user = activeUser("danilo@example.com", "hashed-password");

        when(userRepository.findByEmail("danilo@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong-password", "hashed-password")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(new LoginRequest("danilo@example.com", "wrong-password")))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void loginFailsWhenUserNotFound() {
        AuthService authService = authService();
        when(userRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest("missing@example.com", "any-password")))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void loginFailsWhenUserIsInactive() {
        AuthService authService = authService();
        User user = activeUser("danilo@example.com", "hashed-password");
        user.setActive(false);
        when(userRepository.findByEmail("danilo@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.login(new LoginRequest("danilo@example.com", "plain-password")))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void loginFailsWhenUserHasNoLocalPassword() {
        AuthService authService = authService();
        User user = activeUser("danilo@example.com", null);
        when(userRepository.findByEmail("danilo@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.login(new LoginRequest("danilo@example.com", "plain-password")))
                .isInstanceOf(InvalidCredentialsException.class);
        verify(passwordEncoder, never()).matches(anyString(), anyString());
    }

    @Test
    void refreshRotatesTokenAndIssuesNewAccessToken() {
        AuthService authService = authService();
        RefreshToken existingToken = new RefreshToken();
        existingToken.setUserId(1);
        existingToken.setExpiresAt(Instant.now().plusSeconds(3600));
        existingToken.setRevoked(false);

        User user = activeUser("danilo@example.com", "hashed-password");

        when(refreshTokenRepository.findByTokenHash(anyString())).thenReturn(Optional.of(existingToken));
        when(userRepository.findByIdAndActiveTrue(1)).thenReturn(Optional.of(user));
        when(jwtEncoder.encode(any(JwtEncoderParameters.class))).thenReturn(fakeJwt("new-access-token"));

        TokenResponse response = authService.refresh(new RefreshRequest("some-refresh-token"));

        assertThat(response.accessToken()).isEqualTo("new-access-token");
        assertThat(response.refreshToken()).isNotBlank();
        assertThat(existingToken.isRevoked()).isTrue();

        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository, times(2)).save(captor.capture());
    }

    @Test
    void refreshFailsWhenTokenNotFound() {
        AuthService authService = authService();
        when(refreshTokenRepository.findByTokenHash(anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.refresh(new RefreshRequest("unknown-token")))
                .isInstanceOf(InvalidRefreshTokenException.class);
    }

    @Test
    void refreshFailsWhenTokenIsRevoked() {
        AuthService authService = authService();
        RefreshToken revokedToken = new RefreshToken();
        revokedToken.setUserId(1);
        revokedToken.setExpiresAt(Instant.now().plusSeconds(3600));
        revokedToken.setRevoked(true);

        when(refreshTokenRepository.findByTokenHash(anyString())).thenReturn(Optional.of(revokedToken));

        assertThatThrownBy(() -> authService.refresh(new RefreshRequest("revoked-token")))
                .isInstanceOf(InvalidRefreshTokenException.class);
    }

    @Test
    void refreshFailsWhenTokenIsExpired() {
        AuthService authService = authService();
        RefreshToken expiredToken = new RefreshToken();
        expiredToken.setUserId(1);
        expiredToken.setExpiresAt(Instant.now().minusSeconds(1));
        expiredToken.setRevoked(false);

        when(refreshTokenRepository.findByTokenHash(anyString())).thenReturn(Optional.of(expiredToken));

        assertThatThrownBy(() -> authService.refresh(new RefreshRequest("expired-token")))
                .isInstanceOf(InvalidRefreshTokenException.class);
    }

    @Test
    void refreshFailsWhenUserIsNoLongerActive() {
        AuthService authService = authService();
        RefreshToken existingToken = new RefreshToken();
        existingToken.setUserId(1);
        existingToken.setExpiresAt(Instant.now().plusSeconds(3600));
        existingToken.setRevoked(false);

        when(refreshTokenRepository.findByTokenHash(anyString())).thenReturn(Optional.of(existingToken));
        when(userRepository.findByIdAndActiveTrue(1)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.refresh(new RefreshRequest("some-refresh-token")))
                .isInstanceOf(InvalidRefreshTokenException.class);
    }

    @Test
    void logoutRevokesMatchingToken() {
        AuthService authService = authService();
        RefreshToken existingToken = new RefreshToken();
        existingToken.setUserId(1);
        existingToken.setExpiresAt(Instant.now().plusSeconds(3600));
        existingToken.setRevoked(false);

        when(refreshTokenRepository.findByTokenHash(anyString())).thenReturn(Optional.of(existingToken));

        authService.logout(new LogoutRequest("some-refresh-token"));

        assertThat(existingToken.isRevoked()).isTrue();
        verify(refreshTokenRepository).save(existingToken);
    }

    @Test
    void logoutIsNoOpWhenTokenIsUnknown() {
        AuthService authService = authService();
        when(refreshTokenRepository.findByTokenHash(anyString())).thenReturn(Optional.empty());

        authService.logout(new LogoutRequest("unknown-token"));

        verify(refreshTokenRepository, never()).save(any());
    }
}
