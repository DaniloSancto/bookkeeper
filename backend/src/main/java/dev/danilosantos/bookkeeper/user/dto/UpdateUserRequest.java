package dev.danilosantos.bookkeeper.user.dto;

public record UpdateUserRequest(String name, String email, String password) {
}
