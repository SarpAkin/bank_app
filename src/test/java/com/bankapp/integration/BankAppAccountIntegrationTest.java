package com.bankapp.integration;

import com.bankapp.BankApp;
import com.bankapp.account.Account;
import com.bankapp.account.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.PrintStream;
import java.util.Scanner;

import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pair-wise integration of the menu ({@link BankApp#runMenu}) with the Account
 * and Operation classes. The Account is a mock and the output PrintStream is a
 * mock, while the menu, Deposit and Withdrawal objects are real.
 */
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
