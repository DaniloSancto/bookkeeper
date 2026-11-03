package dev.danilosantos.bookkeeper.statement.service.parser;

/** Reads one bank's statement layout from the PDF's text (in content order, as PDFBox extracts it). */
public interface StatementParser {

    boolean supports(String text);

    ParsedStatement parse(String text);
}
