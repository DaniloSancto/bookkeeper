package dev.danilosantos.bookkeeper.expense;

import dev.danilosantos.bookkeeper.category.entity.Category;
import dev.danilosantos.bookkeeper.category.repository.CategoryRepository;
import dev.danilosantos.bookkeeper.expense.entity.Expense;
import dev.danilosantos.bookkeeper.expense.entity.PaymentType;
import dev.danilosantos.bookkeeper.expense.repository.ExpenseRepository;
import dev.danilosantos.bookkeeper.user.entity.User;
import dev.danilosantos.bookkeeper.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ExpenseRepositoryTest {

    @Autowired
    private ExpenseRepository expenseRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private UserRepository userRepository;

    private User persistUser(String email) {
        User user = new User();
        user.setName("Expense Owner");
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

    private Expense expenseFor(User owner) {
        Expense expense = new Expense();
        expense.setUserId(owner.getId());
        return expense;
    }

    @Test
    void persistsCompleteExpense() {
        User owner = persistUser("complete@example.com");
        Category category = persistCategory(owner, "Mercado");
        Expense expense = expenseFor(owner);
        expense.setAmount(new BigDecimal("150.75"));
        expense.setPaymentType(PaymentType.PIX);
        expense.setFees(new BigDecimal("2.50"));
        expense.setLocation("Supermercado Central");
        expense.setDescription("Compras do mês");
        expense.setPaidAt(LocalDateTime.of(2026, 10, 12, 14, 35, 20));
        expense.setCategoryId(category.getId());

        Expense saved = expenseRepository.save(expense);
        expenseRepository.flush();

        Expense found = expenseRepository.findByIdAndUserIdAndActiveTrue(saved.getId(), owner.getId()).orElseThrow();
        assertThat(found.getAmount()).isEqualByComparingTo("150.75");
        assertThat(found.getPaymentType()).isEqualTo(PaymentType.PIX);
        assertThat(found.getFees()).isEqualByComparingTo("2.50");
        assertThat(found.getLocation()).isEqualTo("Supermercado Central");
        assertThat(found.getDescription()).isEqualTo("Compras do mês");
        assertThat(found.getPaidAt()).isEqualTo(LocalDateTime.of(2026, 10, 12, 14, 35, 20));
        assertThat(found.getCategoryId()).isEqualTo(category.getId());
    }

    @Test
    void allowsIncompleteExpenseWithAllFieldsNull() {
        User owner = persistUser("incomplete@example.com");

        Expense saved = expenseRepository.save(expenseFor(owner));
        expenseRepository.flush();

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getAmount()).isNull();
        assertThat(saved.getPaymentType()).isNull();
        assertThat(saved.getFees()).isNull();
        assertThat(saved.getLocation()).isNull();
        assertThat(saved.getDescription()).isNull();
        assertThat(saved.getPaidAt()).isNull();
        assertThat(saved.getCategoryId()).isNull();
        assertThat(saved.isActive()).isTrue();
    }

    @Test
    void doesNotFindExpenseOwnedByAnotherUser() {
        User owner = persistUser("owner@example.com");
        User intruder = persistUser("intruder@example.com");
        Expense saved = expenseRepository.save(expenseFor(owner));

        assertThat(expenseRepository.findByIdAndUserIdAndActiveTrue(saved.getId(), intruder.getId())).isEmpty();
    }

    @Test
    void listsOnlyActiveExpensesOfTheOwner() {
        User owner = persistUser("lister@example.com");
        User other = persistUser("other-lister@example.com");
        Expense first = expenseRepository.save(expenseFor(owner));
        Expense second = expenseRepository.save(expenseFor(owner));
        Expense deleted = expenseFor(owner);
        deleted.setActive(false);
        expenseRepository.save(deleted);
        expenseRepository.save(expenseFor(other));

        List<Expense> found = expenseRepository.findAllByUserIdAndActiveTrueOrderByIdAsc(owner.getId());

        assertThat(found).extracting(Expense::getId).containsExactly(first.getId(), second.getId());
    }

    @Test
    void listsOnlyOwnersActiveExpensesPaidWithinThePeriodOrderedByPaidAt() {
        User owner = persistUser("period-lister@example.com");
        User other = persistUser("other-period-lister@example.com");
        Expense lastSecond = expenseFor(owner);
        lastSecond.setPaidAt(LocalDateTime.of(2026, 10, 31, 23, 59, 59));
        Expense firstSecond = expenseFor(owner);
        firstSecond.setPaidAt(LocalDateTime.of(2026, 10, 1, 0, 0));
        Expense before = expenseFor(owner);
        before.setPaidAt(LocalDateTime.of(2026, 9, 30, 23, 59, 59));
        Expense after = expenseFor(owner);
        after.setPaidAt(LocalDateTime.of(2026, 11, 1, 0, 0));
        Expense deleted = expenseFor(owner);
        deleted.setPaidAt(LocalDateTime.of(2026, 10, 10, 12, 0));
        deleted.setActive(false);
        Expense otherUsers = expenseFor(other);
        otherUsers.setPaidAt(LocalDateTime.of(2026, 10, 10, 12, 0));
        expenseRepository.saveAll(List.of(lastSecond, firstSecond, before, after, deleted, otherUsers,
                expenseFor(owner)));

        List<Expense> found = expenseRepository
                .findAllByUserIdAndActiveTrueAndPaidAtGreaterThanEqualAndPaidAtLessThanOrderByPaidAtAscIdAsc(
                        owner.getId(), LocalDateTime.of(2026, 10, 1, 0, 0), LocalDateTime.of(2026, 11, 1, 0, 0));

        assertThat(found).extracting(Expense::getId).containsExactly(firstSecond.getId(), lastSecond.getId());
    }

    @Test
    void softDeletedExpenseRowStillExistsButIsExcludedFromActiveQueries() {
        User owner = persistUser("soft-delete-expense@example.com");
        Expense saved = expenseRepository.save(expenseFor(owner));

        saved.setActive(false);
        expenseRepository.save(saved);

        assertThat(expenseRepository.findById(saved.getId())).isPresent();
        assertThat(expenseRepository.findByIdAndUserIdAndActiveTrue(saved.getId(), owner.getId())).isEmpty();
    }

    @Test
    void clearsCategoryFromAllExpensesThatReferenceIt() {
        User owner = persistUser("clear-category@example.com");
        Category removed = persistCategory(owner, "Removida");
        Category kept = persistCategory(owner, "Mantida");
        Expense withRemoved = expenseFor(owner);
        withRemoved.setCategoryId(removed.getId());
        Expense withKept = expenseFor(owner);
        withKept.setCategoryId(kept.getId());
        expenseRepository.saveAndFlush(withRemoved);
        expenseRepository.saveAndFlush(withKept);

        int updated = expenseRepository.clearCategory(removed.getId());

        assertThat(updated).isEqualTo(1);
        assertThat(expenseRepository.findById(withRemoved.getId()).orElseThrow().getCategoryId()).isNull();
        assertThat(expenseRepository.findById(withKept.getId()).orElseThrow().getCategoryId()).isEqualTo(kept.getId());
    }
}
