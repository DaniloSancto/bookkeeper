package dev.danilosantos.bookkeeper.statement;

import dev.danilosantos.bookkeeper.category.entity.Category;
import dev.danilosantos.bookkeeper.category.repository.CategoryRepository;
import dev.danilosantos.bookkeeper.expense.entity.Expense;
import dev.danilosantos.bookkeeper.expense.repository.ExpenseRepository;
import dev.danilosantos.bookkeeper.income.entity.Income;
import dev.danilosantos.bookkeeper.income.repository.IncomeRepository;
import dev.danilosantos.bookkeeper.statement.entity.StatementImportedLine;
import dev.danilosantos.bookkeeper.statement.repository.CategorizedRecord;
import dev.danilosantos.bookkeeper.statement.repository.ManualRecord;
import dev.danilosantos.bookkeeper.statement.repository.StatementImportedLineRepository;
import dev.danilosantos.bookkeeper.user.entity.User;
import dev.danilosantos.bookkeeper.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class StatementImportedLineRepositoryTest {

    @Autowired
    private StatementImportedLineRepository repository;

    @Autowired
    private ExpenseRepository expenseRepository;

    @Autowired
    private IncomeRepository incomeRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private UserRepository userRepository;

    private User persistUser(String email) {
        User user = new User();
        user.setName("Statement Owner");
        user.setEmail(email);
        user.setPassword("hashed-password");
        return userRepository.save(user);
    }

    private Expense persistExpense(User owner, boolean active) {
        Expense expense = new Expense();
        expense.setUserId(owner.getId());
        expense.setAmount(new BigDecimal("10.00"));
        expense.setActive(active);
        return expenseRepository.save(expense);
    }

    private Income persistIncome(User owner) {
        Income income = new Income();
        income.setUserId(owner.getId());
        income.setAmount(new BigDecimal("10.00"));
        return incomeRepository.save(income);
    }

    private void record(User owner, String fingerprint, Long expenseId, Long incomeId) {
        StatementImportedLine line = new StatementImportedLine();
        line.setUserId(owner.getId());
        line.setFingerprint(fingerprint);
        line.setExpenseId(expenseId);
        line.setIncomeId(incomeId);
        line.setImportedAt(Instant.now());
        repository.save(line);
    }

    @Test
    void findsOnlyTheCallersFingerprintsWhoseRecordIsStillActive() {
        User owner = persistUser("statement-repo-owner@example.com");
        User other = persistUser("statement-repo-other@example.com");
        record(owner, "active-expense", persistExpense(owner, true).getId(), null);
        record(owner, "deleted-expense", persistExpense(owner, false).getId(), null);
        record(owner, "active-income", null, persistIncome(owner).getId());
        record(other, "other-user", persistExpense(other, true).getId(), null);
        record(owner, "not-asked", persistExpense(owner, true).getId(), null);

        List<String> found = repository.findImportedFingerprints(owner.getId(),
                List.of("active-expense", "deleted-expense", "active-income", "other-user", "unknown"));

        assertThat(found).containsExactlyInAnyOrder("active-expense", "active-income");
    }

    @Test
    void anImportAfterTheRecordWasDeletedCountsAgain() {
        User owner = persistUser("statement-repo-reimport@example.com");
        record(owner, "reimported", persistExpense(owner, false).getId(), null);
        record(owner, "reimported", persistExpense(owner, true).getId(), null);

        assertThat(repository.findImportedFingerprints(owner.getId(), List.of("reimported")))
                .containsExactly("reimported");
    }

    private Expense categorized(User owner, Long categoryId, String description, boolean active) {
        Expense expense = persistExpense(owner, active);
        expense.setCategoryId(categoryId);
        expense.setDescription(description);
        return expenseRepository.save(expense);
    }

    private Long persistCategory(User owner, String name) {
        Category category = new Category();
        category.setUserId(owner.getId());
        category.setName(name);
        return categoryRepository.save(category).getId();
    }

    @Test
    void categorizedHistoryIsTheCallersActiveRecordsOldestFirstWithTheirMerchantKey() {
        User owner = persistUser("statement-repo-history@example.com");
        User other = persistUser("statement-repo-history-other@example.com");
        Long food = persistCategory(owner, "Comida");
        Expense manual = categorized(owner, food, "Padaria", true);
        Expense imported = categorized(owner, food, "Cafezinho", true);
        StatementImportedLine line = new StatementImportedLine();
        line.setUserId(owner.getId());
        line.setFingerprint("history");
        line.setExpenseId(imported.getId());
        line.setMerchantKey("CAFE IMAGINARIO");
        line.setImportedAt(Instant.now());
        repository.save(line);
        categorized(owner, food, "Apagado", false);
        categorized(owner, null, "Sem categoria", true);
        categorized(other, persistCategory(other, "Alheia"), "Alheio", true);
        Income income = persistIncome(owner);
        income.setCategoryId(food);
        income.setSource("Reembolso");
        incomeRepository.save(income);

        assertThat(manual.getId()).isLessThan(imported.getId());
        assertThat(repository.findCategorizedExpenses(owner.getId())).containsExactly(
                new CategorizedRecord("Padaria", null, food),
                new CategorizedRecord("Cafezinho", "CAFE IMAGINARIO", food));
        assertThat(repository.findCategorizedIncomes(owner.getId()))
                .containsExactly(new CategorizedRecord("Reembolso", null, food));
    }

    @Test
    void manualRecordsAreTheCallersActiveOnesInThePeriodThatDidNotComeFromAStatement() {
        User owner = persistUser("statement-repo-manual@example.com");
        LocalDate day = LocalDate.of(2026, 9, 10);
        paidOn(persistExpense(owner, true), day.atTime(23, 30));
        paidOn(persistExpense(owner, false), day.atStartOfDay());
        paidOn(persistExpense(owner, true), day.plusDays(1).atStartOfDay());
        record(owner, "manual-imported", paidOn(persistExpense(owner, true), day.atStartOfDay()).getId(), null);
        paidOn(persistExpense(persistUser("statement-repo-manual-other@example.com"), true), day.atStartOfDay());
        receivedOn(persistIncome(owner), day);
        receivedOn(persistIncome(owner), day.plusDays(1));
        record(owner, "manual-imported-income", null, receivedOn(persistIncome(owner), day).getId());

        assertThat(repository.findManualExpenses(owner.getId(), day.atStartOfDay(), day.plusDays(1).atStartOfDay()))
                .containsExactly(new ManualRecord(new BigDecimal("10.00"), day));
        assertThat(repository.findManualIncomes(owner.getId(), day, day))
                .containsExactly(new ManualRecord(new BigDecimal("10.00"), day));
    }

    private Expense paidOn(Expense expense, LocalDateTime paidAt) {
        expense.setPaidAt(paidAt);
        return expenseRepository.save(expense);
    }

    private Income receivedOn(Income income, LocalDate date) {
        income.setReceivedOn(date);
        return incomeRepository.save(income);
    }
}
