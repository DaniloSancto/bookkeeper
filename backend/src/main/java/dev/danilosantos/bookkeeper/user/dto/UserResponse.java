package dev.danilosantos.bookkeeper.user.dto;

import dev.danilosantos.bookkeeper.user.entity.User;

public record UserResponse(Integer id, String name, String email) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getName(), user.getEmail());
    }
}
