package dev.danilosantos.bookkeeper.category.exception;

public class InvalidCategoryNameException extends RuntimeException {

    public InvalidCategoryNameException() {
        super("Category name must not be blank");
    }
}
