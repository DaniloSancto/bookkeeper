package dev.danilosantos.bookkeeper.loan.dto;

import java.util.List;

/** A generated table for the user to correct against the bank's before creating the loan with it. */
public record LoanPreviewResponse(List<InstallmentRequest> installments) {
}
