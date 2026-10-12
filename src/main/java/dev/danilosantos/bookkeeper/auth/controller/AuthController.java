package dev.danilosantos.bookkeeper.auth.controller;

import dev.danilosantos.bookkeeper.auth.dto.LoginRequest;
import dev.danilosantos.bookkeeper.auth.dto.LogoutRequest;
import dev.danilosantos.bookkeeper.auth.dto.RefreshRequest;
import dev.danilosantos.bookkeeper.auth.dto.TokenResponse;
import dev.danilosantos.bookkeeper.auth.service.AuthService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public TokenResponse login(@RequestBody LoginRequest request) {
        return authService.login(request);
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
