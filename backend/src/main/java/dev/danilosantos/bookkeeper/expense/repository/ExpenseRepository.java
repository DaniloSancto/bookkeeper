package dev.danilosantos.bookkeeper.expense.repository;

import dev.danilosantos.bookkeeper.expense.entity.Expense;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ExpenseRepository extends JpaRepository<Expense, Long> {

    Optional<Expense> findByIdAndUserIdAndActiveTrue(Long id, Integer userId);

    List<Expense> findAllByUserIdAndActiveTrueOrderByIdAsc(Integer userId);

    List<Expense> findAllByUserIdAndActiveTrueAndPaidAtGreaterThanEqualAndPaidAtLessThanOrderByPaidAtAscIdAsc(
            Integer userId, LocalDateTime startInclusive, LocalDateTime endExclusive);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Expense e set e.categoryId = null where e.categoryId = :categoryId")
    int clearCategory(@Param("categoryId") Long categoryId);
}
