package dev.danilosantos.bookkeeper.expense.service;

import dev.danilosantos.bookkeeper.category.exception.CategoryNotFoundException;
import dev.danilosantos.bookkeeper.category.repository.CategoryRepository;
import dev.danilosantos.bookkeeper.common.range.DateRange;
import dev.danilosantos.bookkeeper.expense.dto.CreateExpenseRequest;
import dev.danilosantos.bookkeeper.expense.dto.ExpenseResponse;
import dev.danilosantos.bookkeeper.expense.dto.UpdateExpenseRequest;
import dev.danilosantos.bookkeeper.expense.entity.Expense;
import dev.danilosantos.bookkeeper.expense.exception.ExpenseLinkedToLoanException;
import dev.danilosantos.bookkeeper.expense.exception.ExpenseNotFoundException;
import dev.danilosantos.bookkeeper.expense.repository.ExpenseRepository;
import dev.danilosantos.bookkeeper.loan.entity.LoanInstallment;
import dev.danilosantos.bookkeeper.loan.repository.LoanInstallmentRepository;
import dev.danilosantos.bookkeeper.loan.service.LoanService;
import dev.danilosantos.bookkeeper.user.entity.User;
import dev.danilosantos.bookkeeper.user.exception.UserNotFoundException;
import dev.danilosantos.bookkeeper.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class ExpenseService {

    private final ExpenseRepository expenseRepository;
    private final CategoryRepository categoryRepository;
    private final LoanInstallmentRepository installmentRepository;
    private final LoanService loanService;
    private final UserRepository userRepository;

    public ExpenseService(ExpenseRepository expenseRepository, CategoryRepository categoryRepository,
                          LoanInstallmentRepository installmentRepository, LoanService loanService,
                          UserRepository userRepository) {
        this.expenseRepository = expenseRepository;
        this.categoryRepository = categoryRepository;
        this.installmentRepository = installmentRepository;
        this.loanService = loanService;
        this.userRepository = userRepository;
    }

    @Transactional
    public ExpenseResponse create(String email, CreateExpenseRequest request) {
        Integer userId = findActiveUserIdOrThrow(email);
        ensureCategoryOwned(userId, request.categoryId());

        Expense expense = new Expense();
        expense.setUserId(userId);
        expense.setAmount(request.amount());
        expense.setPaymentType(request.paymentType());
        expense.setFees(request.fees());
        expense.setLocation(request.location());
        expense.setDescription(request.description());
        expense.setPaidAt(request.paidAt());
        expense.setCategoryId(request.categoryId());

        return ExpenseResponse.from(expenseRepository.save(expense));
    }

    @Transactional(readOnly = true)
    public List<ExpenseResponse> findAll(String email) {
        return expenseRepository.findAllByUserIdAndActiveTrueOrderByIdAsc(findActiveUserIdOrThrow(email)).stream()
                .map(ExpenseResponse::from)
                .toList();
    }

    /** Expenses without {@code paidAt} have no place in a period, so they only show up unfiltered. */
    @Transactional(readOnly = true)
    public List<ExpenseResponse> findAll(String email, DateRange period) {
        return expenseRepository
                .findAllByUserIdAndActiveTrueAndPaidAtGreaterThanEqualAndPaidAtLessThanOrderByPaidAtAscIdAsc(
                        findActiveUserIdOrThrow(email), period.startInclusive(), period.endExclusive()).stream()
                .map(ExpenseResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public ExpenseResponse findById(String email, Long id) {
        return ExpenseResponse.from(findOwnedExpenseOrThrow(findActiveUserIdOrThrow(email), id));
    }

    @Transactional
    public ExpenseResponse update(String email, Long id, UpdateExpenseRequest request) {
        Integer userId = findActiveUserIdOrThrow(email);
        Expense expense = findOwnedExpenseOrThrow(userId, id);
        if (request.hasAmount() || request.hasPaidAt()) {
            installmentRepository.findByExpenseId(id).ifPresent(installment -> {
                throw new ExpenseLinkedToLoanException(
                        "Amount and paidAt of a loan installment's expense are edited through the installment",
                        installment.getLoanId(), installment.getNumber());
            });
        }

        if (request.hasAmount()) {
            expense.setAmount(request.getAmount());
        }
        if (request.hasPaymentType()) {
            expense.setPaymentType(request.getPaymentType());
        }
        if (request.hasFees()) {
            expense.setFees(request.getFees());
        }
        if (request.hasLocation()) {
            expense.setLocation(request.getLocation());
        }
        if (request.hasDescription()) {
            expense.setDescription(request.getDescription());
        }
        if (request.hasPaidAt()) {
            expense.setPaidAt(request.getPaidAt());
        }
        if (request.hasCategoryId()) {
            ensureCategoryOwned(userId, request.getCategoryId());
            expense.setCategoryId(request.getCategoryId());
        }

        return ExpenseResponse.from(expenseRepository.save(expense));
    }

    /**
     * Deleting the expense of a paid loan installment reopens that installment, so it needs
     * {@code cascade}; without it nothing changes and the caller learns which installment it is.
     */
    @Transactional
    public void delete(String email, Long id, boolean cascade) {
        Expense expense = findOwnedExpenseOrThrow(findActiveUserIdOrThrow(email), id);
        Optional<LoanInstallment> installment = installmentRepository.findByExpenseId(id);
        if (installment.isPresent()) {
            Long loanId = installment.get().getLoanId();
            Integer number = installment.get().getNumber();
            if (!cascade) {
                throw new ExpenseLinkedToLoanException(
                        "Deleting this expense reopens installment " + number + " of loan " + loanId, loanId, number);
            }
            loanService.undoPayment(email, loanId, number);
            return;
        }

        expense.setActive(false);
        expenseRepository.save(expense);
    }

    private void ensureCategoryOwned(Integer userId, Long categoryId) {
        if (categoryId != null && !categoryRepository.existsByIdAndUserIdAndActiveTrue(categoryId, userId)) {
            throw new CategoryNotFoundException(categoryId);
        }
    }

    private Expense findOwnedExpenseOrThrow(Integer userId, Long id) {
        return expenseRepository.findByIdAndUserIdAndActiveTrue(id, userId)
                .orElseThrow(() -> new ExpenseNotFoundException(id));
    }

    private Integer findActiveUserIdOrThrow(String email) {
        return userRepository.findByEmail(email)
                .filter(User::isActive)
                .map(User::getId)
                .orElseThrow(() -> new UserNotFoundException(email));
    }
}
