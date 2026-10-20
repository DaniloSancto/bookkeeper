package dev.danilosantos.bookkeeper.user.controller;

import dev.danilosantos.bookkeeper.user.dto.CreateUserRequest;
import dev.danilosantos.bookkeeper.user.dto.UpdateUserRequest;
import dev.danilosantos.bookkeeper.user.dto.UserResponse;
import dev.danilosantos.bookkeeper.user.service.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
@RequestMapping("/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping
    public ResponseEntity<UserResponse> create(@RequestBody CreateUserRequest request) {
        UserResponse created = userService.create(request);
        return ResponseEntity.created(URI.create("/users/me")).body(created);
    }

    @GetMapping("/me")
    public UserResponse findSelf(@AuthenticationPrincipal Jwt jwt) {
        return userService.findSelf(jwt.getSubject());
    }

    @PutMapping("/me")
    public UserResponse updateSelf(@AuthenticationPrincipal Jwt jwt, @RequestBody UpdateUserRequest request) {
        return userService.updateSelf(jwt.getSubject(), request);
    }

    @DeleteMapping("/me")
    public ResponseEntity<Void> deleteSelf(@AuthenticationPrincipal Jwt jwt) {
        userService.deleteSelf(jwt.getSubject());
        return ResponseEntity.noContent().build();
    }
}
