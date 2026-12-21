package com.shop.salesapp.data.remote

import java.math.BigDecimal

data class FinanceEntry(
    val id: String,
    val date: String,
    val type: String,
    val category: String,
    val amount: Double,
    val paid: Double,
    val due: Double,
    val method: String,
    val description: String,
    val reference: String,
    val cash: Double,
    val bank: Double,
    val unallocated: Double
)

data class FinanceEntryRequest(
    val requestId: String,
    val type: String,
    val category: String,
    val amount: Double,
    val method: String,
    val description: String,
    val paidNow: Boolean = true,
    val reference: String = ""
)

data class FinanceTotals(
    val deposits: Double,
    val expenses: Double,
    val paidExpenses: Double,
    val due: Double,
    val cash: Double,
    val bank: Double,
    val unallocated: Double
) {
    val balance: Double
        get() = BigDecimal.valueOf(deposits).subtract(BigDecimal.valueOf(paidExpenses)).toDouble()
}

fun financeTotals(entries: List<FinanceEntry>): FinanceTotals {
    fun sum(selected: List<FinanceEntry>, value: (FinanceEntry) -> Double): Double =
        selected.fold(BigDecimal.ZERO) { total, item -> total + BigDecimal.valueOf(value(item)) }.toDouble()
    val deposits = entries.filter { it.type == "DEPOSIT" || it.type == "RECEIPT" }
    val expenses = entries.filter { it.type == "EXPENSE" }
    val outflows = entries.filter { it.type in listOf("EXPENSE", "REFUND", "EXPENSE_PAYMENT") }
    val transfers = entries.filter { it.type == "TRANSFER" }
    fun net(value: (FinanceEntry) -> Double): Double =
        BigDecimal.valueOf(sum(deposits, value)).subtract(BigDecimal.valueOf(sum(outflows, value))).add(BigDecimal.valueOf(sum(transfers, value))).toDouble()
    return FinanceTotals(
        sum(deposits) { it.amount }, sum(entries.filter { it.type == "EXPENSE" || it.type == "GIFT_EXPENSE" }) { it.amount }, sum(outflows) { it.paid },
        sum(expenses) { it.due }, net { it.cash }, net { it.bank }, net { it.unallocated }
    )
}
