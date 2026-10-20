package dev.danilosantos.bookkeeper.category;

import dev.danilosantos.bookkeeper.category.dto.CategoryRequest;
import dev.danilosantos.bookkeeper.category.dto.CategoryResponse;
import dev.danilosantos.bookkeeper.category.entity.Category;
import dev.danilosantos.bookkeeper.category.exception.CategoryNameAlreadyInUseException;
import dev.danilosantos.bookkeeper.category.exception.CategoryNotFoundException;
import dev.danilosantos.bookkeeper.category.exception.InvalidCategoryNameException;
import dev.danilosantos.bookkeeper.category.repository.CategoryRepository;
import dev.danilosantos.bookkeeper.category.service.CategoryService;
import dev.danilosantos.bookkeeper.expense.repository.ExpenseRepository;
import dev.danilosantos.bookkeeper.income.repository.IncomeRepository;
import dev.danilosantos.bookkeeper.user.entity.User;
import dev.danilosantos.bookkeeper.user.exception.UserNotFoundException;
import dev.danilosantos.bookkeeper.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CategoryServiceTest {

    private static final String EMAIL = "danilo@example.com";
    private static final Integer USER_ID = 7;

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private ExpenseRepository expenseRepository;

    @Mock
    private IncomeRepository incomeRepository;

    @Mock
    private UserRepository userRepository;

    private CategoryService service() {
        return new CategoryService(categoryRepository, expenseRepository, incomeRepository, userRepository);
    }

    private void givenActiveUser() {
        User user = new User();
        user.setId(USER_ID);
        user.setEmail(EMAIL);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
    }

    private Category ownedCategory(Long id, String name) {
        Category category = new Category();
        category.setId(id);
        category.setUserId(USER_ID);
        category.setName(name);
        return category;
    }

    @Test
    void createsCategoryOwnedByCallerWithTrimmedName() {
        givenActiveUser();
        when(categoryRepository.existsByUserIdAndNameAndActiveTrue(USER_ID, "Mercado")).thenReturn(false);
        when(categoryRepository.save(any(Category.class))).thenAnswer(invocation -> {
            Category category = invocation.getArgument(0);
            category.setId(1L);
            return category;
        });

        CategoryResponse response = service().create(EMAIL, new CategoryRequest("  Mercado  "));

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.name()).isEqualTo("Mercado");
        ArgumentCaptor<Category> captor = ArgumentCaptor.forClass(Category.class);
        verify(categoryRepository).save(captor.capture());
        assertThat(captor.getValue().getUserId()).isEqualTo(USER_ID);
    }

    @Test
    void rejectsBlankOrMissingName() {
        assertThatThrownBy(() -> service().create(EMAIL, new CategoryRequest("   ")))
                .isInstanceOf(InvalidCategoryNameException.class);
        assertThatThrownBy(() -> service().create(EMAIL, new CategoryRequest(null)))
                .isInstanceOf(InvalidCategoryNameException.class);
        verify(categoryRepository, never()).save(any());
    }

    @Test
    void rejectsDuplicateNameForSameUser() {
        givenActiveUser();
        when(categoryRepository.existsByUserIdAndNameAndActiveTrue(USER_ID, "Mercado")).thenReturn(true);

        assertThatThrownBy(() -> service().create(EMAIL, new CategoryRequest("Mercado")))
                .isInstanceOf(CategoryNameAlreadyInUseException.class);
        verify(categoryRepository, never()).save(any());
    }

    @Test
    void rejectsOperationsWhenCallerIsInactiveOrMissing() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().findAll(EMAIL))
                .isInstanceOf(UserNotFoundException.class);
    }

    @Test
    void listsCallersCategories() {
        givenActiveUser();
        when(categoryRepository.findAllByUserIdAndActiveTrueOrderByNameAsc(USER_ID))
                .thenReturn(List.of(ownedCategory(2L, "Alimentação"), ownedCategory(1L, "Transporte")));

        List<CategoryResponse> responses = service().findAll(EMAIL);

        assertThat(responses).extracting(CategoryResponse::name).containsExactly("Alimentação", "Transporte");
    }

    @Test
    void findsOwnCategoryById() {
        givenActiveUser();
        when(categoryRepository.findByIdAndUserIdAndActiveTrue(3L, USER_ID))
                .thenReturn(Optional.of(ownedCategory(3L, "Casa")));

        assertThat(service().findById(EMAIL, 3L).name()).isEqualTo("Casa");
    }

    @Test
    void throwsWhenCategoryIsNotOwnedMissingOrDeleted() {
        givenActiveUser();
        when(categoryRepository.findByIdAndUserIdAndActiveTrue(99L, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().findById(EMAIL, 99L))
                .isInstanceOf(CategoryNotFoundException.class);
    }

    @Test
    void renamesOwnCategory() {
        givenActiveUser();
        Category existing = ownedCategory(4L, "Lazer");
        when(categoryRepository.findByIdAndUserIdAndActiveTrue(4L, USER_ID)).thenReturn(Optional.of(existing));
        when(categoryRepository.existsByUserIdAndNameAndActiveTrue(USER_ID, "Diversão")).thenReturn(false);
        when(categoryRepository.save(any(Category.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CategoryResponse response = service().update(EMAIL, 4L, new CategoryRequest("Diversão"));

        assertThat(response.name()).isEqualTo("Diversão");
    }

    @Test
    void keepingTheSameNameOnUpdateIsNotADuplicate() {
        givenActiveUser();
        Category existing = ownedCategory(4L, "Lazer");
        when(categoryRepository.findByIdAndUserIdAndActiveTrue(4L, USER_ID)).thenReturn(Optional.of(existing));
        when(categoryRepository.save(any(Category.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CategoryResponse response = service().update(EMAIL, 4L, new CategoryRequest("Lazer"));

        assertThat(response.name()).isEqualTo("Lazer");
        verify(categoryRepository, never()).existsByUserIdAndNameAndActiveTrue(any(), any());
    }

    @Test
    void rejectsRenameToNameOfAnotherOwnCategory() {
        givenActiveUser();
        when(categoryRepository.findByIdAndUserIdAndActiveTrue(4L, USER_ID))
                .thenReturn(Optional.of(ownedCategory(4L, "Lazer")));
        when(categoryRepository.existsByUserIdAndNameAndActiveTrue(USER_ID, "Casa")).thenReturn(true);

        assertThatThrownBy(() -> service().update(EMAIL, 4L, new CategoryRequest("Casa")))
                .isInstanceOf(CategoryNameAlreadyInUseException.class);
        verify(categoryRepository, never()).save(any());
    }

    @Test
    void softDeletesOwnCategoryAndUnlinksItFromExpensesAndIncomes() {
        givenActiveUser();
        when(categoryRepository.findByIdAndUserIdAndActiveTrue(5L, USER_ID))
                .thenReturn(Optional.of(ownedCategory(5L, "Antiga")));

        service().delete(EMAIL, 5L);

        ArgumentCaptor<Category> captor = ArgumentCaptor.forClass(Category.class);
        verify(categoryRepository).save(captor.capture());
        assertThat(captor.getValue().isActive()).isFalse();
        verify(expenseRepository).clearCategory(5L);
        verify(incomeRepository).clearCategory(5L);
    }

    @Test
    void throwsWhenDeletingCategoryNotOwned() {
        givenActiveUser();
        when(categoryRepository.findByIdAndUserIdAndActiveTrue(6L, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().delete(EMAIL, 6L))
                .isInstanceOf(CategoryNotFoundException.class);
        verify(categoryRepository, never()).save(any());
        verify(expenseRepository, never()).clearCategory(anyLong());
        verify(incomeRepository, never()).clearCategory(anyLong());
    }
}
