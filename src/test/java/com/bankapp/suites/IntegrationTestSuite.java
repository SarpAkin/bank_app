package com.bankapp.suites;

import com.bankapp.integration.AccountDatabaseIntegrationTest;
import com.bankapp.integration.BankAppAccountIntegrationTest;
import com.bankapp.integration.OperationAccountIntegrationTest;
import org.junit.platform.suite.api.SelectClasses;
import org.junit.platform.suite.api.Suite;
import org.junit.platform.suite.api.SuiteDisplayName;

@Suite
@SuiteDisplayName("HW3 Integration Test Suite")
@SelectClasses({
        OperationAccountIntegrationTest.class,
        AccountDatabaseIntegrationTest.class,
        BankAppAccountIntegrationTest.class
})
public class IntegrationTestSuite {
}
