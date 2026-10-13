package dev.danilosantos.bookkeeper.loan.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * PATCH body for one installment, same {@code hasX()} pattern as the other PATCH requests.
 * Schedule fields fix a typo against the bank's table; payment fields only apply to a paid
 * installment and are mirrored on its expense. None of them can be cleared — to reopen a paid
 * installment, delete its payment.
 */
public class UpdateInstallmentRequest {

    private LocalDate dueOn;
    private boolean dueOnSet;

    private BigDecimal scheduledAmount;
    private boolean scheduledAmountSet;

    private BigDecimal paidAmount;
    private boolean paidAmountSet;

    private LocalDateTime paidAt;
    private boolean paidAtSet;

    public LocalDate getDueOn() {
        return dueOn;
    }

    public void setDueOn(LocalDate dueOn) {
        this.dueOn = dueOn;
        this.dueOnSet = true;
    }

    public boolean hasDueOn() {
        return dueOnSet;
    }

    public BigDecimal getScheduledAmount() {
        return scheduledAmount;
    }

    public void setScheduledAmount(BigDecimal scheduledAmount) {
        this.scheduledAmount = scheduledAmount;
        this.scheduledAmountSet = true;
    }

    public boolean hasScheduledAmount() {
        return scheduledAmountSet;
    }

    public BigDecimal getPaidAmount() {
        return paidAmount;
    }

    public void setPaidAmount(BigDecimal paidAmount) {
        this.paidAmount = paidAmount;
        this.paidAmountSet = true;
    }

    public boolean hasPaidAmount() {
        return paidAmountSet;
    }

    public LocalDateTime getPaidAt() {
        return paidAt;
    }

    public void setPaidAt(LocalDateTime paidAt) {
        this.paidAt = paidAt;
        this.paidAtSet = true;
    }

    public boolean hasPaidAt() {
        return paidAtSet;
    }
}
