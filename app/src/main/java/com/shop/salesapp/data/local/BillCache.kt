package com.shop.salesapp.data.local

import com.shop.salesapp.data.remote.InvoiceLine
import com.shop.salesapp.data.remote.ShopInvoice
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** On-device copy of bills previously synced from Shop or created in this app. */
object BillCache {
    private const val PREFS = "sales_app_bill_cache"
    private const val KEY_BILLS = "bills_json"
    private const val KEY_SCHEMA_VERSION = "bills_schema_version"
    private const val MAX_BILLS = 1000

    fun loadLegacy(context: Context): List<ShopInvoice> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_BILLS, null) ?: return emptyList()
        return runCatching {
            val rows = JSONArray(raw)
            val schemaChanged = migrateBillCacheSchema(rows)
            if (schemaChanged || prefs.getInt(KEY_SCHEMA_VERSION, 0) < CURRENT_INVOICE_CACHE_SCHEMA) {
                prefs.edit()
                    .putString(KEY_BILLS, rows.toString())
                    .putInt(KEY_SCHEMA_VERSION, CURRENT_INVOICE_CACHE_SCHEMA)
                    .apply()
            }
            (0 until rows.length()).mapNotNull { index ->
                val row = rows.optJSONObject(index) ?: return@mapNotNull null
                val number = row.optString("number")
                if (number.isBlank()) null
                else {
                    val itemRows = row.optJSONArray("items") ?: JSONArray()
                    val items = (0 until itemRows.length()).mapNotNull { itemIndex ->
                        val item = itemRows.optJSONObject(itemIndex) ?: return@mapNotNull null
                        InvoiceLine(
                            sku = item.optString("sku"),
                            name = item.optString("name"),
                            category = item.optString("category"),
                            sizeVariant = item.optString("sizeVariant"),
                            quantity = item.optDouble("quantity"),
                            unitPrice = item.optInt("unitPrice"),
                            discount = item.optInt("discount"),
                            lineTotal = item.optInt("lineTotal"),
                            voided = item.optBoolean("voided", false),
                            fractionalQuantity = item.optBoolean("fractionalQuantity", false),
                            unit = item.optString("unit").ifBlank { if (item.optBoolean("fractionalQuantity", false)) "METRE" else "PIECE" },
                            measureQuantity = item.optDouble("measureQuantity", 0.0).takeIf { it.isFinite() } ?: 0.0,
                            pricingUnit = item.optString("pricingUnit"),
                            lineId = item.optInt("lineId"),
                            returnedQuantity = item.optDouble("returnedQuantity", 0.0),
                            returnedMeasureQuantity = item.optDouble("returnedMeasureQuantity", 0.0),
                            returnedAmount = item.optInt("returnedAmount")
                        )
                    }
                    ShopInvoice(
                    number = number,
                    date = row.optString("date"),
                    customerName = row.optString("customerName"),
                    phone = row.optString("phone"),
                    total = row.optInt("total"),
                    paymentMode = row.optString("paymentMode"),
                    pdfUrl = row.optString("pdfUrl"),
                    paid = row.optInt("paid", if (row.optString("paymentMode") == "Credit") 0 else row.optInt("total")),
                    due = row.optInt("due", if (row.optString("paymentMode") == "Credit") row.optInt("total") else 0),
                    isVoided = row.optBoolean("isVoided", false),
                    items = items,
                    subtotal = row.optInt("subtotal"),
                    discount = row.optInt("discount"),
                    miscellaneousExtra = row.optInt("miscellaneousExtra"),
                    paymentBreakdown = row.optJSONObject("paymentBreakdown")?.let { breakdown ->
                        breakdown.keys().asSequence().associateWith { breakdown.optInt(it) }
                    } ?: emptyMap(),
                    returnedAmount = row.optInt("returnedAmount"),
                    storeCreditIssued = row.optInt("storeCreditIssued")
                    ).takeIf { it.isComplete() }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun cacheable(bills: List<ShopInvoice>): List<ShopInvoice> =
        bills.asSequence().filter { it.isComplete() }.distinctBy { it.number }.take(MAX_BILLS).toList()

    fun merge(existing: List<ShopInvoice>, updates: List<ShopInvoice>): List<ShopInvoice> {
        val merged = LinkedHashMap<String, ShopInvoice>()
        existing.filter { it.isComplete() }.forEach { merged[it.number] = it }
        updates.filter { it.isComplete() }.forEach { merged[it.number] = it }
        return merged.values
            .sortedWith(compareByDescending<ShopInvoice> { it.date }.thenByDescending { it.number })
            .take(MAX_BILLS)
    }

    private fun ShopInvoice.isComplete(): Boolean =
        number.isNotBlank() &&
            CustomerCache.normalizePhone(phone).length >= 8 &&
            total > 0 &&
            paymentMode.trim() in setOf("Cash", "UPI", "Card", "Credit", "Split") &&
            items.all { it.quantity.isFinite() && it.measureQuantity.isFinite() }
}
