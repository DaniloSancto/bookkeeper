package dev.danilosantos.bookkeeper.expense;

import dev.danilosantos.bookkeeper.category.exception.CategoryNotFoundException;
import dev.danilosantos.bookkeeper.category.repository.CategoryRepository;
import dev.danilosantos.bookkeeper.common.range.DateRange;
import dev.danilosantos.bookkeeper.expense.dto.CreateExpenseRequest;
import dev.danilosantos.bookkeeper.expense.dto.ExpenseResponse;
import dev.danilosantos.bookkeeper.expense.dto.UpdateExpenseRequest;
import dev.danilosantos.bookkeeper.expense.entity.Expense;
import dev.danilosantos.bookkeeper.expense.entity.PaymentType;
import dev.danilosantos.bookkeeper.expense.exception.ExpenseNotFoundException;
import dev.danilosantos.bookkeeper.expense.repository.ExpenseRepository;
import dev.danilosantos.bookkeeper.expense.service.ExpenseService;
import dev.danilosantos.bookkeeper.expense.exception.ExpenseLinkedToLoanException;
import dev.danilosantos.bookkeeper.loan.entity.LoanInstallment;
import dev.danilosantos.bookkeeper.loan.repository.LoanInstallmentRepository;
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
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ExpenseServiceTest {

    private static final String EMAIL = "danilo@example.com";
    private static final Integer USER_ID = 7;

    @Mock
    private LoanInstallmentRepository installmentRepository;

    @Mock
    private LoanService loanService;

    @Mock
    private ExpenseRepository expenseRepository;

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private UserRepository userRepository;

    private ExpenseService service() {
        return new ExpenseService(expenseRepository, categoryRepository, installmentRepository, loanService,
                userRepository);
    }

    private void givenActiveUser() {
        User user = new User();
        user.setId(USER_ID);
        user.setEmail(EMAIL);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
    }

    private Expense ownedExpense(Long id) {
        Expense expense = new Expense();
        expense.setId(id);
        expense.setUserId(USER_ID);
        return expense;
    }

    private Expense completeOwnedExpense(Long id) {
        Expense expense = ownedExpense(id);
        expense.setAmount(new BigDecimal("10.00"));
        expense.setPaymentType(PaymentType.PIX);
        expense.setFees(new BigDecimal("0.50"));
        expense.setLocation("Padaria");
        expense.setDescription("Café");
        expense.setPaidAt(LocalDateTime.of(2026, 10, 1, 14, 35, 20));
        expense.setCategoryId(30L);
        return expense;
    }

    private CreateExpenseRequest emptyCreate() {
        return new CreateExpenseRequest(null, null, null, null, null, null, null);
    }

    private void givenSaveReturnsArgument() {
        when(expenseRepository.save(any(Expense.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void createsCompleteExpenseOwnedByCaller() {
        givenActiveUser();
        when(categoryRepository.existsByIdAndUserIdAndActiveTrue(30L, USER_ID)).thenReturn(true);
        when(expenseRepository.save(any(Expense.class))).thenAnswer(invocation -> {
            Expense expense = invocation.getArgument(0);
            expense.setId(1L);
            return expense;
        });

        ExpenseResponse response = service().create(EMAIL, new CreateExpenseRequest(
                new BigDecimal("99.90"), PaymentType.CREDIT, new BigDecimal("1.20"),
                "Loja X", "Tênis", LocalDateTime.of(2026, 10, 12, 14, 35, 20), 30L));

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.amount()).isEqualByComparingTo("99.90");
        assertThat(response.paymentType()).isEqualTo(PaymentType.CREDIT);
        assertThat(response.fees()).isEqualByComparingTo("1.20");
        assertThat(response.location()).isEqualTo("Loja X");
        assertThat(response.description()).isEqualTo("Tênis");
        assertThat(response.paidAt()).isEqualTo(LocalDateTime.of(2026, 10, 12, 14, 35, 20));
        assertThat(response.categoryId()).isEqualTo(30L);

        ArgumentCaptor<Expense> captor = ArgumentCaptor.forClass(Expense.class);
        verify(expenseRepository).save(captor.capture());
        assertThat(captor.getValue().getUserId()).isEqualTo(USER_ID);
    }

    @Test
    void createsIncompleteExpenseWithNullFields() {
        givenActiveUser();
        givenSaveReturnsArgument();

        ExpenseResponse response = service().create(EMAIL, emptyCreate());

        assertThat(response.amount()).isNull();
        assertThat(response.paymentType()).isNull();
        assertThat(response.categoryId()).isNull();
        verifyNoInteractions(categoryRepository);
    }

    @Test
    void rejectsCreateWithCategoryNotOwnedByCaller() {
        givenActiveUser();
        when(categoryRepository.existsByIdAndUserIdAndActiveTrue(40L, USER_ID)).thenReturn(false);

        assertThatThrownBy(() -> service().create(EMAIL,
                new CreateExpenseRequest(null, null, null, null, null, null, 40L)))
                .isInstanceOf(CategoryNotFoundException.class);
        verify(expenseRepository, never()).save(any());
    }

    @Test
    void rejectsOperationsWhenCallerIsInactiveOrMissing() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().create(EMAIL, emptyCreate()))
                .isInstanceOf(UserNotFoundException.class);
        verify(expenseRepository, never()).save(any());
    }

    @Test
    void listsOnlyCallersActiveExpenses() {
        givenActiveUser();
        when(expenseRepository.findAllByUserIdAndActiveTrueOrderByIdAsc(USER_ID))
                .thenReturn(List.of(ownedExpense(1L), ownedExpense(2L)));

        List<ExpenseResponse> responses = service().findAll(EMAIL);

        assertThat(responses).extracting(ExpenseResponse::id).containsExactly(1L, 2L);
    }

    @Test
    void listsCallersExpensesPaidWithinTheDateRange() {
        givenActiveUser();
        DateRange october = DateRange.of(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31));
        when(expenseRepository.findAllByUserIdAndActiveTrueAndPaidAtGreaterThanEqualAndPaidAtLessThanOrderByPaidAtAscIdAsc(
                USER_ID, LocalDateTime.of(2026, 10, 1, 0, 0), LocalDateTime.of(2026, 11, 1, 0, 0)))
                .thenReturn(List.of(ownedExpense(4L)));

        List<ExpenseResponse> responses = service().findAll(EMAIL, october);

        assertThat(responses).extracting(ExpenseResponse::id).containsExactly(4L);
    }

    @Test
    void findsOwnExpenseById() {
        givenActiveUser();
        when(expenseRepository.findByIdAndUserIdAndActiveTrue(3L, USER_ID))
                .thenReturn(Optional.of(completeOwnedExpense(3L)));

        ExpenseResponse response = service().findById(EMAIL, 3L);

        assertThat(response.id()).isEqualTo(3L);
        assertThat(response.location()).isEqualTo("Padaria");
    }

    @Test
    void throwsWhenExpenseIsNotOwnedMissingOrDeleted() {
        givenActiveUser();
        when(expenseRepository.findByIdAndUserIdAndActiveTrue(99L, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().findById(EMAIL, 99L))
                .isInstanceOf(ExpenseNotFoundException.class);
    }

    @Test
    void patchWithNoFieldsChangesNothing() {
        givenActiveUser();
        Expense existing = completeOwnedExpense(4L);
        when(expenseRepository.findByIdAndUserIdAndActiveTrue(4L, USER_ID)).thenReturn(Optional.of(existing));
        givenSaveReturnsArgument();

        ExpenseResponse response = service().update(EMAIL, 4L, new UpdateExpenseRequest());

        assertThat(response.amount()).isEqualByComparingTo("10.00");
        assertThat(response.paymentType()).isEqualTo(PaymentType.PIX);
        assertThat(response.fees()).isEqualByComparingTo("0.50");
        assertThat(response.location()).isEqualTo("Padaria");
        assertThat(response.description()).isEqualTo("Café");
        assertThat(response.paidAt()).isEqualTo(LocalDateTime.of(2026, 10, 1, 14, 35, 20));
        assertThat(response.categoryId()).isEqualTo(30L);
    }

    @Test
    void patchChangesOnlySentFieldsAndClearsExplicitNulls() {
        givenActiveUser();
        Expense existing = completeOwnedExpense(4L);
        when(expenseRepository.findByIdAndUserIdAndActiveTrue(4L, USER_ID)).thenReturn(Optional.of(existing));
        givenSaveReturnsArgument();

        UpdateExpenseRequest request = new UpdateExpenseRequest();
        request.setAmount(new BigDecimal("25.00"));
        request.setDescription(null);
        request.setCategoryId(null);

        ExpenseResponse response = service().update(EMAIL, 4L, request);

        assertThat(response.amount()).isEqualByComparingTo("25.00");
        assertThat(response.description()).isNull();
        assertThat(response.categoryId()).isNull();
        assertThat(response.paymentType()).isEqualTo(PaymentType.PIX);
        assertThat(response.fees()).isEqualByComparingTo("0.50");
        assertThat(response.location()).isEqualTo("Padaria");
        assertThat(response.paidAt()).isEqualTo(LocalDateTime.of(2026, 10, 1, 14, 35, 20));
        assertThat(existing.getUserId()).isEqualTo(USER_ID);
        verifyNoInteractions(categoryRepository);
    }

    @Test
    void patchCanSetEveryField() {
        givenActiveUser();
        when(expenseRepository.findByIdAndUserIdAndActiveTrue(4L, USER_ID)).thenReturn(Optional.of(ownedExpense(4L)));
        when(categoryRepository.existsByIdAndUserIdAndActiveTrue(31L, USER_ID)).thenReturn(true);
        givenSaveReturnsArgument();

        UpdateExpenseRequest request = new UpdateExpenseRequest();
        request.setAmount(new BigDecimal("1.00"));
        request.setPaymentType(PaymentType.DEBIT);
        request.setFees(new BigDecimal("0.10"));
        request.setLocation("Farmácia");
        request.setDescription("Remédio");
        request.setPaidAt(LocalDateTime.of(2026, 9, 30, 14, 35, 20));
        request.setCategoryId(31L);

        ExpenseResponse response = service().update(EMAIL, 4L, request);

        assertThat(response.amount()).isEqualByComparingTo("1.00");
        assertThat(response.paymentType()).isEqualTo(PaymentType.DEBIT);
        assertThat(response.fees()).isEqualByComparingTo("0.10");
        assertThat(response.location()).isEqualTo("Farmácia");
        assertThat(response.description()).isEqualTo("Remédio");
        assertThat(response.paidAt()).isEqualTo(LocalDateTime.of(2026, 9, 30, 14, 35, 20));
        assertThat(response.categoryId()).isEqualTo(31L);
    }

    @Test
    void rejectsPatchToCategoryNotOwnedByCaller() {
        givenActiveUser();
        when(expenseRepository.findByIdAndUserIdAndActiveTrue(4L, USER_ID)).thenReturn(Optional.of(ownedExpense(4L)));
        when(categoryRepository.existsByIdAndUserIdAndActiveTrue(41L, USER_ID)).thenReturn(false);

        UpdateExpenseRequest request = new UpdateExpenseRequest();
        request.setCategoryId(41L);

        assertThatThrownBy(() -> service().update(EMAIL, 4L, request))
                .isInstanceOf(CategoryNotFoundException.class);
        verify(expenseRepository, never()).save(any());
    }

    @Test
    void throwsWhenPatchingExpenseNotOwned() {
        givenActiveUser();
        when(expenseRepository.findByIdAndUserIdAndActiveTrue(5L, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().update(EMAIL, 5L, new UpdateExpenseRequest()))
                .isInstanceOf(ExpenseNotFoundException.class);
        verify(expenseRepository, never()).save(any());
    }

    @Test
    void softDeletesOwnExpense() {
        givenActiveUser();
        when(expenseRepository.findByIdAndUserIdAndActiveTrue(6L, USER_ID)).thenReturn(Optional.of(ownedExpense(6L)));

        service().delete(EMAIL, 6L, false);

        ArgumentCaptor<Expense> captor = ArgumentCaptor.forClass(Expense.class);
        verify(expenseRepository).save(captor.capture());
        assertThat(captor.getValue().isActive()).isFalse();
    }

    @Test
    void throwsWhenDeletingExpenseNotOwned() {
        givenActiveUser();
        when(expenseRepository.findByIdAndUserIdAndActiveTrue(8L, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().delete(EMAIL, 8L, false))
                .isInstanceOf(ExpenseNotFoundException.class);
        verify(expenseRepository, never()).save(any());
    }

    private void givenExpenseOfInstallment(Long expenseId) {
        when(expenseRepository.findByIdAndUserIdAndActiveTrue(expenseId, USER_ID))
                .thenReturn(Optional.of(completeOwnedExpense(expenseId)));
        LoanInstallment installment = new LoanInstallment();
        installment.setLoanId(3L);
        installment.setNumber(10);
        installment.setExpenseId(expenseId);
        when(installmentRepository.findByExpenseId(expenseId)).thenReturn(Optional.of(installment));
    }

    @Test
    void deletingExpenseOfAPaidInstallmentWithoutCascadeReportsTheInstallment() {
        givenActiveUser();
        givenExpenseOfInstallment(6L);

        assertThatThrownBy(() -> service().delete(EMAIL, 6L, false))
                .isInstanceOfSatisfying(ExpenseLinkedToLoanException.class, ex -> {
                    assertThat(ex.getLoanId()).isEqualTo(3L);
                    assertThat(ex.getInstallmentNumber()).isEqualTo(10);
                });
        verify(expenseRepository, never()).save(any());
        verifyNoInteractions(loanService);
    }

    @Test
    void deletingExpenseOfAPaidInstallmentWithCascadeReopensTheInstallment() {
        givenActiveUser();
        givenExpenseOfInstallment(6L);

        service().delete(EMAIL, 6L, true);

        verify(loanService).undoPayment(EMAIL, 3L, 10);
        verify(expenseRepository, never()).save(any());
    }

    @Test
    void rejectsChangingAmountOrPaidAtOfAnInstallmentExpense() {
        givenActiveUser();
        givenExpenseOfInstallment(6L);
        UpdateExpenseRequest amount = new UpdateExpenseRequest();
        amount.setAmount(BigDecimal.ONE);
        UpdateExpenseRequest paidAt = new UpdateExpenseRequest();
        paidAt.setPaidAt(LocalDateTime.of(2026, 1, 1, 0, 0));

        assertThatThrownBy(() -> service().update(EMAIL, 6L, amount)).isInstanceOf(ExpenseLinkedToLoanException.class);
        assertThatThrownBy(() -> service().update(EMAIL, 6L, paidAt)).isInstanceOf(ExpenseLinkedToLoanException.class);
        verify(expenseRepository, never()).save(any());
    }

    @Test
    void allowsEditingOtherFieldsOfAnInstallmentExpense() {
        givenActiveUser();
        when(expenseRepository.findByIdAndUserIdAndActiveTrue(6L, USER_ID))
                .thenReturn(Optional.of(completeOwnedExpense(6L)));
        givenSaveReturnsArgument();
        UpdateExpenseRequest request = new UpdateExpenseRequest();
        request.setDescription("Parcela do carro");
        request.setPaymentType(PaymentType.DEBIT);

        ExpenseResponse response = service().update(EMAIL, 6L, request);

        assertThat(response.description()).isEqualTo("Parcela do carro");
        assertThat(response.paymentType()).isEqualTo(PaymentType.DEBIT);
        verifyNoInteractions(installmentRepository);
    }
}
