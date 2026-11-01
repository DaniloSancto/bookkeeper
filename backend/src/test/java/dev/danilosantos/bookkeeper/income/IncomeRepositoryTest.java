package dev.danilosantos.bookkeeper.income;

import dev.danilosantos.bookkeeper.category.entity.Category;
import dev.danilosantos.bookkeeper.category.repository.CategoryRepository;
import dev.danilosantos.bookkeeper.income.entity.Income;
import dev.danilosantos.bookkeeper.income.repository.IncomeRepository;
import dev.danilosantos.bookkeeper.user.entity.User;
import dev.danilosantos.bookkeeper.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class IncomeRepositoryTest {

    @Autowired
    private IncomeRepository incomeRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private UserRepository userRepository;

    private User persistUser(String email) {
        User user = new User();
        user.setName("Income Owner");
        user.setEmail(email);
        user.setPassword("hashed-password");
        return userRepository.save(user);
    }

    private Category persistCategory(User owner, String name) {
        Category category = new Category();
        category.setUserId(owner.getId());
        category.setName(name);
        return categoryRepository.save(category);
    }

    private Income incomeFor(User owner) {
        Income income = new Income();
        income.setUserId(owner.getId());
        return income;
    }

    @Test
    void persistsCompleteIncome() {
        User owner = persistUser("income-repo-complete@example.com");
        Category category = persistCategory(owner, "Salário");
        Income income = incomeFor(owner);
        income.setAmount(new BigDecimal("5400.00"));
        income.setSource("Empresa X");
        income.setReceivedOn(LocalDate.of(2026, 10, 5));
        income.setCategoryId(category.getId());

        Income saved = incomeRepository.save(income);
        incomeRepository.flush();

        Income found = incomeRepository.findByIdAndUserIdAndActiveTrue(saved.getId(), owner.getId()).orElseThrow();
        assertThat(found.getAmount()).isEqualByComparingTo("5400.00");
        assertThat(found.getSource()).isEqualTo("Empresa X");
        assertThat(found.getReceivedOn()).isEqualTo(LocalDate.of(2026, 10, 5));
        assertThat(found.getCategoryId()).isEqualTo(category.getId());
    }

    @Test
    void allowsIncompleteIncomeWithAllFieldsNull() {
        User owner = persistUser("income-repo-incomplete@example.com");

        Income saved = incomeRepository.save(incomeFor(owner));
        incomeRepository.flush();

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getAmount()).isNull();
        assertThat(saved.getSource()).isNull();
        assertThat(saved.getReceivedOn()).isNull();
        assertThat(saved.getCategoryId()).isNull();
        assertThat(saved.isActive()).isTrue();
    }

    @Test
    void doesNotFindIncomeOwnedByAnotherUser() {
        User owner = persistUser("income-repo-owner@example.com");
        User intruder = persistUser("income-repo-intruder@example.com");
        Income saved = incomeRepository.save(incomeFor(owner));

        assertThat(incomeRepository.findByIdAndUserIdAndActiveTrue(saved.getId(), intruder.getId())).isEmpty();
    }

    @Test
    void listsOnlyActiveIncomesOfTheOwner() {
        User owner = persistUser("income-repo-lister@example.com");
        User other = persistUser("income-repo-other-lister@example.com");
        Income first = incomeRepository.save(incomeFor(owner));
        Income second = incomeRepository.save(incomeFor(owner));
        Income deleted = incomeFor(owner);
        deleted.setActive(false);
        incomeRepository.save(deleted);
        incomeRepository.save(incomeFor(other));

        List<Income> found = incomeRepository.findAllByUserIdAndActiveTrueOrderByIdAsc(owner.getId());

        assertThat(found).extracting(Income::getId).containsExactly(first.getId(), second.getId());
    }

    @Test
    void listsOnlyOwnersActiveIncomesReceivedWithinThePeriodOrderedByDate() {
        User owner = persistUser("income-repo-period@example.com");
        User other = persistUser("income-repo-other-period@example.com");
        Income last = incomeFor(owner);
        last.setReceivedOn(LocalDate.of(2026, 10, 31));
        Income first = incomeFor(owner);
        first.setReceivedOn(LocalDate.of(2026, 10, 1));
        Income before = incomeFor(owner);
        before.setReceivedOn(LocalDate.of(2026, 9, 30));
        Income after = incomeFor(owner);
        after.setReceivedOn(LocalDate.of(2026, 11, 1));
        Income deleted = incomeFor(owner);
        deleted.setReceivedOn(LocalDate.of(2026, 10, 10));
        deleted.setActive(false);
        Income otherUsers = incomeFor(other);
        otherUsers.setReceivedOn(LocalDate.of(2026, 10, 10));
        incomeRepository.saveAll(List.of(last, first, before, after, deleted, otherUsers, incomeFor(owner)));

        List<Income> found = incomeRepository.findAllByUserIdAndActiveTrueAndReceivedOnBetweenOrderByReceivedOnAscIdAsc(
                owner.getId(), LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31));

        assertThat(found).extracting(Income::getId).containsExactly(first.getId(), last.getId());
    }

    @Test
    void softDeletedIncomeRowStillExistsButIsExcludedFromActiveQueries() {
        User owner = persistUser("income-repo-soft-delete@example.com");
        Income saved = incomeRepository.save(incomeFor(owner));

        saved.setActive(false);
        incomeRepository.save(saved);

        assertThat(incomeRepository.findById(saved.getId())).isPresent();
        assertThat(incomeRepository.findByIdAndUserIdAndActiveTrue(saved.getId(), owner.getId())).isEmpty();
    }

    @Test
    void clearsCategoryFromAllIncomesThatReferenceIt() {
        User owner = persistUser("income-repo-clear-category@example.com");
        Category removed = persistCategory(owner, "Removida");
        Category kept = persistCategory(owner, "Mantida");
        Income withRemoved = incomeFor(owner);
        withRemoved.setCategoryId(removed.getId());
        Income withKept = incomeFor(owner);
        withKept.setCategoryId(kept.getId());
        incomeRepository.saveAndFlush(withRemoved);
        incomeRepository.saveAndFlush(withKept);

        int updated = incomeRepository.clearCategory(removed.getId());

        assertThat(updated).isEqualTo(1);
        assertThat(incomeRepository.findById(withRemoved.getId()).orElseThrow().getCategoryId()).isNull();
        assertThat(incomeRepository.findById(withKept.getId()).orElseThrow().getCategoryId()).isEqualTo(kept.getId());
    }
}
