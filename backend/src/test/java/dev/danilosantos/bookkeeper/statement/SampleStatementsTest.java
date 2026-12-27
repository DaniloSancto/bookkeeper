package dev.danilosantos.bookkeeper.statement;

import dev.danilosantos.bookkeeper.statement.service.PdfTextExtractor;
import dev.danilosantos.bookkeeper.statement.service.parser.NubankAccountParser;
import dev.danilosantos.bookkeeper.statement.service.parser.NubankCardParser;
import dev.danilosantos.bookkeeper.statement.service.parser.ParsedStatement;
import dev.danilosantos.bookkeeper.statement.service.parser.SantanderAccountParser;
import dev.danilosantos.bookkeeper.statement.service.parser.SantanderCardParser;
import dev.danilosantos.bookkeeper.statement.service.parser.StatementParser;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Runs the parsers over real statements dropped in {@code backend/samples/statements/} (git-ignored: they hold
 * personal data) and requires every one to reconcile with the bank's own totals. Skipped when the folder is
 * absent. Password-protected samples need an unprotected copy. Failure messages carry only totals.
 */
class SampleStatementsTest {

    private static final Path SAMPLES = Path.of("samples", "statements");

    private final PdfTextExtractor extractor = new PdfTextExtractor();
    private final List<StatementParser> parsers = List.of(new NubankAccountParser(), new NubankCardParser(),
            new SantanderAccountParser(), new SantanderCardParser());

    @TestFactory
    Stream<DynamicTest> everySampleReconcilesWithTheBankTotals() throws IOException {
        assumeTrue(Files.isDirectory(SAMPLES), "no samples/statements folder");
        List<Path> pdfs;
        try (Stream<Path> files = Files.list(SAMPLES)) {
            pdfs = files.filter(path -> path.toString().toLowerCase().endsWith(".pdf")).sorted().toList();
        }
        assumeTrue(!pdfs.isEmpty(), "no sample PDFs");

        return pdfs.stream().map(pdf -> DynamicTest.dynamicTest(pdf.getFileName().toString(), () -> {
            String text = extractor.extract(Files.readAllBytes(pdf), null);
            StatementParser parser = parsers.stream().filter(p -> p.supports(text)).findFirst().orElseThrow(
                    () -> new AssertionError("no parser recognizes this layout"));

            ParsedStatement statement = parser.parse(text);

            assertThat(statement.lines()).isNotEmpty();
            assertThat(statement.reconciled())
                    .as("parsed in %s / out %s vs statement in %s / out %s", statement.parsedIn(),
                            statement.parsedOut(), statement.statementIn(), statement.statementOut())
                    .isTrue();
        }));
    }
}
