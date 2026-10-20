package dev.danilosantos.bookkeeper.category;

import dev.danilosantos.bookkeeper.category.entity.Category;
import dev.danilosantos.bookkeeper.category.repository.CategoryRepository;
import dev.danilosantos.bookkeeper.user.entity.User;
import dev.danilosantos.bookkeeper.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class CategoryRepositoryTest {

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private UserRepository userRepository;

    private User persistUser(String email) {
        User user = new User();
        user.setName("Category Owner");
        user.setEmail(email);
        user.setPassword("hashed-password");
        return userRepository.save(user);
    }

    private Category categoryFor(User owner, String name) {
        Category category = new Category();
        category.setUserId(owner.getId());
        category.setName(name);
        return category;
    }

    @Test
    void persistsAndFindsOwnCategory() {
        User owner = persistUser("category-owner@example.com");
        Category saved = categoryRepository.save(categoryFor(owner, "Mercado"));

        Category found = categoryRepository.findByIdAndUserIdAndActiveTrue(saved.getId(), owner.getId()).orElseThrow();

        assertThat(found.getName()).isEqualTo("Mercado");
        assertThat(found.isActive()).isTrue();
    }

    @Test
    void doesNotFindCategoryOwnedByAnotherUser() {
        User owner = persistUser("category-repo-victim@example.com");
        User intruder = persistUser("category-repo-intruder@example.com");
        Category saved = categoryRepository.save(categoryFor(owner, "Lazer"));

        assertThat(categoryRepository.findByIdAndUserIdAndActiveTrue(saved.getId(), intruder.getId())).isEmpty();
        assertThat(categoryRepository.existsByIdAndUserIdAndActiveTrue(saved.getId(), intruder.getId())).isFalse();
        assertThat(categoryRepository.existsByIdAndUserIdAndActiveTrue(saved.getId(), owner.getId())).isTrue();
    }

    @Test
    void listsOnlyActiveCategoriesOfTheOwnerSortedByName() {
        User owner = persistUser("category-lister@example.com");
        User other = persistUser("category-other@example.com");
        categoryRepository.save(categoryFor(owner, "Transporte"));
        categoryRepository.save(categoryFor(owner, "Alimentação"));
        Category deleted = categoryFor(owner, "Antiga");
        deleted.setActive(false);
        categoryRepository.save(deleted);
        categoryRepository.save(categoryFor(other, "Outra"));

        List<Category> found = categoryRepository.findAllByUserIdAndActiveTrueOrderByNameAsc(owner.getId());

        assertThat(found).extracting(Category::getName).containsExactly("Alimentação", "Transporte");
    }

    @Test
    void nameUniquenessIsCheckedPerOwnerAmongActiveCategories() {
        User owner = persistUser("category-unique@example.com");
        User other = persistUser("category-unique-other@example.com");
        categoryRepository.save(categoryFor(owner, "Casa"));
        Category deleted = categoryFor(owner, "Viagem");
        deleted.setActive(false);
        categoryRepository.save(deleted);

        assertThat(categoryRepository.existsByUserIdAndNameAndActiveTrue(owner.getId(), "Casa")).isTrue();
        assertThat(categoryRepository.existsByUserIdAndNameAndActiveTrue(owner.getId(), "Viagem")).isFalse();
        assertThat(categoryRepository.existsByUserIdAndNameAndActiveTrue(other.getId(), "Casa")).isFalse();
    }
}
