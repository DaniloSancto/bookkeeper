package dev.danilosantos.bookkeeper.category.controller;

import dev.danilosantos.bookkeeper.category.exception.CategoryNameAlreadyInUseException;
import dev.danilosantos.bookkeeper.category.exception.CategoryNotFoundException;
import dev.danilosantos.bookkeeper.category.exception.InvalidCategoryNameException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class CategoryExceptionHandler {

    @ExceptionHandler(CategoryNotFoundException.class)
    public ResponseEntity<String> handleCategoryNotFound(CategoryNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ex.getMessage());
    }

    @ExceptionHandler(CategoryNameAlreadyInUseException.class)
    public ResponseEntity<String> handleCategoryNameAlreadyInUse(CategoryNameAlreadyInUseException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ex.getMessage());
    }

    @ExceptionHandler(InvalidCategoryNameException.class)
    public ResponseEntity<String> handleInvalidCategoryName(InvalidCategoryNameException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ex.getMessage());
    }
}
