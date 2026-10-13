package dev.danilosantos.bookkeeper.category.exception;

public class CategoryNameAlreadyInUseException extends RuntimeException {

    public CategoryNameAlreadyInUseException(String name) {
        super("Category name already in use: " + name);
    }
}
