package dev.danilosantos.bookkeeper.statement;

import dev.danilosantos.bookkeeper.expense.dto.CreateExpenseRequest;
import dev.danilosantos.bookkeeper.expense.dto.ExpenseResponse;
import dev.danilosantos.bookkeeper.expense.entity.PaymentType;
import dev.danilosantos.bookkeeper.expense.service.ExpenseService;
import dev.danilosantos.bookkeeper.income.dto.CreateIncomeRequest;
import dev.danilosantos.bookkeeper.income.dto.IncomeResponse;
import dev.danilosantos.bookkeeper.income.service.IncomeService;
import dev.danilosantos.bookkeeper.statement.dto.ImportStatementLineRequest;
import dev.danilosantos.bookkeeper.statement.dto.ImportStatementRequest;
import dev.danilosantos.bookkeeper.statement.dto.ImportStatementResponse;
import dev.danilosantos.bookkeeper.statement.dto.StatementLineResponse;
import dev.danilosantos.bookkeeper.statement.dto.StatementPreviewResponse;
import dev.danilosantos.bookkeeper.statement.entity.StatementImportedLine;
import dev.danilosantos.bookkeeper.statement.exception.InvalidStatementImportException;
import dev.danilosantos.bookkeeper.statement.exception.StatementUnrecognizedException;
import dev.danilosantos.bookkeeper.statement.repository.CategorizedRecord;
import dev.danilosantos.bookkeeper.statement.repository.ManualRecord;
import dev.danilosantos.bookkeeper.statement.repository.StatementImportedLineRepository;
import dev.danilosantos.bookkeeper.statement.service.PdfTextExtractor;
import dev.danilosantos.bookkeeper.statement.service.StatementService;
import dev.danilosantos.bookkeeper.statement.service.parser.Bank;
import dev.danilosantos.bookkeeper.statement.service.parser.LineKind;
import dev.danilosantos.bookkeeper.statement.service.parser.LineType;
import dev.danilosantos.bookkeeper.statement.service.parser.ParsedLine;
import dev.danilosantos.bookkeeper.statement.service.parser.ParsedStatement;
import dev.danilosantos.bookkeeper.statement.service.parser.StatementParser;
import dev.danilosantos.bookkeeper.user.entity.User;
import dev.danilosantos.bookkeeper.user.exception.UserNotFoundException;
import dev.danilosantos.bookkeeper.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StatementServiceTest {

    private static final String EMAIL = "danilo@example.com";
    private static final Integer USER_ID = 7;
    private static final byte[] PDF = {1, 2, 3};
    private static final LocalDate DAY = LocalDate.of(2026, 9, 12);

    @Mock
    private PdfTextExtractor extractor;

    @Mock
    private StatementParser otherBankParser;

    @Mock
    private StatementParser parser;

    @Mock
    private StatementImportedLineRepository importedLineRepository;

    @Mock
    private ExpenseService expenseService;

    @Mock
    private IncomeService incomeService;

    @Mock
    private UserRepository userRepository;

    private StatementService service() {
        return new StatementService(extractor, List.of(otherBankParser, parser), importedLineRepository,
                expenseService, incomeService, userRepository);
    }

    private void givenActiveUser() {
        User user = new User();
        user.setId(USER_ID);
        user.setEmail(EMAIL);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
    }

    private static ParsedLine line(String text, String amount) {
        return new ParsedLine(DAY, LineType.EXPENSE, new BigDecimal(amount), text, null, PaymentType.DEBIT,
                LineKind.REGULAR, text);
    }

    private void givenStatement(ParsedLine... lines) {
        when(extractor.extract(PDF, "secret")).thenReturn("statement text");
        when(otherBankParser.supports("statement text")).thenReturn(false);
        when(parser.supports("statement text")).thenReturn(true);
        when(parser.parse("statement text")).thenReturn(new ParsedStatement(Bank.SANTANDER, DAY.withDayOfMonth(1),
                DAY.withDayOfMonth(30), List.of(lines), new BigDecimal("0.00"), new BigDecimal("40.00")));
    }

    @Test
    void previewReturnsTheParsedLinesFromTheParserThatRecognizesTheLayout() {
        givenActiveUser();
        ParsedLine income = new ParsedLine(DAY, LineType.INCOME, new BigDecimal("15.00"), "PIX RECEBIDO - Ana",
                "Ana", null, LineKind.OWN_TRANSFER, "PIX RECEBIDO Ana -");
        givenStatement(line("YARD", "40.00"), income);

        StatementPreviewResponse preview = service().preview(EMAIL, PDF, "secret");

        assertThat(preview.bank()).isEqualTo(Bank.SANTANDER);
        assertThat(preview.periodStart()).isEqualTo(LocalDate.of(2026, 9, 1));
        assertThat(preview.periodEnd()).isEqualTo(LocalDate.of(2026, 9, 30));
        assertThat(preview.statementOut()).isEqualByComparingTo("40.00");
        assertThat(preview.parsedIn()).isEqualByComparingTo("15.00");
        assertThat(preview.reconciled()).isFalse();
        assertThat(preview.lines())
                .extracting(StatementLineResponse::type, StatementLineResponse::amount,
                        StatementLineResponse::description, StatementLineResponse::counterparty,
                        StatementLineResponse::paymentType, StatementLineResponse::kind)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(LineType.EXPENSE, new BigDecimal("40.00"), "YARD", null,
                                PaymentType.DEBIT, LineKind.REGULAR),
                        org.assertj.core.groups.Tuple.tuple(LineType.INCOME, new BigDecimal("15.00"),
                                "PIX RECEBIDO - Ana", "Ana", null, LineKind.OWN_TRANSFER));
        assertThat(preview.lines()).allSatisfy(l -> assertThat(l.fingerprint()).hasSize(64));
    }

    @Test
    void identicalLinesOnTheSameDayGetDistinctFingerprintsThatSurviveAnOverlappingStatement() {
        givenActiveUser();
        givenStatement(line("YARD", "40.00"), line("YARD", "40.00"));
        List<StatementLineResponse> first = service().preview(EMAIL, PDF, "secret").lines();

        givenStatement(line("POSTO MAXX", "10.00"), line("YARD", "40.00"), line("YARD", "40.00"));
        List<StatementLineResponse> overlapping = service().preview(EMAIL, PDF, "secret").lines();

        assertThat(first.get(0).fingerprint()).isNotEqualTo(first.get(1).fingerprint());
        assertThat(overlapping.subList(1, 3)).extracting(StatementLineResponse::fingerprint)
                .containsExactly(first.get(0).fingerprint(), first.get(1).fingerprint());
    }

    @Test
    void previewFlagsLinesAlreadyImported() {
        givenActiveUser();
        givenStatement(line("YARD", "40.00"), line("POSTO MAXX", "10.00"));
        List<StatementLineResponse> lines = service().preview(EMAIL, PDF, "secret").lines();
        when(importedLineRepository.findImportedFingerprints(eq(USER_ID), anyCollection()))
                .thenReturn(List.of(lines.get(1).fingerprint()));

        List<StatementLineResponse> again = service().preview(EMAIL, PDF, "secret").lines();

        assertThat(again).extracting(StatementLineResponse::duplicate).containsExactly(false, true);
    }

    @Test
    void previewSuggestsCategoriesFromTheUsersOwnHistoryOfTheSameDirection() {
        givenActiveUser();
        ParsedLine income = new ParsedLine(DAY, LineType.INCOME, new BigDecimal("15.00"), "YARD", null, null,
                LineKind.REGULAR, "YARD");
        givenStatement(line("YARD", "40.00"), line("POSTO MAXX", "10.00"), income);
        when(importedLineRepository.findCategorizedExpenses(USER_ID))
                .thenReturn(List.of(new CategorizedRecord("Yard", null, 3L)));
        when(importedLineRepository.findCategorizedIncomes(USER_ID))
                .thenReturn(List.of(new CategorizedRecord("Yard", null, 8L)));

        List<StatementLineResponse> lines = service().preview(EMAIL, PDF, "secret").lines();

        assertThat(lines).extracting(StatementLineResponse::suggestedCategoryId).containsExactly(3L, null, 8L);
        assertThat(lines).extracting(StatementLineResponse::merchantKey)
                .containsExactly("YARD", "POSTO MAXX", "YARD");
    }

    @Test
    void previewFlagsRegularLinesTheUserSeemsToHaveTypedInAlready() {
        givenActiveUser();
        ParsedLine ownTransfer = new ParsedLine(DAY, LineType.EXPENSE, new BigDecimal("40.00"), "PIX", null,
                PaymentType.PIX, LineKind.OWN_TRANSFER, "PIX");
        ParsedLine salary = new ParsedLine(DAY.plusDays(5), LineType.INCOME, new BigDecimal("2500.00"), "SALARIO",
                null, null, LineKind.REGULAR, "SALARIO");
        givenStatement(ownTransfer, line("YARD", "40.00"), line("YARD", "40.00"), salary);
        when(importedLineRepository.findManualExpenses(USER_ID, DAY.minusDays(3).atStartOfDay(),
                DAY.plusDays(9).atStartOfDay()))
                .thenReturn(List.of(new ManualRecord(new BigDecimal("40.00"), DAY)));
        when(importedLineRepository.findManualIncomes(USER_ID, DAY.minusDays(3), DAY.plusDays(8)))
                .thenReturn(List.of(new ManualRecord(new BigDecimal("2500.00"), DAY.plusDays(4))));

        assertThat(service().preview(EMAIL, PDF, "secret").lines())
                .extracting(StatementLineResponse::possibleDuplicate).containsExactly(false, true, false, true);
    }

    @Test
    void previewRejectsAPdfWithoutText() {
        givenActiveUser();
        when(extractor.extract(PDF, null)).thenReturn("  \n ");

        assertThatThrownBy(() -> service().preview(EMAIL, PDF, null))
                .isInstanceOf(StatementUnrecognizedException.class)
                .hasMessageContaining("scanned");
    }

    @Test
    void previewRejectsAnUnknownLayout() {
        givenActiveUser();
        when(extractor.extract(PDF, null)).thenReturn("some other bank");

        assertThatThrownBy(() -> service().preview(EMAIL, PDF, null))
                .isInstanceOf(StatementUnrecognizedException.class);
    }

    @Test
    void previewRequiresAnActiveUser() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().preview(EMAIL, PDF, null)).isInstanceOf(UserNotFoundException.class);
        verifyNoInteractions(extractor);
    }

    @Test
    void importCreatesExpensesAndIncomesAndRemembersTheirLines() {
        givenActiveUser();
        String expenseFingerprint = "a".repeat(64);
        String incomeFingerprint = "b".repeat(64);
        when(expenseService.create(eq(EMAIL), any())).thenReturn(
                new ExpenseResponse(31L, null, null, null, null, null, null, null));
        when(incomeService.create(eq(EMAIL), any())).thenReturn(
                new IncomeResponse(41L, null, null, null, null, null));

        ImportStatementResponse response = service().importLines(EMAIL, new ImportStatementRequest(List.of(
                new ImportStatementLineRequest(expenseFingerprint, LineType.EXPENSE, DAY, new BigDecimal("40.00"),
                        "Yard", PaymentType.DEBIT, 3L, "YARD"),
                new ImportStatementLineRequest(incomeFingerprint, LineType.INCOME, DAY, new BigDecimal("15.00"),
                        "PIX RECEBIDO - Ana", PaymentType.PIX, 4L, null))));

        assertThat(response).isEqualTo(new ImportStatementResponse(1, 1));
        verify(expenseService).create(EMAIL, new CreateExpenseRequest(new BigDecimal("40.00"), PaymentType.DEBIT,
                null, null, "Yard", LocalDateTime.of(2026, 9, 12, 0, 0), 3L));
        verify(incomeService).create(EMAIL, new CreateIncomeRequest(new BigDecimal("15.00"), "PIX RECEBIDO - Ana",
                DAY, 4L));

        ArgumentCaptor<StatementImportedLine> saved = ArgumentCaptor.forClass(StatementImportedLine.class);
        verify(importedLineRepository, times(2)).save(saved.capture());
        List<StatementImportedLine> records = new ArrayList<>(saved.getAllValues());
        assertThat(records).extracting(StatementImportedLine::getUserId, StatementImportedLine::getFingerprint,
                        StatementImportedLine::getExpenseId, StatementImportedLine::getIncomeId,
                        StatementImportedLine::getMerchantKey)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(USER_ID, expenseFingerprint, 31L, null, "YARD"),
                        org.assertj.core.groups.Tuple.tuple(USER_ID, incomeFingerprint, null, 41L, null));
        assertThat(records).allSatisfy(r -> assertThat(r.getImportedAt()).isNotNull());
    }

    @Test
    void importRejectsAnEmptyRequest() {
        assertThatThrownBy(() -> service().importLines(EMAIL, new ImportStatementRequest(List.of())))
                .isInstanceOf(InvalidStatementImportException.class);
        assertThatThrownBy(() -> service().importLines(EMAIL, new ImportStatementRequest(null)))
                .isInstanceOf(InvalidStatementImportException.class);
    }

    @Test
    void importRejectsIncompleteLinesBeforeCreatingAnything() {
        ImportStatementLineRequest valid = new ImportStatementLineRequest("a".repeat(64), LineType.EXPENSE, DAY,
                new BigDecimal("1.00"), null, null, null, null);
        List<ImportStatementLineRequest> invalid = List.of(
                new ImportStatementLineRequest(null, LineType.EXPENSE, DAY, BigDecimal.ONE, null, null, null, null),
                new ImportStatementLineRequest("a".repeat(64), null, DAY, BigDecimal.ONE, null, null, null, null),
                new ImportStatementLineRequest("a".repeat(64), LineType.EXPENSE, null, BigDecimal.ONE, null, null, null, null),
                new ImportStatementLineRequest("a".repeat(64), LineType.EXPENSE, DAY, null, null, null, null, null),
                new ImportStatementLineRequest("a".repeat(64), LineType.EXPENSE, DAY, BigDecimal.ZERO, null, null, null, null));

        for (ImportStatementLineRequest line : invalid) {
            assertThatThrownBy(() -> service().importLines(EMAIL, new ImportStatementRequest(List.of(valid, line))))
                    .isInstanceOf(InvalidStatementImportException.class);
        }
        verify(expenseService, never()).create(anyString(), any());
        verifyNoInteractions(importedLineRepository);
    }
}
