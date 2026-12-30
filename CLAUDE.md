# Bookkeeper — Project Conventions

Personal financial bookkeeping app. Each user manages only their own data —
there is no admin role and no cross-user access. If an admin/reporting panel
is ever needed, it must be discussed explicitly before building it.

## Roadmap (requested)

1. **Credit card bill (fatura) import.** Done — see "Statements: PDF import". Still
   unconfirmed against a real PDF: Santander purchases abroad and refunds, Nubank
   refunds and unpaid balances (rotativo), and the Santander account statement's
   `CARD_BILL` regex (a guess; no sample has shown that line yet).
2. **Automatic category on import.** Done — see "Category suggestions" under
   "Statements: PDF import".
3. **Incomes screen (mobile).** Done — "Receitas" tab.
4. **Loans screens (mobile).** Done — "Empréstimos" tab.
5. **Categories screen (mobile).** Rename and delete (the backend has both; today the
   app only creates one inline from a form).
6. **Account screen (mobile).** Edit the user's data and delete the account
   (`PUT`/`DELETE /users/me`).

Changed 2026-12-30: production comes first (the milestone below); 5 and 6 wait.

### Current milestone: backend in production

Started 2026-12-30; focus on it 100%. The user wants to use the app daily with real
data, and to **learn as much as possible**: explain each step and why, go one step at a
time, and let the user run the commands on the server.

Decided 2026-12-30:
- **Production only**, no homolog for now (local dev plays that role).
- **A VPS running Docker Compose**: backend + Postgres + Caddy (automatic HTTPS).
  Provider not chosen yet: compare current prices first, in Brazil or near it.
- **Free subdomain** (e.g. DuckDNS), no paid domain.
- **Production starts with an empty database**; nothing is copied from local dev.

Done (backend, tested in a container against a throwaway Postgres):
- Fixed JWT key from a file, no fallback credentials, registration closed by default,
  login attempt limit, `backend/Dockerfile` (see "Production settings").

Next, in this order:
1. Choose and create the VPS; SSH by key only, non-root user, firewall (22, 80, 443),
   automatic security updates.
2. Free subdomain pointing to it.
3. `compose.prod.yml` + Caddyfile, with `${VAR:?}` so a missing variable fails with a
   clear message; only Caddy publishes ports. Health check endpoint. Try it locally first.
4. Generate the secrets on the server (database password, JWT key), never in the repo.
   Deploy, open registration, create the user's account, close it again.
5. Daily backup stored outside the VPS, encrypted, **with a tested restore** — before
   real data goes in.
6. App: own release signing key, backed up (today release uses the debug key),
   `API_BASE_URL` of production, installable build only for the user's phone.
7. Repeatable update: a short script or documented commands.

### After the first stable backend deploy (1.0.0)

Requested 2026-12-27 as a reminder: bring it up once production is stable, and
implement none of it before then. The user wants to learn how each part works —
build one stage at a time and explain it.

**Branches**
- `main` = production, `homolog` = under validation, `develop` = integration.
- Work in `feat/`, `refactor/` or `fix/` + `<implementation-title>`, off `develop`.
- Path: branch → PR → `develop` → `homolog` → `main`, with a version tag (`v1.1.0`).
- `hotfix/<title>` branches off `main` and is merged back into `homolog` and `develop` too.

**Homolog environment**
- Start on the same VPS if memory allows: a second copy of the Docker Compose
  project with its own database, passwords, JWT key and subdomain. This does not
  isolate production from an outage or overload; a second server does, at a cost.
- Fictitious data only, never a copy of the user's real financial data.
- Three app versions (dev, homolog, prod), each with its own API URL, name and
  application id, installable side by side.

**Pipeline (GitHub Actions)**
1. Every PR: backend tests, `flutter analyze` and `flutter test`.
2. `homolog`: build the Docker image, push it to GitHub's registry, update the server.
3. `main`: deploy the same, already validated image to production — triggered
   manually, backup first, back to the previous version if it fails.

Passwords live in GitHub Secrets, never in the repo. The APK stays a local build;
generating it in the pipeline is a possible later stage.

## Monorepo layout

```
backend/  Spring Boot API (Maven) — run ./mvnw from inside backend/
mobile/   Flutter app (Android + iOS), org dev.danilosantos — current focus
web/      reserved for a future web frontend, not started
assets/   app icon source (SVG + PNGs + site.webmanifest), shared by mobile and web
```

**App icon:** the source is `assets/bookkeeper-icon.svg`. `node assets/generate-icons.mjs`
regenerates everything from it: the PNGs in `assets/`, the Android icons (legacy mipmaps,
adaptive and themed) and the iOS `AppIcon.appiconset` (full bleed, no alpha channel —
iOS rejects it). Never edit the generated files by hand; Flutter builds from the copies
under `mobile/`, so commit them too.

Every backend section below is relative to `backend/` (e.g. `src/main/...`
means `backend/src/main/...`). `backend/docker-compose.yml` pins
`name: bookkeeper` so the compose project (and its `bookkeeper-pgdata`
volume) keeps the same name it had at the repo root.

Flutter SDK lives at `C:\flutter` (stable channel); use
`/c/flutter/bin/flutter` if it isn't on PATH. Android SDK (no Android Studio,
command-line tools only) is at `%LOCALAPPDATA%\Android\Sdk` = `ANDROID_HOME`;
add packages with `sdkmanager --package_file=<file>` — `cmd.exe` splits
`platforms;android-36` on the `;` when passed as an argument to the `.bat`.
Builds use the system JDK 25 (`JAVA_HOME`) and require NDK 28.2.13676358.

## Backend architecture: layered-per-feature

Each feature gets its own top-level package with the same internal layering:

```
<feature>/
  entity/      JPA entities
  repository/  Spring Data repositories
  service/     business logic, transactional boundaries
  controller/  REST controllers + a <Feature>ExceptionHandler (@RestControllerAdvice)
  dto/         request/response records
  exception/   domain exceptions specific to the feature
```

Existing features: `user`, `auth`, `category`, `expense`, `income`, `loan`, `statement`. Follow this same structure for any new
feature (e.g. a future `transaction`/`account` module for the bookkeeping
records themselves).

## TDD workflow

Always write the test first, confirm it fails to compile/run (red), then
implement the minimum to make it pass (green). This applies per layer:
repository test → repository, service test (Mockito, no Spring context) →
service, controller integration test → controller. Don't skip the red step —
it's the only proof the test is actually exercising the new code.

## Authorization model: self-service only

- No scopes, no roles, no admin API. A valid JWT just proves *who* the caller
  is; every operation acts on that caller's own record, resolved from the
  JWT `sub` claim (the user's email) — never from a client-supplied id.
- Pattern to copy for future entities: `/<feature>/me`-style routes (or
  filter every query by the owner derived from the JWT) rather than
  `/<feature>/{id}` + an ownership check. Structurally prevents ever
  reaching another user's data — no id to guess, nothing to authorize.
- `POST /users` (registration) is the only public write endpoint, and answers 403
  `REGISTRATION_CLOSED` unless `bookkeeper.auth.registration-enabled`. Everything
  else under `/users/**`, `/expenses/**`, `/categories/**`, `/incomes/**`, `/loans/**` and `/statements/**` requires authentication via `.anyRequest().authenticated()`
  in `ResourceServerConfig` — no authority/scope checks. New owned features must
  add their path to that chain's `securityMatcher`, or the default chain denies them.
- Owned collections (e.g. `expense`) use `/<feature>/{id}`, but every repository
  lookup is `...ByIdAndUserIdAndActiveTrue` — another user's id is a plain 404.
  Same for ids referenced in a body (e.g. `categoryId` on an expense must
  belong to the caller, else 404).

## Loans: recorded, not computed

The bank's installment table and every paid amount are stored as the bank
reports them — never derived from the rate. Real bank figures (IOF, insurance,
daily pro-rata, rounding) never match a textbook formula, and the user
populates real data, so a computed value would just disagree with the bank.
`PriceTable` only pre-fills installments when no table is sent; `POST /loans/preview`
returns that table without saving, so the app shows it for correction first and always
creates the loan with an explicit table. When the user knows the bank's installment
amount, the app fills the rows with it and no estimate is made. "Interest
saved" = scheduled − paid per installment. `POST /loans` also creates the
received money as an `Income` with `loanId` set (so reports can exclude it
from real income), and paying an installment creates the matching `Expense`.

Linked records stay consistent: amount/date of the loan's income and of an
installment's expense can only change through the loan (`PATCH
/loans/{id}/installments/{n}` syncs the expense) — the plain PATCH returns 409.
Deletes that would cascade (loan with paid installments, loan income → whole
loan, installment expense → reopens the installment) return 409 with a JSON
body naming what would be affected, and only proceed with `?cascade=true` —
so a client can show a warning first.

## Statements: PDF import (`statement`)

Two steps, so nothing is saved from a PDF without the user confirming it:
`POST /statements/preview` (multipart `file` + optional `password`) reads the PDF
**in memory** — never stored — and returns the lines; `POST /statements/import`
creates only the confirmed lines as expenses/incomes, in one transaction.

- One `StatementParser` per bank layout, for account statements (`NubankAccountParser`,
  `SantanderAccountParser`) and credit card bills (`NubankCardParser`,
  `SantanderCardParser`); the layout is detected from the text. Parsers read
  PDFBox's text in **content-stream order** (the default, not sorted by
  position): sorting by position interleaves the statement's table columns.
- Amounts and dates are recorded as the bank printed them. Santander debit-card
  lines use the purchase date (`12/09 SLAINTE...`), not the posting date.
- Card bills: each charge is an expense with `paymentType = CREDIT`, dated and valued as
  printed — an installment ("Parcela 3/12") counts only its own month's amount, and its
  number is in the fingerprint text so the next one isn't a duplicate. Refunds become
  incomes; the previous bill's payment is `CARD_BILL`; zeroed lines are dropped.
  `statementOut`/`statementIn` are the bill's new charges and payments + refunds, never
  an unpaid previous balance. Nubank prints refunds only netted, so its parser adds the
  refunds it read to both sides.
- Each line has a `kind`: `REGULAR`, `OWN_TRANSFER` (counterparty = account
  holder), `INVESTMENT` (RDB, aplicação/resgate) or `CARD_BILL`. Only `REGULAR`
  lines are real spending/income — the others would double count — so the app
  pre-selects only those.
- `reconciled` = the parsed lines add up to the bank's own printed totals. If
  false, a line was missed or misread; the app warns before importing.
- Re-import detection: `statement_imported_lines` keeps a SHA-256 fingerprint of
  each imported line (bank, date, type, amount, normalized text, occurrence among
  identical lines that day). A line counts as a duplicate only while its
  expense/income is still active.
- `possibleDuplicate`: a `REGULAR` line that seems to be already recorded by hand (or by
  a loan) — same type and amount, up to 3 days apart, record not linked to any imported
  line. Each record explains one line only. It's a guess, so the app unselects the line
  ("Parece já lançado") but the user can still import it.
- Category suggestions: the preview fills `suggestedCategoryId` with the category the
  user last gave (highest record id) to the same merchant, expenses and incomes apart,
  from all their categorized records, typed by hand or imported. `CategorySuggester.merchantKey` normalizes
  the description (no accents, punctuation, installment, month or codes); the client echoes
  `merchantKey` on import and `statement_imported_lines.merchant_key` keeps it, so a
  renamed expense still teaches. Suggestion only: always editable in the review.
- Real statements for testing go in `backend/samples/statements/` (git-ignored —
  personal data). `SampleStatementsTest` requires every PDF there to reconcile,
  and is skipped when the folder is absent. Committed fixtures
  (`src/test/resources/statements/*.txt`) copy the layouts with fictitious data.
- Errors: `STATEMENT_PASSWORD_REQUIRED`, `STATEMENT_PASSWORD_INVALID`,
  `STATEMENT_UNRECOGNIZED`, `STATEMENT_UNREADABLE` (all 422),
  `STATEMENT_IMPORT_INVALID` (400).

## API contract: errors and periods

- **Every error is a problem** (RFC 9457, `application/problem+json`):
  `{type, title, status, detail, instance, code}` + feature-specific extras
  (e.g. `loanId`, `installmentNumber` on a cascade 409). Feature handlers
  return `ApiProblem.of(status, "STABLE_CODE", ex.getMessage())` from
  `common/error`; `CommonExceptionHandler` (lowest precedence) gives framework
  errors the same shape (`MALFORMED_REQUEST`, `INVALID_PARAMETER`, else the
  status name). Clients branch on `code`, never on `detail`. New domain
  exceptions get a new `code`; never return a bare string or a custom error record.
  `ApiErrorContractTest` pins the shape.
- **Period filter:** list endpoints of dated records take `?from=yyyy-MM-dd&to=yyyy-MM-dd`
  (both inclusive, both or neither → else 400 `INVALID_DATE_RANGE`), parsed into
  `common/range/DateRange`. For `LocalDateTime` columns query
  `>= startInclusive() and < endExclusive()` — never `BETWEEN ... 23:59:59.999`.
  Records without a date only appear in the unfiltered list.

## Mobile architecture (Flutter, `mobile/`)

```
lib/core/contract/   RequestDto, Decoder<T>, Money (int cents), Patch<T>, wire date formats
lib/core/network/    ApiClient (only door to the API), ApiException (= the problem contract), TokenStorage
lib/features/<f>/data/dto/          one Dart class per backend record, same names/fields
lib/features/<f>/data/<f>_repository.dart   abstract interface + Api implementation
lib/features/<f>/{bloc,cubit}/      state; Bloc for event-driven screens, Cubit for the rest
lib/features/<f>/view/              widgets
```

- DTOs mirror the Java records 1:1 (`ExpenseResponse`, `CreateExpenseRequest`, ...);
  `test/features/contract_dto_test.dart` pins the JSON shape, so a rename on
  either side must be mirrored there.
- PATCH requests use `Patch<T>` per field (`keep()` omits, `set(null)` clears);
  edit forms send only changed fields (a loan installment's expense must not
  send `amount`/`paidAt`, or it gets a 409).
- Cascade 409s (`ApiException.isCascadeConflict`) are shown as a confirmation
  dialog and retried with `cascade=true`.
- File uploads go through `ApiClient.upload` (multipart, `UploadFile`). On the
  401 refresh-and-retry the `FormData` is cloned — a multipart body is a one-shot
  stream. Statement import: `ImportStatementButton` on the Gastos and Receitas app bars →
  `file_picker` (`FilePicker.pickFile`, v13 static API) → `StatementImportPage`
  (Bloc) → pops an `ImportStatementResponse`.
- **Debug log panel** (`core/debug/`, debug builds only): shaking the device opens
  `DebugLogPage` over `AppLog` — a JSONL file in the app's cache dir, last 2000
  entries, never sent anywhere. Records uncaught/bloc errors and every API
  call, successful or not, including `/auth/refresh`; never bodies, queries or headers. Backend 500s
  carry their stack trace there because `application-dev.yml` sets
  `spring.web.error.include-stacktrace: always` (prod keeps the default, never).
  Everything hangs off `kDebugMode` in `main.dart`; release records nothing.
- Every tab of `HomeShell` reloads on arrival: an import or a loan cascade in one tab
  changes the others. Form pieces shared by features: `core/ui/money_field.dart`,
  `features/category/view/category_picker.dart`, `core/form/form_status.dart`.
- Money is never a `double` in app logic: `Money` holds cents; JSON numbers in/out.
- Chart colors come from `core/ui/chart_palette.dart` (validated categorical
  palette, fixed order, folds into gray "Outros"); a category's color follows
  its id, never its rank in a chart.
- TDD applies here too: DTO/contract test, cubit/bloc test (`bloc_test` +
  `mocktail`), then widget test. Run `flutter test` and `flutter analyze` from `mobile/`.
- Backend URL is `--dart-define=API_BASE_URL=...` (default `http://10.0.2.2:8080`,
  the host as seen from the Android emulator). Only debug builds allow cleartext HTTP.

## Partial updates (PATCH)

Updates that must allow both "leave untouched" and "clear to null" in one
request (e.g. `PATCH /expenses/{id}`) use a mutable request class with setters
plus a `hasX()` flag per field — not a record. Jackson 3 deserializes an
absent property and an explicit `null` identically for records (even with
`Optional<T>` components), but only calls a setter when the property is
present. The service applies a field only when `hasX()` is true.

Dates/times: when the user records *when something happened* as read off a
receipt or bank statement (e.g. `expense.paidAt`), use `LocalDateTime` +
`TIMESTAMP` (no time zone) — stores the wall-clock time exactly as printed,
no UTC shift moving a 23:30 purchase into the next day/month. Use `Instant` +
`TIMESTAMPTZ` only for system-generated moments (audit `created_at`, token
expiry). JSON format: `"2026-10-12T14:35:20"`; date-only is rejected (400).

Avoid SQL reserved words as column names (`value`, `date`, ...) — use
`amount`, `payment_date`, etc. instead of quoting identifiers.

## Auth: custom endpoints, not a full OAuth2 Authorization Server

We tried wiring this through `spring-boot-starter-oauth2-authorization-server`
with `client_credentials` for an "admin API" and then discarded it — it
didn't fit a single-user-owns-their-data app. Current design:

- `POST /auth/login`, `POST /auth/refresh`, `POST /auth/logout` — plain REST
  endpoints in `AuthService`/`AuthController`, public (no Bearer token
  required — the password or the refresh token itself is the proof).
- Access tokens are JWTs signed with an RSA key pair, built directly via
  `NimbusJwtEncoder`/`NimbusJwtDecoder` in `config/JwtConfig.java` (no
  Authorization Server framework involved). Claims are minimal: `iss`,
  `sub` (email), `iat`, `exp`. No `scope`/`uid` claims — resolve the user by
  `sub` when needed.
- Refresh tokens are opaque random strings (not JWTs), stored **hashed**
  (SHA-256) in the `refresh_tokens` table with `expires_at` + `revoked`.
  `/auth/refresh` **rotates**: the old token is revoked and a new pair is
  issued. `/auth/logout` revokes the given refresh token; idempotent for
  unknown tokens (don't leak whether a token existed).
- Logout only revokes the refresh token — the current access token stays
  valid until its natural (short) expiry. Deliberate trade-off: no
  per-request revocation check, simpler and no extra latency on the hot
  path. If the account is soft-deleted, refresh is cut off automatically
  (the active-user check in `/auth/refresh` already covers it).
- TTLs are configurable: `bookkeeper.auth.access-token-ttl` (15m),
  `bookkeeper.auth.refresh-token-ttl` (7d), in `application.yml`.

- **Signing key:** `bookkeeper.auth.private-key-location` points to a PKCS#8 PEM file
  (the public key is derived from it). Without the property (dev, tests) a key is generated
  on every boot; set but empty or unreadable stops the boot. No rotation: replacing the
  file only makes clients refresh once, since refresh tokens don't depend on it.
- **Login attempts** (`LoginAttempts`): `login-max-attempts` per client address in each
  `login-attempts-window`, then 429 `TOO_MANY_LOGIN_ATTEMPTS` with `Retry-After`; a
  successful login starts over. Per address, not per account, so knowing the user's email
  is not enough to lock them out. In memory: fine while there is a single instance.

## Soft delete

Entities that need deletion use an `active` boolean column (default `true`)
instead of a real `DELETE`. Repository methods are named `...AndActiveTrue`.
Service-layer lookups always filter on `active` so a soft-deleted row is
invisible to the API while still present in the database.

## Database / migrations

Flyway, sequential `V1`, `V2`, ... files under `src/main/resources/db/migration`.
Never edit an existing migration file — always add a new one, even for
a one-column tweak (e.g. `V3` added `active`, `V4` added `refresh_tokens`,
`V7` renamed `payment_date` → `paid_at`). This includes **uncommitted**
migrations: the user runs the app against the local dev Postgres between
turns, so any migration that exists on disk may already be applied there, and
editing it breaks Flyway's checksum validation. To check what's applied:
`wsl docker exec bookkeeper-postgres psql -U bookkeeper -d bookkeeper -c "select version, checksum from flyway_schema_history"`.

## Testing stack

- **H2 in-memory** (`MODE=PostgreSQL`), not Testcontainers — Testcontainers
  was tried first and explicitly dropped for being too slow to loop on
  locally. Don't reintroduce it without asking.
- Repository tests: `@DataJpaTest` + `@AutoConfigureTestDatabase(replace = Replace.NONE)`
  (so it uses the H2 config instead of Boot's own auto-replaced datasource,
  which would skip Flyway).
- Service tests: pure Mockito, no Spring context.
- Controller tests: `@SpringBootTest(webEnvironment = RANDOM_PORT)` +
  `@AutoConfigureTestRestTemplate` + `TestRestTemplate` (the annotation is
  required explicitly in this Spring Boot version — it's not auto-added by
  `@SpringBootTest` alone).
- `src/test/resources/application.yml` **fully replaces** the main
  `application.yml` during tests (it does not layer on top of
  `application-dev.yml`/`application-prod.yml`). Any new property added to
  the main config (e.g. `bookkeeper.auth.*`) must be duplicated there too,
  or the test context fails to start with a placeholder-resolution error.
- The H2 database is shared by every test class in a run and controller
  tests commit their data, so test users need **emails unique across the
  whole suite** — a reused email only fails in the full run, with a
  unique-constraint violation.
- After deleting/renaming a migration, run `mvnw clean test` — a stale copy in
  `target/classes` causes "Found more than one migration with version N".
- Test classes must end in `Test` (e.g. `UserControllerTest`), not `IT` —
  there's no Failsafe plugin configured, so Surefire (`mvn test`) silently
  skips anything matching the `*IT` naming convention.

## Config profiles

- `application.yml` — shared base (app name, `spring.profiles.active: dev`,
  JPA/Flyway common settings, `bookkeeper.auth.*` TTLs).
- `application-dev.yml` — plain local values, no env var indirection.
  Swagger/OpenAPI enabled here.
- `application-prod.yml` — values as `${ENV_VAR}`, **without a default** for anything
  secret or server-specific, so nothing from the repo reaches production
  (`ProdProfileTest`). Swagger/OpenAPI disabled here (`springdoc.*.enabled: false`).
- Swagger paths are permitted in the security filter unconditionally — safe
  because in prod they 404 anyway (springdoc disabled), so no profile-gated
  security rule is needed on top of the profile-gated springdoc properties.

### Production settings

- Required: `DB_HOST`, `DB_NAME`, `DB_USER`, `DB_PASSWORD`, `JWT_PRIVATE_KEY_LOCATION`
  (e.g. `file:/run/secrets/jwt.pem`, readable by uid 10001). Optional: `DB_PORT` (5432),
  `REGISTRATION_ENABLED` (false).
- Key: `openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:3072 -out jwt.pem`.
- `backend/Dockerfile`: multi-stage, layered jar, non-root, `prod` profile by default. It
  skips tests, so run `mvnw test` before building. `.dockerignore` is an allowlist: `.env`
  and `samples/` never enter the build.
- The backend must only be reachable through the reverse proxy: it trusts
  `X-Forwarded-For` from private networks to tell clients apart.
- It used ~400 MB in a container limited to 512 MB, Postgres ~55 MB: plan for 2 GB of RAM.

## Git workflow

- Repo is initialized; commit only when explicitly asked, never proactively.
- Never run `git config` — if identity isn't set, ask the user to do it
  themselves (they can use `! git config --global ...` in the session).
- Commit subject: `type(scope): what changed`, in English — e.g.
  `feat(backend): import credit card bills`.
  - Types: `feat`, `fix`, `refactor`, `test`, `docs`, `chore`, `ci`.
  - Scopes: `backend`, `mobile`, `web`, `repo` (root files, general docs).
  - A change on both sides becomes two commits, one per scope.
  - Commits before 2026-12-27 have no scope; leave them, don't rewrite history.
- Commit body: one short paragraph explaining *why*, ending with
  `Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>`.
- `.mcp.json` is intentionally left untracked — don't `git add -A` blindly;
  check `git status` and stage files explicitly when in doubt.

## Environment notes specific to this machine

- Spring Boot 4.1.1 / Spring Security 7.1.1 / Spring Framework 7 / springdoc
  3.x are all very recent majors — package names and artifact ids have moved
  from what older training data expects (e.g. `spring-boot-starter-webmvc-test`
  instead of `spring-boot-starter-test`, `org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest`
  instead of the old `org.springframework.boot.test.autoconfigure.orm.jpa`
  package, Testcontainers 2.x renamed artifacts to `testcontainers-postgresql`/
  `testcontainers-junit-jupiter`). When adding a new dependency or using an
  unfamiliar API in this stack, verify the actual artifact/class/method
  (resolve the dependency, `javap` the class) rather than assuming parity
  with older Spring Boot versions.
- Docker on this machine only runs inside WSL (Ubuntu), not natively on
  Windows — relevant only if Testcontainers (or anything else needing
  Docker) comes back into play.
