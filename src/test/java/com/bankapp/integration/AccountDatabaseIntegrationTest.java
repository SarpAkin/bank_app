package com.bankapp.integration;

import com.bankapp.account.Account;
import com.bankapp.account.User;
import com.bankapp.db.Database;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pair-wise integration of {@link Account} with the {@link Database}/JDBC layer.
 * The Account is real; Database and the JDBC objects are mocks, so the test
 * exercises the SQL statements and the statement rendering logic in isolation
 * from a real H2 instance.
 */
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

    private void stubInsert(int updatedRows) throws SQLException {
        when(connection.prepareStatement(INSERT_SQL)).thenReturn(preparedStatement);
        when(preparedStatement.executeUpdate()).thenReturn(updatedRows);
    }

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
