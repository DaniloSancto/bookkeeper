package dev.danilosantos.bookkeeper.income.controller;

import dev.danilosantos.bookkeeper.common.range.DateRange;
import dev.danilosantos.bookkeeper.income.dto.CreateIncomeRequest;
import dev.danilosantos.bookkeeper.income.dto.IncomeResponse;
import dev.danilosantos.bookkeeper.income.dto.UpdateIncomeRequest;
import dev.danilosantos.bookkeeper.income.service.IncomeService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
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
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/incomes")
public class IncomeController {

    private final IncomeService incomeService;

    public IncomeController(IncomeService incomeService) {
        this.incomeService = incomeService;
    }

    @PostMapping
    public ResponseEntity<IncomeResponse> create(@AuthenticationPrincipal Jwt jwt,
                                                 @RequestBody CreateIncomeRequest request) {
        IncomeResponse created = incomeService.create(jwt.getSubject(), request);
        return ResponseEntity.created(URI.create("/incomes/" + created.id())).body(created);
    }

    /** {@code from}/{@code to} (inclusive, {@code yyyy-MM-dd}) filter by period; send both or neither. */
    @GetMapping
    public List<IncomeResponse> findAll(@AuthenticationPrincipal Jwt jwt,
                                        @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate from,
                                        @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate to) {
        if (from == null && to == null) {
            return incomeService.findAll(jwt.getSubject());
        }
        return incomeService.findAll(jwt.getSubject(), DateRange.of(from, to));
    }

    @GetMapping("/{id}")
    public IncomeResponse findById(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return incomeService.findById(jwt.getSubject(), id);
    }

    @PatchMapping("/{id}")
    public IncomeResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                                 @RequestBody UpdateIncomeRequest request) {
        return incomeService.update(jwt.getSubject(), id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                                       @RequestParam(defaultValue = "false") boolean cascade) {
        incomeService.delete(jwt.getSubject(), id, cascade);
        return ResponseEntity.noContent().build();
    }
}
