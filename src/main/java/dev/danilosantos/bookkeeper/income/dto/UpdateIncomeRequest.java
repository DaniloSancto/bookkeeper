package dev.danilosantos.bookkeeper.income.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * PATCH body. Jackson only calls a setter for properties present in the JSON, so each
 * {@code hasX()} tells "not sent" (leave untouched) apart from an explicit {@code null}
 * (clear the field). A record can't do this: absent and null deserialize the same way.
 */
public class UpdateIncomeRequest {

    private BigDecimal amount;
    private boolean amountSet;

    private String source;
    private boolean sourceSet;

    private LocalDate receivedOn;
    private boolean receivedOnSet;

    private Long categoryId;
    private boolean categoryIdSet;

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
        this.amountSet = true;
    }

    public boolean hasAmount() {
        return amountSet;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
        this.sourceSet = true;
    }

    public boolean hasSource() {
        return sourceSet;
    }

    public LocalDate getReceivedOn() {
        return receivedOn;
    }

    public void setReceivedOn(LocalDate receivedOn) {
        this.receivedOn = receivedOn;
        this.receivedOnSet = true;
    }

    public boolean hasReceivedOn() {
        return receivedOnSet;
    }

    public Long getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(Long categoryId) {
        this.categoryId = categoryId;
        this.categoryIdSet = true;
    }

    public boolean hasCategoryId() {
        return categoryIdSet;
    }
}
