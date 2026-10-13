package dev.danilosantos.bookkeeper.loan;

import dev.danilosantos.bookkeeper.expense.entity.Expense;
import dev.danilosantos.bookkeeper.expense.repository.ExpenseRepository;
import dev.danilosantos.bookkeeper.income.entity.Income;
import dev.danilosantos.bookkeeper.income.repository.IncomeRepository;
import dev.danilosantos.bookkeeper.loan.entity.Loan;
import dev.danilosantos.bookkeeper.loan.entity.LoanInstallment;
import dev.danilosantos.bookkeeper.loan.repository.LoanInstallmentRepository;
import dev.danilosantos.bookkeeper.loan.repository.LoanRepository;
import dev.danilosantos.bookkeeper.user.entity.User;
import dev.danilosantos.bookkeeper.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class LoanRepositoryTest {

    @Autowired
    private LoanRepository loanRepository;

    @Autowired
    private LoanInstallmentRepository installmentRepository;

    @Autowired
    private IncomeRepository incomeRepository;

    @Autowired
    private ExpenseRepository expenseRepository;

    @Autowired
    private UserRepository userRepository;

    private User persistUser(String email) {
        User user = new User();
        user.setName("Loan Owner");
        user.setEmail(email);
        user.setPassword("hashed-password");
        return userRepository.save(user);
    }

    private Loan persistLoan(User owner) {
        Loan loan = new Loan();
        loan.setUserId(owner.getId());
        loan.setLender("Banco X");
        loan.setPrincipal(new BigDecimal("5000.00"));
        loan.setMonthlyRate(new BigDecimal("10.0000"));
        loan.setInstallmentsCount(10);
        loan.setContractedOn(LocalDate.of(2026, 10, 1));
        return loanRepository.save(loan);
    }

    private LoanInstallment installment(Loan loan, int number, String amount) {
        LoanInstallment installment = new LoanInstallment();
        installment.setLoanId(loan.getId());
        installment.setNumber(number);
        installment.setDueOn(loan.getContractedOn().plusMonths(number));
        installment.setScheduledAmount(new BigDecimal(amount));
        return installment;
    }

    @Test
    void persistsLoanWithItsInstallmentsInOrder() {
        User owner = persistUser("loan-repo-persist@example.com");
        Loan loan = persistLoan(owner);
        installmentRepository.save(installment(loan, 2, "813.73"));
        installmentRepository.save(installment(loan, 1, "813.73"));
        installmentRepository.flush();

        Loan found = loanRepository.findByIdAndUserIdAndActiveTrue(loan.getId(), owner.getId()).orElseThrow();
        assertThat(found.getLender()).isEqualTo("Banco X");
        assertThat(found.getPrincipal()).isEqualByComparingTo("5000.00");
        assertThat(found.getMonthlyRate()).isEqualByComparingTo("10");
        assertThat(found.getInstallmentsCount()).isEqualTo(10);
        assertThat(found.getContractedOn()).isEqualTo(LocalDate.of(2026, 10, 1));

        List<LoanInstallment> installments = installmentRepository.findAllByLoanIdOrderByNumberAsc(loan.getId());
        assertThat(installments).extracting(LoanInstallment::getNumber).containsExactly(1, 2);
        assertThat(installments.getFirst().getDueOn()).isEqualTo(LocalDate.of(2026, 11, 1));
    }

    @Test
    void persistsPaymentOfAnInstallmentLinkedToItsExpense() {
        User owner = persistUser("loan-repo-payment@example.com");
        Loan loan = persistLoan(owner);
        Expense expense = new Expense();
        expense.setUserId(owner.getId());
        expense = expenseRepository.save(expense);

        LoanInstallment installment = installment(loan, 10, "813.73");
        installment.setPaidAmount(new BigDecimal("345.10"));
        installment.setPaidAt(LocalDateTime.of(2026, 11, 1, 9, 15, 0));
        installment.setExpenseId(expense.getId());
        installmentRepository.saveAndFlush(installment);

        LoanInstallment found = installmentRepository.findByLoanIdAndNumber(loan.getId(), 10).orElseThrow();
        assertThat(installmentRepository.findByExpenseId(expense.getId())).get()
                .extracting(LoanInstallment::getId).isEqualTo(found.getId());
        assertThat(found.getPaidAmount()).isEqualByComparingTo("345.10");
        assertThat(found.getPaidAt()).isEqualTo(LocalDateTime.of(2026, 11, 1, 9, 15, 0));
        assertThat(found.getExpenseId()).isEqualTo(expense.getId());
        assertThat(found.isPaid()).isTrue();
    }

    @Test
    void rejectsDuplicateInstallmentNumberInTheSameLoan() {
        User owner = persistUser("loan-repo-duplicate@example.com");
        Loan loan = persistLoan(owner);
        installmentRepository.saveAndFlush(installment(loan, 1, "100.00"));

        assertThatThrownBy(() -> installmentRepository.saveAndFlush(installment(loan, 1, "100.00")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void doesNotFindLoanOwnedByAnotherUserOrDeleted() {
        User owner = persistUser("loan-repo-owner@example.com");
        User intruder = persistUser("loan-repo-intruder@example.com");
        Loan loan = persistLoan(owner);
        Loan deleted = persistLoan(owner);
        deleted.setActive(false);
        loanRepository.save(deleted);

        assertThat(loanRepository.findByIdAndUserIdAndActiveTrue(loan.getId(), intruder.getId())).isEmpty();
        assertThat(loanRepository.findByIdAndUserIdAndActiveTrue(deleted.getId(), owner.getId())).isEmpty();
        assertThat(loanRepository.findAllByUserIdAndActiveTrueOrderByIdAsc(owner.getId()))
                .extracting(Loan::getId).containsExactly(loan.getId());
    }

    @Test
    void incomeCanBeLinkedToTheLoanThatOriginatedIt() {
        User owner = persistUser("loan-repo-income@example.com");
        Loan loan = persistLoan(owner);
        Income income = new Income();
        income.setUserId(owner.getId());
        income.setAmount(loan.getPrincipal());
        income.setLoanId(loan.getId());
        incomeRepository.saveAndFlush(income);

        Income found = incomeRepository.findByLoanId(loan.getId()).orElseThrow();
        assertThat(found.getId()).isEqualTo(income.getId());
        assertThat(found.getLoanId()).isEqualTo(loan.getId());
    }
}
