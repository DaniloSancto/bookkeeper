package dev.danilosantos.bookkeeper.statement.service.parser;

import dev.danilosantos.bookkeeper.expense.entity.PaymentType;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Nubank credit card bill ("fatura"). Each transaction starts with {@code dd MMM} and ends with its amount, on the
 * same line or — after exchange rate or financing details — on a line holding nothing else. A minus sign marks
 * money back: a refund, or the payment of the previous bill.
 */
@Component
public class NubankCardParser implements StatementParser {

    static final String BILL_SUMMARY = "RESUMO DA FATURA ATUAL";

    /** Nubank prints both the hyphen and the real minus sign (U+2212). */
    private static final String AMOUNT = "([-−]?)R\\$ ([\\d.]+,\\d{2})";
    private static final Pattern PERIOD = Pattern.compile(
            "^Período vigente: (\\d{2}) (\\p{Lu}{3}) a (\\d{2}) (\\p{Lu}{3})$");
    private static final Pattern ISSUED = Pattern.compile("^FATURA .* EMISSÃO E ENVIO \\d{2} \\p{Lu}{3} (\\d{4})$");
    private static final Pattern SUMMARY = Pattern.compile(
            "^(Fatura anterior|Pagamento recebido|Total a pagar) " + AMOUNT + "$");
    private static final Pattern TRANSACTION = Pattern.compile("^(\\d{2}) (\\p{Lu}{3}) (.+)$");
    private static final Pattern TRAILING_AMOUNT = Pattern.compile("^(.*\\S) " + AMOUNT + "$");
    private static final Pattern AMOUNT_ONLY = Pattern.compile("^" + AMOUNT + "$");
    private static final Pattern CARD_NUMBER = Pattern.compile("^•+ \\d{4} ");
    private static final Pattern QUOTED = Pattern.compile("\"(.+)\"");

    @Override
    public boolean supports(String text) {
        return text.contains(BILL_SUMMARY) && text.contains("Nu Pagamentos S.A.");
    }

    @Override
    public ParsedStatement parse(String text) {
        List<String> lines = StatementText.lines(text);
        LocalDate periodStart = null;
        LocalDate periodEnd = null;
        Matcher period = firstMatch(PERIOD, lines);
        Matcher issued = firstMatch(ISSUED, lines);
        if (period != null && issued != null) {
            int year = Integer.parseInt(issued.group(1));
            int endMonth = NubankAccountParser.MONTHS.get(period.group(4));
            periodEnd = LocalDate.of(year, endMonth, Integer.parseInt(period.group(3)));
            periodStart = StatementText.dateUpTo(periodEnd, Integer.parseInt(period.group(1)),
                    NubankAccountParser.MONTHS.get(period.group(2)));
        }

        BigDecimal previousBill = null;
        BigDecimal paid = BigDecimal.ZERO;
        BigDecimal total = null;
        List<ParsedLine> parsed = new ArrayList<>();
        boolean inSummary = false;
        boolean inTransactions = false;
        LocalDate date = null;
        String pending = null;

        for (String line : lines) {
            if (line.equals(BILL_SUMMARY)) {
                inSummary = true;
                continue;
            }
            if (line.startsWith("TRANSAÇÕES DE ")) {
                inTransactions = periodEnd != null;
                continue;
            }
            if (!inTransactions) {
                Matcher summary = SUMMARY.matcher(line);
                if (inSummary && summary.matches()) {
                    BigDecimal amount = StatementText.amount(summary.group(3));
                    switch (summary.group(1)) {
                        case "Fatura anterior" -> previousBill = signed(summary.group(2), amount);
                        case "Pagamento recebido" -> paid = paid.add(amount);
                        default -> total = signed(summary.group(2), amount);
                    }
                }
                continue;
            }

            Matcher transaction = TRANSACTION.matcher(line);
            if (transaction.matches() && NubankAccountParser.MONTHS.containsKey(transaction.group(2))) {
                date = StatementText.dateUpTo(periodEnd, Integer.parseInt(transaction.group(1)),
                        NubankAccountParser.MONTHS.get(transaction.group(2)));
                Matcher withAmount = TRAILING_AMOUNT.matcher(transaction.group(3));
                if (withAmount.matches()) {
                    parsed.add(line(date, withAmount.group(1), withAmount.group(2), withAmount.group(3)));
                    pending = null;
                } else {
                    pending = transaction.group(3);
                }
                continue;
            }
            // Only a lone amount closes a pending transaction: detail lines may end in one ("... = R$ 5,80").
            Matcher amountOnly = AMOUNT_ONLY.matcher(line);
            if (pending != null && amountOnly.matches()) {
                parsed.add(line(date, pending, amountOnly.group(1), amountOnly.group(2)));
                pending = null;
            }
        }

        if (previousBill == null || total == null) {
            return new ParsedStatement(Bank.NUBANK, periodStart, periodEnd, List.copyOf(parsed), null, null);
        }
        // The bill prints refunds only netted into the new charges, so the refunds read are added to both sides:
        // money in still checks the payments, and money out still checks every charge and refund.
        BigDecimal refunds = parsed.stream()
                .filter(l -> l.type() == LineType.INCOME && l.kind() != LineKind.CARD_BILL)
                .map(ParsedLine::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal netCharges = total.subtract(previousBill).add(paid);
        return new ParsedStatement(Bank.NUBANK, periodStart, periodEnd, List.copyOf(parsed), paid.add(refunds),
                netCharges.add(refunds));
    }

    private static ParsedLine line(LocalDate date, String text, String sign, String amount) {
        LineType type = sign.isEmpty() ? LineType.EXPENSE : LineType.INCOME;
        String description = CARD_NUMBER.matcher(text).replaceFirst("");
        boolean payment = type == LineType.INCOME && description.startsWith("Pagamento");
        return new ParsedLine(date, type, StatementText.amount(amount), description,
                payment ? null : merchant(description), type == LineType.EXPENSE ? PaymentType.CREDIT : null,
                payment ? LineKind.CARD_BILL : LineKind.REGULAR, text);
    }

    /** {@code IOF de "X"}, {@code Estorno de "X"} and {@code X - Parcela 3/12} are all about X. */
    private static String merchant(String description) {
        Matcher quoted = QUOTED.matcher(description);
        return quoted.find() ? quoted.group(1) : description.replaceFirst(" - Parcela \\d+/\\d+$", "");
    }

    private static BigDecimal signed(String sign, BigDecimal amount) {
        return sign.isEmpty() ? amount : amount.negate();
    }

    private static Matcher firstMatch(Pattern pattern, List<String> lines) {
        return lines.stream().map(pattern::matcher).filter(Matcher::matches).findFirst().orElse(null);
    }
}
