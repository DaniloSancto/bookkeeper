package dev.danilosantos.bookkeeper.statement.dto;

import java.util.List;

public record ImportStatementRequest(List<ImportStatementLineRequest> lines) {
}
