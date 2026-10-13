package dev.danilosantos.bookkeeper.expense.controller;

import dev.danilosantos.bookkeeper.expense.dto.CreateExpenseRequest;
import dev.danilosantos.bookkeeper.expense.dto.UpdateExpenseRequest;
import dev.danilosantos.bookkeeper.expense.dto.ExpenseResponse;
import dev.danilosantos.bookkeeper.expense.service.ExpenseService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/expenses")
public class ExpenseController {

    private final ExpenseService expenseService;

    public ExpenseController(ExpenseService expenseService) {
        this.expenseService = expenseService;
    }

    @PostMapping
    public ResponseEntity<ExpenseResponse> create(@AuthenticationPrincipal Jwt jwt,
                                                  @RequestBody CreateExpenseRequest request) {
        ExpenseResponse created = expenseService.create(jwt.getSubject(), request);
        return ResponseEntity.created(URI.create("/expenses/" + created.id())).body(created);
    }

    @GetMapping
    public List<ExpenseResponse> findAll(@AuthenticationPrincipal Jwt jwt) {
        return expenseService.findAll(jwt.getSubject());
    }

    @GetMapping("/{id}")
    public ExpenseResponse findById(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return expenseService.findById(jwt.getSubject(), id);
    }

    @PatchMapping("/{id}")
    public ExpenseResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                                  @RequestBody UpdateExpenseRequest request) {
        return expenseService.update(jwt.getSubject(), id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                                       @RequestParam(defaultValue = "false") boolean cascade) {
        expenseService.delete(jwt.getSubject(), id, cascade);
        return ResponseEntity.noContent().build();
    }
}
