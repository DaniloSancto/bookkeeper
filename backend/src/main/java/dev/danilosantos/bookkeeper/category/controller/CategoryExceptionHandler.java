package dev.danilosantos.bookkeeper.category.controller;

import dev.danilosantos.bookkeeper.category.exception.CategoryNameAlreadyInUseException;
import dev.danilosantos.bookkeeper.category.exception.CategoryNotFoundException;
import dev.danilosantos.bookkeeper.category.exception.InvalidCategoryNameException;
import dev.danilosantos.bookkeeper.common.error.ApiProblem;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class CategoryExceptionHandler {

    @ExceptionHandler(CategoryNotFoundException.class)
    public ProblemDetail handleCategoryNotFound(CategoryNotFoundException ex) {
        return ApiProblem.of(HttpStatus.NOT_FOUND, "CATEGORY_NOT_FOUND", ex.getMessage());
    }

    @ExceptionHandler(CategoryNameAlreadyInUseException.class)
    public ProblemDetail handleCategoryNameAlreadyInUse(CategoryNameAlreadyInUseException ex) {
        return ApiProblem.of(HttpStatus.CONFLICT, "CATEGORY_NAME_IN_USE", ex.getMessage());
    }

    @ExceptionHandler(InvalidCategoryNameException.class)
    public ProblemDetail handleInvalidCategoryName(InvalidCategoryNameException ex) {
        return ApiProblem.of(HttpStatus.BAD_REQUEST, "INVALID_CATEGORY_NAME", ex.getMessage());
    }
}
