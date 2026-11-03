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
}
