package dev.danilosantos.bookkeeper.statement.service.parser;

import dev.danilosantos.bookkeeper.expense.entity.PaymentType;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Santander "Extrato Consolidado Inteligente", checking account section. Each movement is one or more description
 * lines closed by a line with the document number (or {@code -}), the amount ({@code -} suffix = debit) and,
 * on the day's last movement, the balance. A {@code dd/mm} prefix on a movement's first line is the posting date
 * (it carries over to the following movements); on a later line it is the debit-card purchase date.
 */
@Component
public class SantanderAccountParser implements StatementParser {

    private static final Pattern MONTH_YEAR = Pattern.compile("^(\\p{Ll}+)/(\\d{4})$");
    private static final Pattern TOTAL_IN = Pattern.compile("^\\(\\+\\) Total de Créditos ([\\d.]+,\\d{2})$");
    private static final Pattern TOTAL_OUT = Pattern.compile("^\\(-\\) Total de Débitos ([\\d.]+,\\d{2})$");
    private static final Pattern CLOSING = Pattern.compile(
            "^(?:(.*?) )?(\\d+|-) ([\\d.]+,\\d{2})(-?)(?: [\\d.]+,\\d{2}-?)?$");
    private static final Pattern DATED = Pattern.compile("^(\\d{2})/(\\d{2}) (.+)$");
    private static final Pattern PAGE_NOISE = Pattern.compile(
            "^(EXTRATO CONSOLIDADO INTELIGENTE|\\p{Ll}+/\\d{4}|Extrato_PF.*|BALP_.*|Pagina: ?\\d+/\\d+|Data Descrição.*)$");
    private static final Pattern CARD_BILL = Pattern.compile(".*(FATURA|PAGTO CARTAO|PAGAMENTO CARTAO|PAGAMENTO DE CARTAO).*");

    private static final Map<String, Integer> MONTHS = Map.ofEntries(
            Map.entry("janeiro", 1), Map.entry("fevereiro", 2), Map.entry("março", 3), Map.entry("marco", 3),
            Map.entry("abril", 4), Map.entry("maio", 5), Map.entry("junho", 6), Map.entry("julho", 7),
            Map.entry("agosto", 8), Map.entry("setembro", 9), Map.entry("outubro", 10),
            Map.entry("novembro", 11), Map.entry("dezembro", 12));

    @Override
    public boolean supports(String text) {
        return text.contains("EXTRATO CONSOLIDADO INTELIGENTE");
    }

    @Override
    public ParsedStatement parse(String text) {
        List<String> lines = StatementText.lines(text);
        YearMonth month = null;
        String holder = null;
        BigDecimal totalIn = null;
        BigDecimal totalOut = null;

        List<ParsedLine> parsed = new ArrayList<>();
        boolean inMovements = false;
        boolean openingSeen = false;
        LocalDate postingDate = null;
        List<String> description = new ArrayList<>();
        LocalDate purchaseDate = null;

        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (!inMovements) {
                Matcher monthYear = MONTH_YEAR.matcher(line);
                Matcher in = TOTAL_IN.matcher(line);
                Matcher out = TOTAL_OUT.matcher(line);
                if (month == null && monthYear.matches() && MONTHS.containsKey(monthYear.group(1))) {
                    month = YearMonth.of(Integer.parseInt(monthYear.group(2)), MONTHS.get(monthYear.group(1)));
                } else if (holder == null && line.equals("Nome") && i + 1 < lines.size()) {
                    holder = lines.get(i + 1);
                } else if (in.matches()) {
                    totalIn = StatementText.amount(in.group(1));
                } else if (out.matches()) {
                    totalOut = StatementText.amount(out.group(1));
                } else if (line.equals("Movimentação")) {
                    inMovements = true;
                }
                continue;
            }
            if (month == null) {
                break;
            }
            if (line.startsWith("SALDO EM ")) {
                if (openingSeen) {
                    break;
                }
                openingSeen = true;
                continue;
            }
            if (PAGE_NOISE.matcher(line).matches()) {
                continue;
            }

            Matcher closing = CLOSING.matcher(line);
            String descriptionPart = closing.matches() ? closing.group(1) : line;
            if (descriptionPart != null) {
                Matcher dated = DATED.matcher(descriptionPart);
                if (dated.matches()) {
                    LocalDate date = date(dated.group(1), dated.group(2), month);
                    if (description.isEmpty()) {
                        postingDate = date;
                    } else {
                        purchaseDate = date;
                    }
                    descriptionPart = dated.group(3);
                }
                description.add(descriptionPart);
            }

            if (closing.matches()) {
                if (postingDate != null && !description.isEmpty()) {
                    LineType type = closing.group(4).isEmpty() ? LineType.INCOME : LineType.EXPENSE;
                    LocalDate date = purchaseDate != null ? purchaseDate : postingDate;
                    parsed.add(movement(holder, date, type, StatementText.amount(closing.group(3)), description,
                            purchaseDate != null, closing.group(2)));
                }
                description = new ArrayList<>();
                purchaseDate = null;
            }
        }

        LocalDate periodStart = month == null ? null : month.atDay(1);
        LocalDate periodEnd = month == null ? null : month.atEndOfMonth();
        return new ParsedStatement(Bank.SANTANDER, periodStart, periodEnd, List.copyOf(parsed), totalIn, totalOut);
    }

    private static ParsedLine movement(String holder, LocalDate date, LineType type, BigDecimal amount,
                                       List<String> lines, boolean cardPurchase, String document) {
        String first = lines.getFirst();
        String statementText = String.join(" ", lines) + " " + document;

        String counterparty = null;
        String description;
        PaymentType paymentType = null;
        if (first.startsWith("PIX ENVIADO") || first.startsWith("PIX RECEBIDO")) {
            String pix = first.startsWith("PIX ENVIADO") ? "PIX ENVIADO" : "PIX RECEBIDO";
            String rest = first.substring(pix.length()).trim();
            counterparty = !rest.isEmpty() ? rest : lines.size() > 1 ? lines.get(1) : null;
            description = counterparty == null ? pix : pix + " - " + counterparty;
            paymentType = PaymentType.PIX;
        } else if (cardPurchase || first.startsWith("DEBITO VISA")) {
            counterparty = lines.size() > 1 ? lines.get(1) : first;
            description = counterparty;
            paymentType = PaymentType.DEBIT;
        } else {
            description = String.join(" ", lines);
        }

        LineKind kind;
        if (StatementText.isHolder(holder, counterparty)) {
            kind = LineKind.OWN_TRANSFER;
        } else if (first.startsWith("APLICACAO") || first.startsWith("RESGATE")) {
            kind = LineKind.INVESTMENT;
        } else if (CARD_BILL.matcher(first).matches()) {
            kind = LineKind.CARD_BILL;
        } else {
            kind = LineKind.REGULAR;
        }

        return new ParsedLine(date, type, amount, description, counterparty,
                type == LineType.EXPENSE ? paymentType : null, kind, statementText);
    }

    /** Statements only print {@code dd/mm}: a month after the statement's month belongs to the previous year. */
    private static LocalDate date(String day, String month, YearMonth statementMonth) {
        int monthNumber = Integer.parseInt(month);
        int year = monthNumber > statementMonth.getMonthValue() ? statementMonth.getYear() - 1 : statementMonth.getYear();
        return LocalDate.of(year, monthNumber, Integer.parseInt(day));
    }
}
