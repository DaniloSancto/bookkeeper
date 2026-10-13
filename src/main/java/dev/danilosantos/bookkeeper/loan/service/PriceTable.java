package dev.danilosantos.bookkeeper.loan.service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/**
 * Tabela Price (fixed installments, compound interest). Only a starting point for a loan whose
 * bank table wasn't provided — the bank's real figures (IOF, insurance, daily pro-rata) differ,
 * so the generated installments are meant to be replaced by the bank's numbers.
 */
public final class PriceTable {

    private static final MathContext MC = MathContext.DECIMAL64;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private PriceTable() {
    }

    /** {@code monthlyRatePercent} as a percentage: 5 means 5% a.m. */
    public static BigDecimal installmentAmount(BigDecimal principal, BigDecimal monthlyRatePercent, int installments) {
        if (monthlyRatePercent.signum() == 0) {
            return principal.divide(BigDecimal.valueOf(installments), 2, RoundingMode.HALF_EVEN);
        }
        BigDecimal rate = monthlyRatePercent.divide(HUNDRED, MC);
        BigDecimal discount = BigDecimal.ONE.subtract(BigDecimal.ONE.divide(BigDecimal.ONE.add(rate).pow(installments, MC), MC));
        return principal.multiply(rate, MC).divide(discount, MC).setScale(2, RoundingMode.HALF_EVEN);
    }
}
