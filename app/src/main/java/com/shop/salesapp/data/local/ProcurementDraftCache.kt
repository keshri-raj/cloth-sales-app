package com.shop.salesapp.data.local

import android.content.Context
import com.shop.salesapp.data.remote.PurchaseLine
import com.shop.salesapp.data.remote.Supplier
import org.json.JSONArray
import org.json.JSONObject

internal data class ProcurementDraft(
    val requestId: String,
    val supplier: Supplier? = null,
    val step: String = "SUPPLIER",
    val picker: Boolean = false,
    val mapExistingStock: Boolean = false,
    val itemQuery: String = "",
    val pendingLines: List<PurchaseLine> = emptyList(),
    val lines: List<PurchaseLine> = emptyList(),
    val supplierQuery: String = "",
    val transportationText: String = "",
    val transportationPaidSeparately: Boolean = false,
    val transportationPaymentMethod: String = "",
    val supplierDiscountText: String = "",
    val paid: String = "",
    val method: String = "",
    val supplierInvoiceDate: String = "",
    val invoiceImageBase64: String = ""
)

/** Persists the active purchase locally so navigating away or restarting does not lose the draft. */
internal object ProcurementDraftCache {
    private const val PREFS = "sales_app_form_drafts"
    private const val KEY = "procurement_draft"

    fun load(context: Context): ProcurementDraft? {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return null
        return runCatching {
            val root = JSONObject(raw)
            val supplierObject = root.optJSONObject("supplier")
            val supplier = supplierObject?.let {
                Supplier(it.optString("id"), it.optString("name"), it.optString("phone"), it.optDouble("due", 0.0))
            }
            ProcurementDraft(
                requestId = root.optString("requestId"),
                supplier = supplier,
                step = root.optString("step", "SUPPLIER"),
                picker = root.optBoolean("picker", false),
                mapExistingStock = root.optBoolean("mapExistingStock", false),
                itemQuery = root.optString("itemQuery"),
                pendingLines = readLines(root.optJSONArray("pendingLines")),
                lines = readLines(root.optJSONArray("lines")),
                supplierQuery = root.optString("supplierQuery"),
                transportationText = root.optString("transportationText"),
                transportationPaidSeparately = root.optBoolean("transportationPaidSeparately", false),
                transportationPaymentMethod = root.optString("transportationPaymentMethod"),
                supplierDiscountText = root.optString("supplierDiscountText"),
                paid = root.optString("paid"),
                method = root.optString("method"),
                supplierInvoiceDate = root.optString("supplierInvoiceDate"),
                invoiceImageBase64 = root.optString("invoiceImageBase64")
            ).takeIf { it.requestId.isNotBlank() }
        }.getOrNull()
    }

    fun save(context: Context, draft: ProcurementDraft) {
        if (draft.supplier == null && draft.pendingLines.isEmpty() && draft.lines.isEmpty() &&
            draft.supplierQuery.isBlank() && draft.itemQuery.isBlank() && draft.transportationText.isBlank() &&
            draft.supplierDiscountText.isBlank() && draft.paid.isBlank() && draft.invoiceImageBase64.isBlank()
        ) {
            clear(context)
            return
        }
        val supplier = draft.supplier?.let {
            JSONObject().put("id", it.id).put("name", it.name).put("phone", it.phone).put("due", it.due)
        }
        val root = JSONObject()
            .put("requestId", draft.requestId)
            .put("supplier", supplier ?: JSONObject.NULL)
            .put("step", draft.step)
            .put("picker", draft.picker)
            .put("mapExistingStock", draft.mapExistingStock)
            .put("itemQuery", draft.itemQuery)
            .put("pendingLines", writeLines(draft.pendingLines))
            .put("lines", writeLines(draft.lines))
            .put("supplierQuery", draft.supplierQuery)
            .put("transportationText", draft.transportationText)
            .put("transportationPaidSeparately", draft.transportationPaidSeparately)
            .put("transportationPaymentMethod", draft.transportationPaymentMethod)
            .put("supplierDiscountText", draft.supplierDiscountText)
            .put("paid", draft.paid)
            .put("method", draft.method)
            .put("supplierInvoiceDate", draft.supplierInvoiceDate)
            .put("invoiceImageBase64", draft.invoiceImageBase64)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, root.toString()).apply()
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
    }

    private fun writeLines(lines: List<PurchaseLine>): JSONArray = JSONArray().also { rows ->
        lines.forEach { line ->
            rows.put(JSONObject()
                .put("sku", line.sku).put("name", line.name).put("sizeVariant", line.sizeVariant)
                .put("category", line.category).put("unit", line.unit).put("pricingUnit", line.pricingUnit)
                .put("quantity", line.quantity).put("measureQuantity", line.measureQuantity)
                .put("unitCost", line.unitCost).put("sellingPrice", line.sellingPrice)
                .put("sourceSku", line.sourceSku)
                .put("originalSellingPrice", line.originalSellingPrice ?: JSONObject.NULL)
                .put("imageBase64", line.imageBase64).put("fractionalQuantity", line.fractionalQuantity)
                .put("mapExistingStock", line.mapExistingStock).put("gender", line.gender))
        }
    }

    private fun readLines(rows: JSONArray?): List<PurchaseLine> {
        if (rows == null) return emptyList()
        return (0 until rows.length()).mapNotNull { index ->
            val row = rows.optJSONObject(index) ?: return@mapNotNull null
            val name = row.optString("name")
            if (name.isBlank()) return@mapNotNull null
            PurchaseLine(
                sku = row.optString("sku"), name = name, sizeVariant = row.optString("sizeVariant"),
                category = row.optString("category"), unit = row.optString("unit", "PIECE"),
                pricingUnit = row.optString("pricingUnit", "PIECE"), quantity = row.optDouble("quantity", 1.0),
                measureQuantity = row.optDouble("measureQuantity", 0.0), unitCost = row.optDouble("unitCost", 0.0),
                sellingPrice = row.optInt("sellingPrice", 0), sourceSku = row.optString("sourceSku"),
                originalSellingPrice = if (row.isNull("originalSellingPrice")) null else row.optInt("originalSellingPrice"),
                imageBase64 = row.optString("imageBase64"), fractionalQuantity = row.optBoolean("fractionalQuantity", false),
                mapExistingStock = row.optBoolean("mapExistingStock", false), gender = row.optString("gender")
            )
        }
    }
}
