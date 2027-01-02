package com.shop.salesapp.ui.finance

import com.shop.salesapp.data.remote.FinanceEntry
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters.previousOrSame

internal enum class FinanceReportPeriod { WEEK, MONTH }

internal fun financeReportDates(period: FinanceReportPeriod, today: LocalDate, offset: Long): ClosedRange<LocalDate> {
    val start = when (period) {
        FinanceReportPeriod.WEEK -> today.with(previousOrSame(DayOfWeek.MONDAY)).plusWeeks(offset)
        FinanceReportPeriod.MONTH -> today.withDayOfMonth(1).plusMonths(offset)
    }
    val end = when (period) {
        FinanceReportPeriod.WEEK -> start.plusDays(6)
        FinanceReportPeriod.MONTH -> start.plusMonths(1).minusDays(1)
    }
    return start..minOf(end, today)
}

internal fun financeReportCsv(entries: List<FinanceEntry>, dates: ClosedRange<LocalDate>): String {
    val datedEntries = entries.mapNotNull { entry ->
        val date = runCatching { LocalDate.parse(entry.date.take(10)) }.getOrNull()
        if (date != null && date in dates) entry else null
    }
    return buildString {
        append("Date and time (IST),Transaction ID,Reference,Type,Category,Payment method,Description,")
        append("Amount (INR),Paid (INR),Due (INR),Cash movement (INR),Bank movement (INR),Unallocated movement (INR)\r\n")
        datedEntries.sortedWith(compareBy({ it.date }, { it.id })).forEach { entry ->
            val sign = when (entry.type) {
                "EXPENSE", "REFUND", "EXPENSE_PAYMENT" -> -1
                "RECEIPT", "DEPOSIT", "TRANSFER" -> 1
                else -> 0
            }
            val fields = listOf(entry.date, entry.id, entry.reference, entry.type, entry.category, entry.method, entry.description)
            append(fields.joinToString(",") { csvText(it) })
            append(',')
            val amounts = listOf(entry.amount, entry.paid, entry.due, entry.cash * sign, entry.bank * sign, entry.unallocated * sign)
            append(amounts.joinToString(",") { BigDecimal.valueOf(it).setScale(2, RoundingMode.HALF_UP).toPlainString() })
            append("\r\n")
        }
    }
}

private fun csvText(value: String): String {
    val startsFormula = value.trimStart().firstOrNull() in listOf('=', '+', '-', '@')
    val safeValue = if (startsFormula || value.startsWith('\t') || value.startsWith('\r') || value.startsWith('\n')) {
        "'$value"
    } else {
        value
    }
    return "\"${safeValue.replace("\"", "\"\"")}\""
}
