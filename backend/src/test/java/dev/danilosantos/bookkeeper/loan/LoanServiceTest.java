package dev.danilosantos.bookkeeper.loan;

import dev.danilosantos.bookkeeper.expense.entity.Expense;
import dev.danilosantos.bookkeeper.expense.entity.PaymentType;
import dev.danilosantos.bookkeeper.expense.repository.ExpenseRepository;
import dev.danilosantos.bookkeeper.income.entity.Income;
import dev.danilosantos.bookkeeper.income.repository.IncomeRepository;
import dev.danilosantos.bookkeeper.loan.dto.CreateLoanRequest;
import dev.danilosantos.bookkeeper.loan.dto.InstallmentRequest;
import dev.danilosantos.bookkeeper.loan.dto.LoanInstallmentResponse;
import dev.danilosantos.bookkeeper.loan.dto.LoanResponse;
import dev.danilosantos.bookkeeper.loan.dto.PayInstallmentRequest;
import dev.danilosantos.bookkeeper.loan.dto.UpdateInstallmentRequest;
import dev.danilosantos.bookkeeper.loan.entity.Loan;
import dev.danilosantos.bookkeeper.loan.entity.LoanInstallment;
import dev.danilosantos.bookkeeper.loan.exception.InstallmentAlreadyPaidException;
import dev.danilosantos.bookkeeper.loan.exception.InstallmentNotPaidException;
import dev.danilosantos.bookkeeper.loan.exception.InvalidInstallmentPaymentException;
import dev.danilosantos.bookkeeper.loan.exception.InvalidLoanException;
import dev.danilosantos.bookkeeper.loan.exception.LoanHasPaidInstallmentsException;
import dev.danilosantos.bookkeeper.loan.exception.LoanInstallmentNotFoundException;
import dev.danilosantos.bookkeeper.loan.exception.LoanNotFoundException;
import dev.danilosantos.bookkeeper.loan.repository.LoanInstallmentRepository;
import dev.danilosantos.bookkeeper.loan.repository.LoanRepository;
import dev.danilosantos.bookkeeper.loan.service.LoanService;
import dev.danilosantos.bookkeeper.user.entity.User;
import dev.danilosantos.bookkeeper.user.exception.UserNotFoundException;
import dev.danilosantos.bookkeeper.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LoanServiceTest {

    private static final String EMAIL = "danilo@example.com";
    private static final Integer USER_ID = 7;
    private static final Long LOAN_ID = 3L;
    private static final LocalDate CONTRACTED_ON = LocalDate.of(2026, 10, 1);
    private static final LocalDateTime PAID_AT = LocalDateTime.of(2026, 11, 1, 9, 15, 0);

    @Mock
    private LoanRepository loanRepository;

    @Mock
    private LoanInstallmentRepository installmentRepository;

    @Mock
    private IncomeRepository incomeRepository;

    @Mock
    private ExpenseRepository expenseRepository;

    @Mock
    private UserRepository userRepository;

    private LoanService service() {
        return new LoanService(loanRepository, installmentRepository, incomeRepository, expenseRepository,
                userRepository);
    }

    private void givenActiveUser() {
        User user = new User();
        user.setId(USER_ID);
        user.setEmail(EMAIL);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
    }

    private Loan ownedLoan() {
        Loan loan = new Loan();
        loan.setId(LOAN_ID);
        loan.setUserId(USER_ID);
        loan.setLender("Banco X");
        loan.setPrincipal(new BigDecimal("5000.00"));
        loan.setMonthlyRate(new BigDecimal("10"));
        loan.setInstallmentsCount(10);
        loan.setContractedOn(CONTRACTED_ON);
        return loan;
    }

    private void givenOwnedLoan() {
        when(loanRepository.findByIdAndUserIdAndActiveTrue(LOAN_ID, USER_ID)).thenReturn(Optional.of(ownedLoan()));
    }

    private LoanInstallment installment(int number, String scheduled) {
        LoanInstallment installment = new LoanInstallment();
        installment.setLoanId(LOAN_ID);
        installment.setNumber(number);
        installment.setDueOn(CONTRACTED_ON.plusMonths(number));
        installment.setScheduledAmount(new BigDecimal(scheduled));
        return installment;
    }

    private LoanInstallment paidInstallment(int number, String scheduled, String paid, Long expenseId) {
        LoanInstallment installment = installment(number, scheduled);
        installment.setPaidAmount(new BigDecimal(paid));
        installment.setPaidAt(PAID_AT);
        installment.setExpenseId(expenseId);
        return installment;
    }

    private void givenSavesAssignIds() {
        when(loanRepository.save(any(Loan.class))).thenAnswer(invocation -> {
            Loan loan = invocation.getArgument(0);
            loan.setId(LOAN_ID);
            return loan;
        });
        when(incomeRepository.save(any(Income.class))).thenAnswer(invocation -> {
            Income income = invocation.getArgument(0);
            income.setId(50L);
            return income;
        });
        when(installmentRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @SuppressWarnings("unchecked")
    private List<LoanInstallment> capturedInstallments() {
        ArgumentCaptor<List<LoanInstallment>> captor = ArgumentCaptor.forClass(List.class);
        verify(installmentRepository).saveAll(captor.capture());
        return captor.getValue();
    }

    @Test
    void createsLoanFromBankTableWithIncomeAndInstallments() {
        givenActiveUser();
        givenSavesAssignIds();

        LoanResponse response = service().create(EMAIL, new CreateLoanRequest("Banco X", new BigDecimal("1000.00"),
                new BigDecimal("5"), null, CONTRACTED_ON, List.of(
                new InstallmentRequest(LocalDate.of(2026, 11, 3), new BigDecimal("550.10")),
                new InstallmentRequest(LocalDate.of(2026, 12, 3), new BigDecimal("551.30")))));

        ArgumentCaptor<Loan> loanCaptor = ArgumentCaptor.forClass(Loan.class);
        verify(loanRepository).save(loanCaptor.capture());
        assertThat(loanCaptor.getValue().getUserId()).isEqualTo(USER_ID);
        assertThat(loanCaptor.getValue().getInstallmentsCount()).isEqualTo(2);

        ArgumentCaptor<Income> incomeCaptor = ArgumentCaptor.forClass(Income.class);
        verify(incomeRepository).save(incomeCaptor.capture());
        Income income = incomeCaptor.getValue();
        assertThat(income.getUserId()).isEqualTo(USER_ID);
        assertThat(income.getAmount()).isEqualByComparingTo("1000.00");
        assertThat(income.getSource()).isEqualTo("Banco X");
        assertThat(income.getReceivedOn()).isEqualTo(CONTRACTED_ON);
        assertThat(income.getLoanId()).isEqualTo(LOAN_ID);

        List<LoanInstallment> installments = capturedInstallments();
        assertThat(installments).extracting(LoanInstallment::getNumber).containsExactly(1, 2);
        assertThat(installments).extracting(LoanInstallment::getLoanId).containsOnly(LOAN_ID);
        assertThat(installments.get(1).getDueOn()).isEqualTo(LocalDate.of(2026, 12, 3));
        assertThat(installments.get(1).getScheduledAmount()).isEqualByComparingTo("551.30");

        assertThat(response.id()).isEqualTo(LOAN_ID);
        assertThat(response.incomeId()).isEqualTo(50L);
        assertThat(response.installmentsCount()).isEqualTo(2);
        assertThat(response.totalScheduled()).isEqualByComparingTo("1101.40");
        assertThat(response.remainingBalance()).isEqualByComparingTo("1101.40");
        assertThat(response.totalPaid()).isEqualByComparingTo("0");
        assertThat(response.interestSaved()).isEqualByComparingTo("0");
    }

    @Test
    void generatesPriceInstallmentsWhenBankTableIsOmitted() {
        givenActiveUser();
        givenSavesAssignIds();

        service().create(EMAIL, new CreateLoanRequest("Banco X", new BigDecimal("5000.00"), new BigDecimal("10"),
                10, CONTRACTED_ON, null));

        List<LoanInstallment> installments = capturedInstallments();
        assertThat(installments).hasSize(10);
        assertThat(installments).extracting(LoanInstallment::getScheduledAmount)
                .allSatisfy(amount -> assertThat(amount).isEqualByComparingTo("813.73"));
        assertThat(installments.getFirst().getDueOn()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(installments.getLast().getDueOn()).isEqualTo(LocalDate.of(2027, 8, 1));
    }

    @Test
    void rejectsInvalidLoans() {
        givenActiveUser();
        List<InstallmentRequest> table = List.of(new InstallmentRequest(CONTRACTED_ON.plusMonths(1), BigDecimal.TEN));

        List<CreateLoanRequest> invalid = List.of(
                new CreateLoanRequest("B", null, null, null, CONTRACTED_ON, table),
                new CreateLoanRequest("B", BigDecimal.ZERO, null, null, CONTRACTED_ON, table),
                new CreateLoanRequest("B", BigDecimal.TEN, null, null, null, table),
                new CreateLoanRequest("B", BigDecimal.TEN, new BigDecimal("-1"), null, CONTRACTED_ON, table),
                new CreateLoanRequest("B", BigDecimal.TEN, null, 2, CONTRACTED_ON, table),
                new CreateLoanRequest("B", BigDecimal.TEN, null, null, CONTRACTED_ON,
                        List.of(new InstallmentRequest(null, BigDecimal.TEN))),
                new CreateLoanRequest("B", BigDecimal.TEN, null, null, CONTRACTED_ON,
                        List.of(new InstallmentRequest(CONTRACTED_ON, BigDecimal.ZERO))),
                new CreateLoanRequest("B", BigDecimal.TEN, null, 10, CONTRACTED_ON, null),
                new CreateLoanRequest("B", BigDecimal.TEN, BigDecimal.ONE, null, CONTRACTED_ON, null),
                new CreateLoanRequest("B", BigDecimal.TEN, BigDecimal.ONE, 0, CONTRACTED_ON, null));

        for (CreateLoanRequest request : invalid) {
            assertThatThrownBy(() -> service().create(EMAIL, request))
                    .as(request.toString())
                    .isInstanceOf(InvalidLoanException.class);
        }
        verify(loanRepository, never()).save(any());
        verifyNoInteractions(incomeRepository);
    }

    @Test
    void rejectsOperationsWhenCallerIsInactiveOrMissing() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().findAll(EMAIL)).isInstanceOf(UserNotFoundException.class);
    }

    @Test
    void summarizesFromRecordedValuesOnly() {
        givenActiveUser();
        givenOwnedLoan();
        when(installmentRepository.findAllByLoanIdOrderByNumberAsc(LOAN_ID)).thenReturn(List.of(
                paidInstallment(1, "813.73", "813.73", 90L),
                installment(2, "813.73"),
                paidInstallment(10, "813.73", "345.10", 91L)));
        Income income = new Income();
        income.setId(50L);
        when(incomeRepository.findByLoanId(LOAN_ID)).thenReturn(Optional.of(income));

        LoanResponse response = service().findById(EMAIL, LOAN_ID);

        assertThat(response.incomeId()).isEqualTo(50L);
        assertThat(response.totalScheduled()).isEqualByComparingTo("2441.19");
        assertThat(response.totalPaid()).isEqualByComparingTo("1158.83");
        assertThat(response.interestSaved()).isEqualByComparingTo("468.63");
        assertThat(response.remainingBalance()).isEqualByComparingTo("813.73");
        List<LoanInstallmentResponse> installments = response.installments();
        assertThat(installments.get(0).interestSaved()).isEqualByComparingTo("0");
        assertThat(installments.get(1).interestSaved()).isNull();
        assertThat(installments.get(2).interestSaved()).isEqualByComparingTo("468.63");
    }

    @Test
    void listsOnlyCallersActiveLoans() {
        givenActiveUser();
        when(loanRepository.findAllByUserIdAndActiveTrueOrderByIdAsc(USER_ID)).thenReturn(List.of(ownedLoan()));

        assertThat(service().findAll(EMAIL)).extracting(LoanResponse::id).containsExactly(LOAN_ID);
    }

    @Test
    void throwsWhenLoanIsNotOwnedMissingOrDeleted() {
        givenActiveUser();
        when(loanRepository.findByIdAndUserIdAndActiveTrue(99L, USER_ID)).thenReturn(Optional.empty());
        PayInstallmentRequest payment = new PayInstallmentRequest(BigDecimal.TEN, PAID_AT, null);

        assertThatThrownBy(() -> service().findById(EMAIL, 99L)).isInstanceOf(LoanNotFoundException.class);
        assertThatThrownBy(() -> service().payInstallment(EMAIL, 99L, 1, payment))
                .isInstanceOf(LoanNotFoundException.class);
        assertThatThrownBy(() -> service().delete(EMAIL, 99L, true)).isInstanceOf(LoanNotFoundException.class);
        verifyNoInteractions(expenseRepository);
    }

    @Test
    void paysInstallmentEarlyAndRecordsItAsExpense() {
        givenActiveUser();
        givenOwnedLoan();
        LoanInstallment last = installment(10, "813.73");
        when(installmentRepository.findByLoanIdAndNumber(LOAN_ID, 10)).thenReturn(Optional.of(last));
        when(expenseRepository.save(any(Expense.class))).thenAnswer(invocation -> {
            Expense expense = invocation.getArgument(0);
            expense.setId(91L);
            return expense;
        });
        when(installmentRepository.save(any(LoanInstallment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        LoanInstallmentResponse response = service().payInstallment(EMAIL, LOAN_ID, 10,
                new PayInstallmentRequest(new BigDecimal("345.10"), PAID_AT, PaymentType.PIX));

        ArgumentCaptor<Expense> captor = ArgumentCaptor.forClass(Expense.class);
        verify(expenseRepository).save(captor.capture());
        Expense expense = captor.getValue();
        assertThat(expense.getUserId()).isEqualTo(USER_ID);
        assertThat(expense.getAmount()).isEqualByComparingTo("345.10");
        assertThat(expense.getPaidAt()).isEqualTo(PAID_AT);
        assertThat(expense.getPaymentType()).isEqualTo(PaymentType.PIX);
        assertThat(expense.getDescription()).isEqualTo("Parcela 10/10 do empréstimo - Banco X");

        assertThat(last.getPaidAmount()).isEqualByComparingTo("345.10");
        assertThat(last.getPaidAt()).isEqualTo(PAID_AT);
        assertThat(last.getExpenseId()).isEqualTo(91L);
        assertThat(response.number()).isEqualTo(10);
        assertThat(response.interestSaved()).isEqualByComparingTo("468.63");
        assertThat(response.expenseId()).isEqualTo(91L);
    }

    @Test
    void rejectsPayingAnAlreadyPaidInstallment() {
        givenActiveUser();
        givenOwnedLoan();
        when(installmentRepository.findByLoanIdAndNumber(LOAN_ID, 1))
                .thenReturn(Optional.of(paidInstallment(1, "813.73", "813.73", 90L)));

        assertThatThrownBy(() -> service().payInstallment(EMAIL, LOAN_ID, 1,
                new PayInstallmentRequest(BigDecimal.TEN, PAID_AT, null)))
                .isInstanceOf(InstallmentAlreadyPaidException.class);
        verifyNoInteractions(expenseRepository);
    }

    @Test
    void rejectsInvalidPayment() {
        givenActiveUser();

        for (PayInstallmentRequest request : List.of(
                new PayInstallmentRequest(null, PAID_AT, null),
                new PayInstallmentRequest(BigDecimal.ZERO, PAID_AT, null),
                new PayInstallmentRequest(BigDecimal.TEN, null, null))) {
            assertThatThrownBy(() -> service().payInstallment(EMAIL, LOAN_ID, 1, request))
                    .as(request.toString())
                    .isInstanceOf(InvalidInstallmentPaymentException.class);
        }
        verifyNoInteractions(expenseRepository);
    }

    @Test
    void throwsWhenInstallmentDoesNotExist() {
        givenActiveUser();
        givenOwnedLoan();
        when(installmentRepository.findByLoanIdAndNumber(LOAN_ID, 11)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().payInstallment(EMAIL, LOAN_ID, 11,
                new PayInstallmentRequest(BigDecimal.TEN, PAID_AT, null)))
                .isInstanceOf(LoanInstallmentNotFoundException.class);
    }

    @Test
    void undoingPaymentClearsInstallmentAndSoftDeletesItsExpense() {
        givenActiveUser();
        givenOwnedLoan();
        LoanInstallment paid = paidInstallment(10, "813.73", "345.10", 91L);
        when(installmentRepository.findByLoanIdAndNumber(LOAN_ID, 10)).thenReturn(Optional.of(paid));
        Expense expense = new Expense();
        expense.setId(91L);
        when(expenseRepository.findById(91L)).thenReturn(Optional.of(expense));

        service().undoPayment(EMAIL, LOAN_ID, 10);

        assertThat(paid.getPaidAmount()).isNull();
        assertThat(paid.getPaidAt()).isNull();
        assertThat(paid.getExpenseId()).isNull();
        verify(installmentRepository).save(paid);
        assertThat(expense.isActive()).isFalse();
        verify(expenseRepository).save(expense);
    }

    @Test
    void rejectsUndoingPaymentOfUnpaidInstallment() {
        givenActiveUser();
        givenOwnedLoan();
        when(installmentRepository.findByLoanIdAndNumber(LOAN_ID, 2)).thenReturn(Optional.of(installment(2, "1")));

        assertThatThrownBy(() -> service().undoPayment(EMAIL, LOAN_ID, 2))
                .isInstanceOf(InstallmentNotPaidException.class);
    }

    @Test
    void deletingLoanSoftDeletesItsIncomeAndInstallmentExpenses() {
        givenActiveUser();
        Loan loan = ownedLoan();
        when(loanRepository.findByIdAndUserIdAndActiveTrue(LOAN_ID, USER_ID)).thenReturn(Optional.of(loan));
        Income income = new Income();
        when(incomeRepository.findByLoanId(LOAN_ID)).thenReturn(Optional.of(income));
        when(installmentRepository.findAllByLoanIdOrderByNumberAsc(LOAN_ID)).thenReturn(List.of(
                paidInstallment(1, "813.73", "813.73", 90L), installment(2, "813.73")));
        Expense expense = new Expense();
        when(expenseRepository.findById(90L)).thenReturn(Optional.of(expense));

        service().delete(EMAIL, LOAN_ID, true);

        assertThat(loan.isActive()).isFalse();
        verify(loanRepository).save(loan);
        assertThat(income.isActive()).isFalse();
        verify(incomeRepository).save(income);
        assertThat(expense.isActive()).isFalse();
        verify(expenseRepository).save(expense);
    }

    @Test
    void deletingLoanWithPaidInstallmentsWithoutCascadeReportsThemAndChangesNothing() {
        givenActiveUser();
        givenOwnedLoan();
        when(installmentRepository.findAllByLoanIdOrderByNumberAsc(LOAN_ID)).thenReturn(List.of(
                paidInstallment(1, "813.73", "813.73", 90L), installment(2, "813.73"),
                paidInstallment(10, "813.73", "345.10", 91L)));

        assertThatThrownBy(() -> service().delete(EMAIL, LOAN_ID, false))
                .isInstanceOfSatisfying(LoanHasPaidInstallmentsException.class, ex -> {
                    assertThat(ex.getLoanId()).isEqualTo(LOAN_ID);
                    assertThat(ex.getPaidInstallments()).containsExactly(1, 10);
                });
        verify(loanRepository, never()).save(any());
        verifyNoInteractions(incomeRepository, expenseRepository);
    }

    @Test
    void deletingLoanWithoutPaidInstallmentsNeedsNoCascade() {
        givenActiveUser();
        Loan loan = ownedLoan();
        when(loanRepository.findByIdAndUserIdAndActiveTrue(LOAN_ID, USER_ID)).thenReturn(Optional.of(loan));
        when(installmentRepository.findAllByLoanIdOrderByNumberAsc(LOAN_ID)).thenReturn(List.of(installment(1, "1")));

        service().delete(EMAIL, LOAN_ID, false);

        assertThat(loan.isActive()).isFalse();
        verifyNoInteractions(expenseRepository);
    }

    @Test
    void editsTheScheduleOfAnInstallment() {
        givenActiveUser();
        givenOwnedLoan();
        LoanInstallment existing = installment(2, "813.73");
        when(installmentRepository.findByLoanIdAndNumber(LOAN_ID, 2)).thenReturn(Optional.of(existing));
        when(installmentRepository.save(any(LoanInstallment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UpdateInstallmentRequest request = new UpdateInstallmentRequest();
        request.setScheduledAmount(new BigDecimal("820.15"));
        request.setDueOn(LocalDate.of(2026, 12, 5));

        LoanInstallmentResponse response = service().updateInstallment(EMAIL, LOAN_ID, 2, request);

        assertThat(response.scheduledAmount()).isEqualByComparingTo("820.15");
        assertThat(response.dueOn()).isEqualTo(LocalDate.of(2026, 12, 5));
        assertThat(response.paidAt()).isNull();
        verifyNoInteractions(expenseRepository);
    }

    @Test
    void editingThePaymentOfAPaidInstallmentKeepsItsExpenseInSync() {
        givenActiveUser();
        givenOwnedLoan();
        LoanInstallment paid = paidInstallment(10, "813.73", "345.10", 91L);
        when(installmentRepository.findByLoanIdAndNumber(LOAN_ID, 10)).thenReturn(Optional.of(paid));
        when(installmentRepository.save(any(LoanInstallment.class))).thenAnswer(invocation -> invocation.getArgument(0));
        Expense expense = new Expense();
        expense.setId(91L);
        when(expenseRepository.findById(91L)).thenReturn(Optional.of(expense));

        UpdateInstallmentRequest request = new UpdateInstallmentRequest();
        request.setPaidAmount(new BigDecimal("351.47"));
        request.setPaidAt(LocalDateTime.of(2026, 11, 2, 10, 0, 0));

        LoanInstallmentResponse response = service().updateInstallment(EMAIL, LOAN_ID, 10, request);

        assertThat(response.paidAmount()).isEqualByComparingTo("351.47");
        assertThat(response.interestSaved()).isEqualByComparingTo("462.26");
        assertThat(response.scheduledAmount()).isEqualByComparingTo("813.73");
        assertThat(expense.getAmount()).isEqualByComparingTo("351.47");
        assertThat(expense.getPaidAt()).isEqualTo(LocalDateTime.of(2026, 11, 2, 10, 0, 0));
        verify(expenseRepository).save(expense);
    }

    @Test
    void rejectsEditingThePaymentOfAnUnpaidInstallment() {
        givenActiveUser();
        givenOwnedLoan();
        when(installmentRepository.findByLoanIdAndNumber(LOAN_ID, 2)).thenReturn(Optional.of(installment(2, "1")));

        UpdateInstallmentRequest request = new UpdateInstallmentRequest();
        request.setPaidAmount(BigDecimal.TEN);

        assertThatThrownBy(() -> service().updateInstallment(EMAIL, LOAN_ID, 2, request))
                .isInstanceOf(InstallmentNotPaidException.class);
        verify(installmentRepository, never()).save(any());
    }

    @Test
    void rejectsInvalidInstallmentEdits() {
        givenActiveUser();
        UpdateInstallmentRequest nullDueOn = new UpdateInstallmentRequest();
        nullDueOn.setDueOn(null);
        UpdateInstallmentRequest zeroScheduled = new UpdateInstallmentRequest();
        zeroScheduled.setScheduledAmount(BigDecimal.ZERO);
        UpdateInstallmentRequest nullPaidAmount = new UpdateInstallmentRequest();
        nullPaidAmount.setPaidAmount(null);
        UpdateInstallmentRequest nullPaidAt = new UpdateInstallmentRequest();
        nullPaidAt.setPaidAt(null);

        assertThatThrownBy(() -> service().updateInstallment(EMAIL, LOAN_ID, 1, nullDueOn))
                .isInstanceOf(InvalidLoanException.class);
        assertThatThrownBy(() -> service().updateInstallment(EMAIL, LOAN_ID, 1, zeroScheduled))
                .isInstanceOf(InvalidLoanException.class);
        assertThatThrownBy(() -> service().updateInstallment(EMAIL, LOAN_ID, 1, nullPaidAmount))
                .isInstanceOf(InvalidInstallmentPaymentException.class);
        assertThatThrownBy(() -> service().updateInstallment(EMAIL, LOAN_ID, 1, nullPaidAt))
                .isInstanceOf(InvalidInstallmentPaymentException.class);
        verifyNoInteractions(loanRepository, installmentRepository);
    }

    @Test
    void previewsThePriceTableWithoutSavingAnything() {
        List<InstallmentRequest> table = service().preview(new CreateLoanRequest("Banco X",
                new BigDecimal("5000.00"), new BigDecimal("10"), 10, CONTRACTED_ON, null)).installments();

        assertThat(table).hasSize(10);
        assertThat(table.getFirst()).isEqualTo(
                new InstallmentRequest(CONTRACTED_ON.plusMonths(1), new BigDecimal("813.73")));
        verifyNoInteractions(loanRepository, installmentRepository, incomeRepository, expenseRepository);
    }

    @Test
    void rejectsPreviewWithoutRate() {
        assertThatThrownBy(() -> service().preview(
                new CreateLoanRequest(null, new BigDecimal("5000.00"), null, 10, CONTRACTED_ON, null)))
                .isInstanceOf(InvalidLoanException.class);
    }
}
