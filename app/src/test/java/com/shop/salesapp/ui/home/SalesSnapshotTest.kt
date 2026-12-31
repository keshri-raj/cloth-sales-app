package com.shop.salesapp.ui.home

import com.shop.salesapp.data.remote.HomeDashboard
import com.shop.salesapp.data.remote.SalesPeriod
import com.shop.salesapp.data.remote.StockAudit
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class SalesSnapshotTest {
    @Test fun todayShowsOneZeroPointWhenNoSalesHavePosted() {
        val today = LocalDate.of(2026, 12, 31)
        val sales = HomeDashboard(emptyMap(), StockAudit(0.0, 0, 0, 0), today,
            mapOf(SalesPeriod.TODAY to today),
            mapOf(today.minusDays(1) to 125.0))
        assertEquals(listOf(SalesPoint(today, today, 0.0)), sales.salesPoints(SalesPeriod.TODAY))
    }

    @Test fun olderBackendResponseDoesNotShowAMisleadingZeroTrend() {
        val sales = HomeDashboard(mapOf(SalesPeriod.ALL to 125.0), StockAudit(0.0, 0, 0, 0),
            null, emptyMap(), emptyMap())
        assertEquals(emptyList<SalesPoint>(), sales.salesPoints(SalesPeriod.ALL))
    }

    @Test fun shortPeriodsIncludeZeroSalesDays() {
        val today = LocalDate.of(2026, 12, 31)
        val sales = HomeDashboard(emptyMap(), StockAudit(0.0, 0, 0, 0), today,
            mapOf(SalesPeriod.DAYS_7 to today.minusDays(6)),
            mapOf(today.minusDays(6) to 125.0, today.minusDays(1) to 300.0))
        assertEquals(listOf(125.0, 0.0, 0.0, 0.0, 0.0, 300.0, 0.0),
            sales.salesPoints(SalesPeriod.DAYS_7).map { it.amount })
    }

    @Test fun longerPeriodsKeepPartialBoundaryBucketsAndPreserveSum() {
        val today = LocalDate.of(2026, 5, 18)
        val start = LocalDate.of(2025, 5, 18)
        val sales = HomeDashboard(emptyMap(), StockAudit(0.0, 0, 0, 0), today,
            mapOf(SalesPeriod.YEAR_1 to start),
            mapOf(start.minusDays(1) to 999.0, start to 25.0, today to 50.0))
        val points = sales.salesPoints(SalesPeriod.YEAR_1)
        assertEquals(start, points.first().start)
        assertEquals(today, points.last().end)
        assertEquals(75.0, points.sumOf { it.amount }, 0.0)
    }

    @Test fun allTimeTrendGroupsHistoryByCalendarQuarter() {
        val firstSale = LocalDate.of(2024, 12, 29)
        val nextQuarter = LocalDate.of(2025, 1, 1)
        val today = LocalDate.of(2026, 2, 15)
        val sales = HomeDashboard(emptyMap(), StockAudit(0.0, 0, 0, 0), today, emptyMap(),
            mapOf(firstSale to 10.0, nextQuarter to 20.0, today to 30.0))

        assertEquals(listOf(
            SalesPoint(firstSale, LocalDate.of(2024, 12, 31), 10.0),
            SalesPoint(nextQuarter, LocalDate.of(2025, 3, 31), 20.0),
            SalesPoint(LocalDate.of(2025, 4, 1), LocalDate.of(2025, 6, 30), 0.0),
            SalesPoint(LocalDate.of(2025, 7, 1), LocalDate.of(2025, 9, 30), 0.0),
            SalesPoint(LocalDate.of(2025, 10, 1), LocalDate.of(2025, 12, 31), 0.0),
            SalesPoint(LocalDate.of(2026, 1, 1), today, 30.0)
        ), sales.salesPoints(SalesPeriod.ALL))
    }
}
