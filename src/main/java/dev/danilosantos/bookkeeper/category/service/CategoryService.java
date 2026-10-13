package dev.danilosantos.bookkeeper.category.service;

import dev.danilosantos.bookkeeper.category.dto.CategoryRequest;
import dev.danilosantos.bookkeeper.category.dto.CategoryResponse;
import dev.danilosantos.bookkeeper.category.entity.Category;
import dev.danilosantos.bookkeeper.category.exception.CategoryNameAlreadyInUseException;
import dev.danilosantos.bookkeeper.category.exception.CategoryNotFoundException;
import dev.danilosantos.bookkeeper.category.exception.InvalidCategoryNameException;
import dev.danilosantos.bookkeeper.category.repository.CategoryRepository;
import dev.danilosantos.bookkeeper.expense.repository.ExpenseRepository;
import dev.danilosantos.bookkeeper.income.repository.IncomeRepository;
import dev.danilosantos.bookkeeper.user.entity.User;
import dev.danilosantos.bookkeeper.user.exception.UserNotFoundException;
import dev.danilosantos.bookkeeper.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CategoryService {

    private final CategoryRepository categoryRepository;
    private final ExpenseRepository expenseRepository;
    private final IncomeRepository incomeRepository;
    private final UserRepository userRepository;

    public CategoryService(CategoryRepository categoryRepository, ExpenseRepository expenseRepository,
                           IncomeRepository incomeRepository, UserRepository userRepository) {
        this.categoryRepository = categoryRepository;
        this.expenseRepository = expenseRepository;
        this.incomeRepository = incomeRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public CategoryResponse create(String email, CategoryRequest request) {
        String name = normalizeName(request.name());
        Integer userId = findActiveUserIdOrThrow(email);
        if (categoryRepository.existsByUserIdAndNameAndActiveTrue(userId, name)) {
            throw new CategoryNameAlreadyInUseException(name);
        }

        Category category = new Category();
        category.setUserId(userId);
        category.setName(name);

        return CategoryResponse.from(categoryRepository.save(category));
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> findAll(String email) {
        return categoryRepository.findAllByUserIdAndActiveTrueOrderByNameAsc(findActiveUserIdOrThrow(email)).stream()
                .map(CategoryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public CategoryResponse findById(String email, Long id) {
        return CategoryResponse.from(findOwnedCategoryOrThrow(findActiveUserIdOrThrow(email), id));
    }

    @Transactional
    public CategoryResponse update(String email, Long id, CategoryRequest request) {
        String name = normalizeName(request.name());
        Integer userId = findActiveUserIdOrThrow(email);
        Category category = findOwnedCategoryOrThrow(userId, id);

        if (!category.getName().equals(name) && categoryRepository.existsByUserIdAndNameAndActiveTrue(userId, name)) {
            throw new CategoryNameAlreadyInUseException(name);
        }
        category.setName(name);

        return CategoryResponse.from(categoryRepository.save(category));
    }

    @Transactional
    public void delete(String email, Long id) {
        Category category = findOwnedCategoryOrThrow(findActiveUserIdOrThrow(email), id);
        category.setActive(false);
        categoryRepository.save(category);
        expenseRepository.clearCategory(id);
        incomeRepository.clearCategory(id);
    }

    private String normalizeName(String name) {
        if (name == null || name.isBlank()) {
            throw new InvalidCategoryNameException();
        }
        return name.strip();
    }

    private Category findOwnedCategoryOrThrow(Integer userId, Long id) {
        return categoryRepository.findByIdAndUserIdAndActiveTrue(id, userId)
                .orElseThrow(() -> new CategoryNotFoundException(id));
    }

    private Integer findActiveUserIdOrThrow(String email) {
        return userRepository.findByEmail(email)
                .filter(User::isActive)
                .map(User::getId)
                .orElseThrow(() -> new UserNotFoundException(email));
    }
}
