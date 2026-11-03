package dev.danilosantos.bookkeeper.statement.controller;

import dev.danilosantos.bookkeeper.statement.dto.ImportStatementRequest;
import dev.danilosantos.bookkeeper.statement.dto.ImportStatementResponse;
import dev.danilosantos.bookkeeper.statement.dto.StatementPreviewResponse;
import dev.danilosantos.bookkeeper.statement.exception.StatementUnreadableException;
import dev.danilosantos.bookkeeper.statement.service.StatementService;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController
@RequestMapping("/statements")
public class StatementController {

    private final StatementService statementService;

    public StatementController(StatementService statementService) {
        this.statementService = statementService;
    }

    /** Multipart {@code file} (the statement PDF) and optional {@code password}. Saves nothing. */
    @PostMapping(path = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public StatementPreviewResponse preview(@AuthenticationPrincipal Jwt jwt, @RequestPart("file") MultipartFile file,
                                            @RequestParam(required = false) String password) {
        return statementService.preview(jwt.getSubject(), bytesOf(file), password);
    }

    @PostMapping("/import")
    public ImportStatementResponse importLines(@AuthenticationPrincipal Jwt jwt,
                                               @RequestBody ImportStatementRequest request) {
        return statementService.importLines(jwt.getSubject(), request);
    }

    private static byte[] bytesOf(MultipartFile file) {
        try {
            if (file.isEmpty()) {
                throw new StatementUnreadableException();
            }
            return file.getBytes();
        } catch (IOException e) {
            throw new StatementUnreadableException();
        }
    }
}
