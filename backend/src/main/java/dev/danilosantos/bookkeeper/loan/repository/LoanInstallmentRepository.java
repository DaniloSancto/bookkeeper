package dev.danilosantos.bookkeeper.loan.repository;

import dev.danilosantos.bookkeeper.loan.entity.LoanInstallment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LoanInstallmentRepository extends JpaRepository<LoanInstallment, Long> {

    List<LoanInstallment> findAllByLoanIdOrderByNumberAsc(Long loanId);

    Optional<LoanInstallment> findByLoanIdAndNumber(Long loanId, Integer number);

    Optional<LoanInstallment> findByExpenseId(Long expenseId);
}
