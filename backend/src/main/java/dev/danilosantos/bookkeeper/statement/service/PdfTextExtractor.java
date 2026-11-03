package dev.danilosantos.bookkeeper.statement.service;

import dev.danilosantos.bookkeeper.statement.exception.StatementPasswordInvalidException;
import dev.danilosantos.bookkeeper.statement.exception.StatementPasswordRequiredException;
import dev.danilosantos.bookkeeper.statement.exception.StatementUnreadableException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * The PDF's text in content-stream order (PDFBox's default, not sorted by position): bank statements write each
 * movement's description, amount and balance together, while sorting by position interleaves table columns.
 * Works in memory only — the PDF is never stored.
 */
@Component
public class PdfTextExtractor {

    public String extract(byte[] pdf, String password) {
        boolean hasPassword = password != null && !password.isBlank();
        try (PDDocument document = hasPassword ? Loader.loadPDF(pdf, password) : Loader.loadPDF(pdf)) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setLineSeparator("\n");
            return stripper.getText(document);
        } catch (InvalidPasswordException e) {
            throw hasPassword ? new StatementPasswordInvalidException() : new StatementPasswordRequiredException();
        } catch (IOException e) {
            throw new StatementUnreadableException();
        }
    }
}
