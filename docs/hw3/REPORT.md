---
title: "Homework 3: Integration Testing of the Bank App"
subtitle: "Call graph, pair-wise integration, mock objects and JUnit tests"
author:
  - "Student 1: ______________________"
  - "Student 2: ______________________"
date: "2026-11-26"
---

> **Build note (read before converting to PDF).**
> The diagrams are kept as PlantUML source next to this report. Render them to
> PNG first so the image links below resolve:
>
> ```bash
> cd docs/hw3
> plantuml -tpng call_graph.puml pairwise_integration.puml mock_objects.puml
> pandoc REPORT.md -o REPORT.pdf
> ```

# 1. Introduction

This report documents the integration-testing work for the `bank_app` project, a
small Java 11 / Maven application with no web framework. The application has a
layered design:

| Layer | Classes | Responsibility |
|---|---|---|
| Menu | `BankApp` | Interactive console loop (deposit / withdraw / statement / exit) |
| Domain | `Account`, `User` | Balance, account holder, statement rendering |
| Operations | `Operation`, `Deposit`, `Withdrawal` | Amount validation and balance mutation |
| Persistence | `Database` | H2 in-memory database wrapper and JDBC connection |
| Utilities | `DateUtils` | Timestamp formatting for statements |
| Exceptions | `InvalidAmountException`, `InsufficientBalanceException` | Domain errors |

The goal of the assignment was to design integration tests that exercise pairs of
these classes together, using mock objects for the collaborators that cross the
integration boundary. All tests are JUnit 5 tests and use Mockito 5.24.0.

# 2. Method Call Graph

The call graph was produced with PlantUML from the actual method calls in the
source code; it is not hand-drawn. The source file is
`docs/hw3/call_graph.puml`, so the diagram can be regenerated at any time.

![Figure 1 — Method call graph of the Bank App](call_graph.png){width=100%}

The main call chains are:

- **Startup:** `BankApp.main` constructs `Database`, `User`, `Account` and `Scanner`,
  then calls `BankApp.runMenu`.
- **Menu loop:** `runMenu` constructs `Deposit` and `Withdrawal`, reads input with
  `Scanner`, calls the real operation objects, and delegates the statement to
  `Account.printStatement(PrintStream)`.
- **Operations:** `Deposit.execute` and `Withdrawal.execute` validate the amount
  with `Double.isFinite` and then call `Account.getBalance`, `Account.setBalance`
  and `Account.saveTransaction`.
- **Persistence:** `Account.saveTransaction` obtains the shared connection from
  `Database.getConnection` and uses `PreparedStatement` (`setTimestamp`,
  `setDouble`, `setString`, `executeUpdate`).
- **Statement:** `Account.printStatement` uses `Statement.executeQuery`,
  iterates the `ResultSet`, formats each timestamp with `DateUtils.formatDate`,
  and prints through `PrintStream`.
- **Database lifecycle:** `Database` constructs the `TRANSACTION` table through
  `DriverManager.getConnection` and `createTransactionTable`; `isTableCreated`
  goes through `isConnected` and the JDBC metadata API.

# 3. Pair-wise Integration Strategy

Pair-wise integration tests combine two classes (or one class and one external
boundary) at a time. The class that owns the behaviour under test is kept real;
its collaborators are replaced by test doubles where they would otherwise pull in
a database, the console, or the JDBC driver. Seven pairs are covered, using seven
real classes.

| ID | Pair under test | Integration test class |
|---|---|---|
| P1 | `Deposit` / `Withdrawal` ↔ `Account` | `OperationAccountIntegrationTest` |
| P2 | `Account` ↔ `Database` / JDBC | `AccountDatabaseIntegrationTest` |
| P3 | `Account` ↔ `User` | `AccountDatabaseIntegrationTest`, `BankAppAccountIntegrationTest` |
| P4 | `Account` ↔ `DateUtils` | `AccountDatabaseIntegrationTest` |
| P5 | `BankApp` ↔ `Account` | `BankAppAccountIntegrationTest` |
| P6 | `BankApp` ↔ `Deposit` / `Withdrawal` | `BankAppAccountIntegrationTest` |
| P7 | `BankApp` ↔ `PrintStream` | `BankAppAccountIntegrationTest` |

![Figure 2 — Pair-wise integration test design](pairwise_integration.png){width=100%}

## 3.1 Test cases per integration suite

| Integration test class | Pair(s) | Number of cases |
|---|---|---|
| `OperationAccountIntegrationTest` | P1 | 15 |
| `AccountDatabaseIntegrationTest` | P2, P3, P4 | 16 |
| `BankAppAccountIntegrationTest` | P3, P5, P6, P7 | 16 |
| **Total** | | **47** |

The assignment requires at least 20 cases; the suite contains **47 integration
test cases**, all running against mock collaborators.

# 4. Mock Objects

Three primary mock objects are used. Each one handles at least five
`when(...).thenReturn(...)` behaviours, as required. Five additional mock objects
support the JDBC and console boundaries.

![Figure 3 — Mock objects and their stubbed behaviours](mock_objects.png){width=100%}

## 4.1 Primary mock objects (5+ behaviours each)

### Account mock — 6 stubbed behaviours

| # | Stub |
|---|---|
| 1 | `when(account.getBalance()).thenReturn(0.0)` |
| 2 | `when(account.getBalance()).thenReturn(100.0, 40.0)` |
| 3 | `when(account.getUser()).thenReturn(user)` |
| 4 | `when(account.saveTransaction(75.0, "Deposit")).thenReturn(true)` |
| 5 | `when(account.saveTransaction(40.0, "Withdrawal")).thenReturn(true)` |
| 6 | `when(account.saveTransaction(anyDouble(), anyString())).thenReturn(false)` |

### Database mock — 5 stubbed behaviours

| # | Stub |
|---|---|
| 1 | `when(database.getConnection()).thenReturn(connection)` |
| 2 | `when(database.isConnected()).thenReturn(true)` |
| 3 | `when(database.isConnected()).thenReturn(false)` |
| 4 | `when(database.isTableCreated("TRANSACTION")).thenReturn(true)` |
| 5 | `when(database.isTableCreated("ACCOUNTS")).thenReturn(false)` |

### ResultSet mock — 7 stubbed behaviours

| # | Stub |
|---|---|
| 1 | `when(resultSet.next()).thenReturn(false)` |
| 2 | `when(resultSet.next()).thenReturn(true, false)` |
| 3 | `when(resultSet.next()).thenReturn(true, true, false)` |
| 4 | `when(resultSet.getTimestamp("date")).thenReturn(TIMESTAMP)` |
| 5 | `when(resultSet.getString("type")).thenReturn("Deposit")` |
| 6 | `when(resultSet.getString("type")).thenReturn("Withdrawal", "Transfer")` |
| 7 | `when(resultSet.getDouble("amount")).thenReturn(100.0, 30.0)` |

## 4.2 Supporting mock objects

| Mock | Role in the tests |
|---|---|
| `Connection` | Returns the prepared/ordinary statements and is verified never to be closed |
| `PreparedStatement` | Captures SQL binding and close behaviour for `saveTransaction` |
| `Statement` | Returns the result set for `printStatement` and is verified closed |
| `PrintStream` | Captures menu and statement output for `verify(...)` assertions |
| `User` | Supplies the account holder name used by the menu greeting |

In total the suite creates **8 mock types** (3 primary + 5 supporting) and
contains **54 `when(...)` stubbings**.

# 5. JUnit Tests with Mock Objects

All 47 integration tests use at least one Mockito mock. The suite is registered as
`com.bankapp.suites.IntegrationTestSuite` so that the existing Maven
`*TestSuite` filter picks it up.

| Test class | Tests with mocks | Main assertions |
|---|---|---|
| `OperationAccountIntegrationTest` | 15 | Balance mutation, operation validation, transaction type |
| `AccountDatabaseIntegrationTest` | 16 | SQL statement text, parameter binding, statement rendering, SQL-error handling |
| `BankAppAccountIntegrationTest` | 16 | Menu output, option dispatch, error messages, loop termination |
| **Total** | **47** | (requirement: 40) |

Example of a test that combines a real operation object with a mocked Account:

```java
@Test
void withdrawalReducesBalance() throws Exception {
    when(account.getBalance()).thenReturn(100.0);

    withdrawal.execute(30.0);

    verify(account).setBalance(70.0);
}
```

# 6. verify() Usage

The suite contains **51 `verify(...)` calls**, well above the required 10. They
check both interactions and the absence of side effects.

| Test class | `verify(...)` calls | Representative checks |
|---|---|---|
| `OperationAccountIntegrationTest` | 19 | `verify(account).setBalance(...)`, `verify(account, never()).saveTransaction(...)`, `verify(account, times(1)).setBalance(40.0)` |
| `AccountDatabaseIntegrationTest` | 10 | `verify(connection).prepareStatement(INSERT_SQL)`, `verify(preparedStatement).setDouble(2, 100.0)`, `verify(statement).close()`, `verify(connection, never()).close()` |
| `BankAppAccountIntegrationTest` | 22 | `verify(out).println("Deposit of 100.0 successful.")`, `verify(account).printStatement(out)`, `verify(out, times(3)).println("\nWelcome, Alice!")` |
| **Total** | **51** | |

Representative examples:

```java
verify(account).setBalance(100.0);
verify(account, never()).setBalance(anyDouble());
verify(connection).prepareStatement(INSERT_SQL);
verify(preparedStatement).setTimestamp(eq(1), any(Timestamp.class));
verify(statement).close();
verify(resultSet).close();
verify(connection, never()).close();
verify(out).println("Invalid option, please try again.");
verify(account).printStatement(out);
verify(out, times(3)).println("\nWelcome, Alice!");
```

# 7. Results

The complete Maven test run passes:

```text
Tests run: 131, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

This total is made up of the 84 pre-existing tests and the **47 new integration
tests**. Running only the new suite gives:

```text
mvn test -Dtest=IntegrationTestSuite
Tests run: 47, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

| Suite | Tests | Result |
|---|---|---|
| `OperationsTestSuite` | 33 | Pass |
| `CoreTestSuite` | 34 | Pass |
| `Hw2TestSuite` | 17 | Pass |
| `IntegrationTestSuite` | 47 | Pass |
| **All suites** | **131** | **Pass** |

# 8. How to Reproduce

```bash
# Full build and test run
mvn clean test

# Only the HW3 integration tests
mvn test -Dtest=IntegrationTestSuite

# Render the diagrams and build the PDF report
cd docs/hw3
plantuml -tpng call_graph.puml pairwise_integration.puml mock_objects.puml
pandoc REPORT.md -o REPORT.pdf
```

# 9. Conclusion

The homework requirements are met:

- a method-level call graph generated from the source with PlantUML;
- seven pair-wise integration pairs across seven classes;
- 47 integration test cases (requirement: 20);
- three primary mock objects with 6, 5 and 7 stubbed behaviours (requirement: 5 each);
- 47 JUnit tests with mock objects (requirement: 40);
- 51 `verify(...)` calls (requirement: 10).

All 131 tests in the project pass with `mvn test`.

---

# Appendix A — Full Integration Test Inventory

## A.1 `OperationAccountIntegrationTest` (15)

| # | Test method | Behaviour verified |
|---|---|---|
| 1 | `depositIncreasesBalance` | Deposit adds the amount to the current balance |
| 2 | `depositAccumulatesOnExistingBalance` | Deposit accumulates on a non-zero balance |
| 3 | `depositAcceptsSmallestAmount` | Deposit accepts 0.01 |
| 4 | `depositRecordsTransactionWithType` | Deposit stores type `"Deposit"` |
| 5 | `depositRejectsZero` | Zero amount raises `InvalidAmountException`, no side effects |
| 6 | `depositRejectsNegative` | Negative amount is rejected |
| 7 | `depositRejectsNaN` | NaN is rejected |
| 8 | `depositRejectsNonFiniteAmounts` | Positive and negative infinity are rejected |
| 9 | `depositUpdatesBalanceEvenIfSaveFails` | Balance is updated even when persistence returns `false` |
| 10 | `withdrawalReducesBalance` | Withdrawal subtracts the amount |
| 11 | `withdrawalAllowsFullBalance` | The full balance can be withdrawn |
| 12 | `withdrawalRecordsTransactionWithType` | Withdrawal stores type `"Withdrawal"` |
| 13 | `withdrawalRejectsAmountAboveBalance` | Over-balance withdrawal raises `InsufficientBalanceException` with no side effects |
| 14 | `withdrawalChecksUpdatedBalance` | A second withdrawal uses the updated balance |
| 15 | `withdrawalRejectsInvalidAmounts` | Zero, negative, NaN and infinities are rejected |

## A.2 `AccountDatabaseIntegrationTest` (16)

| # | Test method | Behaviour verified |
|---|---|---|
| 1 | `saveTransactionReturnsTrueOnSuccess` | Returns `true` when the insert succeeds |
| 2 | `saveTransactionUsesInsertStatement` | Prepares the expected `INSERT` SQL |
| 3 | `saveTransactionBindsTimestamp` | Binds the timestamp at index 1 |
| 4 | `saveTransactionBindsAmount` | Binds the amount at index 2 |
| 5 | `saveTransactionBindsType` | Binds the type at index 3 |
| 6 | `saveTransactionReturnsFalseWhenInsertFails` | Returns `false` on `SQLException` from `executeUpdate` |
| 7 | `saveTransactionReturnsFalseWhenPreparingFails` | Returns `false` when `prepareStatement` fails |
| 8 | `saveTransactionClosesPreparedStatement` | Closes the prepared statement |
| 9 | `printStatementEmptyResult` | Prints header and zero balance when there are no rows |
| 10 | `printStatementDepositRow` | Prints a deposit row and adds to the balance |
| 11 | `printStatementWithdrawalRow` | Prints a withdrawal row and subtracts from the balance |
| 12 | `printStatementUnknownType` | Ignores unknown transaction types |
| 13 | `printStatementAccumulatesRows` | Accumulates multiple rows |
| 14 | `printStatementHandlesSqlException` | Produces no output when `createStatement` throws |
| 15 | `printStatementClosesResourcesButKeepsConnection` | Closes statement and result set, never the connection |
| 16 | `databaseConnectivityFlagsAreMocked` | Database connectivity and table-state stubs behave as configured |

## A.3 `BankAppAccountIntegrationTest` (16)

| # | Test method | Behaviour verified |
|---|---|---|
| 1 | `menuGreetsUser` | Menu greets the account holder |
| 2 | `menuPrintsAllOptions` | All five menu lines are printed |
| 3 | `depositOptionPromptsForAmount` | Option 1 prompts for the deposit amount |
| 4 | `depositOptionUpdatesBalance` | Option 1 calls the real `Deposit` operation |
| 5 | `depositOptionPrintsSuccess` | Option 1 prints the success message |
| 6 | `depositOptionRecordsTransaction` | Option 1 stores the `"Deposit"` transaction |
| 7 | `depositInvalidAmountPrintsError` | Option 1 prints the invalid-amount error |
| 8 | `depositInvalidAmountDoesNotChangeBalance` | Invalid deposit has no side effects |
| 9 | `withdrawalOptionPromptsForAmount` | Option 2 prompts for the withdrawal amount |
| 10 | `withdrawalOptionUpdatesBalance` | Option 2 calls the real `Withdrawal` operation |
| 11 | `withdrawalInsufficientBalancePrintsError` | Option 2 prints the insufficient-balance error |
| 12 | `withdrawalInvalidAmountPrintsError` | Option 2 prints the invalid-amount error |
| 13 | `statementOptionDelegatesToAccount` | Option 3 delegates to `Account.printStatement` |
| 14 | `exitOptionPrintsGoodbye` | Option 4 prints the goodbye message |
| 15 | `unknownOptionPrintsWarning` | An unknown option prints a warning |
| 16 | `loopRunsUntilExit` | The menu loops until option 4 is chosen |
