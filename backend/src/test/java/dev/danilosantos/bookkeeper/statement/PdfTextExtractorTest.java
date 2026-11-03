package dev.danilosantos.bookkeeper.statement;

import dev.danilosantos.bookkeeper.statement.exception.StatementPasswordInvalidException;
import dev.danilosantos.bookkeeper.statement.exception.StatementPasswordRequiredException;
import dev.danilosantos.bookkeeper.statement.exception.StatementUnreadableException;
import dev.danilosantos.bookkeeper.statement.service.PdfTextExtractor;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PdfTextExtractorTest {

    private final PdfTextExtractor extractor = new PdfTextExtractor();

    @Test
    void extractsTheTextOfAnOpenPdf() {
        String text = extractor.extract(TestPdfs.withText("Movimentações\nTransferência •••.123 1.000,00"), null);

        assertThat(text).contains("Movimentações", "Transferência •••.123 1.000,00");
    }

    @Test
    void asksForThePasswordOfAProtectedPdf() {
        byte[] pdf = TestPdfs.withText("secret", "12345");

        assertThatThrownBy(() -> extractor.extract(pdf, null)).isInstanceOf(StatementPasswordRequiredException.class);
        assertThatThrownBy(() -> extractor.extract(pdf, " ")).isInstanceOf(StatementPasswordRequiredException.class);
    }

    @Test
    void rejectsAWrongPassword() {
        byte[] pdf = TestPdfs.withText("secret", "12345");

        assertThatThrownBy(() -> extractor.extract(pdf, "54321")).isInstanceOf(StatementPasswordInvalidException.class);
    }

    @Test
    void opensAProtectedPdfWithTheRightPassword() {
        assertThat(extractor.extract(TestPdfs.withText("secret", "12345"), "12345")).contains("secret");
    }

    @Test
    void rejectsSomethingThatIsNotAPdf() {
        byte[] notPdf = "just some text".getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> extractor.extract(notPdf, null)).isInstanceOf(StatementUnreadableException.class);
    }
}
