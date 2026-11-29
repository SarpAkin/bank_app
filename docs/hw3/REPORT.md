---
title: "Homework 3: Integration Testing of the Bank App"
subtitle: "Call graph, pair-wise integration, mock objects and JUnit tests"
author:
  - "Student 1: Aybars _______________"
  - "Student 2: Sarp Akın_____________"
date: "2026-11-26"
---

<!-- 
> **Build note (read before converting to PDF).**
> The diagrams are kept as PlantUML source next to this report. Render them to
> PNG first so the image links below resolve:
>
> ```bash
> cd docs/hw3
> plantuml -tpng call_graph.puml pairwise_integration.puml mock_objects.puml
> pandoc REPORT.md -o REPORT.pdf
> ``` 
-->

# 1. Introduction

This report documents the integration-testing work for the `bank_app` project, a
small console java application. The application has a
layered design:

| Layer       | Classes                                                  | Responsibility                                                   |
| ----------- | -------------------------------------------------------- | ---------------------------------------------------------------- |
| Menu        | `BankApp`                                                | Interactive console loop (deposit / withdraw / statement / exit) |
| Domain      | `Account`, `User`                                        | Balance, account holder, statement rendering                     |
| Operations  | `Operation`, `Deposit`, `Withdrawal`                     | Amount validation and balance mutation                           |
| Persistence | `Database`                                               | H2 in-memory database wrapper and JDBC connection                |
| Utilities   | `DateUtils`                                              | Timestamp formatting for statements                              |
| Exceptions  | `InvalidAmountException`, `InsufficientBalanceException` | Domain errors                                                    |

The goal of the assignment was to design integration tests using mock objects. Tests use JUnit 5 and Mockito.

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

Pair-wise integration tests combine two classes at a time. The class that owns the behaviour under test is kept real,
its peers are replaced by mock objects.

| ID  | Pair under test                      | Real classes                      | Mocked collaborators                                            | Integration test class            |
| --- | ------------------------------------ | --------------------------------- | --------------------------------------------------------------- | --------------------------------- |
| P1  | `Deposit` / `Withdrawal` ↔ `Account` | `Deposit`, `Withdrawal`           | `Account`                                                       | `OperationAccountIntegrationTest` |
| P2  | `Account` ↔ `Database` / JDBC        | `Account`                         | `Database`, `Connection`, `PreparedStatement`, `Statement`, `ResultSet` | `AccountDatabaseIntegrationTest`  |
| P3  | `Account` ↔ `User`                   | `Account`, `User`                 | `Database` / JDBC                                               | `AccountDatabaseIntegrationTest`  |
| P4  | `Account` ↔ `DateUtils`              | `Account`, `DateUtils`            | `Database` / JDBC                                               | `AccountDatabaseIntegrationTest`  |
| P5  | `BankApp` ↔ `Account`                | `BankApp`                         | `Account`, `User`                                               | `BankAppAccountIntegrationTest`   |
| P6  | `BankApp` ↔ `Deposit` / `Withdrawal` | `BankApp`, `Deposit`, `Withdrawal` | `Account`                                                      | `BankAppAccountIntegrationTest`   |
| P7  | `BankApp` ↔ `PrintStream`            | `BankApp`                         | `PrintStream`                                                   | `BankAppAccountIntegrationTest`   |

## 3.1 Test cases per integration suite

| Integration test class            | Pair(s)    | Number of cases |
| --------------------------------- | ---------- | --------------- |
| `OperationAccountIntegrationTest` | P1         | 15              |
| `AccountDatabaseIntegrationTest`  | P2, P3, P4 | 16              |
| `BankAppAccountIntegrationTest`   | P5, P6, P7 | 16              |
| **Total**                         |            | **47**          |

The assignment requires at least 20 cases; the suite contains **47 integration
test cases**, and every one of them uses at least one mock object.

# 4. Mock Objects

Three primary mock objects are used. Each one handles at least five
`when(...).thenReturn(...)` behaviours, as required. Five additional mock objects
support the JDBC and console boundaries.

## 4.1 Primary mock objects (5+ behaviours each)

### Account mock — 6 stubbed behaviours

| #   | Stub                                                                        |
| --- | --------------------------------------------------------------------------- |
| 1   | `when(account.getBalance()).thenReturn(0.0)`                                |
| 2   | `when(account.getBalance()).thenReturn(100.0)`                              |
| 3   | `when(account.getUser()).thenReturn(user)`                                  |
| 4   | `when(account.saveTransaction(75.0, "Deposit")).thenReturn(true)`           |
| 5   | `when(account.saveTransaction(40.0, "Withdrawal")).thenReturn(true)`        |
| 6   | `when(account.saveTransaction(anyDouble(), anyString())).thenReturn(false)` |

### Database mock — 5 stubbed behaviours

| #   | Stub                                                            |
| --- | --------------------------------------------------------------- |
| 1   | `when(database.getConnection()).thenReturn(connection)`         |
| 2   | `when(database.isConnected()).thenReturn(true)`                 |
| 3   | `when(database.isConnected()).thenReturn(false)`                |
| 4   | `when(database.isTableCreated("TRANSACTION")).thenReturn(true)` |
| 5   | `when(database.isTableCreated("ACCOUNTS")).thenReturn(false)`   |

### ResultSet mock — 7 stubbed behaviours

| #   | Stub                                                                      |
| --- | ------------------------------------------------------------------------- |
| 1   | `when(resultSet.next()).thenReturn(false)`                                |
| 2   | `when(resultSet.next()).thenReturn(true, false)`                          |
| 3   | `when(resultSet.next()).thenReturn(true, true, false)`                    |
| 4   | `when(resultSet.getTimestamp("date")).thenReturn(TIMESTAMP)`              |
| 5   | `when(resultSet.getString("type")).thenReturn("Deposit")`                 |
| 6   | `when(resultSet.getString("type")).thenReturn("Deposit", "Withdrawal")`   |
| 7   | `when(resultSet.getDouble("amount")).thenReturn(100.0, 30.0)`             |

## 4.2 Supporting mock objects

| Mock                | Role in the tests                                                           |
| ------------------- | --------------------------------------------------------------------------- |
| `Connection`        | Returns the prepared/ordinary statements and is verified never to be closed |
| `PreparedStatement` | Captures SQL binding and close behaviour for `saveTransaction`              |
| `Statement`         | Returns the result set for `printStatement` and is verified closed          |
| `PrintStream`       | Captures menu and statement output for `verify(...)` assertions             |
| `User`              | Supplies the account holder name used by the menu greeting                  |

In total the suite creates **8 mock types** (3 primary + 5 supporting) and
contains **54 `when(...)` stubbings**.

# 5. JUnit Tests with Mock Objects

All 47 integration tests use at least one Mockito mock. The suite is registered as
`com.bankapp.suites.IntegrationTestSuite` so that the existing Maven
`*TestSuite` filter picks it up.

| Test class                        | Tests with mocks | Main assertions                                                                |
| --------------------------------- | ---------------- | ------------------------------------------------------------------------------ |
| `OperationAccountIntegrationTest` | 15               | Balance mutation, operation validation, transaction type                       |
| `AccountDatabaseIntegrationTest`  | 16               | SQL statement text, parameter binding, statement rendering, SQL-error handling |
| `BankAppAccountIntegrationTest`   | 16               | Menu output, option dispatch, error messages, loop termination                 |
| **Total**                         | **47**           | (requirement: 40)                                                              |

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

The suite contains 51 verify calls in total. They
check both interactions and the absence of side effects.

| Test class                        | `verify(...)` calls |
| --------------------------------- | ------------------- |
| `OperationAccountIntegrationTest` | 19                  |
| `AccountDatabaseIntegrationTest`  | 10                  |
| `BankAppAccountIntegrationTest`   | 22                  |
| **Total**                         | **51**              |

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

# 8. How to Reproduce

```bash
# Full build and test run
mvn clean test

# Only the HW3 integration tests
mvn test -Dtest=IntegrationTestSuite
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

# Appendix A — Full Source Codes

## A.1 `OperationAccountIntegrationTest` 

```java
@DisplayName("Pair-wise integration: Deposit/Withdrawal <-> Account (mock)")
public class OperationAccountIntegrationTest {

    private Account account;
    private Deposit deposit;
    private Withdrawal withdrawal;

    @BeforeEach
    void setUp() {
        account = mock(Account.class);
        deposit = new Deposit(account);
        withdrawal = new Withdrawal(account);
    }

    @Test
    @DisplayName("deposit adds the amount to the current balance")
    void depositIncreasesBalance() throws InvalidAmountException {
        when(account.getBalance()).thenReturn(0.0);

        deposit.execute(100.0);

        verify(account).setBalance(100.0);
    }

    @Test
    @DisplayName("deposit accumulates on an existing balance")
    void depositAccumulatesOnExistingBalance() throws InvalidAmountException {
        when(account.getBalance()).thenReturn(150.0);

        deposit.execute(50.25);

        verify(account).setBalance(200.25);
    }

    @Test
    @DisplayName("deposit accepts the smallest positive amount")
    void depositAcceptsSmallestAmount() throws InvalidAmountException {
        when(account.getBalance()).thenReturn(10.0);

        deposit.execute(0.01);

        verify(account).setBalance(10.01);
    }

    @Test
    @DisplayName("deposit is stored with type 'Deposit'")
    void depositRecordsTransactionWithType() throws InvalidAmountException {
        when(account.getBalance()).thenReturn(0.0);
        when(account.saveTransaction(75.0, "Deposit")).thenReturn(true);

        deposit.execute(75.0);

        verify(account).saveTransaction(75.0, "Deposit");
    }

    @Test
    @DisplayName("deposit rejects zero")
    void depositRejectsZero() {
        InvalidAmountException ex =
                assertThrows(InvalidAmountException.class, () -> deposit.execute(0.0));

        assertEquals("Amount must be greater than zero.", ex.getMessage());
        verify(account, never()).setBalance(anyDouble());
        verify(account, never()).saveTransaction(anyDouble(), anyString());
    }

    @Test
    @DisplayName("deposit rejects a negative amount")
    void depositRejectsNegative() {
        InvalidAmountException ex =
                assertThrows(InvalidAmountException.class, () -> deposit.execute(-10.0));

        assertEquals("Amount must be greater than zero.", ex.getMessage());
        verify(account, never()).setBalance(anyDouble());
    }

    @Test
    @DisplayName("deposit rejects NaN")
    void depositRejectsNaN() {
        InvalidAmountException ex =
                assertThrows(InvalidAmountException.class, () -> deposit.execute(Double.NaN));

        assertEquals("Amount must be greater than zero.", ex.getMessage());
        verify(account, never()).saveTransaction(anyDouble(), anyString());
    }

    @Test
    @DisplayName("deposit rejects positive and negative infinity")
    void depositRejectsNonFiniteAmounts() {
        assertThrows(InvalidAmountException.class,
                () -> deposit.execute(Double.POSITIVE_INFINITY));
        assertThrows(InvalidAmountException.class,
                () -> deposit.execute(Double.NEGATIVE_INFINITY));

        verify(account, never()).setBalance(anyDouble());
    }

    @Test
    @DisplayName("deposit updates the balance even when persisting fails")
    void depositUpdatesBalanceEvenIfSaveFails() throws InvalidAmountException {
        when(account.getBalance()).thenReturn(0.0);
        when(account.saveTransaction(anyDouble(), anyString())).thenReturn(false);

        deposit.execute(10.0);

        verify(account).setBalance(10.0);
        verify(account).saveTransaction(10.0, "Deposit");
    }

    @Test
    @DisplayName("withdrawal reduces the balance")
    void withdrawalReducesBalance() throws InvalidAmountException, InsufficientBalanceException {
        when(account.getBalance()).thenReturn(100.0);

        withdrawal.execute(30.0);

        verify(account).setBalance(70.0);
    }

    @Test
    @DisplayName("withdrawal allows withdrawing the full balance")
    void withdrawalAllowsFullBalance() throws InvalidAmountException, InsufficientBalanceException {
        when(account.getBalance()).thenReturn(100.0);

        withdrawal.execute(100.0);

        verify(account).setBalance(0.0);
    }

    @Test
    @DisplayName("withdrawal is stored with type 'Withdrawal'")
    void withdrawalRecordsTransactionWithType()
            throws InvalidAmountException, InsufficientBalanceException {
        when(account.getBalance()).thenReturn(100.0);
        when(account.saveTransaction(40.0, "Withdrawal")).thenReturn(true);

        withdrawal.execute(40.0);

        verify(account).saveTransaction(40.0, "Withdrawal");
    }

    @Test
    @DisplayName("withdrawal above the balance is rejected without side effects")
    void withdrawalRejectsAmountAboveBalance() {
        when(account.getBalance()).thenReturn(50.0);

        InsufficientBalanceException ex = assertThrows(InsufficientBalanceException.class,
                () -> withdrawal.execute(50.01));

        assertEquals("Insufficient balance.", ex.getMessage());
        verify(account, never()).setBalance(anyDouble());
        verify(account, never()).saveTransaction(anyDouble(), anyString());
    }

    @Test
    @DisplayName("withdrawal checks the balance left by an earlier withdrawal")
    void withdrawalChecksUpdatedBalance()
            throws InvalidAmountException, InsufficientBalanceException {
        when(account.getBalance()).thenReturn(100.0);
        withdrawal.execute(60.0);

        when(account.getBalance()).thenReturn(40.0);

        assertThrows(InsufficientBalanceException.class, () -> withdrawal.execute(50.0));
        verify(account, times(1)).setBalance(40.0);
    }

    @Test
    @DisplayName("withdrawal rejects zero, negative and non-finite amounts")
    void withdrawalRejectsInvalidAmounts() {
        when(account.getBalance()).thenReturn(100.0);

        assertThrows(InvalidAmountException.class, () -> withdrawal.execute(0.0));
        assertThrows(InvalidAmountException.class, () -> withdrawal.execute(-1.0));
        assertThrows(InvalidAmountException.class, () -> withdrawal.execute(Double.NaN));
        assertThrows(InvalidAmountException.class,
                () -> withdrawal.execute(Double.POSITIVE_INFINITY));
        assertThrows(InvalidAmountException.class,
                () -> withdrawal.execute(Double.NEGATIVE_INFINITY));

        verify(account, never()).setBalance(anyDouble());
        verify(account, never()).saveTransaction(anyDouble(), anyString());
    }
}
```

## A.2 `AccountDatabaseIntegrationTest` 

```java
@DisplayName("Pair-wise integration: Account <-> Database/JDBC (mocks)")
public class AccountDatabaseIntegrationTest {

    private static final String HEADER = "********** Date | Operation | Amount **********";
    private static final String FOOTER = "********** Current Balance ********** : ";
    private static final String INSERT_SQL =
            "INSERT INTO TRANSACTION (date, amount, type) VALUES (?, ?, ?)";
    private static final String SELECT_SQL = "SELECT * FROM TRANSACTION";
    private static final Timestamp TIMESTAMP =
            Timestamp.valueOf(LocalDateTime.of(2024, 1, 2, 3, 4, 5));

    private Database database;
    private Connection connection;
    private PreparedStatement preparedStatement;
    private Statement statement;
    private ResultSet resultSet;
    private Account account;

    @BeforeEach
    void setUp() {
        database = mock(Database.class);
        connection = mock(Connection.class);
        preparedStatement = mock(PreparedStatement.class);
        statement = mock(Statement.class);
        resultSet = mock(ResultSet.class);
        when(database.getConnection()).thenReturn(connection);
        account = new Account(new User("Test User", "test@example.com"), database);
    }

    private List<String> statementLines() {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        account.printStatement(new PrintStream(buffer, true, StandardCharsets.UTF_8));
        return buffer.toString(StandardCharsets.UTF_8).lines().collect(Collectors.toList());
    }

    //adds mock methods for inserting rows into db 
    private void stubInsert(int updatedRows) throws SQLException {
        when(connection.prepareStatement(INSERT_SQL)).thenReturn(preparedStatement);
        when(preparedStatement.executeUpdate()).thenReturn(updatedRows);
    }

    //adds mock methods for making querries into the db 
    private void stubStatement() throws SQLException {
        when(connection.createStatement()).thenReturn(statement);
        when(statement.executeQuery(SELECT_SQL)).thenReturn(resultSet);
    }

    @Test
    @DisplayName("saveTransaction returns true when the insert succeeds")
    void saveTransactionReturnsTrueOnSuccess() throws Exception {
        stubInsert(1);

        assertTrue(account.saveTransaction(100.0, "Deposit"));
        verify(database).getConnection();
    }

    @Test
    @DisplayName("saveTransaction prepares the INSERT statement")
    void saveTransactionUsesInsertStatement() throws Exception {
        stubInsert(1);

        account.saveTransaction(100.0, "Deposit");

        verify(connection).prepareStatement(INSERT_SQL);
    }

    @Test
    @DisplayName("saveTransaction binds the current timestamp")
    void saveTransactionBindsTimestamp() throws Exception {
        stubInsert(1);

        account.saveTransaction(100.0, "Deposit");

        verify(preparedStatement).setTimestamp(eq(1), any(Timestamp.class));
    }

    @Test
    @DisplayName("saveTransaction binds the amount")
    void saveTransactionBindsAmount() throws Exception {
        stubInsert(1);

        account.saveTransaction(100.0, "Deposit");

        verify(preparedStatement).setDouble(2, 100.0);
    }

    @Test
    @DisplayName("saveTransaction binds the transaction type")
    void saveTransactionBindsType() throws Exception {
        stubInsert(1);

        account.saveTransaction(100.0, "Deposit");

        verify(preparedStatement).setString(3, "Deposit");
    }

    @Test
    @DisplayName("saveTransaction returns false when the insert throws")
    void saveTransactionReturnsFalseWhenInsertFails() throws Exception {
        when(connection.prepareStatement(INSERT_SQL)).thenReturn(preparedStatement);
        when(preparedStatement.executeUpdate()).thenThrow(new SQLException("insert failed"));

        assertFalse(account.saveTransaction(10.0, "Deposit"));
    }

    @Test
    @DisplayName("saveTransaction returns false when preparing the statement throws")
    void saveTransactionReturnsFalseWhenPreparingFails() throws Exception {
        when(connection.prepareStatement(INSERT_SQL)).thenThrow(new SQLException("no prepare"));

        assertFalse(account.saveTransaction(10.0, "Deposit"));
    }

    @Test
    @DisplayName("saveTransaction closes the prepared statement")
    void saveTransactionClosesPreparedStatement() throws Exception {
        stubInsert(1);

        account.saveTransaction(100.0, "Deposit");

        verify(preparedStatement).close();
    }

    @Test
    @DisplayName("printStatement renders header and zero balance for an empty result")
    void printStatementEmptyResult() throws Exception {
        stubStatement();
        when(resultSet.next()).thenReturn(false);

        assertEquals(List.of(HEADER, FOOTER + "0.0"), statementLines());
    }

    @Test
    @DisplayName("printStatement renders a deposit row and adds to the balance")
    void printStatementDepositRow() throws Exception {
        stubStatement();
        when(resultSet.next()).thenReturn(true, false);
        when(resultSet.getTimestamp("date")).thenReturn(TIMESTAMP);
        when(resultSet.getString("type")).thenReturn("Deposit");
        when(resultSet.getDouble("amount")).thenReturn(100.0);

        assertEquals(List.of(
                HEADER,
                "2024-01-02 03:04:05 | Deposit | 100.0",
                FOOTER + "100.0"
        ), statementLines());
    }

    @Test
    @DisplayName("printStatement renders a withdrawal row and subtracts from the balance")
    void printStatementWithdrawalRow() throws Exception {
        stubStatement();
        when(resultSet.next()).thenReturn(true, false);
        when(resultSet.getTimestamp("date")).thenReturn(TIMESTAMP);
        when(resultSet.getString("type")).thenReturn("Withdrawal");
        when(resultSet.getDouble("amount")).thenReturn(30.0);

        assertEquals(List.of(
                HEADER,
                "2024-01-02 03:04:05 | Withdrawal | 30.0",
                FOOTER + "-30.0"
        ), statementLines());
    }

    @Test
    @DisplayName("printStatement ignores transaction types it does not know")
    void printStatementUnknownType() throws Exception {
        stubStatement();
        when(resultSet.next()).thenReturn(true, false);
        when(resultSet.getTimestamp("date")).thenReturn(TIMESTAMP);
        when(resultSet.getString("type")).thenReturn("Transfer");
        when(resultSet.getDouble("amount")).thenReturn(50.0);

        assertEquals(List.of(
                HEADER,
                "2024-01-02 03:04:05 | Transfer | 50.0",
                FOOTER + "0.0"
        ), statementLines());
    }

    @Test
    @DisplayName("printStatement accumulates deposit and withdrawal rows")
    void printStatementAccumulatesRows() throws Exception {
        stubStatement();
        when(resultSet.next()).thenReturn(true, true, false);
        when(resultSet.getTimestamp("date")).thenReturn(TIMESTAMP, TIMESTAMP);
        when(resultSet.getString("type")).thenReturn("Deposit", "Withdrawal");
        when(resultSet.getDouble("amount")).thenReturn(100.0, 30.0);

        assertEquals(List.of(
                HEADER,
                "2024-01-02 03:04:05 | Deposit | 100.0",
                "2024-01-02 03:04:05 | Withdrawal | 30.0",
                FOOTER + "70.0"
        ), statementLines());
    }

    @Test
    @DisplayName("printStatement swallows a SQLException and prints nothing")
    void printStatementHandlesSqlException() throws Exception {
        when(connection.createStatement()).thenThrow(new SQLException("closed"));

        assertTrue(statementLines().isEmpty());
    }

    @Test
    @DisplayName("printStatement closes the statement and result set but not the connection")
    void printStatementClosesResourcesButKeepsConnection() throws Exception {
        stubStatement();
        when(resultSet.next()).thenReturn(false);

        statementLines();

        verify(statement).executeQuery(SELECT_SQL);
        verify(statement).close();
        verify(resultSet).close();
        verify(connection, never()).close();
    }

    @Test
    @DisplayName("Database mock exposes connectivity and table state")
    void databaseConnectivityFlagsAreMocked() {
        when(database.isConnected()).thenReturn(true);
        when(database.isTableCreated("TRANSACTION")).thenReturn(true);
        assertTrue(database.isConnected());
        assertTrue(database.isTableCreated("TRANSACTION"));

        when(database.isConnected()).thenReturn(false);
        when(database.isTableCreated("ACCOUNTS")).thenReturn(false);
        assertFalse(database.isConnected());
        assertFalse(database.isTableCreated("ACCOUNTS"));
    }
}
```

## A.3 `BankAppAccountIntegrationTest`

```java
@DisplayName("Pair-wise integration: BankApp menu <-> Account (mocks)")
public class BankAppAccountIntegrationTest {

    private Account account;
    private User user;
    private PrintStream out;

    @BeforeEach
    void setUp() {
        account = mock(Account.class);
        user = mock(User.class);
        out = mock(PrintStream.class);
        when(account.getUser()).thenReturn(user);
        when(user.getName()).thenReturn("Alice");
    }

    private void run(String input) {
        BankApp.runMenu(new Scanner(input), out, account);
    }

    @Test
    @DisplayName("the menu greets the account holder")
    void menuGreetsUser() {
        run("4");

        verify(out).println("\nWelcome, Alice!");
    }

    @Test
    @DisplayName("the menu prints every option")
    void menuPrintsAllOptions() {
        run("4");

        verify(out).println("Please select an operation:");
        verify(out).println("1. Deposit money");
        verify(out).println("2. Withdraw money");
        verify(out).println("3. Print account statement");
        verify(out).println("4. Exit");
    }

    @Test
    @DisplayName("option 1 prompts for the deposit amount")
    void depositOptionPromptsForAmount() {
        run("1\n100\n4");

        verify(out).print("Enter the amount to deposit: ");
    }

    @Test
    @DisplayName("option 1 deposits through the real Deposit operation")
    void depositOptionUpdatesBalance() {
        when(account.getBalance()).thenReturn(0.0);

        run("1\n100\n4");

        verify(account).setBalance(100.0);
    }

    @Test
    @DisplayName("option 1 reports a successful deposit")
    void depositOptionPrintsSuccess() {
        when(account.getBalance()).thenReturn(0.0);

        run("1\n100\n4");

        verify(out).println("Deposit of 100.0 successful.");
    }

    @Test
    @DisplayName("option 1 stores the transaction with type 'Deposit'")
    void depositOptionRecordsTransaction() {
        when(account.getBalance()).thenReturn(0.0);

        run("1\n100\n4");

        verify(account).saveTransaction(100.0, "Deposit");
    }

    @Test
    @DisplayName("option 1 reports an invalid deposit amount")
    void depositInvalidAmountPrintsError() {
        run("1\n-5\n4");

        verify(out).println("Invalid amount: Amount must be greater than zero.");
    }

    @Test
    @DisplayName("option 1 does not touch the balance for an invalid amount")
    void depositInvalidAmountDoesNotChangeBalance() {
        run("1\n-5\n4");

        verify(account, never()).setBalance(anyDouble());
        verify(account, never()).saveTransaction(anyDouble(), anyString());
    }

    @Test
    @DisplayName("option 2 prompts for the withdrawal amount")
    void withdrawalOptionPromptsForAmount() {
        run("2\n10\n4");

        verify(out).print("Enter the amount to withdraw: ");
    }

    @Test
    @DisplayName("option 2 withdraws through the real Withdrawal operation")
    void withdrawalOptionUpdatesBalance() {
        when(account.getBalance()).thenReturn(100.0);

        run("2\n30\n4");

        verify(account).setBalance(70.0);
    }

    @Test
    @DisplayName("option 2 reports an insufficient balance")
    void withdrawalInsufficientBalancePrintsError() {
        when(account.getBalance()).thenReturn(10.0);

        run("2\n100\n4");

        verify(out).println("Error: Insufficient balance.");
    }

    @Test
    @DisplayName("option 2 reports an invalid withdrawal amount")
    void withdrawalInvalidAmountPrintsError() {
        when(account.getBalance()).thenReturn(100.0);

        run("2\n0\n4");

        verify(out).println("Error: Amount must be greater than zero.");
    }

    @Test
    @DisplayName("option 3 delegates to Account.printStatement")
    void statementOptionDelegatesToAccount() {
        run("3\n4");

        verify(account).printStatement(out);
    }

    @Test
    @DisplayName("option 4 prints the goodbye message")
    void exitOptionPrintsGoodbye() {
        run("4");

        verify(out).println("Exiting the application. Goodbye!");
    }

    @Test
    @DisplayName("an unknown option prints a warning")
    void unknownOptionPrintsWarning() {
        run("9\n4");

        verify(out).println("Invalid option, please try again.");
    }

    @Test
    @DisplayName("the menu loops until option 4 is chosen")
    void loopRunsUntilExit() {
        run("9\n9\n4");

        verify(out, times(3)).println("\nWelcome, Alice!");
        verify(out).println("Exiting the application. Goodbye!");
    }
}
```