package dev.danilosantos.bookkeeper.loan.controller;

import dev.danilosantos.bookkeeper.loan.dto.CreateLoanRequest;
import dev.danilosantos.bookkeeper.loan.dto.LoanInstallmentResponse;
import dev.danilosantos.bookkeeper.loan.dto.LoanPreviewResponse;
import dev.danilosantos.bookkeeper.loan.dto.LoanResponse;
import dev.danilosantos.bookkeeper.loan.dto.PayInstallmentRequest;
import dev.danilosantos.bookkeeper.loan.dto.UpdateInstallmentRequest;
import dev.danilosantos.bookkeeper.loan.service.LoanService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/loans")
public class LoanController {

    private final LoanService loanService;

    public LoanController(LoanService loanService) {
        this.loanService = loanService;
    }

    @PostMapping
    public ResponseEntity<LoanResponse> create(@AuthenticationPrincipal Jwt jwt,
                                               @RequestBody CreateLoanRequest request) {
        LoanResponse created = loanService.create(jwt.getSubject(), request);
        return ResponseEntity.created(URI.create("/loans/" + created.id())).body(created);
    }

    @PostMapping("/preview")
    public LoanPreviewResponse preview(@RequestBody CreateLoanRequest request) {
        return loanService.preview(request);
    }

    @GetMapping
    public List<LoanResponse> findAll(@AuthenticationPrincipal Jwt jwt) {
        return loanService.findAll(jwt.getSubject());
    }

    @GetMapping("/{id}")
    public LoanResponse findById(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return loanService.findById(jwt.getSubject(), id);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                                       @RequestParam(defaultValue = "false") boolean cascade) {
        loanService.delete(jwt.getSubject(), id, cascade);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/installments/{number}/payment")
    public LoanInstallmentResponse pay(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                                       @PathVariable Integer number, @RequestBody PayInstallmentRequest request) {
        return loanService.payInstallment(jwt.getSubject(), id, number, request);
    }

    @DeleteMapping("/{id}/installments/{number}/payment")
    public ResponseEntity<Void> undoPayment(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                                            @PathVariable Integer number) {
        loanService.undoPayment(jwt.getSubject(), id, number);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/installments/{number}")
    public LoanInstallmentResponse updateInstallment(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                                                     @PathVariable Integer number,
                                                     @RequestBody UpdateInstallmentRequest request) {
        return loanService.updateInstallment(jwt.getSubject(), id, number, request);
    }
}
