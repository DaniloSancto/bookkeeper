package dev.danilosantos.bookkeeper.statement.service.parser;

import dev.danilosantos.bookkeeper.expense.entity.PaymentType;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Nubank checking account statement ("extrato de conta"). Movements are grouped per day into
 * "Total de entradas/saídas" sections, each followed by its lines: the movement type and counterparty, optional
 * bank/agency/account detail lines, and the amount — on the first line or on a line of its own.
 */
@Component
public class NubankAccountParser implements StatementParser {

    private static final Pattern PERIOD = Pattern.compile(
            "(\\d{2}) DE (\\p{Lu}+) DE (\\d{4}) (?:a )?(\\d{2}) DE (\\p{Lu}+) DE (\\d{4})");
    private static final Pattern SECTION = Pattern.compile(
            "^(?:(\\d{2}) (\\p{Lu}{3}) (\\d{4}) )?Total de (entradas|saídas) [+-] ([\\d.]+,\\d{2})$");
    private static final Pattern AMOUNT_ONLY = Pattern.compile("^[\\d.]+,\\d{2}$");
    private static final Pattern TRAILING_AMOUNT = Pattern.compile("^(.*\\S) ([\\d.]+,\\d{2})$");
    private static final Pattern ACCOUNT_NUMBER = Pattern.compile("^[\\d.\\-]+$");
    private static final String CPF_MASK = " - •••";

    static final Map<String, Integer> MONTHS = Map.ofEntries(
            Map.entry("JANEIRO", 1), Map.entry("FEVEREIRO", 2), Map.entry("MARÇO", 3), Map.entry("MARCO", 3),
            Map.entry("ABRIL", 4), Map.entry("MAIO", 5), Map.entry("JUNHO", 6), Map.entry("JULHO", 7),
            Map.entry("AGOSTO", 8), Map.entry("SETEMBRO", 9), Map.entry("OUTUBRO", 10), Map.entry("NOVEMBRO", 11),
            Map.entry("DEZEMBRO", 12),
            Map.entry("JAN", 1), Map.entry("FEV", 2), Map.entry("MAR", 3), Map.entry("ABR", 4), Map.entry("MAI", 5),
            Map.entry("JUN", 6), Map.entry("JUL", 7), Map.entry("AGO", 8), Map.entry("SET", 9),
            Map.entry("OUT", 10), Map.entry("NOV", 11), Map.entry("DEZ", 12));

    /** Movement types seen in Nubank statements, longest first so the most specific one wins. */
    private static final List<String> TYPES = List.of(
            "Transferência recebida pelo Pix", "Transferência enviada pelo Pix", "Reembolso recebido pelo Pix",
            "Pagamento de boleto efetuado", "Transferência Recebida", "Transferência enviada",
            "Resgate de empréstimo", "Pagamento de fatura", "Compra no débito", "Débito em conta",
            "Aplicação RDB", "Resgate RDB", "Estorno");

    @Override
    public boolean supports(String text) {
        return (text.contains("nubank.com.br") || text.contains("Nu Pagamentos S.A."))
                && !text.contains(NubankCardParser.BILL_SUMMARY);
    }

    @Override
    public ParsedStatement parse(String text) {
        List<String> lines = StatementText.lines(text);
        String holder = lines.isEmpty() ? null : lines.getFirst();
        LocalDate periodStart = null;
        LocalDate periodEnd = null;

        List<ParsedLine> parsed = new ArrayList<>();
        BigDecimal totalIn = BigDecimal.ZERO;
        BigDecimal totalOut = BigDecimal.ZERO;
        boolean inMovements = false;
        boolean inPageBreak = false;
        LocalDate date = null;
        LineType section = null;
        String pending = null;

        for (String line : lines) {
            Matcher period = PERIOD.matcher(line);
            if (period.find()) {
                if (periodStart == null) {
                    periodStart = date(period.group(1), period.group(2), period.group(3));
                    periodEnd = date(period.group(4), period.group(5), period.group(6));
                }
                inPageBreak = false;
                continue;
            }
            if (!inMovements) {
                inMovements = line.equals("Movimentações");
                continue;
            }
            if (line.startsWith("O saldo líquido corresponde")) {
                break;
            }
            if (inPageBreak) {
                continue;
            }
            if (line.startsWith("Tem alguma dúvida?")) {
                inPageBreak = true;
                continue;
            }

            Matcher header = SECTION.matcher(line);
            if (header.matches()) {
                if (header.group(1) != null) {
                    date = date(header.group(1), header.group(2), header.group(3));
                }
                section = header.group(4).equals("entradas") ? LineType.INCOME : LineType.EXPENSE;
                BigDecimal total = StatementText.amount(header.group(5));
                if (section == LineType.INCOME) {
                    totalIn = totalIn.add(total);
                } else {
                    totalOut = totalOut.add(total);
                }
                pending = null;
                continue;
            }
            if (date == null || section == null) {
                continue;
            }
            if (AMOUNT_ONLY.matcher(line).matches()) {
                if (pending != null) {
                    parsed.add(movement(holder, date, section, pending, StatementText.amount(line)));
                    pending = null;
                }
                continue;
            }
            if (isDetail(line)) {
                continue;
            }
            Matcher withAmount = TRAILING_AMOUNT.matcher(line);
            if (withAmount.matches()) {
                parsed.add(movement(holder, date, section, withAmount.group(1),
                        StatementText.amount(withAmount.group(2))));
                pending = null;
            } else if (pending == null) {
                pending = line;
            }
        }

        return new ParsedStatement(Bank.NUBANK, periodStart, periodEnd, List.copyOf(parsed), totalIn, totalOut);
    }

    /** Bank, agency and account of the counterparty — printed below the movement, sometimes on the next page. */
    private static boolean isDetail(String line) {
        return line.contains("Agência:") || line.startsWith("Conta:") || ACCOUNT_NUMBER.matcher(line).matches();
    }

    private static ParsedLine movement(String holder, LocalDate date, LineType type, String text, BigDecimal amount) {
        int mask = text.indexOf(CPF_MASK);
        String head = (mask >= 0 ? text.substring(0, mask) : text).replaceAll("\\s+-$", "").trim();

        String kindText = head;
        String counterparty = null;
        for (String known : TYPES) {
            if (head.regionMatches(true, 0, known, 0, known.length())) {
                kindText = head.substring(0, known.length());
                String rest = head.substring(known.length()).trim();
                counterparty = rest.isEmpty() ? null : rest;
                break;
            }
        }

        String description = counterparty == null ? kindText : kindText + " - " + counterparty;
        return new ParsedLine(date, type, amount, description, counterparty, paymentType(type, kindText),
                kind(holder, kindText, counterparty), text);
    }

    private static PaymentType paymentType(LineType type, String kindText) {
        if (type != LineType.EXPENSE) {
            return null;
        }
        String lower = kindText.toLowerCase(Locale.ROOT);
        if (lower.contains("pix")) {
            return PaymentType.PIX;
        }
        return lower.contains("débito") ? PaymentType.DEBIT : null;
    }

    private static LineKind kind(String holder, String kindText, String counterparty) {
        String lower = kindText.toLowerCase(Locale.ROOT);
        if (StatementText.isHolder(holder, counterparty)) {
            return LineKind.OWN_TRANSFER;
        }
        if (lower.contains("rdb") || lower.startsWith("aplicação")
                || (lower.startsWith("resgate") && !lower.contains("empréstimo"))) {
            return LineKind.INVESTMENT;
        }
        return lower.startsWith("pagamento de fatura") ? LineKind.CARD_BILL : LineKind.REGULAR;
    }

    private static LocalDate date(String day, String month, String year) {
        Integer monthNumber = MONTHS.get(month.toUpperCase(Locale.ROOT));
        if (monthNumber == null) {
            throw new IllegalArgumentException("Unknown month " + month);
        }
        return LocalDate.of(Integer.parseInt(year), monthNumber, Integer.parseInt(day));
    }
}
