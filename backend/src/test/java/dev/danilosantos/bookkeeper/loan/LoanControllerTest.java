package dev.danilosantos.bookkeeper.loan;

import dev.danilosantos.bookkeeper.auth.dto.LoginRequest;
import dev.danilosantos.bookkeeper.auth.dto.TokenResponse;
import dev.danilosantos.bookkeeper.expense.dto.ExpenseResponse;
import dev.danilosantos.bookkeeper.expense.entity.PaymentType;
import dev.danilosantos.bookkeeper.income.dto.IncomeResponse;
import dev.danilosantos.bookkeeper.loan.dto.CreateLoanRequest;
import dev.danilosantos.bookkeeper.loan.dto.InstallmentRequest;
import dev.danilosantos.bookkeeper.loan.dto.LoanInstallmentResponse;
import dev.danilosantos.bookkeeper.loan.dto.LoanPreviewResponse;
import dev.danilosantos.bookkeeper.loan.dto.LoanResponse;
import dev.danilosantos.bookkeeper.loan.dto.PayInstallmentRequest;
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
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
class LoanControllerTest {

    private static final LocalDate CONTRACTED_ON = LocalDate.of(2026, 10, 1);
    private static final LocalDateTime PAID_AT = LocalDateTime.of(2026, 11, 1, 9, 15, 0);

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

    private CreateLoanRequest priceLoan() {
        return new CreateLoanRequest("Banco X", new BigDecimal("5000.00"), new BigDecimal("10"), 10, CONTRACTED_ON,
                null);
    }

    private LoanResponse createLoan(String token, CreateLoanRequest request) {
        ResponseEntity<LoanResponse> response = restTemplate.exchange(
                "/loans", HttpMethod.POST, new HttpEntity<>(request, authHeaders(token)), LoanResponse.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getHeaders().getLocation()).hasPath("/loans/" + response.getBody().id());
        return response.getBody();
    }

    private ResponseEntity<LoanInstallmentResponse> pay(String token, Long loanId, int number,
                                                        PayInstallmentRequest request) {
        return restTemplate.exchange("/loans/" + loanId + "/installments/" + number + "/payment", HttpMethod.POST,
                new HttpEntity<>(request, authHeaders(token)), LoanInstallmentResponse.class);
    }

    private <T> T get(String token, String url, Class<T> type) {
        ResponseEntity<T> response = restTemplate.exchange(
                url, HttpMethod.GET, new HttpEntity<>(authHeaders(token)), type);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return response.getBody();
    }

    @Test
    void rejectsLoanEndpointsWithoutToken() {
        ResponseEntity<String> response = restTemplate.getForEntity("/loans", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void createsLoanFromBankTableAndRecordsTheReceivedMoneyAsLoanIncome() {
        String token = registerAndLogin("loan-bank-table@example.com");

        LoanResponse loan = createLoan(token, new CreateLoanRequest("Banco X", new BigDecimal("1000.00"),
                new BigDecimal("5"), null, CONTRACTED_ON, List.of(
                new InstallmentRequest(LocalDate.of(2026, 11, 3), new BigDecimal("550.10")),
                new InstallmentRequest(LocalDate.of(2026, 12, 3), new BigDecimal("551.30")))));

        assertThat(loan.installmentsCount()).isEqualTo(2);
        assertThat(loan.remainingBalance()).isEqualByComparingTo("1101.40");
        assertThat(loan.installments()).extracting(LoanInstallmentResponse::number).containsExactly(1, 2);

        IncomeResponse income = get(token, "/incomes/" + loan.incomeId(), IncomeResponse.class);
        assertThat(income.amount()).isEqualByComparingTo("1000.00");
        assertThat(income.source()).isEqualTo("Banco X");
        assertThat(income.receivedOn()).isEqualTo(CONTRACTED_ON);
        assertThat(income.loanId()).isEqualTo(loan.id());
    }

    @Test
    void rejectsInvalidLoan() {
        String token = registerAndLogin("loan-invalid@example.com");

        ResponseEntity<String> response = restTemplate.exchange("/loans", HttpMethod.POST,
                new HttpEntity<>(new CreateLoanRequest("Banco X", new BigDecimal("1000.00"), null, null,
                        CONTRACTED_ON, null), authHeaders(token)), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void payingLastInstallmentEarlyRecordsTheDiscountAndAnExpense() {
        String token = registerAndLogin("loan-pay-early@example.com");
        LoanResponse loan = createLoan(token, priceLoan());

        ResponseEntity<LoanInstallmentResponse> paid = pay(token, loan.id(), 10,
                new PayInstallmentRequest(new BigDecimal("345.10"), PAID_AT, PaymentType.PIX));

        assertThat(paid.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(paid.getBody().interestSaved()).isEqualByComparingTo("468.63");

        LoanResponse after = get(token, "/loans/" + loan.id(), LoanResponse.class);
        assertThat(after.totalPaid()).isEqualByComparingTo("345.10");
        assertThat(after.interestSaved()).isEqualByComparingTo("468.63");
        assertThat(after.remainingBalance()).isEqualByComparingTo("7323.57");

        ExpenseResponse expense = get(token, "/expenses/" + paid.getBody().expenseId(), ExpenseResponse.class);
        assertThat(expense.amount()).isEqualByComparingTo("345.10");
        assertThat(expense.paidAt()).isEqualTo(PAID_AT);
        assertThat(expense.paymentType()).isEqualTo(PaymentType.PIX);
        assertThat(expense.description()).isEqualTo("Parcela 10/10 do empréstimo - Banco X");
    }

    @Test
    void payingTheSameInstallmentTwiceIsAConflict() {
        String token = registerAndLogin("loan-pay-twice@example.com");
        LoanResponse loan = createLoan(token, priceLoan());
        PayInstallmentRequest payment = new PayInstallmentRequest(new BigDecimal("813.73"), PAID_AT, null);
        assertThat(pay(token, loan.id(), 1, payment).getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<String> second = restTemplate.exchange(
                "/loans/" + loan.id() + "/installments/1/payment", HttpMethod.POST,
                new HttpEntity<>(payment, authHeaders(token)), String.class);

        assertThat(second.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void payingUnknownInstallmentIsNotFoundAndInvalidPaymentIsBadRequest() {
        String token = registerAndLogin("loan-pay-bad@example.com");
        LoanResponse loan = createLoan(token, priceLoan());
        String url = "/loans/" + loan.id() + "/installments/";

        ResponseEntity<String> unknown = restTemplate.exchange(url + "11/payment", HttpMethod.POST,
                new HttpEntity<>(new PayInstallmentRequest(BigDecimal.TEN, PAID_AT, null), authHeaders(token)),
                String.class);
        ResponseEntity<String> invalid = restTemplate.exchange(url + "1/payment", HttpMethod.POST,
                new HttpEntity<>(new PayInstallmentRequest(BigDecimal.TEN, null, null), authHeaders(token)),
                String.class);

        assertThat(unknown.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(invalid.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void undoingPaymentReopensTheInstallmentAndRemovesItsExpense() {
        String token = registerAndLogin("loan-undo@example.com");
        LoanResponse loan = createLoan(token, priceLoan());
        Long expenseId = pay(token, loan.id(), 3,
                new PayInstallmentRequest(new BigDecimal("700.00"), PAID_AT, null)).getBody().expenseId();
        String url = "/loans/" + loan.id() + "/installments/3/payment";

        ResponseEntity<Void> undone = restTemplate.exchange(
                url, HttpMethod.DELETE, new HttpEntity<>(authHeaders(token)), Void.class);
        ResponseEntity<String> undoneAgain = restTemplate.exchange(
                url, HttpMethod.DELETE, new HttpEntity<>(authHeaders(token)), String.class);

        assertThat(undone.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(undoneAgain.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(get(token, "/loans/" + loan.id(), LoanResponse.class).totalPaid()).isEqualByComparingTo("0");
        assertThat(restTemplate.exchange("/expenses/" + expenseId, HttpMethod.GET,
                new HttpEntity<>(authHeaders(token)), String.class).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void cannotReachAnotherUsersLoan() {
        String ownerToken = registerAndLogin("loan-victim@example.com");
        String intruderToken = registerAndLogin("loan-intruder@example.com");
        LoanResponse loan = createLoan(ownerToken, priceLoan());
        String url = "/loans/" + loan.id();

        ResponseEntity<String> read = restTemplate.exchange(
                url, HttpMethod.GET, new HttpEntity<>(authHeaders(intruderToken)), String.class);
        ResponseEntity<String> payment = restTemplate.exchange(url + "/installments/1/payment", HttpMethod.POST,
                new HttpEntity<>(new PayInstallmentRequest(BigDecimal.TEN, PAID_AT, null), authHeaders(intruderToken)),
                String.class);
        ResponseEntity<String> delete = restTemplate.exchange(
                url, HttpMethod.DELETE, new HttpEntity<>(authHeaders(intruderToken)), String.class);
        ResponseEntity<LoanResponse[]> intruderList = restTemplate.exchange(
                "/loans", HttpMethod.GET, new HttpEntity<>(authHeaders(intruderToken)), LoanResponse[].class);

        assertThat(read.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(payment.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(delete.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(intruderList.getBody()).isEmpty();
        assertThat(get(ownerToken, url, LoanResponse.class).totalPaid()).isEqualByComparingTo("0");
    }

    @Test
    void deletingLoanWithPaidInstallmentsAsksForCascadeThenRemovesIncomeAndExpenses() {
        String token = registerAndLogin("loan-delete@example.com");
        LoanResponse loan = createLoan(token, priceLoan());
        Long expenseId = pay(token, loan.id(), 1,
                new PayInstallmentRequest(new BigDecimal("813.73"), PAID_AT, null)).getBody().expenseId();

        ResponseEntity<String> conflict = delete(token, "/loans/" + loan.id());
        assertThat(conflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(conflict.getBody()).contains("\"code\":\"LOAN_HAS_PAID_INSTALLMENTS\"",
                "\"loanId\":" + loan.id(), "\"paidInstallments\":[1]");
        assertThat(get(token, "/loans/" + loan.id(), LoanResponse.class).totalPaid()).isEqualByComparingTo("813.73");

        assertThat(delete(token, "/loans/" + loan.id() + "?cascade=true").getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);
        assertNotFound(token, "/loans/" + loan.id(), "/incomes/" + loan.incomeId(), "/expenses/" + expenseId);
    }

    @Test
    void deletingLoanWithoutPaidInstallmentsNeedsNoCascade() {
        String token = registerAndLogin("loan-delete-unpaid@example.com");
        LoanResponse loan = createLoan(token, priceLoan());

        assertThat(delete(token, "/loans/" + loan.id()).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertNotFound(token, "/loans/" + loan.id(), "/incomes/" + loan.incomeId());
    }

    @Test
    void deletingAnInstallmentExpenseAsksForCascadeThenReopensTheInstallment() {
        String token = registerAndLogin("loan-expense-delete@example.com");
        LoanResponse loan = createLoan(token, priceLoan());
        Long expenseId = pay(token, loan.id(), 2,
                new PayInstallmentRequest(new BigDecimal("813.73"), PAID_AT, null)).getBody().expenseId();

        ResponseEntity<String> conflict = delete(token, "/expenses/" + expenseId);
        assertThat(conflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(conflict.getBody()).contains("\"code\":\"EXPENSE_LINKED_TO_LOAN\"",
                "\"loanId\":" + loan.id(), "\"installmentNumber\":2");

        assertThat(delete(token, "/expenses/" + expenseId + "?cascade=true").getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);
        assertNotFound(token, "/expenses/" + expenseId);
        LoanInstallmentResponse reopened = get(token, "/loans/" + loan.id(), LoanResponse.class).installments().get(1);
        assertThat(reopened.paidAt()).isNull();
        assertThat(reopened.expenseId()).isNull();
    }

    @Test
    void deletingTheLoanIncomeAsksForCascadeThenDeletesTheLoan() {
        String token = registerAndLogin("loan-income-delete@example.com");
        LoanResponse loan = createLoan(token, priceLoan());

        ResponseEntity<String> conflict = delete(token, "/incomes/" + loan.incomeId());
        assertThat(conflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(conflict.getBody()).contains("\"code\":\"INCOME_LINKED_TO_LOAN\"", "\"loanId\":" + loan.id());

        assertThat(delete(token, "/incomes/" + loan.incomeId() + "?cascade=true").getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);
        assertNotFound(token, "/loans/" + loan.id(), "/incomes/" + loan.incomeId());
    }

    @Test
    void amountOfLoanIncomeAndInstallmentExpenseCanOnlyChangeThroughTheLoan() {
        String token = registerAndLogin("loan-linked-patch@example.com");
        LoanResponse loan = createLoan(token, priceLoan());
        Long expenseId = pay(token, loan.id(), 1,
                new PayInstallmentRequest(new BigDecimal("813.73"), PAID_AT, null)).getBody().expenseId();

        assertThat(patch(token, "/incomes/" + loan.incomeId(), "{\"amount\":1}").getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
        assertThat(patch(token, "/expenses/" + expenseId, "{\"amount\":1}").getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
        assertThat(patch(token, "/expenses/" + expenseId, "{\"description\":\"Carro\"}").getStatusCode())
                .isEqualTo(HttpStatus.OK);
    }

    @Test
    void editsInstallmentScheduleAndPaymentKeepingTheExpenseInSync() {
        String token = registerAndLogin("loan-installment-patch@example.com");
        LoanResponse loan = createLoan(token, priceLoan());
        String installments = "/loans/" + loan.id() + "/installments/";

        ResponseEntity<String> schedule = patch(token, installments + "1",
                "{\"scheduledAmount\":820.15,\"dueOn\":\"2026-11-05\"}");
        assertThat(schedule.getStatusCode()).isEqualTo(HttpStatus.OK);
        LoanInstallmentResponse first = get(token, "/loans/" + loan.id(), LoanResponse.class).installments().getFirst();
        assertThat(first.scheduledAmount()).isEqualByComparingTo("820.15");
        assertThat(first.dueOn()).isEqualTo(LocalDate.of(2026, 11, 5));

        assertThat(patch(token, installments + "2", "{\"paidAmount\":1}").getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
        assertThat(patch(token, installments + "2", "{\"dueOn\":null}").getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        Long expenseId = pay(token, loan.id(), 10,
                new PayInstallmentRequest(new BigDecimal("345.10"), PAID_AT, null)).getBody().expenseId();
        assertThat(patch(token, installments + "10", "{\"paidAmount\":351.47}").getStatusCode())
                .isEqualTo(HttpStatus.OK);
        assertThat(get(token, "/expenses/" + expenseId, ExpenseResponse.class).amount())
                .isEqualByComparingTo("351.47");
        assertThat(get(token, "/loans/" + loan.id(), LoanResponse.class).interestSaved())
                .isEqualByComparingTo("462.26");
    }

    private ResponseEntity<String> delete(String token, String url) {
        return restTemplate.exchange(url, HttpMethod.DELETE, new HttpEntity<>(authHeaders(token)), String.class);
    }

    private ResponseEntity<String> patch(String token, String url, String json) {
        HttpHeaders headers = authHeaders(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return restTemplate.exchange(url, HttpMethod.PATCH, new HttpEntity<>(json, headers), String.class);
    }

    private void assertNotFound(String token, String... urls) {
        for (String url : urls) {
            ResponseEntity<String> response = restTemplate.exchange(
                    url, HttpMethod.GET, new HttpEntity<>(authHeaders(token)), String.class);
            assertThat(response.getStatusCode()).as(url).isEqualTo(HttpStatus.NOT_FOUND);
        }
    }

    @Test
    void previewReturnsTheTableAndCreatesNothing() {
        String token = registerAndLogin("loan-preview@example.com");

        ResponseEntity<LoanPreviewResponse> response = restTemplate.exchange("/loans/preview", HttpMethod.POST,
                new HttpEntity<>(priceLoan(), authHeaders(token)), LoanPreviewResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().installments()).hasSize(10);
        assertThat(get(token, "/loans", LoanResponse[].class)).isEmpty();
        assertThat(get(token, "/incomes", IncomeResponse[].class)).isEmpty();
    }
}
