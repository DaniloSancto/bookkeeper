package dev.danilosantos.bookkeeper.expense.dto;

import dev.danilosantos.bookkeeper.expense.entity.PaymentType;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * PATCH body. Jackson only calls a setter for properties present in the JSON, so each
 * {@code hasX()} tells "not sent" (leave untouched) apart from an explicit {@code null}
 * (clear the field). A record can't do this: absent and null deserialize the same way.
 */
public class UpdateExpenseRequest {

    private BigDecimal amount;
    private boolean amountSet;

    private PaymentType paymentType;
    private boolean paymentTypeSet;

    private BigDecimal fees;
    private boolean feesSet;

    private String location;
    private boolean locationSet;

    private String description;
    private boolean descriptionSet;

    private LocalDateTime paidAt;
    private boolean paidAtSet;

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

    public PaymentType getPaymentType() {
        return paymentType;
    }

    public void setPaymentType(PaymentType paymentType) {
        this.paymentType = paymentType;
        this.paymentTypeSet = true;
    }

    public boolean hasPaymentType() {
        return paymentTypeSet;
    }

    public BigDecimal getFees() {
        return fees;
    }

    public void setFees(BigDecimal fees) {
        this.fees = fees;
        this.feesSet = true;
    }

    public boolean hasFees() {
        return feesSet;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
        this.locationSet = true;
    }

    public boolean hasLocation() {
        return locationSet;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
        this.descriptionSet = true;
    }

    public boolean hasDescription() {
        return descriptionSet;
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
