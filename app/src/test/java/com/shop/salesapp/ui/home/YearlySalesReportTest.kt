package com.shop.salesapp.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class YearlySalesReportTest {
    @Test fun priorYearIncludesTwelveMonthsAndOnlyThatYearsNetSales() {
        val today = LocalDate.parse("2027-01-02")
        val daily = mapOf(
            LocalDate.parse("2025-12-31") to 999.0,
            LocalDate.parse("2026-01-01") to 200.10,
            LocalDate.parse("2026-01-31") to 25.25,
            LocalDate.parse("2026-12-31") to 100.0,
            today to 50.0
        )
        val rows = yearlySalesCsv(2026, today, daily).trim().lines()
        assertEquals(14, rows.size)
        assertEquals("2026-01,2026-01-31,225.35", rows[1])
        assertEquals("2026-02,2026-02-28,0.00", rows[2])
        assertEquals("Total,2026-12-31,325.35", rows.last())
        assertEquals(listOf(2027, 2026, 2025), availableSalesYears(today, daily).toList())
    }

    @Test fun currentYearStopsAtLastSyncedDayAndExcludesFutureSales() {
        val today = LocalDate.parse("2028-02-29")
        val report = yearlySalesCsv(2028, today, mapOf(today to 10.0, today.plusDays(1) to 100.0))
        assertTrue(report.contains("2028-02,2028-02-29,10.00"))
        assertTrue(report.contains("Total,2028-02-29,10.00"))
        assertFalse(report.contains("2028-03"))
    }
}
