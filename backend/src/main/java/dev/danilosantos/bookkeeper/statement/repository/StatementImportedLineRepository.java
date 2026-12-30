package dev.danilosantos.bookkeeper.statement.repository;

import dev.danilosantos.bookkeeper.statement.entity.StatementImportedLine;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface StatementImportedLineRepository extends JpaRepository<StatementImportedLine, Long> {

    /**
     * Which of {@code fingerprints} the user already imported and still has: a line whose expense/income was
     * deleted since doesn't count, so it can be imported again.
     */
    @Query("""
            select distinct l.fingerprint from StatementImportedLine l
            where l.userId = :userId and l.fingerprint in :fingerprints
              and (exists (select 1 from Expense e where e.id = l.expenseId and e.active = true)
                or exists (select 1 from Income i where i.id = l.incomeId and i.active = true))
            """)
    List<String> findImportedFingerprints(@Param("userId") Integer userId,
                                          @Param("fingerprints") Collection<String> fingerprints);

    /** The user's categorized expenses, oldest first. */
    @Query("""
            select new dev.danilosantos.bookkeeper.statement.repository.CategorizedRecord(
                e.description, l.merchantKey, e.categoryId)
            from Expense e left join StatementImportedLine l on l.expenseId = e.id
            where e.userId = :userId and e.active = true and e.categoryId is not null
            order by e.id
            """)
    List<CategorizedRecord> findCategorizedExpenses(@Param("userId") Integer userId);

    /** The user's categorized incomes, oldest first. */
    @Query("""
            select new dev.danilosantos.bookkeeper.statement.repository.CategorizedRecord(
                i.source, l.merchantKey, i.categoryId)
            from Income i left join StatementImportedLine l on l.incomeId = i.id
            where i.userId = :userId and i.active = true and i.categoryId is not null
            order by i.id
            """)
    List<CategorizedRecord> findCategorizedIncomes(@Param("userId") Integer userId);

    /** The user's expenses paid in [from, to) that didn't come from a statement. */
    @Query("""
            select new dev.danilosantos.bookkeeper.statement.repository.ManualRecord(e.amount, e.paidAt)
            from Expense e
            where e.userId = :userId and e.active = true and e.amount is not null
              and e.paidAt >= :from and e.paidAt < :to
              and not exists (select 1 from StatementImportedLine l where l.expenseId = e.id)
            """)
    List<ManualRecord> findManualExpenses(@Param("userId") Integer userId, @Param("from") LocalDateTime from,
                                          @Param("to") LocalDateTime to);

    /** The user's incomes received from {@code from} through {@code to} that didn't come from a statement. */
    @Query("""
            select new dev.danilosantos.bookkeeper.statement.repository.ManualRecord(i.amount, i.receivedOn)
            from Income i
            where i.userId = :userId and i.active = true and i.amount is not null
              and i.receivedOn >= :from and i.receivedOn <= :to
              and not exists (select 1 from StatementImportedLine l where l.incomeId = i.id)
            """)
    List<ManualRecord> findManualIncomes(@Param("userId") Integer userId, @Param("from") LocalDate from,
                                         @Param("to") LocalDate to);
}
