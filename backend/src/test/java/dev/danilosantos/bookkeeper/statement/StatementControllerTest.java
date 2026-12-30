package dev.danilosantos.bookkeeper.statement;

import dev.danilosantos.bookkeeper.auth.dto.LoginRequest;
import dev.danilosantos.bookkeeper.auth.dto.TokenResponse;
import dev.danilosantos.bookkeeper.category.dto.CategoryRequest;
import dev.danilosantos.bookkeeper.category.dto.CategoryResponse;
import dev.danilosantos.bookkeeper.expense.dto.ExpenseResponse;
import dev.danilosantos.bookkeeper.expense.entity.PaymentType;
import dev.danilosantos.bookkeeper.income.dto.CreateIncomeRequest;
import dev.danilosantos.bookkeeper.income.dto.IncomeResponse;
import dev.danilosantos.bookkeeper.statement.dto.ImportStatementLineRequest;
import dev.danilosantos.bookkeeper.statement.dto.ImportStatementRequest;
import dev.danilosantos.bookkeeper.statement.dto.ImportStatementResponse;
import dev.danilosantos.bookkeeper.statement.dto.StatementLineResponse;
import dev.danilosantos.bookkeeper.statement.dto.StatementPreviewResponse;
import dev.danilosantos.bookkeeper.statement.service.parser.Bank;
import dev.danilosantos.bookkeeper.statement.service.parser.LineKind;
import dev.danilosantos.bookkeeper.user.dto.CreateUserRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
class StatementControllerTest {

    @Autowired
    private TestRestTemplate restTemplate;

    private String registerAndLogin(String email) {
        ResponseEntity<Void> registered = restTemplate.postForEntity(
                "/users", new CreateUserRequest("Statement User", email, "password123"), Void.class);
        assertThat(registered.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return restTemplate.postForEntity("/auth/login", new LoginRequest(email, "password123"), TokenResponse.class)
                .getBody().accessToken();
    }

    private HttpHeaders authHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return headers;
    }

    private <T> ResponseEntity<T> upload(String token, byte[] pdf, String password, Class<T> type) {
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", new ByteArrayResource(pdf) {
            @Override
            public String getFilename() {
                return "statement.pdf";
            }
        });
        if (password != null) {
            body.add("password", password);
        }
        HttpHeaders headers = authHeaders(token);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        return restTemplate.exchange("/statements/preview", HttpMethod.POST, new HttpEntity<>(body, headers), type);
    }

    private StatementPreviewResponse preview(String token, byte[] pdf) {
        ResponseEntity<StatementPreviewResponse> response = upload(token, pdf, null, StatementPreviewResponse.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return response.getBody();
    }

    private <T> ResponseEntity<T> importLines(String token, List<ImportStatementLineRequest> lines, Class<T> type) {
        return restTemplate.exchange("/statements/import", HttpMethod.POST,
                new HttpEntity<>(new ImportStatementRequest(lines), authHeaders(token)), type);
    }

    private static ImportStatementLineRequest confirm(StatementLineResponse line, Long categoryId) {
        return new ImportStatementLineRequest(line.fingerprint(), line.type(), line.date(), line.amount(),
                line.description(), line.paymentType(), categoryId, line.merchantKey());
    }

    private CategoryResponse createCategory(String token, String name) {
        return restTemplate.exchange("/categories", HttpMethod.POST,
                new HttpEntity<>(new CategoryRequest(name), authHeaders(token)), CategoryResponse.class).getBody();
    }

    private <T> List<T> list(String token, String path, Class<T[]> type) {
        return List.of(restTemplate.exchange(path, HttpMethod.GET, new HttpEntity<>(authHeaders(token)), type)
                .getBody());
    }

    @Test
    void previewReadsAStatementPdfWithoutSavingAnything() {
        String token = registerAndLogin("statement-preview@example.com");

        StatementPreviewResponse preview = preview(token, TestPdfs.withText(Fixtures.text("nubank-account.txt")));

        assertThat(preview.bank()).isEqualTo(Bank.NUBANK);
        assertThat(preview.reconciled()).isTrue();
        assertThat(preview.lines()).hasSize(8).noneMatch(StatementLineResponse::duplicate);
        assertThat(list(token, "/expenses", ExpenseResponse[].class)).isEmpty();
    }

    @Test
    void importCreatesTheConfirmedLinesAndALaterPreviewFlagsThemAsDuplicates() {
        String token = registerAndLogin("statement-import@example.com");
        Long mercado = createCategory(token, "Mercado").id();
        byte[] pdf = TestPdfs.withText(Fixtures.text("santander-account.txt"));
        List<StatementLineResponse> lines = preview(token, pdf).lines();
        List<StatementLineResponse> regular = lines.stream().filter(l -> l.kind() == LineKind.REGULAR).toList();

        ResponseEntity<ImportStatementResponse> imported = importLines(token,
                regular.stream().map(l -> confirm(l, mercado)).toList(), ImportStatementResponse.class);

        assertThat(imported.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(imported.getBody()).isEqualTo(new ImportStatementResponse(7, 2));
        assertThat(list(token, "/expenses", ExpenseResponse[].class))
                .extracting(ExpenseResponse::description, ExpenseResponse::amount, ExpenseResponse::paymentType,
                        ExpenseResponse::paidAt, ExpenseResponse::categoryId)
                .contains(org.assertj.core.groups.Tuple.tuple("POSTO FICTICIO", new BigDecimal("100.00"),
                        PaymentType.DEBIT, LocalDateTime.of(2026, 8, 31, 0, 0), mercado));
        assertThat(list(token, "/incomes", IncomeResponse[].class))
                .extracting(IncomeResponse::source)
                .containsExactly("LIQUIDO DE VENCIMENTO EMPRESA FICTICIA S/A", "REMUNERACAO APLICACAO AUTOMATICA");

        List<StatementLineResponse> again = preview(token, pdf).lines();
        assertThat(again).filteredOn(StatementLineResponse::duplicate).hasSize(regular.size());
        assertThat(again).filteredOn(l -> l.kind() != LineKind.REGULAR).noneMatch(StatementLineResponse::duplicate);
    }

    @Test
    void importsACardBillAsCreditExpensesAndFlagsThemOnTheNextPreview() {
        String token = registerAndLogin("statement-card-bill@example.com");
        // The test font has no U+2212 minus sign; the parser accepts both.
        byte[] pdf = TestPdfs.withText(Fixtures.text("nubank-card.txt").replace('−', '-'));
        StatementPreviewResponse preview = preview(token, pdf);
        assertThat(preview.reconciled()).isTrue();
        List<StatementLineResponse> regular =
                preview.lines().stream().filter(l -> l.kind() == LineKind.REGULAR).toList();

        ResponseEntity<ImportStatementResponse> imported = importLines(token,
                regular.stream().map(l -> confirm(l, null)).toList(), ImportStatementResponse.class);

        assertThat(imported.getBody()).isEqualTo(new ImportStatementResponse(8, 1));
        assertThat(list(token, "/expenses", ExpenseResponse[].class))
                .extracting(ExpenseResponse::paymentType).containsOnly(PaymentType.CREDIT);
        assertThat(preview(token, pdf).lines()).filteredOn(StatementLineResponse::duplicate).hasSize(9);
    }

    @Test
    void theNextPreviewSuggestsTheCategoryGivenToTheSameMerchantEvenIfRenamed() {
        String token = registerAndLogin("statement-suggestion@example.com");
        String otherToken = registerAndLogin("statement-suggestion-other@example.com");
        Long cafe = createCategory(token, "Café").id();
        byte[] pdf = TestPdfs.withText(Fixtures.text("nubank-card.txt").replace('−', '-'));
        StatementLineResponse coffee = preview(token, pdf).lines().get(1);
        assertThat(coffee.suggestedCategoryId()).isNull();
        importLines(token, List.of(new ImportStatementLineRequest(coffee.fingerprint(), coffee.type(), coffee.date(),
                coffee.amount(), "Cafezinho", coffee.paymentType(), cafe, coffee.merchantKey())), String.class);

        assertThat(preview(token, pdf).lines()).filteredOn(l -> l.suggestedCategoryId() != null)
                .extracting(StatementLineResponse::description, StatementLineResponse::suggestedCategoryId)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("Cafe Imaginario", cafe),
                        org.assertj.core.groups.Tuple.tuple("Cafe Imaginario", cafe));
        assertThat(preview(otherToken, pdf).lines()).allMatch(l -> l.suggestedCategoryId() == null);
    }

    @Test
    void aSalaryTypedInByHandIsFlaggedWhenTheStatementArrives() {
        String token = registerAndLogin("statement-manual-salary@example.com");
        restTemplate.exchange("/incomes", HttpMethod.POST, new HttpEntity<>(new CreateIncomeRequest(
                new BigDecimal("2500.00"), "Salário", LocalDate.of(2026, 9, 2), null), authHeaders(token)), String.class);

        assertThat(preview(token, TestPdfs.withText(Fixtures.text("santander-account.txt"))).lines())
                .filteredOn(StatementLineResponse::possibleDuplicate).singleElement()
                .extracting(StatementLineResponse::description)
                .isEqualTo("LIQUIDO DE VENCIMENTO EMPRESA FICTICIA S/A");
    }

    @Test
    void importIsAllOrNothingWhenALineReferencesAnotherUsersCategory() {
        String token = registerAndLogin("statement-rollback@example.com");
        String otherToken = registerAndLogin("statement-rollback-other@example.com");
        Long foreignCategory = createCategory(otherToken, "Alheia").id();
        List<StatementLineResponse> lines =
                preview(token, TestPdfs.withText(Fixtures.text("nubank-account.txt"))).lines();

        ResponseEntity<String> response = importLines(token,
                List.of(confirm(lines.get(1), null), confirm(lines.get(4), foreignCategory)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).contains("\"code\":\"CATEGORY_NOT_FOUND\"");
        assertThat(list(token, "/incomes", IncomeResponse[].class)).isEmpty();
    }

    @Test
    void importWithoutLinesIsRejected() {
        String token = registerAndLogin("statement-import-empty@example.com");

        ResponseEntity<String> response = importLines(token, List.of(), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).contains("\"code\":\"STATEMENT_IMPORT_INVALID\"");
    }

    @Test
    void aProtectedPdfNeedsItsPassword() {
        String token = registerAndLogin("statement-password@example.com");
        byte[] pdf = TestPdfs.withText(Fixtures.text("nubank-account.txt"), "12345");

        ResponseEntity<String> missing = upload(token, pdf, null, String.class);
        ResponseEntity<String> wrong = upload(token, pdf, "00000", String.class);
        ResponseEntity<StatementPreviewResponse> right = upload(token, pdf, "12345", StatementPreviewResponse.class);

        assertThat(missing.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(missing.getBody()).contains("\"code\":\"STATEMENT_PASSWORD_REQUIRED\"");
        assertThat(wrong.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(wrong.getBody()).contains("\"code\":\"STATEMENT_PASSWORD_INVALID\"");
        assertThat(right.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(right.getBody().lines()).hasSize(8);
    }

    @Test
    void aPdfOfAnotherLayoutIsUnrecognized() {
        String token = registerAndLogin("statement-unrecognized@example.com");

        ResponseEntity<String> response = upload(token, TestPdfs.withText("Banco Qualquer\nExtrato"), null,
                String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(response.getBody()).contains("\"code\":\"STATEMENT_UNRECOGNIZED\"");
    }

    @Test
    void aFileThatIsNotAPdfIsUnreadable() {
        String token = registerAndLogin("statement-unreadable@example.com");

        ResponseEntity<String> response = upload(token, "not a pdf".getBytes(StandardCharsets.UTF_8), null,
                String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(response.getBody()).contains("\"code\":\"STATEMENT_UNREADABLE\"");
    }

    @Test
    void requiresAuthentication() {
        ResponseEntity<String> response = upload(null, TestPdfs.withText("x"), null, String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }
}
