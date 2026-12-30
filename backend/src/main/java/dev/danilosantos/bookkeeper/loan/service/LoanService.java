package dev.danilosantos.bookkeeper.loan.service;

import dev.danilosantos.bookkeeper.expense.entity.Expense;
import dev.danilosantos.bookkeeper.expense.repository.ExpenseRepository;
import dev.danilosantos.bookkeeper.income.entity.Income;
import dev.danilosantos.bookkeeper.income.repository.IncomeRepository;
import dev.danilosantos.bookkeeper.loan.dto.CreateLoanRequest;
import dev.danilosantos.bookkeeper.loan.dto.InstallmentRequest;
import dev.danilosantos.bookkeeper.loan.dto.LoanInstallmentResponse;
import dev.danilosantos.bookkeeper.loan.dto.LoanPreviewResponse;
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
import dev.danilosantos.bookkeeper.user.entity.User;
import dev.danilosantos.bookkeeper.user.exception.UserNotFoundException;
import dev.danilosantos.bookkeeper.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * A loan is recorded, not computed: the installment table and each paid amount come from the bank.
 * Creating a loan also records the received money as an {@link Income} tagged with the loan id, and
 * paying an installment records an {@link Expense}, so the monthly cash flow stays complete.
 */
@Service
public class LoanService {

    private final LoanRepository loanRepository;
    private final LoanInstallmentRepository installmentRepository;
    private final IncomeRepository incomeRepository;
    private final ExpenseRepository expenseRepository;
    private final UserRepository userRepository;

    public LoanService(LoanRepository loanRepository, LoanInstallmentRepository installmentRepository,
                       IncomeRepository incomeRepository, ExpenseRepository expenseRepository,
                       UserRepository userRepository) {
        this.loanRepository = loanRepository;
        this.installmentRepository = installmentRepository;
        this.incomeRepository = incomeRepository;
        this.expenseRepository = expenseRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public LoanResponse create(String email, CreateLoanRequest request) {
        Integer userId = findActiveUserIdOrThrow(email);
        validate(request);
        List<InstallmentRequest> table = tableOf(request);

        Loan loan = new Loan();
        loan.setUserId(userId);
        loan.setLender(request.lender());
        loan.setPrincipal(request.principal());
        loan.setMonthlyRate(request.monthlyRate());
        loan.setInstallmentsCount(table.size());
        loan.setContractedOn(request.contractedOn());
        loan = loanRepository.save(loan);

        Income income = new Income();
        income.setUserId(userId);
        income.setAmount(request.principal());
        income.setSource(request.lender());
        income.setReceivedOn(request.contractedOn());
        income.setLoanId(loan.getId());
        income = incomeRepository.save(income);

        List<LoanInstallment> installments = new ArrayList<>();
        for (int i = 0; i < table.size(); i++) {
            LoanInstallment installment = new LoanInstallment();
            installment.setLoanId(loan.getId());
            installment.setNumber(i + 1);
            installment.setDueOn(table.get(i).dueOn());
            installment.setScheduledAmount(table.get(i).amount());
            installments.add(installment);
        }

        return LoanResponse.from(loan, income.getId(), installmentRepository.saveAll(installments));
    }

    /** The table {@link #create} would record for this request. Saves nothing. */
    public LoanPreviewResponse preview(CreateLoanRequest request) {
        validate(request);
        return new LoanPreviewResponse(tableOf(request));
    }

    @Transactional(readOnly = true)
    public List<LoanResponse> findAll(String email) {
        return loanRepository.findAllByUserIdAndActiveTrueOrderByIdAsc(findActiveUserIdOrThrow(email)).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public LoanResponse findById(String email, Long id) {
        return toResponse(findOwnedLoanOrThrow(findActiveUserIdOrThrow(email), id));
    }

    /**
     * Also removes the loan's income and the expenses of its paid installments. When there are paid
     * installments and {@code cascade} is false, nothing is changed and the caller gets their numbers
     * back, so a client can warn before confirming.
     */
    @Transactional
    public void delete(String email, Long id, boolean cascade) {
        Loan loan = findOwnedLoanOrThrow(findActiveUserIdOrThrow(email), id);
        List<LoanInstallment> paid = installmentRepository.findAllByLoanIdOrderByNumberAsc(id).stream()
                .filter(LoanInstallment::isPaid)
                .toList();
        if (!paid.isEmpty() && !cascade) {
            throw new LoanHasPaidInstallmentsException(id, paid.stream().map(LoanInstallment::getNumber).toList());
        }

        loan.setActive(false);
        loanRepository.save(loan);
        incomeRepository.findByLoanId(id).ifPresent(income -> {
            income.setActive(false);
            incomeRepository.save(income);
        });
        paid.forEach(installment -> softDeleteExpense(installment.getExpenseId()));
    }

    @Transactional
    public LoanInstallmentResponse updateInstallment(String email, Long loanId, Integer number,
                                                     UpdateInstallmentRequest request) {
        Integer userId = findActiveUserIdOrThrow(email);
        validate(request);
        findOwnedLoanOrThrow(userId, loanId);
        LoanInstallment installment = findInstallmentOrThrow(loanId, number);
        boolean editsPayment = request.hasPaidAmount() || request.hasPaidAt();
        if (editsPayment && !installment.isPaid()) {
            throw new InstallmentNotPaidException(number);
        }

        if (request.hasDueOn()) {
            installment.setDueOn(request.getDueOn());
        }
        if (request.hasScheduledAmount()) {
            installment.setScheduledAmount(request.getScheduledAmount());
        }
        if (request.hasPaidAmount()) {
            installment.setPaidAmount(request.getPaidAmount());
        }
        if (request.hasPaidAt()) {
            installment.setPaidAt(request.getPaidAt());
        }
        if (editsPayment) {
            expenseRepository.findById(installment.getExpenseId()).ifPresent(expense -> {
                expense.setAmount(installment.getPaidAmount());
                expense.setPaidAt(installment.getPaidAt());
                expenseRepository.save(expense);
            });
        }

        return LoanInstallmentResponse.from(installmentRepository.save(installment));
    }

    @Transactional
    public LoanInstallmentResponse payInstallment(String email, Long loanId, Integer number,
                                                  PayInstallmentRequest request) {
        Integer userId = findActiveUserIdOrThrow(email);
        validate(request);
        Loan loan = findOwnedLoanOrThrow(userId, loanId);
        LoanInstallment installment = findInstallmentOrThrow(loanId, number);
        if (installment.isPaid()) {
            throw new InstallmentAlreadyPaidException(number);
        }

        Expense expense = new Expense();
        expense.setUserId(userId);
        expense.setAmount(request.amount());
        expense.setPaidAt(request.paidAt());
        expense.setPaymentType(request.paymentType());
        expense.setDescription(describe(loan, number));
        expense = expenseRepository.save(expense);

        installment.setPaidAmount(request.amount());
        installment.setPaidAt(request.paidAt());
        installment.setExpenseId(expense.getId());

        return LoanInstallmentResponse.from(installmentRepository.save(installment));
    }

    @Transactional
    public void undoPayment(String email, Long loanId, Integer number) {
        findOwnedLoanOrThrow(findActiveUserIdOrThrow(email), loanId);
        LoanInstallment installment = findInstallmentOrThrow(loanId, number);
        if (!installment.isPaid()) {
            throw new InstallmentNotPaidException(number);
        }

        softDeleteExpense(installment.getExpenseId());
        installment.setPaidAmount(null);
        installment.setPaidAt(null);
        installment.setExpenseId(null);
        installmentRepository.save(installment);
    }

    private void validate(CreateLoanRequest request) {
        if (!isPositive(request.principal())) {
            throw new InvalidLoanException("principal must be greater than zero");
        }
        if (request.contractedOn() == null) {
            throw new InvalidLoanException("contractedOn is required");
        }
        if (request.monthlyRate() != null && request.monthlyRate().signum() < 0) {
            throw new InvalidLoanException("monthlyRate must not be negative");
        }
        if (hasTable(request)) {
            if (request.installmentsCount() != null && request.installmentsCount() != request.installments().size()) {
                throw new InvalidLoanException("installmentsCount does not match the installments table");
            }
            for (InstallmentRequest installment : request.installments()) {
                if (installment.dueOn() == null || !isPositive(installment.amount())) {
                    throw new InvalidLoanException("every installment needs a dueOn and an amount greater than zero");
                }
            }
        } else if (request.monthlyRate() == null || request.installmentsCount() == null
                || request.installmentsCount() < 1) {
            throw new InvalidLoanException(
                    "send the bank's installments table, or monthlyRate and installmentsCount to generate one");
        }
    }

    private void validate(PayInstallmentRequest request) {
        if (!isPositive(request.amount())) {
            throw new InvalidInstallmentPaymentException("amount must be greater than zero");
        }
        if (request.paidAt() == null) {
            throw new InvalidInstallmentPaymentException("paidAt is required");
        }
    }

    private void validate(UpdateInstallmentRequest request) {
        if (request.hasDueOn() && request.getDueOn() == null) {
            throw new InvalidLoanException("dueOn is required");
        }
        if (request.hasScheduledAmount() && !isPositive(request.getScheduledAmount())) {
            throw new InvalidLoanException("scheduledAmount must be greater than zero");
        }
        if (request.hasPaidAmount() && !isPositive(request.getPaidAmount())) {
            throw new InvalidInstallmentPaymentException("paidAmount must be greater than zero");
        }
        if (request.hasPaidAt() && request.getPaidAt() == null) {
            throw new InvalidInstallmentPaymentException("paidAt is required; delete the payment to reopen it");
        }
    }

    private static boolean hasTable(CreateLoanRequest request) {
        return request.installments() != null && !request.installments().isEmpty();
    }

    private static boolean isPositive(BigDecimal value) {
        return value != null && value.signum() > 0;
    }

    private static List<InstallmentRequest> tableOf(CreateLoanRequest request) {
        return hasTable(request) ? request.installments() : priceTable(request);
    }

    private static List<InstallmentRequest> priceTable(CreateLoanRequest request) {
        BigDecimal amount = PriceTable.installmentAmount(request.principal(), request.monthlyRate(),
                request.installmentsCount());
        List<InstallmentRequest> table = new ArrayList<>();
        for (int n = 1; n <= request.installmentsCount(); n++) {
            table.add(new InstallmentRequest(request.contractedOn().plusMonths(n), amount));
        }
        return table;
    }

    private static String describe(Loan loan, Integer number) {
        String description = "Parcela " + number + "/" + loan.getInstallmentsCount() + " do empréstimo";
        return loan.getLender() == null ? description : description + " - " + loan.getLender();
    }

    private void softDeleteExpense(Long expenseId) {
        expenseRepository.findById(expenseId).ifPresent(expense -> {
            expense.setActive(false);
            expenseRepository.save(expense);
        });
    }

    private LoanResponse toResponse(Loan loan) {
        Long incomeId = incomeRepository.findByLoanId(loan.getId()).map(Income::getId).orElse(null);
        return LoanResponse.from(loan, incomeId, installmentRepository.findAllByLoanIdOrderByNumberAsc(loan.getId()));
    }

    private LoanInstallment findInstallmentOrThrow(Long loanId, Integer number) {
        return installmentRepository.findByLoanIdAndNumber(loanId, number)
                .orElseThrow(() -> new LoanInstallmentNotFoundException(number));
    }

    private Loan findOwnedLoanOrThrow(Integer userId, Long id) {
        return loanRepository.findByIdAndUserIdAndActiveTrue(id, userId)
                .orElseThrow(() -> new LoanNotFoundException(id));
    }

    private Integer findActiveUserIdOrThrow(String email) {
        return userRepository.findByEmail(email)
                .filter(User::isActive)
                .map(User::getId)
                .orElseThrow(() -> new UserNotFoundException(email));
    }
}
