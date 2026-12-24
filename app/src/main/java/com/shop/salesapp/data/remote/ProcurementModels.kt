package com.shop.salesapp.data.remote

data class Supplier(val id: String, val name: String, val phone: String = "", val due: Double = 0.0)

data class PurchaseSummary(
    val number: String, val date: String, val supplier: String,
    val total: Double, val paid: Double, val due: Double, val items: Int,
    val supplierInvoiceDate: String = "", val hasInvoicePhoto: Boolean = false,
    val supplierDiscount: Double = 0.0
)

data class ProcurementOverview(val suppliers: List<Supplier>, val purchases: List<PurchaseSummary>)

data class PurchaseLine(
    val sku: String, val name: String, val sizeVariant: String, val category: String,
    val unit: String, val pricingUnit: String, val quantity: Double, val measureQuantity: Double,
    val unitCost: Double, val sellingPrice: Int, val sourceSku: String = "", val originalSellingPrice: Int? = null,
    val imageBase64: String = "", val fractionalQuantity: Boolean = unit != "PIECE",
    /** Records opening stock against a supplier purchase without receiving it again. */
    val mapExistingStock: Boolean = false,
    val gender: String = ""
) {
    val lineTotal: Double
        get() = java.math.BigDecimal.valueOf(if (unit == pricingUnit) quantity else measureQuantity)
            .multiply(java.math.BigDecimal.valueOf(unitCost))
            .setScale(2, java.math.RoundingMode.HALF_UP).toDouble()
}

data class PurchaseRequest(
    val requestId: String, val supplier: Supplier, val items: List<PurchaseLine>,
    val invoiceReference: String, val paid: Double, val method: String, val transportationCost: Double = 0.0, val transportationPaidSeparately: Boolean = false,
    val supplierInvoiceDate: String = "", val invoiceImageBase64: String = "",
    val transportationPaymentMethod: String = "", val supplierDiscount: Double = 0.0
)

data class PurchaseResult(val number: String, val total: Double, val due: Double)
