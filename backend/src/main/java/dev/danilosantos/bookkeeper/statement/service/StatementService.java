package dev.danilosantos.bookkeeper.statement.service;

import dev.danilosantos.bookkeeper.expense.dto.CreateExpenseRequest;
import dev.danilosantos.bookkeeper.expense.service.ExpenseService;
import dev.danilosantos.bookkeeper.income.dto.CreateIncomeRequest;
import dev.danilosantos.bookkeeper.income.service.IncomeService;
import dev.danilosantos.bookkeeper.statement.dto.ImportStatementLineRequest;
import dev.danilosantos.bookkeeper.statement.dto.ImportStatementRequest;
import dev.danilosantos.bookkeeper.statement.dto.ImportStatementResponse;
import dev.danilosantos.bookkeeper.statement.dto.StatementLineResponse;
import dev.danilosantos.bookkeeper.statement.dto.StatementPreviewResponse;
import dev.danilosantos.bookkeeper.statement.entity.StatementImportedLine;
import dev.danilosantos.bookkeeper.statement.exception.InvalidStatementImportException;
import dev.danilosantos.bookkeeper.statement.exception.StatementUnrecognizedException;
import dev.danilosantos.bookkeeper.statement.repository.StatementImportedLineRepository;
import dev.danilosantos.bookkeeper.statement.service.parser.Bank;
import dev.danilosantos.bookkeeper.statement.service.parser.LineKind;
import dev.danilosantos.bookkeeper.statement.service.parser.LineType;
import dev.danilosantos.bookkeeper.statement.service.parser.ParsedLine;
import dev.danilosantos.bookkeeper.statement.service.parser.ParsedStatement;
import dev.danilosantos.bookkeeper.statement.service.parser.StatementParser;
import dev.danilosantos.bookkeeper.statement.service.parser.StatementText;
import dev.danilosantos.bookkeeper.user.entity.User;
import dev.danilosantos.bookkeeper.user.exception.UserNotFoundException;
import dev.danilosantos.bookkeeper.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Imports bank statements in two steps: {@link #preview} reads the PDF and saves nothing (the PDF itself is never
 * stored); {@link #importLines} creates the expenses/incomes the user confirmed, in one transaction.
 */
@Service
public class StatementService {

    private final PdfTextExtractor extractor;
    private final List<StatementParser> parsers;
    private final StatementImportedLineRepository importedLineRepository;
    private final ExpenseService expenseService;
    private final IncomeService incomeService;
    private final UserRepository userRepository;

    public StatementService(PdfTextExtractor extractor, List<StatementParser> parsers,
                            StatementImportedLineRepository importedLineRepository, ExpenseService expenseService,
                            IncomeService incomeService, UserRepository userRepository) {
        this.extractor = extractor;
        this.parsers = parsers;
        this.importedLineRepository = importedLineRepository;
        this.expenseService = expenseService;
        this.incomeService = incomeService;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public StatementPreviewResponse preview(String email, byte[] pdf, String password) {
        Integer userId = findActiveUserIdOrThrow(email);
        String text = extractor.extract(pdf, password);
        if (text == null || text.isBlank()) {
            throw new StatementUnrecognizedException(
                    "The PDF has no text — probably a scanned image; export the statement from the bank's app");
        }
        StatementParser parser = parsers.stream()
                .filter(candidate -> candidate.supports(text))
                .findFirst()
                .orElseThrow(() -> new StatementUnrecognizedException(
                        "Statement layout not recognized; supported: Nubank and Santander account statements and card bills"));

        ParsedStatement statement = parser.parse(text);
        List<String> fingerprints = fingerprints(statement.bank(), statement.lines());
        Set<String> imported = fingerprints.isEmpty() ? Set.of()
                : new HashSet<>(importedLineRepository.findImportedFingerprints(userId, fingerprints));

        CategorySuggester expenseCategories =
                new CategorySuggester(importedLineRepository.findCategorizedExpenses(userId));
        CategorySuggester incomeCategories =
                new CategorySuggester(importedLineRepository.findCategorizedIncomes(userId));

        Map<LineType, ManualRecordMatcher> manualRecords = manualRecords(userId, statement.lines());

        List<StatementLineResponse> lines = new ArrayList<>();
        for (int i = 0; i < statement.lines().size(); i++) {
            ParsedLine line = statement.lines().get(i);
            String fingerprint = fingerprints.get(i);
            boolean duplicate = imported.contains(fingerprint);
            boolean possibleDuplicate = !duplicate && line.kind() == LineKind.REGULAR
                    && manualRecords.get(line.type()).match(line.date(), line.amount());
            CategorySuggester categories = line.type() == LineType.EXPENSE ? expenseCategories : incomeCategories;
            lines.add(new StatementLineResponse(fingerprint, line.date(), line.type(), line.amount(),
                    line.description(), line.counterparty(), line.paymentType(), line.kind(),
                    duplicate, possibleDuplicate, CategorySuggester.merchantKey(line.description()),
                    categories.suggest(line.description(), line.counterparty())));
        }
        return new StatementPreviewResponse(statement.bank(), statement.periodStart(), statement.periodEnd(),
                statement.reconciled(), statement.statementIn(), statement.statementOut(), statement.parsedIn(),
                statement.parsedOut(), List.copyOf(lines));
    }

    /**
     * Statements only print the day, so expenses are paid at midnight of that day. Category ownership is checked
     * by the expense/income services; any failure rolls the whole import back.
     */
    @Transactional
    public ImportStatementResponse importLines(String email, ImportStatementRequest request) {
        validate(request);
        Integer userId = findActiveUserIdOrThrow(email);

        int expenses = 0;
        int incomes = 0;
        for (ImportStatementLineRequest line : request.lines()) {
            StatementImportedLine record = new StatementImportedLine();
            record.setUserId(userId);
            record.setFingerprint(line.fingerprint());
            record.setMerchantKey(CategorySuggester.merchantKey(line.merchantKey()));
            record.setImportedAt(Instant.now());
            if (line.type() == LineType.EXPENSE) {
                record.setExpenseId(expenseService.create(email, new CreateExpenseRequest(line.amount(),
                        line.paymentType(), null, null, line.description(), line.date().atStartOfDay(),
                        line.categoryId())).id());
                expenses++;
            } else {
                record.setIncomeId(incomeService.create(email, new CreateIncomeRequest(line.amount(),
                        line.description(), line.date(), line.categoryId())).id());
                incomes++;
            }
            importedLineRepository.save(record);
        }
        return new ImportStatementResponse(expenses, incomes);
    }

    private Map<LineType, ManualRecordMatcher> manualRecords(Integer userId, List<ParsedLine> lines) {
        if (lines.isEmpty()) {
            return Map.of();
        }
        LocalDate from = lines.stream().map(ParsedLine::date).min(Comparator.naturalOrder()).orElseThrow()
                .minusDays(ManualRecordMatcher.DAYS_APART);
        LocalDate to = lines.stream().map(ParsedLine::date).max(Comparator.naturalOrder()).orElseThrow()
                .plusDays(ManualRecordMatcher.DAYS_APART);
        return Map.of(
                LineType.EXPENSE, new ManualRecordMatcher(importedLineRepository.findManualExpenses(userId,
                        from.atStartOfDay(), to.plusDays(1).atStartOfDay())),
                LineType.INCOME, new ManualRecordMatcher(importedLineRepository.findManualIncomes(userId, from, to)));
    }

    private static void validate(ImportStatementRequest request) {
        if (request == null || request.lines() == null || request.lines().isEmpty()) {
            throw new InvalidStatementImportException("Send at least one line to import");
        }
        for (ImportStatementLineRequest line : request.lines()) {
            if (line == null || line.fingerprint() == null || line.fingerprint().isBlank() || line.type() == null
                    || line.date() == null || line.amount() == null || line.amount().signum() <= 0) {
                throw new InvalidStatementImportException(
                        "Every line needs fingerprint, type, date and a positive amount");
            }
        }
    }

    /**
     * Identifies a line across overlapping statements of the same account: what the bank printed plus its
     * position among identical lines of the same day (two equal coffees on one day are two lines).
     */
    static List<String> fingerprints(Bank bank, List<ParsedLine> lines) {
        Map<String, Integer> occurrences = new HashMap<>();
        List<String> result = new ArrayList<>(lines.size());
        for (ParsedLine line : lines) {
            String key = String.join("|", bank.name(), line.date().toString(), line.type().name(),
                    line.amount().setScale(2, RoundingMode.UNNECESSARY).toPlainString(),
                    StatementText.normalize(line.statementText()));
            int occurrence = occurrences.merge(key, 1, Integer::sum);
            result.add(sha256(key + "|" + occurrence));
        }
        return result;
    }

    private static String sha256(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available", e);
        }
    }

    private Integer findActiveUserIdOrThrow(String email) {
        return userRepository.findByEmail(email)
                .filter(User::isActive)
                .map(User::getId)
                .orElseThrow(() -> new UserNotFoundException(email));
    }
}
