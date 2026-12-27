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
 * Santander credit card bill ("fatura"). Every charge is one line under "Detalhamento da Fatura": {@code dd/mm},
 * description, optional installment ({@code 02/06}), the amount in reais and, for purchases abroad, in dollars.
 * Negative amounts are credits: refunds, or the payment of the previous bill.
 */
@Component
public class SantanderCardParser implements StatementParser {

    private static final String DETAILS = "Detalhamento da Fatura";
    private static final Pattern PERIOD = Pattern.compile(
            "Esta Fatura (\\d{2})/(\\d{2})/(\\d{2}) a (\\d{2})/(\\d{2})/(\\d{2})$");
    /** The first column ("Compra") is a short mark, usually blank. */
    private static final Pattern CHARGE = Pattern.compile(
            "^(?:\\S{1,3} )?(\\d{2})/(\\d{2}) (.+?)(?: (\\d{2})/(\\d{2}))? (-?)([\\d.]+,\\d{2})(?: -?[\\d.]+,\\d{2})?$");
    private static final Pattern TOTAL = Pattern.compile(
            "^\\(([+-])\\) Total (?:Despesas/Débitos no (?:Brasil|Exterior)|de pagamentos|de créditos) ([\\d.]+,\\d{2})(?: .*)?$");

    @Override
    public boolean supports(String text) {
        return text.contains(DETAILS) && text.contains("SANTANDER");
    }

    @Override
    public ParsedStatement parse(String text) {
        LocalDate periodStart = null;
        LocalDate periodEnd = null;
        BigDecimal totalIn = null;
        BigDecimal totalOut = null;
        List<ParsedLine> parsed = new ArrayList<>();
        boolean inDetails = false;

        for (String line : StatementText.lines(text)) {
            Matcher period = PERIOD.matcher(line);
            if (periodEnd == null && period.find()) {
                periodStart = date(period.group(1), period.group(2), period.group(3));
                periodEnd = date(period.group(4), period.group(5), period.group(6));
            } else if (line.equals(DETAILS)) {
                inDetails = periodEnd != null;
            } else if (line.equals("Resumo da Fatura")) {
                inDetails = false;
            }

            Matcher total = TOTAL.matcher(line);
            if (total.matches()) {
                BigDecimal amount = StatementText.amount(total.group(2));
                if (total.group(1).equals("+")) {
                    totalOut = totalOut == null ? amount : totalOut.add(amount);
                } else {
                    totalIn = totalIn == null ? amount : totalIn.add(amount);
                }
                continue;
            }

            Matcher charge = CHARGE.matcher(line);
            if (inDetails && charge.matches()) {
                BigDecimal amount = StatementText.amount(charge.group(7));
                // A waived annual fee is printed as 0,00: nothing was charged.
                if (amount.signum() > 0) {
                    parsed.add(line(periodEnd, charge, amount));
                }
            }
        }

        return new ParsedStatement(Bank.SANTANDER, periodStart, periodEnd, List.copyOf(parsed), totalIn, totalOut);
    }

    private static ParsedLine line(LocalDate periodEnd, Matcher charge, BigDecimal amount) {
        LocalDate date = StatementText.dateUpTo(periodEnd, Integer.parseInt(charge.group(1)),
                Integer.parseInt(charge.group(2)));
        LineType type = charge.group(6).isEmpty() ? LineType.EXPENSE : LineType.INCOME;
        String text = charge.group(3);
        String description = charge.group(4) == null ? text : "%s - Parcela %d/%d".formatted(text,
                Integer.parseInt(charge.group(4)), Integer.parseInt(charge.group(5)));
        boolean payment = type == LineType.INCOME && (text.startsWith("PAGAMENTO") || text.contains("FATURA"));
        return new ParsedLine(date, type, amount, description, payment ? null : text,
                type == LineType.EXPENSE ? PaymentType.CREDIT : null,
                payment ? LineKind.CARD_BILL : LineKind.REGULAR, "CARTAO " + description);
    }

    private static LocalDate date(String day, String month, String shortYear) {
        return LocalDate.of(2000 + Integer.parseInt(shortYear), Integer.parseInt(month), Integer.parseInt(day));
    }
}
