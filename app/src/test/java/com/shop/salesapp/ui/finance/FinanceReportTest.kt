package com.shop.salesapp.ui.finance

import com.shop.salesapp.data.remote.FinanceEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FinanceReportTest {
    @Test fun calendarPeriodsIncludePreviousCompletedWeekAndLeapMonth() {
        val today = LocalDate.of(2024, 3, 6)
        fun date(value: String) = LocalDate.parse(value)
        assertEquals(date("2024-02-26")..date("2024-03-03"), financeReportDates(FinanceReportPeriod.WEEK, today, -1))
        assertEquals(date("2024-02-01")..date("2024-02-29"), financeReportDates(FinanceReportPeriod.MONTH, today, -1))
        assertEquals(date("2024-03-04")..today, financeReportDates(FinanceReportPeriod.WEEK, today, 0))
        assertEquals(date("2024-03-01")..today, financeReportDates(FinanceReportPeriod.MONTH, today, 0))
    }

    @Test fun reportIncludesOnlySelectedDatesAndSignsCashAndBankSeparately() {
        val dates = LocalDate.of(2026, 12, 1)..LocalDate.of(2026, 12, 31)
        val entries = listOf(
            entry("outside", "2027-01-01", "RECEIPT", bank = 100.0),
            entry("transfer", "2026-12-31 13:00:00", "TRANSFER", cash = -100.0, bank = 100.0),
            entry("refund-card", "2026-12-31 12:00:00", "REFUND", bank = 100.0),
            entry("refund-cash", "2026-12-31 11:00:00", "REFUND", cash = 100.0),
            entry("receipt-upi", "2026-12-01", "RECEIPT", bank = 100.0),
            entry("gift", "2026-12-31 14:00:00", "GIFT_EXPENSE")
        )
        val report = financeReportCsv(entries, dates)
        val lines = report.split("\r\n").filter(String::isNotEmpty).drop(1)
        assertFalse(report.contains("outside"))
        assertEquals(listOf("receipt-upi", "refund-cash", "refund-card", "transfer", "gift"),
            lines.map { it.split(',')[1].trim('"') })
        assertEquals(listOf("0.00,100.00,0.00", "-100.00,0.00,0.00", "0.00,-100.00,0.00",
            "-100.00,100.00,0.00", "0.00,0.00,0.00"),
            lines.map { it.split(',').takeLast(3).joinToString(",") })
    }

    @Test fun reportEscapesPunctuationAndNeutralizesSpreadsheetFormulas() {
        val date = LocalDate.of(2026, 12, 1)
        val report = financeReportCsv(listOf(entry("refund", date.toString(), "REFUND")
            .copy(description = "=test(1, \"x\")", reference = "INV-123")), date..date)
        assertTrue(report.contains("\"INV-123\""))
        assertTrue(report.contains("\"'=test(1, \"\"x\"\")\""))
    }

    private fun entry(id: String, date: String, type: String, cash: Double = 0.0, bank: Double = 0.0) =
        FinanceEntry(id, date, type, "", 100.0, 100.0, 0.0, "", "", "", cash, bank, 0.0)
}
