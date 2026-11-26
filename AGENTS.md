# AGENTS.md

Small Java 11 / Maven bank-app (no Spring). Layered: `com.bankapp` (menu), `.account`, `.operation`, `.db`, `.utils`, `.exceptions`. H2 in-memory + Log4j2.

## Build & run

- `mvn clean install` — build.
- `mvn exec:java -Dexec.mainClass="com.bankapp.BankApp"` — run the interactive menu (exec-maven-plugin is resolved on demand; not declared in `pom.xml`).
- `mvn test` — run the suite. JaCoCo report at `target/site/jacoco`.

## Test gotchas (read before trusting results)

- **`mvn test` exits 0 even when tests fail** — surefire sets `testFailureIgnore=true`. Never trust `BUILD SUCCESS` or `$?`; read the `Tests run: N, Failures: F` line or `target/surefire-reports/`.
- **Plain `mvn test` runs only the `*TestSuite` classes**, not individual test classes: surefire `<includes>**/*TestSuite.java</includes>` matches `com.bankapp.suites.{OperationsTestSuite,CoreTestSuite,Hw2TestSuite,IntegrationTestSuite}` (131 tests). A new test class is silently skipped unless added to a suite.
- Integration tests live in `com.bankapp.integration` and are wired through `IntegrationTestSuite`. Run them alone with `mvn test -Dtest=IntegrationTestSuite`. They use Mockito 5.24.0 (`mockito-core`, test scope) with programmatic `Mockito.mock(...)` (no strict-stubbing extension). HW3 diagrams are in `docs/hw3/*.puml`.
- Run one class/suite explicitly (this overrides the includes filter): `mvn test -Dtest=DepositTest` / `mvn test -Dtest=OperationsTestSuite`.
- Parameterized tests: `DepositTest`, `WithdrawalTest`, `AccountTest`, `DateUtilsTest`. Test helper: `com.bankapp.support.TransactionTable`.

## Mutation testing (currently broken)

- `mutation/mutants/M01..M10` are full copies of `Withdrawal.java`, one change each; see `mutation/mutants/MUTANTS.txt`.
- `bash mutation/run-mutants.sh` (or `mutation/run-mutants.ps1`) swaps each mutant into `src`, runs `mvn -q -B test -Dtest=WithdrawalTest -Djacoco.skip=true`, restores the original via a trap.
- **The script classifies a mutant as KILLED only on a non-zero Maven exit code, but `testFailureIgnore=true` forces exit 0**, so it currently prints `Mutation score: 0 / 10 killed` for every run even though failures appear in the log. To classify correctly, grep the output for `<<< FAILURE!` / `Failures:` instead of the exit code. `mutation/results-before.txt` / `results-after.txt` predate the `testFailureIgnore` change.

## Architecture notes

- Menu loop is `BankApp.runMenu(Scanner, PrintStream, Account)` — tests drive it by injecting a `Scanner` over input and a `PrintStream` sink. Don't change that signature.
- `Operation` (`Deposit`, `Withdrawal`) validates amounts with `!Double.isFinite(amount) || amount <= 0`: NaN/Infinity are rejected explicitly because NaN passes `amount <= 0`. Keep this pattern in new operations.
- `Database` default constructor makes a **unique** in-memory DB per instance (`jdbc:h2:mem:bankappdb_<uuid>;DB_CLOSE_DELAY=-1`) so tests are isolated. `Database(String jdbcUrl)` shares a DB by URL.
- `Account.printStatement` deliberately does **not** close the shared connection (see comment) — closing it broke later transactions. `Account` recomputes balance from `TRANSACTION` rows by `type` string.
- `Database.isTableCreated` uppercases with `Locale.ROOT`; the default (Turkish) locale maps `i` to dotted `İ` and the table lookup fails. Keep `Locale.ROOT`.
- Log4j2 writes to `logs/app.log` (gitignored).

## Repo facts

- Remote: `origin` = `SarpAkin/bank_app`, `upstream` = `Ta95/bank_app`. The clone URL in `README.md` is stale.
- `class_diagram.wsd` (PlantUML) is the UML diagram; HW2 flowcharts live in `docs/hw2/flowcharts`.
- No `kilo.json` and no other instruction files. `.idea/`, `target/`, `out/`, `logs/` are gitignored artifacts.
