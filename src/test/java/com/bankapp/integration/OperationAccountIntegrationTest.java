package com.bankapp.integration;

import com.bankapp.account.Account;
import com.bankapp.exceptions.InsufficientBalanceException;
import com.bankapp.exceptions.InvalidAmountException;
import com.bankapp.operation.Deposit;
import com.bankapp.operation.Withdrawal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pair-wise integration of the Operation layer ({@link Deposit}, {@link Withdrawal})
 * with {@link Account}. The real operation objects collaborate with a mocked Account,
 * so the test focuses on the interaction between the two classes.
 */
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
