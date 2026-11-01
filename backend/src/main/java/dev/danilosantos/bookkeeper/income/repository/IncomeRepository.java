package dev.danilosantos.bookkeeper.income.repository;

import dev.danilosantos.bookkeeper.income.entity.Income;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface IncomeRepository extends JpaRepository<Income, Long> {

    Optional<Income> findByIdAndUserIdAndActiveTrue(Long id, Integer userId);

    List<Income> findAllByUserIdAndActiveTrueOrderByIdAsc(Integer userId);

    List<Income> findAllByUserIdAndActiveTrueAndReceivedOnBetweenOrderByReceivedOnAscIdAsc(
            Integer userId, LocalDate from, LocalDate to);

    Optional<Income> findByLoanId(Long loanId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Income i set i.categoryId = null where i.categoryId = :categoryId")
    int clearCategory(@Param("categoryId") Long categoryId);
}
