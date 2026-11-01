package dev.danilosantos.bookkeeper.expense;

import dev.danilosantos.bookkeeper.auth.dto.LoginRequest;
import dev.danilosantos.bookkeeper.auth.dto.TokenResponse;
import dev.danilosantos.bookkeeper.category.dto.CategoryRequest;
import dev.danilosantos.bookkeeper.category.dto.CategoryResponse;
import dev.danilosantos.bookkeeper.expense.dto.CreateExpenseRequest;
import dev.danilosantos.bookkeeper.expense.dto.ExpenseResponse;
import dev.danilosantos.bookkeeper.expense.entity.PaymentType;
import dev.danilosantos.bookkeeper.user.dto.CreateUserRequest;
import dev.danilosantos.bookkeeper.user.dto.UserResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
class ExpenseControllerTest {

    @Autowired
    private TestRestTemplate restTemplate;

    private String registerAndLogin(String email) {
        ResponseEntity<UserResponse> registered = restTemplate.postForEntity(
                "/users", new CreateUserRequest("Test User", email, "password123"), UserResponse.class);
        assertThat(registered.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        ResponseEntity<TokenResponse> response = restTemplate.postForEntity(
                "/auth/login", new LoginRequest(email, "password123"), TokenResponse.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return response.getBody().accessToken();
    }

    private HttpHeaders authHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return headers;
    }

    private HttpHeaders jsonAuthHeaders(String token) {
        HttpHeaders headers = authHeaders(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    private CreateExpenseRequest createRequest(BigDecimal amount, PaymentType paymentType, Long categoryId) {
        return new CreateExpenseRequest(amount, paymentType, null, null, null, null, categoryId);
    }

    private ExpenseResponse createExpense(String token, CreateExpenseRequest request) {
        ResponseEntity<ExpenseResponse> response = restTemplate.exchange(
                "/expenses", HttpMethod.POST, new HttpEntity<>(request, authHeaders(token)), ExpenseResponse.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getHeaders().getLocation()).hasPath("/expenses/" + response.getBody().id());
        return response.getBody();
    }

    private CategoryResponse createCategory(String token, String name) {
        ResponseEntity<CategoryResponse> response = restTemplate.exchange(
                "/categories", HttpMethod.POST, new HttpEntity<>(new CategoryRequest(name), authHeaders(token)),
                CategoryResponse.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return response.getBody();
    }

    private ResponseEntity<ExpenseResponse> patch(String token, Long id, String json) {
        return restTemplate.exchange("/expenses/" + id, HttpMethod.PATCH,
                new HttpEntity<>(json, jsonAuthHeaders(token)), ExpenseResponse.class);
    }

    private ExpenseResponse get(String token, Long id) {
        ResponseEntity<ExpenseResponse> response = restTemplate.exchange(
                "/expenses/" + id, HttpMethod.GET, new HttpEntity<>(authHeaders(token)), ExpenseResponse.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return response.getBody();
    }

    @Test
    void filtersExpensesByPaidAtPeriodWithBothDaysInclusive() {
        String token = registerAndLogin("expense-period@example.com");
        ExpenseResponse first = createExpense(token, new CreateExpenseRequest(BigDecimal.ONE, null, null, null, null,
                LocalDateTime.of(2026, 10, 1, 0, 0), null));
        ExpenseResponse last = createExpense(token, new CreateExpenseRequest(BigDecimal.TWO, null, null, null, null,
                LocalDateTime.of(2026, 10, 31, 23, 30), null));
        createExpense(token, new CreateExpenseRequest(BigDecimal.TEN, null, null, null, null,
                LocalDateTime.of(2026, 11, 1, 0, 0), null));
        createExpense(token, createRequest(BigDecimal.TEN, null, null));

        ResponseEntity<ExpenseResponse[]> response = restTemplate.exchange("/expenses?from=2026-10-01&to=2026-10-31",
                HttpMethod.GET, new HttpEntity<>(authHeaders(token)), ExpenseResponse[].class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).extracting(ExpenseResponse::id).containsExactly(first.id(), last.id());
    }

    @Test
    void rejectsInvertedExpensePeriod() {
        String token = registerAndLogin("expense-period-inverted@example.com");

        ResponseEntity<String> response = restTemplate.exchange("/expenses?from=2026-10-31&to=2026-10-01",
                HttpMethod.GET, new HttpEntity<>(authHeaders(token)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).contains("\"code\":\"INVALID_DATE_RANGE\"");
    }

    @Test
    void rejectsExpenseEndpointsWithoutToken() {
        ResponseEntity<String> response = restTemplate.getForEntity("/expenses", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void createsAndFindsCompleteExpense() {
        String token = registerAndLogin("expense-complete@example.com");
        CategoryResponse category = createCategory(token, "Mercado");

        ExpenseResponse created = createExpense(token, new CreateExpenseRequest(
                new BigDecimal("120.00"), PaymentType.PIX, new BigDecimal("3.15"),
                "Supermercado Central", "Compras do mês", LocalDateTime.of(2026, 10, 12, 14, 35, 20), category.id()));

        ExpenseResponse found = get(token, created.id());
        assertThat(found.amount()).isEqualByComparingTo("120.00");
        assertThat(found.paymentType()).isEqualTo(PaymentType.PIX);
        assertThat(found.fees()).isEqualByComparingTo("3.15");
        assertThat(found.location()).isEqualTo("Supermercado Central");
        assertThat(found.description()).isEqualTo("Compras do mês");
        assertThat(found.paidAt()).isEqualTo(LocalDateTime.of(2026, 10, 12, 14, 35, 20));
        assertThat(found.categoryId()).isEqualTo(category.id());
    }

    @Test
    void createsIncompleteExpenseFromEmptyBody() {
        String token = registerAndLogin("expense-incomplete@example.com");

        ResponseEntity<ExpenseResponse> response = restTemplate.exchange(
                "/expenses", HttpMethod.POST, new HttpEntity<>("{}", jsonAuthHeaders(token)), ExpenseResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody().id()).isNotNull();
        assertThat(response.getBody().amount()).isNull();
        assertThat(response.getBody().paymentType()).isNull();
        assertThat(response.getBody().paidAt()).isNull();
        assertThat(response.getBody().categoryId()).isNull();
    }

    @Test
    void rejectsUnknownPaymentType() {
        String token = registerAndLogin("expense-bad-type@example.com");

        ResponseEntity<String> response = restTemplate.exchange(
                "/expenses", HttpMethod.POST,
                new HttpEntity<>("{\"paymentType\":\"CASH\"}", jsonAuthHeaders(token)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void rejectsCategoryOwnedByAnotherUser() {
        String ownerToken = registerAndLogin("expense-cat-owner@example.com");
        String intruderToken = registerAndLogin("expense-cat-intruder@example.com");
        CategoryResponse foreign = createCategory(ownerToken, "Privada");

        ResponseEntity<String> response = restTemplate.exchange(
                "/expenses", HttpMethod.POST,
                new HttpEntity<>(createRequest(BigDecimal.ONE, null, foreign.id()), authHeaders(intruderToken)),
                String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void listsOnlyOwnExpenses() {
        String ownerToken = registerAndLogin("expense-list-owner@example.com");
        String otherToken = registerAndLogin("expense-list-other@example.com");
        ExpenseResponse mine = createExpense(ownerToken, createRequest(BigDecimal.TEN, null, null));
        createExpense(otherToken, createRequest(BigDecimal.ONE, null, null));

        ResponseEntity<ExpenseResponse[]> response = restTemplate.exchange(
                "/expenses", HttpMethod.GET, new HttpEntity<>(authHeaders(ownerToken)), ExpenseResponse[].class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).extracting(ExpenseResponse::id).containsExactly(mine.id());
    }

    @Test
    void patchChangesOnlySentFieldsInASingleRequest() {
        String token = registerAndLogin("expense-patch@example.com");
        CategoryResponse category = createCategory(token, "Lazer");
        ExpenseResponse created = createExpense(token, new CreateExpenseRequest(
                new BigDecimal("50.00"), PaymentType.DEBIT, null, "Cinema", "Ingresso", LocalDateTime.of(2026, 10, 1, 14, 35, 20), null));

        ResponseEntity<ExpenseResponse> response = patch(token, created.id(),
                "{\"paymentType\":\"CREDIT\",\"fees\":4.99,\"paidAt\":\"2026-10-05T18:42:10\",\"categoryId\":"
                        + category.id() + "}");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        ExpenseResponse body = response.getBody();
        assertThat(body.paymentType()).isEqualTo(PaymentType.CREDIT);
        assertThat(body.fees()).isEqualByComparingTo("4.99");
        assertThat(body.paidAt()).isEqualTo(LocalDateTime.of(2026, 10, 5, 18, 42, 10));
        assertThat(body.categoryId()).isEqualTo(category.id());
        assertThat(body.amount()).isEqualByComparingTo("50.00");
        assertThat(body.location()).isEqualTo("Cinema");
        assertThat(body.description()).isEqualTo("Ingresso");
    }

    @Test
    void patchWithExplicitNullClearsOnlyThatField() {
        String token = registerAndLogin("expense-patch-null@example.com");
        ExpenseResponse created = createExpense(token, new CreateExpenseRequest(
                new BigDecimal("8.00"), PaymentType.PIX, null, "Padaria", "Pão", null, null));

        ResponseEntity<ExpenseResponse> response = patch(token, created.id(), "{\"description\":null}");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        ExpenseResponse persisted = get(token, created.id());
        assertThat(persisted.description()).isNull();
        assertThat(persisted.location()).isEqualTo("Padaria");
        assertThat(persisted.amount()).isEqualByComparingTo("8.00");
        assertThat(persisted.paymentType()).isEqualTo(PaymentType.PIX);
    }

    @Test
    void paidAtKeepsTheWallClockTimeAsSentWithoutTimezoneShift() {
        String token = registerAndLogin("expense-paid-at@example.com");
        HttpHeaders headers = jsonAuthHeaders(token);

        ResponseEntity<ExpenseResponse> created = restTemplate.exchange("/expenses", HttpMethod.POST,
                new HttpEntity<>("{\"paidAt\":\"2026-10-31T23:30:15\"}", headers), ExpenseResponse.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        ResponseEntity<String> raw = restTemplate.exchange("/expenses/" + created.getBody().id(), HttpMethod.GET,
                new HttpEntity<>(authHeaders(token)), String.class);
        assertThat(raw.getBody()).contains("\"paidAt\":\"2026-10-31T23:30:15\"");
    }

    @Test
    void rejectsPaidAtWithoutTime() {
        String token = registerAndLogin("expense-paid-at-date-only@example.com");

        ResponseEntity<String> response = restTemplate.exchange("/expenses", HttpMethod.POST,
                new HttpEntity<>("{\"paidAt\":\"2026-10-31\"}", jsonAuthHeaders(token)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void putIsNoLongerSupported() {
        String token = registerAndLogin("expense-put@example.com");
        ExpenseResponse created = createExpense(token, createRequest(BigDecimal.ONE, null, null));

        ResponseEntity<String> response = restTemplate.exchange("/expenses/" + created.id(), HttpMethod.PUT,
                new HttpEntity<>("{}", jsonAuthHeaders(token)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
    }

    @Test
    void cannotReachAnotherUsersExpense() {
        String ownerToken = registerAndLogin("expense-victim@example.com");
        String intruderToken = registerAndLogin("expense-intruder@example.com");
        ExpenseResponse created = createExpense(ownerToken, createRequest(BigDecimal.TEN, PaymentType.DEBIT, null));
        String url = "/expenses/" + created.id();

        ResponseEntity<String> get = restTemplate.exchange(
                url, HttpMethod.GET, new HttpEntity<>(authHeaders(intruderToken)), String.class);
        ResponseEntity<String> patch = restTemplate.exchange(
                url, HttpMethod.PATCH, new HttpEntity<>("{\"amount\":null}", jsonAuthHeaders(intruderToken)),
                String.class);
        ResponseEntity<String> delete = restTemplate.exchange(
                url, HttpMethod.DELETE, new HttpEntity<>(authHeaders(intruderToken)), String.class);

        assertThat(get.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(patch.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(delete.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        ExpenseResponse ownerView = get(ownerToken, created.id());
        assertThat(ownerView.amount()).isEqualByComparingTo("10");
        assertThat(ownerView.paymentType()).isEqualTo(PaymentType.DEBIT);
    }

    @Test
    void deletingCategoryUnlinksItFromExpenses() {
        String token = registerAndLogin("expense-category-delete@example.com");
        CategoryResponse category = createCategory(token, "Temporária");
        ExpenseResponse created = createExpense(token, createRequest(BigDecimal.ONE, null, category.id()));

        ResponseEntity<Void> deleteResponse = restTemplate.exchange("/categories/" + category.id(),
                HttpMethod.DELETE, new HttpEntity<>(authHeaders(token)), Void.class);
        assertThat(deleteResponse.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        assertThat(get(token, created.id()).categoryId()).isNull();
    }

    @Test
    void deletesOwnExpenseAndItBecomesInaccessible() {
        String token = registerAndLogin("expense-delete@example.com");
        ExpenseResponse created = createExpense(token, createRequest(BigDecimal.ONE, null, null));
        String url = "/expenses/" + created.id();

        ResponseEntity<Void> deleteResponse = restTemplate.exchange(
                url, HttpMethod.DELETE, new HttpEntity<>(authHeaders(token)), Void.class);
        assertThat(deleteResponse.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        ResponseEntity<String> getAfterDelete = restTemplate.exchange(
                url, HttpMethod.GET, new HttpEntity<>(authHeaders(token)), String.class);
        assertThat(getAfterDelete.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }
}
