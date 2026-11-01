package dev.danilosantos.bookkeeper.income;

import dev.danilosantos.bookkeeper.auth.dto.LoginRequest;
import dev.danilosantos.bookkeeper.auth.dto.TokenResponse;
import dev.danilosantos.bookkeeper.category.dto.CategoryRequest;
import dev.danilosantos.bookkeeper.category.dto.CategoryResponse;
import dev.danilosantos.bookkeeper.income.dto.CreateIncomeRequest;
import dev.danilosantos.bookkeeper.income.dto.IncomeResponse;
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
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
class IncomeControllerTest {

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

    private CreateIncomeRequest createRequest(BigDecimal amount, Long categoryId) {
        return new CreateIncomeRequest(amount, null, null, categoryId);
    }

    private IncomeResponse createIncome(String token, CreateIncomeRequest request) {
        ResponseEntity<IncomeResponse> response = restTemplate.exchange(
                "/incomes", HttpMethod.POST, new HttpEntity<>(request, authHeaders(token)), IncomeResponse.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getHeaders().getLocation()).hasPath("/incomes/" + response.getBody().id());
        return response.getBody();
    }

    private CategoryResponse createCategory(String token, String name) {
        ResponseEntity<CategoryResponse> response = restTemplate.exchange(
                "/categories", HttpMethod.POST, new HttpEntity<>(new CategoryRequest(name), authHeaders(token)),
                CategoryResponse.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return response.getBody();
    }

    private ResponseEntity<IncomeResponse> patch(String token, Long id, String json) {
        return restTemplate.exchange("/incomes/" + id, HttpMethod.PATCH,
                new HttpEntity<>(json, jsonAuthHeaders(token)), IncomeResponse.class);
    }

    private IncomeResponse get(String token, Long id) {
        ResponseEntity<IncomeResponse> response = restTemplate.exchange(
                "/incomes/" + id, HttpMethod.GET, new HttpEntity<>(authHeaders(token)), IncomeResponse.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return response.getBody();
    }

    @Test
    void filtersIncomesByReceivedOnPeriodWithBothEndsInclusive() {
        String token = registerAndLogin("income-period@example.com");
        IncomeResponse first = createIncome(token,
                new CreateIncomeRequest(BigDecimal.ONE, null, LocalDate.of(2026, 10, 1), null));
        IncomeResponse last = createIncome(token,
                new CreateIncomeRequest(BigDecimal.TWO, null, LocalDate.of(2026, 10, 31), null));
        createIncome(token, new CreateIncomeRequest(BigDecimal.TEN, null, LocalDate.of(2026, 11, 1), null));

        ResponseEntity<IncomeResponse[]> response = restTemplate.exchange("/incomes?from=2026-10-01&to=2026-10-31",
                HttpMethod.GET, new HttpEntity<>(authHeaders(token)), IncomeResponse[].class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).extracting(IncomeResponse::id).containsExactly(first.id(), last.id());
    }

    @Test
    void rejectsHalfOpenIncomePeriod() {
        String token = registerAndLogin("income-period-half@example.com");

        ResponseEntity<String> response = restTemplate.exchange("/incomes?from=2026-10-01", HttpMethod.GET,
                new HttpEntity<>(authHeaders(token)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).contains("\"code\":\"INVALID_DATE_RANGE\"");
    }

    @Test
    void rejectsIncomeEndpointsWithoutToken() {
        ResponseEntity<String> response = restTemplate.getForEntity("/incomes", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void createsAndFindsCompleteIncome() {
        String token = registerAndLogin("income-complete@example.com");
        CategoryResponse category = createCategory(token, "Salário");

        IncomeResponse created = createIncome(token, new CreateIncomeRequest(
                new BigDecimal("5400.00"), "Empresa X", LocalDate.of(2026, 10, 5), category.id()));

        IncomeResponse found = get(token, created.id());
        assertThat(found.amount()).isEqualByComparingTo("5400.00");
        assertThat(found.source()).isEqualTo("Empresa X");
        assertThat(found.receivedOn()).isEqualTo(LocalDate.of(2026, 10, 5));
        assertThat(found.categoryId()).isEqualTo(category.id());
    }

    @Test
    void createsIncompleteIncomeFromEmptyBody() {
        String token = registerAndLogin("income-incomplete@example.com");

        ResponseEntity<IncomeResponse> response = restTemplate.exchange(
                "/incomes", HttpMethod.POST, new HttpEntity<>("{}", jsonAuthHeaders(token)), IncomeResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody().id()).isNotNull();
        assertThat(response.getBody().amount()).isNull();
        assertThat(response.getBody().source()).isNull();
        assertThat(response.getBody().receivedOn()).isNull();
        assertThat(response.getBody().categoryId()).isNull();
    }

    @Test
    void receivedOnIsDateOnlyInJson() {
        String token = registerAndLogin("income-received-on@example.com");

        ResponseEntity<IncomeResponse> created = restTemplate.exchange("/incomes", HttpMethod.POST,
                new HttpEntity<>("{\"receivedOn\":\"2026-10-31\"}", jsonAuthHeaders(token)), IncomeResponse.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        ResponseEntity<String> raw = restTemplate.exchange("/incomes/" + created.getBody().id(), HttpMethod.GET,
                new HttpEntity<>(authHeaders(token)), String.class);
        assertThat(raw.getBody()).contains("\"receivedOn\":\"2026-10-31\"");
    }

    @Test
    void rejectsCategoryOwnedByAnotherUser() {
        String ownerToken = registerAndLogin("income-cat-owner@example.com");
        String intruderToken = registerAndLogin("income-cat-intruder@example.com");
        CategoryResponse foreign = createCategory(ownerToken, "Privada");

        ResponseEntity<String> response = restTemplate.exchange(
                "/incomes", HttpMethod.POST,
                new HttpEntity<>(createRequest(BigDecimal.ONE, foreign.id()), authHeaders(intruderToken)),
                String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void listsOnlyOwnIncomes() {
        String ownerToken = registerAndLogin("income-list-owner@example.com");
        String otherToken = registerAndLogin("income-list-other@example.com");
        IncomeResponse mine = createIncome(ownerToken, createRequest(BigDecimal.TEN, null));
        createIncome(otherToken, createRequest(BigDecimal.ONE, null));

        ResponseEntity<IncomeResponse[]> response = restTemplate.exchange(
                "/incomes", HttpMethod.GET, new HttpEntity<>(authHeaders(ownerToken)), IncomeResponse[].class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).extracting(IncomeResponse::id).containsExactly(mine.id());
    }

    @Test
    void patchChangesOnlySentFieldsAndClearsExplicitNulls() {
        String token = registerAndLogin("income-patch@example.com");
        IncomeResponse created = createIncome(token, new CreateIncomeRequest(
                new BigDecimal("300.00"), "Freela", LocalDate.of(2026, 10, 1), null));

        ResponseEntity<IncomeResponse> response = patch(token, created.id(),
                "{\"amount\":350.00,\"source\":null}");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        IncomeResponse persisted = get(token, created.id());
        assertThat(persisted.amount()).isEqualByComparingTo("350.00");
        assertThat(persisted.source()).isNull();
        assertThat(persisted.receivedOn()).isEqualTo(LocalDate.of(2026, 10, 1));
    }

    @Test
    void cannotReachAnotherUsersIncome() {
        String ownerToken = registerAndLogin("income-victim@example.com");
        String intruderToken = registerAndLogin("income-intruder@example.com");
        IncomeResponse created = createIncome(ownerToken, createRequest(BigDecimal.TEN, null));
        String url = "/incomes/" + created.id();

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
        assertThat(get(ownerToken, created.id()).amount()).isEqualByComparingTo("10");
    }

    @Test
    void deletingCategoryUnlinksItFromIncomes() {
        String token = registerAndLogin("income-category-delete@example.com");
        CategoryResponse category = createCategory(token, "Temporária");
        IncomeResponse created = createIncome(token, createRequest(BigDecimal.ONE, category.id()));

        ResponseEntity<Void> deleteResponse = restTemplate.exchange("/categories/" + category.id(),
                HttpMethod.DELETE, new HttpEntity<>(authHeaders(token)), Void.class);
        assertThat(deleteResponse.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        assertThat(get(token, created.id()).categoryId()).isNull();
    }

    @Test
    void deletesOwnIncomeAndItBecomesInaccessible() {
        String token = registerAndLogin("income-delete@example.com");
        IncomeResponse created = createIncome(token, createRequest(BigDecimal.ONE, null));
        String url = "/incomes/" + created.id();

        ResponseEntity<Void> deleteResponse = restTemplate.exchange(
                url, HttpMethod.DELETE, new HttpEntity<>(authHeaders(token)), Void.class);
        assertThat(deleteResponse.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        ResponseEntity<String> getAfterDelete = restTemplate.exchange(
                url, HttpMethod.GET, new HttpEntity<>(authHeaders(token)), String.class);
        assertThat(getAfterDelete.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }
}
