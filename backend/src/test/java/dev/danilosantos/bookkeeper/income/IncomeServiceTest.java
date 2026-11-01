package dev.danilosantos.bookkeeper.income;

import dev.danilosantos.bookkeeper.category.exception.CategoryNotFoundException;
import dev.danilosantos.bookkeeper.category.repository.CategoryRepository;
import dev.danilosantos.bookkeeper.common.range.DateRange;
import dev.danilosantos.bookkeeper.income.dto.CreateIncomeRequest;
import dev.danilosantos.bookkeeper.income.dto.IncomeResponse;
import dev.danilosantos.bookkeeper.income.dto.UpdateIncomeRequest;
import dev.danilosantos.bookkeeper.income.entity.Income;
import dev.danilosantos.bookkeeper.income.exception.IncomeNotFoundException;
import dev.danilosantos.bookkeeper.income.repository.IncomeRepository;
import dev.danilosantos.bookkeeper.income.service.IncomeService;
import dev.danilosantos.bookkeeper.income.exception.IncomeLinkedToLoanException;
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
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class IncomeServiceTest {

    private static final String EMAIL = "danilo@example.com";
    private static final Integer USER_ID = 7;

    @Mock
    private LoanService loanService;

    @Mock
    private IncomeRepository incomeRepository;

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private UserRepository userRepository;

    private IncomeService service() {
        return new IncomeService(incomeRepository, categoryRepository, loanService, userRepository);
    }

    private void givenActiveUser() {
        User user = new User();
        user.setId(USER_ID);
        user.setEmail(EMAIL);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
    }

    private Income ownedIncome(Long id) {
        Income income = new Income();
        income.setId(id);
        income.setUserId(USER_ID);
        return income;
    }

    private Income completeOwnedIncome(Long id) {
        Income income = ownedIncome(id);
        income.setAmount(new BigDecimal("3000.00"));
        income.setSource("Empresa X");
        income.setReceivedOn(LocalDate.of(2026, 10, 5));
        income.setCategoryId(30L);
        return income;
    }

    private CreateIncomeRequest emptyCreate() {
        return new CreateIncomeRequest(null, null, null, null);
    }

    private void givenSaveReturnsArgument() {
        when(incomeRepository.save(any(Income.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void createsCompleteIncomeOwnedByCaller() {
        givenActiveUser();
        when(categoryRepository.existsByIdAndUserIdAndActiveTrue(30L, USER_ID)).thenReturn(true);
        when(incomeRepository.save(any(Income.class))).thenAnswer(invocation -> {
            Income income = invocation.getArgument(0);
            income.setId(1L);
            return income;
        });

        IncomeResponse response = service().create(EMAIL, new CreateIncomeRequest(
                new BigDecimal("5400.00"), "Empresa X", LocalDate.of(2026, 10, 5), 30L));

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.amount()).isEqualByComparingTo("5400.00");
        assertThat(response.source()).isEqualTo("Empresa X");
        assertThat(response.receivedOn()).isEqualTo(LocalDate.of(2026, 10, 5));
        assertThat(response.categoryId()).isEqualTo(30L);

        ArgumentCaptor<Income> captor = ArgumentCaptor.forClass(Income.class);
        verify(incomeRepository).save(captor.capture());
        assertThat(captor.getValue().getUserId()).isEqualTo(USER_ID);
    }

    @Test
    void createsIncompleteIncomeWithNullFields() {
        givenActiveUser();
        givenSaveReturnsArgument();

        IncomeResponse response = service().create(EMAIL, emptyCreate());

        assertThat(response.amount()).isNull();
        assertThat(response.source()).isNull();
        assertThat(response.categoryId()).isNull();
        verifyNoInteractions(categoryRepository);
    }

    @Test
    void rejectsCreateWithCategoryNotOwnedByCaller() {
        givenActiveUser();
        when(categoryRepository.existsByIdAndUserIdAndActiveTrue(40L, USER_ID)).thenReturn(false);

        assertThatThrownBy(() -> service().create(EMAIL, new CreateIncomeRequest(null, null, null, 40L)))
                .isInstanceOf(CategoryNotFoundException.class);
        verify(incomeRepository, never()).save(any());
    }

    @Test
    void rejectsOperationsWhenCallerIsInactiveOrMissing() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().create(EMAIL, emptyCreate()))
                .isInstanceOf(UserNotFoundException.class);
        verify(incomeRepository, never()).save(any());
    }

    @Test
    void listsOnlyCallersActiveIncomes() {
        givenActiveUser();
        when(incomeRepository.findAllByUserIdAndActiveTrueOrderByIdAsc(USER_ID))
                .thenReturn(List.of(ownedIncome(1L), ownedIncome(2L)));

        List<IncomeResponse> responses = service().findAll(EMAIL);

        assertThat(responses).extracting(IncomeResponse::id).containsExactly(1L, 2L);
    }

    @Test
    void listsCallersIncomesReceivedWithinTheDateRange() {
        givenActiveUser();
        DateRange october = DateRange.of(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31));
        when(incomeRepository.findAllByUserIdAndActiveTrueAndReceivedOnBetweenOrderByReceivedOnAscIdAsc(
                USER_ID, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31)))
                .thenReturn(List.of(ownedIncome(4L)));

        List<IncomeResponse> responses = service().findAll(EMAIL, october);

        assertThat(responses).extracting(IncomeResponse::id).containsExactly(4L);
    }

    @Test
    void findsOwnIncomeById() {
        givenActiveUser();
        when(incomeRepository.findByIdAndUserIdAndActiveTrue(3L, USER_ID))
                .thenReturn(Optional.of(completeOwnedIncome(3L)));

        IncomeResponse response = service().findById(EMAIL, 3L);

        assertThat(response.id()).isEqualTo(3L);
        assertThat(response.source()).isEqualTo("Empresa X");
    }

    @Test
    void throwsWhenIncomeIsNotOwnedMissingOrDeleted() {
        givenActiveUser();
        when(incomeRepository.findByIdAndUserIdAndActiveTrue(99L, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().findById(EMAIL, 99L))
                .isInstanceOf(IncomeNotFoundException.class);
    }

    @Test
    void patchWithNoFieldsChangesNothing() {
        givenActiveUser();
        when(incomeRepository.findByIdAndUserIdAndActiveTrue(4L, USER_ID))
                .thenReturn(Optional.of(completeOwnedIncome(4L)));
        givenSaveReturnsArgument();

        IncomeResponse response = service().update(EMAIL, 4L, new UpdateIncomeRequest());

        assertThat(response.amount()).isEqualByComparingTo("3000.00");
        assertThat(response.source()).isEqualTo("Empresa X");
        assertThat(response.receivedOn()).isEqualTo(LocalDate.of(2026, 10, 5));
        assertThat(response.categoryId()).isEqualTo(30L);
    }

    @Test
    void patchChangesOnlySentFieldsAndClearsExplicitNulls() {
        givenActiveUser();
        when(incomeRepository.findByIdAndUserIdAndActiveTrue(4L, USER_ID))
                .thenReturn(Optional.of(completeOwnedIncome(4L)));
        givenSaveReturnsArgument();

        UpdateIncomeRequest request = new UpdateIncomeRequest();
        request.setAmount(new BigDecimal("3100.00"));
        request.setSource(null);
        request.setCategoryId(null);

        IncomeResponse response = service().update(EMAIL, 4L, request);

        assertThat(response.amount()).isEqualByComparingTo("3100.00");
        assertThat(response.source()).isNull();
        assertThat(response.categoryId()).isNull();
        assertThat(response.receivedOn()).isEqualTo(LocalDate.of(2026, 10, 5));
        verifyNoInteractions(categoryRepository);
    }

    @Test
    void patchCanSetEveryField() {
        givenActiveUser();
        when(incomeRepository.findByIdAndUserIdAndActiveTrue(4L, USER_ID)).thenReturn(Optional.of(ownedIncome(4L)));
        when(categoryRepository.existsByIdAndUserIdAndActiveTrue(31L, USER_ID)).thenReturn(true);
        givenSaveReturnsArgument();

        UpdateIncomeRequest request = new UpdateIncomeRequest();
        request.setAmount(new BigDecimal("150.00"));
        request.setSource("Freela");
        request.setReceivedOn(LocalDate.of(2026, 9, 30));
        request.setCategoryId(31L);

        IncomeResponse response = service().update(EMAIL, 4L, request);

        assertThat(response.amount()).isEqualByComparingTo("150.00");
        assertThat(response.source()).isEqualTo("Freela");
        assertThat(response.receivedOn()).isEqualTo(LocalDate.of(2026, 9, 30));
        assertThat(response.categoryId()).isEqualTo(31L);
    }

    @Test
    void rejectsPatchToCategoryNotOwnedByCaller() {
        givenActiveUser();
        when(incomeRepository.findByIdAndUserIdAndActiveTrue(4L, USER_ID)).thenReturn(Optional.of(ownedIncome(4L)));
        when(categoryRepository.existsByIdAndUserIdAndActiveTrue(41L, USER_ID)).thenReturn(false);

        UpdateIncomeRequest request = new UpdateIncomeRequest();
        request.setCategoryId(41L);

        assertThatThrownBy(() -> service().update(EMAIL, 4L, request))
                .isInstanceOf(CategoryNotFoundException.class);
        verify(incomeRepository, never()).save(any());
    }

    @Test
    void throwsWhenPatchingIncomeNotOwned() {
        givenActiveUser();
        when(incomeRepository.findByIdAndUserIdAndActiveTrue(5L, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().update(EMAIL, 5L, new UpdateIncomeRequest()))
                .isInstanceOf(IncomeNotFoundException.class);
        verify(incomeRepository, never()).save(any());
    }

    @Test
    void softDeletesOwnIncome() {
        givenActiveUser();
        when(incomeRepository.findByIdAndUserIdAndActiveTrue(6L, USER_ID)).thenReturn(Optional.of(ownedIncome(6L)));

        service().delete(EMAIL, 6L, false);

        ArgumentCaptor<Income> captor = ArgumentCaptor.forClass(Income.class);
        verify(incomeRepository).save(captor.capture());
        assertThat(captor.getValue().isActive()).isFalse();
    }

    @Test
    void throwsWhenDeletingIncomeNotOwned() {
        givenActiveUser();
        when(incomeRepository.findByIdAndUserIdAndActiveTrue(8L, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().delete(EMAIL, 8L, false))
                .isInstanceOf(IncomeNotFoundException.class);
        verify(incomeRepository, never()).save(any());
    }

    private void givenLoanIncome(Long id) {
        Income income = completeOwnedIncome(id);
        income.setLoanId(3L);
        when(incomeRepository.findByIdAndUserIdAndActiveTrue(id, USER_ID)).thenReturn(Optional.of(income));
    }

    @Test
    void deletingLoanIncomeWithoutCascadeReportsTheLoan() {
        givenActiveUser();
        givenLoanIncome(6L);

        assertThatThrownBy(() -> service().delete(EMAIL, 6L, false))
                .isInstanceOfSatisfying(IncomeLinkedToLoanException.class,
                        ex -> assertThat(ex.getLoanId()).isEqualTo(3L));
        verify(incomeRepository, never()).save(any());
        verifyNoInteractions(loanService);
    }

    @Test
    void deletingLoanIncomeWithCascadeDeletesTheWholeLoan() {
        givenActiveUser();
        givenLoanIncome(6L);

        service().delete(EMAIL, 6L, true);

        verify(loanService).delete(EMAIL, 3L, true);
        verify(incomeRepository, never()).save(any());
    }

    @Test
    void rejectsChangingAmountOrReceivedOnOfLoanIncome() {
        givenActiveUser();
        givenLoanIncome(6L);
        UpdateIncomeRequest amount = new UpdateIncomeRequest();
        amount.setAmount(BigDecimal.ONE);
        UpdateIncomeRequest receivedOn = new UpdateIncomeRequest();
        receivedOn.setReceivedOn(LocalDate.of(2026, 1, 1));

        assertThatThrownBy(() -> service().update(EMAIL, 6L, amount)).isInstanceOf(IncomeLinkedToLoanException.class);
        assertThatThrownBy(() -> service().update(EMAIL, 6L, receivedOn))
                .isInstanceOf(IncomeLinkedToLoanException.class);
        verify(incomeRepository, never()).save(any());
    }

    @Test
    void allowsEditingSourceOfLoanIncome() {
        givenActiveUser();
        givenLoanIncome(6L);
        givenSaveReturnsArgument();
        UpdateIncomeRequest request = new UpdateIncomeRequest();
        request.setSource("Banco Y");

        assertThat(service().update(EMAIL, 6L, request).source()).isEqualTo("Banco Y");
    }
}
