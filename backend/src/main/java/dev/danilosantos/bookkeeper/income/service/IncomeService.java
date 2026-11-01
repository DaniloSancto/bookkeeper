package dev.danilosantos.bookkeeper.income.service;

import dev.danilosantos.bookkeeper.category.exception.CategoryNotFoundException;
import dev.danilosantos.bookkeeper.category.repository.CategoryRepository;
import dev.danilosantos.bookkeeper.common.range.DateRange;
import dev.danilosantos.bookkeeper.income.dto.CreateIncomeRequest;
import dev.danilosantos.bookkeeper.income.dto.IncomeResponse;
import dev.danilosantos.bookkeeper.income.dto.UpdateIncomeRequest;
import dev.danilosantos.bookkeeper.income.entity.Income;
import dev.danilosantos.bookkeeper.income.exception.IncomeLinkedToLoanException;
import dev.danilosantos.bookkeeper.income.exception.IncomeNotFoundException;
import dev.danilosantos.bookkeeper.income.repository.IncomeRepository;
import dev.danilosantos.bookkeeper.loan.service.LoanService;
import dev.danilosantos.bookkeeper.user.entity.User;
import dev.danilosantos.bookkeeper.user.exception.UserNotFoundException;
import dev.danilosantos.bookkeeper.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class IncomeService {

    private final IncomeRepository incomeRepository;
    private final CategoryRepository categoryRepository;
    private final LoanService loanService;
    private final UserRepository userRepository;

    public IncomeService(IncomeRepository incomeRepository, CategoryRepository categoryRepository,
                         LoanService loanService, UserRepository userRepository) {
        this.incomeRepository = incomeRepository;
        this.categoryRepository = categoryRepository;
        this.loanService = loanService;
        this.userRepository = userRepository;
    }

    @Transactional
    public IncomeResponse create(String email, CreateIncomeRequest request) {
        Integer userId = findActiveUserIdOrThrow(email);
        ensureCategoryOwned(userId, request.categoryId());

        Income income = new Income();
        income.setUserId(userId);
        income.setAmount(request.amount());
        income.setSource(request.source());
        income.setReceivedOn(request.receivedOn());
        income.setCategoryId(request.categoryId());

        return IncomeResponse.from(incomeRepository.save(income));
    }

    @Transactional(readOnly = true)
    public List<IncomeResponse> findAll(String email) {
        return incomeRepository.findAllByUserIdAndActiveTrueOrderByIdAsc(findActiveUserIdOrThrow(email)).stream()
                .map(IncomeResponse::from)
                .toList();
    }

    /** Incomes without {@code receivedOn} have no place in a period, so they only show up unfiltered. */
    @Transactional(readOnly = true)
    public List<IncomeResponse> findAll(String email, DateRange period) {
        return incomeRepository.findAllByUserIdAndActiveTrueAndReceivedOnBetweenOrderByReceivedOnAscIdAsc(
                        findActiveUserIdOrThrow(email), period.from(), period.to()).stream()
                .map(IncomeResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public IncomeResponse findById(String email, Long id) {
        return IncomeResponse.from(findOwnedIncomeOrThrow(findActiveUserIdOrThrow(email), id));
    }

    @Transactional
    public IncomeResponse update(String email, Long id, UpdateIncomeRequest request) {
        Integer userId = findActiveUserIdOrThrow(email);
        Income income = findOwnedIncomeOrThrow(userId, id);
        if (income.getLoanId() != null && (request.hasAmount() || request.hasReceivedOn())) {
            throw new IncomeLinkedToLoanException(
                    "Amount and receivedOn of a loan's income come from the loan", income.getLoanId());
        }

        if (request.hasAmount()) {
            income.setAmount(request.getAmount());
        }
        if (request.hasSource()) {
            income.setSource(request.getSource());
        }
        if (request.hasReceivedOn()) {
            income.setReceivedOn(request.getReceivedOn());
        }
        if (request.hasCategoryId()) {
            ensureCategoryOwned(userId, request.getCategoryId());
            income.setCategoryId(request.getCategoryId());
        }

        return IncomeResponse.from(incomeRepository.save(income));
    }

    /**
     * A loan's income can't exist without its loan: with {@code cascade} the whole loan is deleted
     * (including its paid installments' expenses); without it nothing changes and the loan id is reported.
     */
    @Transactional
    public void delete(String email, Long id, boolean cascade) {
        Income income = findOwnedIncomeOrThrow(findActiveUserIdOrThrow(email), id);
        if (income.getLoanId() != null) {
            if (!cascade) {
                throw new IncomeLinkedToLoanException(
                        "Deleting this income deletes loan " + income.getLoanId(), income.getLoanId());
            }
            loanService.delete(email, income.getLoanId(), true);
            return;
        }

        income.setActive(false);
        incomeRepository.save(income);
    }

    private void ensureCategoryOwned(Integer userId, Long categoryId) {
        if (categoryId != null && !categoryRepository.existsByIdAndUserIdAndActiveTrue(categoryId, userId)) {
            throw new CategoryNotFoundException(categoryId);
        }
    }

    private Income findOwnedIncomeOrThrow(Integer userId, Long id) {
        return incomeRepository.findByIdAndUserIdAndActiveTrue(id, userId)
                .orElseThrow(() -> new IncomeNotFoundException(id));
    }

    private Integer findActiveUserIdOrThrow(String email) {
        return userRepository.findByEmail(email)
                .filter(User::isActive)
                .map(User::getId)
                .orElseThrow(() -> new UserNotFoundException(email));
    }
}
