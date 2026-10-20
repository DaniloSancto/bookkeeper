package dev.danilosantos.bookkeeper.category.controller;

import dev.danilosantos.bookkeeper.category.dto.CategoryRequest;
import dev.danilosantos.bookkeeper.category.dto.CategoryResponse;
import dev.danilosantos.bookkeeper.category.service.CategoryService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/categories")
public class CategoryController {

    private final CategoryService categoryService;

    public CategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @PostMapping
    public ResponseEntity<CategoryResponse> create(@AuthenticationPrincipal Jwt jwt,
                                                   @RequestBody CategoryRequest request) {
        CategoryResponse created = categoryService.create(jwt.getSubject(), request);
        return ResponseEntity.created(URI.create("/categories/" + created.id())).body(created);
    }

    @GetMapping
    public List<CategoryResponse> findAll(@AuthenticationPrincipal Jwt jwt) {
        return categoryService.findAll(jwt.getSubject());
    }

    @GetMapping("/{id}")
    public CategoryResponse findById(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return categoryService.findById(jwt.getSubject(), id);
    }

    @PutMapping("/{id}")
    public CategoryResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                                   @RequestBody CategoryRequest request) {
        return categoryService.update(jwt.getSubject(), id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        categoryService.delete(jwt.getSubject(), id);
        return ResponseEntity.noContent().build();
    }
}
