package dev.danilosantos.bookkeeper.statement.repository;

import dev.danilosantos.bookkeeper.statement.entity.StatementImportedLine;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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
}
