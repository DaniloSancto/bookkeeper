package dev.danilosantos.bookkeeper.loan.repository;

import dev.danilosantos.bookkeeper.loan.entity.Loan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LoanRepository extends JpaRepository<Loan, Long> {

    Optional<Loan> findByIdAndUserIdAndActiveTrue(Long id, Integer userId);

    List<Loan> findAllByUserIdAndActiveTrueOrderByIdAsc(Integer userId);
}
