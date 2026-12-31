package com.shop.salesapp.data.remote

import java.time.LocalDate

enum class SalesPeriod { TODAY, DAYS_7, MONTH_1, YEAR_1, YTD, YEARS_5, ALL }

data class StockAudit(
    val costValue: Double,
    val inStockSkus: Int,
    val estimatedSkus: Int,
    val unvaluedSkus: Int,
    val items: List<StockAuditItem>? = null
)

data class StockAuditItem(
    val sku: String,
    val name: String,
    val quantity: Double?,
    val unit: String,
    val costValue: Double?,
    val estimated: Boolean
)

data class HomeDashboard(
    val sales: Map<SalesPeriod, Double>,
    val stock: StockAudit,
    val today: LocalDate?,
    val periodStarts: Map<SalesPeriod, LocalDate>,
    val dailySales: Map<LocalDate, Double>
)
