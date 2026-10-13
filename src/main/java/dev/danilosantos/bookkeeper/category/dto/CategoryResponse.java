package dev.danilosantos.bookkeeper.category.dto;

import dev.danilosantos.bookkeeper.category.entity.Category;

public record CategoryResponse(Long id, String name) {

    public static CategoryResponse from(Category category) {
        return new CategoryResponse(category.getId(), category.getName());
    }
}
