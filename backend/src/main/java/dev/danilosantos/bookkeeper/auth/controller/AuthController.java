package dev.danilosantos.bookkeeper.auth.controller;

import dev.danilosantos.bookkeeper.auth.dto.LoginRequest;
import dev.danilosantos.bookkeeper.auth.dto.LogoutRequest;
import dev.danilosantos.bookkeeper.auth.dto.RefreshRequest;
import dev.danilosantos.bookkeeper.auth.dto.TokenResponse;
import dev.danilosantos.bookkeeper.auth.service.AuthService;
import dev.danilosantos.bookkeeper.auth.service.LoginAttempts;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService authService;
    private final LoginAttempts loginAttempts;

    public AuthController(AuthService authService, LoginAttempts loginAttempts) {
        this.authService = authService;
        this.loginAttempts = loginAttempts;
    }

    @PostMapping("/login")
    public TokenResponse login(@RequestBody LoginRequest request, HttpServletRequest http) {
        loginAttempts.register(http.getRemoteAddr());
        TokenResponse tokens = authService.login(request);
        loginAttempts.clear(http.getRemoteAddr());
        return tokens;
    }

    @PostMapping("/refresh")
    public TokenResponse refresh(@RequestBody RefreshRequest request) {
        return authService.refresh(request);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestBody LogoutRequest request) {
        authService.logout(request);
        return ResponseEntity.noContent().build();
    }
}
