package com.shop.salesapp.ui.finance

import com.shop.salesapp.data.remote.FinanceEntry
import com.shop.salesapp.data.remote.financeTotals
import org.junit.Assert.assertEquals
import org.junit.Test

class FinanceTest {
    @Test fun depositAndProcurementBalancesExcludeUnpaidSupplierDues() {
        val entries = listOf(
            FinanceEntry("D", "", "DEPOSIT", "Capital investment", 20000.0, 20000.0, 0.0, "Cash", "", "", 20000.0, 0.0, 0.0),
            FinanceEntry("P", "", "EXPENSE", "Procurement", 15000.0, 10000.0, 5000.0, "Cash + UPI", "", "PO-1", 8000.0, 2000.0, 0.0)
        )
        val totals = financeTotals(entries)
        assertEquals(10000.0, totals.balance, 0.0)
        assertEquals(15000.0, totals.expenses, 0.0)
        assertEquals(5000.0, totals.due, 0.0)
        assertEquals(12000.0, totals.cash, 0.0)
        assertEquals(-2000.0, totals.bank, 0.0)
    }
    @Test fun transfersAndDeferredExpensePaymentsPreserveAccountTotals() {
        val entries = listOf(
            FinanceEntry("R", "", "RECEIPT", "Customer payment", 1000.0, 1000.0, 0.0, "Cash", "", "", 1000.0, 0.0, 0.0),
            FinanceEntry("F", "", "REFUND", "Customer refund", 100.0, 100.0, 0.0, "Cash", "", "", 100.0, 0.0, 0.0),
            FinanceEntry("T", "", "TRANSFER", "Transfer", 300.0, 300.0, 0.0, "Cash to bank", "", "", -300.0, 300.0, 0.0),
            FinanceEntry("E", "", "EXPENSE", "Staff", 120.0, 0.0, 20.0, "", "", "", 0.0, 0.0, 0.0),
            FinanceEntry("P", "", "EXPENSE_PAYMENT", "Expense payment", 100.0, 100.0, 0.0, "Cash", "", "E", 100.0, 0.0, 0.0)
        )
        val totals = financeTotals(entries)
        assertEquals(800.0, totals.balance, 0.0)
        assertEquals(500.0, totals.cash, 0.0)
        assertEquals(300.0, totals.bank, 0.0)
        assertEquals(20.0, totals.due, 0.0)
    }
    @Test fun giftExpensesDoNotReduceRecordedFundsOrCreatePayables() {
        val entries = listOf(
            FinanceEntry("D", "", "DEPOSIT", "Capital investment", 500.0, 500.0, 0.0, "Cash", "", "", 500.0, 0.0, 0.0),
            FinanceEntry("G", "", "GIFT_EXPENSE", "Staff gift", 100.0, 0.0, 0.0, "Non-cash", "", "GIFT-1", 0.0, 0.0, 0.0)
        )
        val totals = financeTotals(entries)
        assertEquals(100.0, totals.expenses, 0.0)
        assertEquals(500.0, totals.cash, 0.0)
        assertEquals(500.0, totals.balance, 0.0)
        assertEquals(0.0, totals.due, 0.0)
        assertEquals(0.0, totals.paidExpenses, 0.0)
    }
}
