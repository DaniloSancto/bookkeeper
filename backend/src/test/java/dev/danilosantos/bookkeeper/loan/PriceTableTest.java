package dev.danilosantos.bookkeeper.loan;

import dev.danilosantos.bookkeeper.loan.service.PriceTable;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class PriceTableTest {

    @Test
    void computesFixedInstallmentWithCompoundInterest() {
        BigDecimal installment = PriceTable.installmentAmount(new BigDecimal("5000.00"), new BigDecimal("10"), 10);

        assertThat(installment).isEqualByComparingTo("813.73");
    }

    @Test
    void zeroRateSplitsPrincipalEvenly() {
        BigDecimal installment = PriceTable.installmentAmount(new BigDecimal("1200.00"), BigDecimal.ZERO, 12);

        assertThat(installment).isEqualByComparingTo("100.00");
    }

    @Test
    void roundsToCents() {
        BigDecimal installment = PriceTable.installmentAmount(new BigDecimal("1000.00"), new BigDecimal("5"), 3);

        assertThat(installment.scale()).isEqualTo(2);
        assertThat(installment).isEqualByComparingTo("367.21");
    }
}
