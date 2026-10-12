package dev.danilosantos.bookkeeper.user.dto;

public record CreateUserRequest(String name, String email, String password) {
}
