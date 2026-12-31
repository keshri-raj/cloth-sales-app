package com.shop.salesapp.data.remote

import com.shop.salesapp.ui.model.CartLine
import com.shop.salesapp.ui.model.requiresMeasuredQuantity
import org.json.JSONArray
import org.json.JSONObject
import android.util.Base64
import java.net.HttpURLConnection
import java.net.URL

data class Product(
    val sku: String,
    val name: String,
    val category: String,
    val price: Int,
    val stock: Double,
    val imageId: String = "",
    val available: Boolean = true,
    val fractionalQuantity: Boolean = false,
    val unit: String = if (fractionalQuantity) "METRE" else "PIECE",
    /** Optional price basis for piece-counted items whose per-piece weight/length varies. */
    val pricingUnit: String = "",
    val sizeVariant: String = "",
    val dateAdded: String = "",
    val costPrice: Int = 0,
    val lastPurchaseRate: Double? = null,
    val baseSellingPrice: Int? = null,
    val gender: String = ""
)
data class ShopSession(val email: String, val role: String)
data class DeletionRequest(
    val id: String,
    val date: String,
    val requestedBy: String,
    val type: String,
    val recordId: String,
    val summary: String,
    val reason: String,
    val status: String,
    val reviewedBy: String = "",
    val decisionNote: String = ""
)

data class ShopCustomer(val id: String, val name: String, val phone: String, val email: String, val customerType: String = "Retail")
data class CreatedProduct(val sku: String, val name: String, val price: Int, val stock: Double, val imageId: String, val fractionalQuantity: Boolean = false, val unit: String = if (fractionalQuantity) "METRE" else "PIECE", val pricingUnit: String = "", val sizeVariant: String = "", val dateAdded: String = "", val costPrice: Int = 0, val gender: String = "")
data class CreatedInvoice(
    val invoiceNumber: String, val total: Int, val pdfUrl: String, val paid: Int, val due: Int,
    val paymentMode: String, val subtotal: Int, val discount: Int, val items: List<InvoiceLine>,
    val miscellaneousExtra: Int = 0,
    val paymentBreakdown: Map<String, Int> = emptyMap()
)
data class InvoicePdf(val fileName: String, val mimeType: String, val bytes: ByteArray)
data class InventoryBatch(
    val id: String, val date: String, val quantity: Double, val remaining: Double,
    val unitCost: Double, val pricingUnit: String, val reference: String
)
data class ProductHistoryEvent(
    val id: String, val type: String, val date: String, val quantity: Double,
    val customer: String = "", val invoiceNumber: String = "", val reason: String = "",
    val reference: String = "", val dayEndStock: Double? = null
)
data class InvoiceLine(
    val sku: String,
    val name: String,
    val category: String,
    val quantity: Double,
    val unitPrice: Int,
    val discount: Int,
    val lineTotal: Int,
    val voided: Boolean = false,
    val fractionalQuantity: Boolean = false,
    val unit: String = if (fractionalQuantity) "METRE" else "PIECE",
    val measureQuantity: Double = 0.0,
    val pricingUnit: String = "",
    val lineId: Int = 0,
    val returnedQuantity: Double = 0.0,
    val returnedMeasureQuantity: Double = 0.0,
    val returnedAmount: Int = 0,
    val sizeVariant: String = ""
)
data class ShopInvoice(
    val number: String,
    val date: String,
    val customerName: String,
    val phone: String,
    val total: Int,
    val paymentMode: String,
    val pdfUrl: String,
    val paid: Int = if (paymentMode.equals("Credit", ignoreCase = true)) 0 else total,
    val due: Int = if (paymentMode.equals("Credit", ignoreCase = true)) total else 0,
    val isVoided: Boolean = false,
    val items: List<InvoiceLine> = emptyList(),
    val subtotal: Int = 0,
    val discount: Int = 0,
    val miscellaneousExtra: Int = 0,
    val paymentBreakdown: Map<String, Int> = emptyMap(),
    val returnedAmount: Int = 0,
    val storeCreditIssued: Int = 0
)
data class PartialReturnRequest(
    val invoiceNumber: String,
    val lineId: Int,
    val quantity: Double,
    val measureQuantity: Double,
    val settlement: String,
    val refundMethod: String,
    val reason: String,
    val requestId: String
)
data class PaymentReceipt(
    val id: String,
    val receiptNumber: String,
    val date: String,
    val invoiceNumber: String,
    val amount: Int,
    val method: String,
    val note: String,
    val syncStatus: String = "SYNCED",
    val requestId: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val isVoided: Boolean = false,
    val advanceAmount: Int = 0
)
data class BillPaymentResult(val receipt: PaymentReceipt, val invoiceDue: Int)
data class CustomerPaymentAllocation(val invoiceNumber: String, val amount: Int, val dueAfter: Int)
data class CustomerPaymentResult(val receipt: PaymentReceipt, val allocations: List<CustomerPaymentAllocation>)
data class CustomerFinance(
    val totalPurchases: Int,
    val totalPaid: Int,
    val currentDue: Int,
    val invoiceCount: Int,
    val payments: List<PaymentReceipt>,
    val advanceBalance: Int = 0
)
data class CreatedOrderRequest(val requestNumber: String, val status: String)
data class OrderRequestItem(val name: String, val sku: String, val quantity: Double)
data class CustomerOrderRequest(
    val number: String,
    val date: String,
    val productName: String,
    val quantity: Double,
    val status: String,
    val notes: String,
    val customerName: String = "",
    val customerPhone: String = "",
    val items: List<OrderRequestItem> = emptyList()
)

class ShopApiClient(baseUrl: String) {
    private val root = baseUrl.trim().trimEnd('/')

    val isConfigured: Boolean get() = root.startsWith("https://")

    fun payments(idToken: String): List<PaymentReceipt> {
        val response = request("listPayments", idToken, JSONObject())
        val rows = response.optJSONArray("payments") ?: JSONArray()
        return (0 until rows.length()).mapNotNull { index ->
            val row = rows.optJSONObject(index) ?: return@mapNotNull null
            PaymentReceipt(
                id = row.optString("id"), receiptNumber = row.optString("receiptNumber"),
                date = row.optString("date"), invoiceNumber = row.optString("invoiceNumber"),
                amount = row.optDouble("amount").toInt(), method = row.optString("method"),
                note = row.optString("note"), syncStatus = "SYNCED", requestId = row.optString("requestId"),
                customerName = row.optString("customerName"), customerPhone = row.optString("customerPhone"),
                isVoided = row.optBoolean("voided", false), advanceAmount = row.optInt("advanceAmount")
            )
        }
    }

    fun products(idToken: String, query: String): List<Product> {
        val response = request("products", idToken, JSONObject().put("query", query))
        val rows = response.optJSONArray("products") ?: JSONArray()
        return (0 until rows.length()).mapNotNull { index ->
            val row = rows.optJSONObject(index) ?: return@mapNotNull null
            Product(
                sku = row.optString("sku"),
                name = row.optString("name"),
                category = row.optString("category"),
                price = row.optDouble("price").toInt(),
                stock = row.optDouble("stock"),
                imageId = row.optString("imageId"),
                available = row.optBoolean("available", true),
                fractionalQuantity = row.optBoolean("fractionalQuantity", false),
                unit = row.optString("unit").ifBlank { if (row.optBoolean("fractionalQuantity", false)) "METRE" else "PIECE" },
                pricingUnit = row.optString("pricingUnit"),
                sizeVariant = row.optString("sizeVariant"),
                dateAdded = row.optString("dateAdded"),
                costPrice = row.optDouble("costPrice").toInt(),
                lastPurchaseRate = row.optDouble("lastPurchaseRate").takeIf { it.isFinite() },
                baseSellingPrice = row.optInt("baseSellingPrice", -1).takeIf { it >= 0 },
                gender = row.optString("gender")
            )
        }
    }

    fun session(idToken: String): ShopSession {
        val response = request("session", idToken, JSONObject())
        return ShopSession(response.optString("email"), response.optString("role", "SALESPERSON"))
    }

    fun requestDeletion(idToken: String, type: String, recordId: String, reason: String): DeletionRequest {
        val row = request("requestDeletion", idToken, JSONObject()
            .put("type", type).put("recordId", recordId).put("reason", reason)).optJSONObject("request") ?: JSONObject()
        return row.toDeletionRequest()
    }

    fun deletionRequests(idToken: String, type: String): List<DeletionRequest> {
        val rows = request("listDeletionRequests", idToken, JSONObject().put("type", type)).optJSONArray("requests") ?: JSONArray()
        return (0 until rows.length()).mapNotNull { rows.optJSONObject(it)?.toDeletionRequest() }
    }

    fun reviewDeletionRequest(idToken: String, requestId: String, approve: Boolean, note: String = "") {
        request("reviewDeletionRequest", idToken, JSONObject()
            .put("requestId", requestId).put("decision", if (approve) "APPROVE" else "REJECT").put("note", note))
    }

    fun setProductAvailability(idToken: String, sku: String, available: Boolean) {
        request("setProductAvailability", idToken, JSONObject().put("sku", sku).put("available", available))
    }

    fun updateProduct(
        idToken: String,
        sku: String,
        name: String,
        category: String,
        sellingPrice: Int,
        fractionalQuantity: Boolean,
        unit: String,
        sizeVariant: String = "",
        pricingUnit: String = unit,
        unitCost: Int? = null,
        gender: String = ""
    ) {
        request("updateProduct", idToken, JSONObject()
            .put("sku", sku)
            .put("name", name)
            .put("category", category)
            .put("sellingPrice", sellingPrice)
            .put("fractionalQuantity", fractionalQuantity)
            .put("unit", unit)
            .put("pricingUnit", pricingUnit)
            .put("sizeVariant", sizeVariant).put("gender", gender).apply { unitCost?.let { put("unitCost", it) } })
    }

    fun addStockAdjustment(idToken: String, sku: String, quantity: Double, reason: String, unitCost: Double) {
        request("addStockAdjustment", idToken, JSONObject()
            .put("sku", sku)
            .put("quantity", quantity)
            .put("reason", reason)
            .put("unitCost", unitCost))
    }

    private fun JSONObject.toDeletionRequest() = DeletionRequest(
        id = optString("id"), date = optString("date"), requestedBy = optString("requestedBy"),
        type = optString("type"), recordId = optString("recordId"), summary = optString("summary"),
        reason = optString("reason"), status = optString("status"), reviewedBy = optString("reviewedBy"),
        decisionNote = optString("decisionNote")
    )

    fun findCustomer(idToken: String, phone: String): ShopCustomer? {
        val response = request("findCustomer", idToken, JSONObject().put("phone", phone))
        val row = response.optJSONObject("customer") ?: return null
        return ShopCustomer(row.optString("id"), row.optString("name"), row.optString("phone"), row.optString("email"), row.optString("customerType", "Retail"))
    }

    fun searchCustomers(idToken: String, phonePrefix: String): List<ShopCustomer> {
        val response = request("searchCustomers", idToken, JSONObject().put("phone", phonePrefix))
        val rows = response.optJSONArray("customers") ?: JSONArray()
        return (0 until rows.length()).mapNotNull { index ->
            val row = rows.optJSONObject(index) ?: return@mapNotNull null
            ShopCustomer(row.optString("id"), row.optString("name"), row.optString("phone"), row.optString("email"), row.optString("customerType", "Retail"))
        }
    }

    fun customerWallet(idToken: String, phone: String): Int =
        request("customerWallet", idToken, JSONObject().put("phone", phone)).getInt("balance")

    fun customerWallets(idToken: String): Map<String, Int> {
        val balances = request("listCustomerWallets", idToken, JSONObject()).getJSONObject("balances")
        return balances.keys().asSequence().associateWith { balances.getInt(it) }
    }

    fun customerFinance(idToken: String, phone: String): CustomerFinance {
        val response = request("customerFinance", idToken, JSONObject().put("phone", phone))
        val summary = response.optJSONObject("summary") ?: JSONObject()
        val rows = response.optJSONArray("payments") ?: JSONArray()
        val payments = (0 until rows.length()).mapNotNull { index ->
            val row = rows.optJSONObject(index) ?: return@mapNotNull null
            PaymentReceipt(
                id = row.optString("id"), receiptNumber = row.optString("receiptNumber"), date = row.optString("date"),
                invoiceNumber = row.optString("invoiceNumber"), amount = row.optDouble("amount").toInt(),
                method = row.optString("method"), note = row.optString("note"), requestId = row.optString("requestId"),
                isVoided = row.optBoolean("voided", false), advanceAmount = row.optInt("advanceAmount")
            )
        }
        return CustomerFinance(
            totalPurchases = summary.optDouble("totalPurchases").toInt(),
            totalPaid = summary.optDouble("totalPaid").toInt(),
            currentDue = summary.optDouble("currentDue").toInt(),
            invoiceCount = summary.optInt("invoiceCount"),
            payments = payments,
            advanceBalance = summary.optInt("advanceBalance")
        )
    }

    fun customers(idToken: String): List<ShopCustomer> {
        val response = request("listCustomers", idToken, JSONObject())
        val rows = response.optJSONArray("customers") ?: JSONArray()
        return (0 until rows.length()).mapNotNull { index ->
            val row = rows.optJSONObject(index) ?: return@mapNotNull null
            ShopCustomer(row.optString("id"), row.optString("name"), row.optString("phone"), row.optString("email"), row.optString("customerType", "Retail"))
        }
    }

    fun bills(idToken: String, phone: String = ""): List<ShopInvoice> {
        val response = request("listBills", idToken, JSONObject().put("phone", phone))
        val rows = response.optJSONArray("bills") ?: JSONArray()
        return (0 until rows.length()).mapNotNull { index ->
            rows.optJSONObject(index)?.toShopInvoice()
        }
    }

    fun partialReturn(idToken: String, returnRequest: PartialReturnRequest) {
        request("partialReturn", idToken, JSONObject()
            .put("invoiceNumber", returnRequest.invoiceNumber)
            .put("lineId", returnRequest.lineId)
            .put("quantity", returnRequest.quantity)
            .put("measureQuantity", returnRequest.measureQuantity)
            .put("settlement", returnRequest.settlement)
            .put("refundMethod", returnRequest.refundMethod)
            .put("reason", returnRequest.reason)
            .put("requestId", returnRequest.requestId))
    }

    fun homeDashboard(idToken: String): HomeDashboard {
        val response = request("homeDashboard", idToken, JSONObject())
        val sales = response.getJSONObject("sales")
        val stock = response.getJSONObject("stock")
        val starts = response.optJSONObject("periodStarts") ?: JSONObject()
        val daily = response.optJSONObject("dailySales") ?: JSONObject()
        return HomeDashboard(
            sales = SalesPeriod.entries.associateWith { sales.getDouble(it.name) },
            today = response.optString("today").takeIf { it.isNotBlank() }?.let(java.time.LocalDate::parse),
            periodStarts = SalesPeriod.entries.mapNotNull { period ->
                starts.optString(period.name).takeIf { it.isNotBlank() }
                    ?.let { period to java.time.LocalDate.parse(it) }
            }.toMap(),
            dailySales = daily.keys().asSequence().associate { date ->
                java.time.LocalDate.parse(date) to daily.getDouble(date)
            },
            stock = StockAudit(
                costValue = stock.getDouble("costValue"),
                inStockSkus = stock.getInt("inStockSkus"),
                estimatedSkus = stock.getInt("estimatedSkus"),
                unvaluedSkus = stock.getInt("unvaluedSkus"),
                items = stock.optJSONArray("items")?.let { items ->
                    List(items.length()) { index ->
                        val item = items.getJSONObject(index)
                        StockAuditItem(
                            sku = item.getString("sku"),
                            name = item.getString("name"),
                            quantity = if (item.isNull("quantity")) null else item.getDouble("quantity"),
                            unit = item.getString("unit"),
                            costValue = if (item.isNull("costValue")) null else item.getDouble("costValue"),
                            estimated = item.getBoolean("estimated")
                        )
                    }
                }
            )
        )
    }

    fun financeEntries(idToken: String): List<FinanceEntry> {
        val rows = request("financeOverview", idToken, JSONObject()).optJSONArray("entries") ?: JSONArray()
        return (0 until rows.length()).mapNotNull { index ->
            rows.optJSONObject(index)?.let {
                FinanceEntry(it.getString("id"), it.optString("date"), it.getString("type"), it.optString("category"),
                    it.optDouble("amount", 0.0), it.optDouble("paid", 0.0), it.optDouble("due", 0.0), it.optString("method"),
                    it.optString("description"), it.optString("reference"),
                    it.optDouble("cash", 0.0), it.optDouble("bank", 0.0), it.optDouble("unallocated", 0.0))
            }
        }
    }

    fun createFinanceEntry(idToken: String, entry: FinanceEntryRequest): String = request(
        "createFinanceEntry", idToken, JSONObject().put("requestId", entry.requestId).put("type", entry.type)
            .put("category", entry.category).put("amount", entry.amount).put("method", entry.method)
            .put("description", entry.description).put("paidNow", entry.paidNow).put("reference", entry.reference)
    ).getString("id")

    fun procurementOverview(idToken: String): ProcurementOverview {
        val result = request("procurementOverview", idToken, JSONObject())
        val suppliers = result.optJSONArray("suppliers") ?: JSONArray()
        val purchases = result.optJSONArray("purchases") ?: JSONArray()
        return ProcurementOverview(
            (0 until suppliers.length()).mapNotNull { i -> suppliers.optJSONObject(i)?.let {
                Supplier(it.optString("id"), it.optString("name"), it.optString("phone"), it.optDouble("due", 0.0))
            } },
            (0 until purchases.length()).mapNotNull { i -> purchases.optJSONObject(i)?.let {
                PurchaseSummary(it.optString("number"), it.optString("date"), it.optString("supplier"),
                    it.optDouble("total", 0.0), it.optDouble("paid", 0.0), it.optDouble("due", 0.0), it.optInt("items"), it.optString("supplierInvoiceDate"), it.optBoolean("hasInvoicePhoto"), it.optDouble("supplierDiscount", 0.0))
            } }
        )
    }

    fun deleteProcurement(idToken: String, purchaseNumber: String) {
        request("deleteProcurement", idToken, JSONObject().put("number", purchaseNumber))
    }

    fun procurementInvoicePhoto(idToken: String, purchaseNumber: String): ByteArray? {
        val data = request("procurementInvoicePhoto", idToken, JSONObject().put("number", purchaseNumber)).optString("data")
        return data.takeIf { it.isNotBlank() }?.let { Base64.decode(it, Base64.DEFAULT) }
    }

    fun createSupplier(idToken: String, supplier: Supplier): Supplier {
        val result = request("createSupplier", idToken, JSONObject().put("name", supplier.name).put("phone", supplier.phone))
        return Supplier(result.getString("id"), result.getString("name"), result.optString("phone"))
    }

    fun createProcurement(idToken: String, purchase: PurchaseRequest): PurchaseResult {
        val items = JSONArray(purchase.items.map { item ->
            JSONObject().put("sku", item.sku).put("name", item.name).put("sizeVariant", item.sizeVariant)
                .put("category", item.category).put("unit", item.unit).put("pricingUnit", item.pricingUnit)
                .put("quantity", item.quantity).put("measureQuantity", item.measureQuantity)
                .put("unitCost", item.unitCost).put("sellingPrice", item.sellingPrice).put("sourceSku", item.sourceSku).put("originalSellingPrice", item.originalSellingPrice ?: JSONObject.NULL)
                .put("imageBase64", item.imageBase64).put("fractionalQuantity", item.fractionalQuantity)
                .put("gender", item.gender)
                .put("mapExistingStock", item.mapExistingStock)
        })
        val result = request("createProcurement", idToken, JSONObject()
            .put("requestId", purchase.requestId)
            .put("supplier", JSONObject().put("id", purchase.supplier.id).put("name", purchase.supplier.name).put("phone", purchase.supplier.phone))
            .put("items", items).put("invoiceReference", purchase.invoiceReference)
            .put("paid", purchase.paid).put("method", purchase.method).put("transportationCost", purchase.transportationCost).put("transportationPaidSeparately", purchase.transportationPaidSeparately)
            .put("supplierDiscount", purchase.supplierDiscount)
            .put("supplierInvoiceDate", purchase.supplierInvoiceDate).put("invoiceImageBase64", purchase.invoiceImageBase64)
            .put("transportationPaymentMethod", purchase.transportationPaymentMethod))
        return PurchaseResult(result.getString("number"), result.getDouble("total"), result.getDouble("due"))
    }

    fun inventoryBatches(idToken: String, sku: String): List<InventoryBatch> {
        val rows = request("inventoryBatches", idToken, JSONObject().put("sku", sku)).optJSONArray("batches") ?: JSONArray()
        return (0 until rows.length()).mapNotNull { index ->
            val row = rows.optJSONObject(index) ?: return@mapNotNull null
            InventoryBatch(row.optString("id"), row.optString("date"), row.optDouble("quantity"),
                row.optDouble("remaining"), row.optDouble("unitCost"), row.optString("pricingUnit"), row.optString("reference"))
        }
    }

    fun productHistory(idToken: String, sku: String): List<ProductHistoryEvent> {
        val rows = request("productHistory", idToken, JSONObject().put("sku", sku)).optJSONArray("events") ?: JSONArray()
        return (0 until rows.length()).mapNotNull { index ->
            val row = rows.optJSONObject(index) ?: return@mapNotNull null
            ProductHistoryEvent(
                id = row.optString("id"), type = row.optString("type"), date = row.optString("date"),
                quantity = row.optDouble("quantity", 0.0), customer = row.optString("customer"),
                invoiceNumber = row.optString("invoiceNumber"), reason = row.optString("reason"),
                reference = row.optString("reference"),
                dayEndStock = if (row.has("dayEndStock")) row.optDouble("dayEndStock").takeIf { it.isFinite() } else null
            )
        }
    }

    fun historyBill(idToken: String, number: String): ShopInvoice =
        (request("historyBill", idToken, JSONObject().put("invoiceNumber", number)).optJSONObject("bill")
            ?: error("Bill not found.")).toShopInvoice()

    private fun JSONObject.toShopInvoice(): ShopInvoice {
            val row = this
            val itemRows = row.optJSONArray("items") ?: JSONArray()
            val invoiceItems = (0 until itemRows.length()).mapNotNull { itemIndex ->
                val item = itemRows.optJSONObject(itemIndex) ?: return@mapNotNull null
                InvoiceLine(
                    sku = item.optString("sku"),
                    name = item.optString("name"),
                    category = item.optString("category"),
                    quantity = item.optDouble("quantity"),
                    unitPrice = item.optDouble("unitPrice").toInt(),
                    discount = item.optDouble("discount").toInt(),
                    lineTotal = item.optDouble("lineTotal").toInt(),
                    voided = item.optBoolean("voided", false),
                    fractionalQuantity = item.optBoolean("fractionalQuantity", false),
                    unit = item.optString("unit").ifBlank { if (item.optBoolean("fractionalQuantity", false)) "METRE" else "PIECE" },
                    measureQuantity = item.optDouble("measureQuantity", 0.0).takeIf { it.isFinite() } ?: 0.0,
                    pricingUnit = item.optString("pricingUnit"),
                    lineId = item.optInt("lineId"),
                    returnedQuantity = item.optDouble("returnedQuantity", 0.0),
                    returnedMeasureQuantity = item.optDouble("returnedMeasureQuantity", 0.0),
                    returnedAmount = item.optDouble("returnedAmount", 0.0).toInt()
                )
            }
            val paymentMode = row.optString("paymentMode")
            val total = row.optDouble("total").toInt()
            return ShopInvoice(
                number = row.optString("invoiceNumber"),
                date = row.optString("date"),
                customerName = row.optString("customerName"),
                phone = row.optString("phone"),
                total = total,
                paymentMode = paymentMode,
                pdfUrl = row.optString("pdfUrl"),
                paid = row.optDouble("paid", if (paymentMode == "Credit") 0.0 else total.toDouble()).toInt(),
                due = row.optDouble("due", if (paymentMode == "Credit") total.toDouble() else 0.0).toInt(),
                isVoided = row.optBoolean("voided", false),
                items = invoiceItems,
                subtotal = row.optDouble("subtotal", 0.0).toInt(),
                discount = row.optDouble("discount", 0.0).toInt(),
                miscellaneousExtra = row.optDouble("miscellaneousExtra", 0.0).toInt(),
                paymentBreakdown = row.optJSONObject("paymentBreakdown")?.let { breakdown ->
                    mapOf("Cash" to breakdown.optDouble("Cash").toInt(), "UPI" to breakdown.optDouble("UPI").toInt(), "Card" to breakdown.optDouble("Card").toInt(), "Wallet" to breakdown.optDouble("Wallet").toInt()).filterValues { it > 0 }
                } ?: emptyMap(),
                returnedAmount = row.optDouble("returnedAmount", 0.0).toInt(),
                storeCreditIssued = row.optDouble("storeCreditIssued", 0.0).toInt()
            )
    }

    fun invoicePdf(idToken: String, invoiceNumber: String): InvoicePdf {
        val response = try {
            request("invoicePdf", idToken, JSONObject().put("invoiceNumber", invoiceNumber))
        } catch (error: IllegalStateException) {
            if (error.message.orEmpty().contains("Unknown Sales App action", ignoreCase = true)) {
                throw IllegalStateException("Bill sharing is not enabled on the server yet. Update Code.gs in Apps Script and deploy a new version, then try again.", error)
            }
            throw error
        }
        val encoded = response.optString("data")
        check(encoded.isNotBlank()) { "The bill PDF is unavailable. Sync bills and try again." }
        val mimeType = response.optString("mimeType", "application/pdf")
        check(mimeType == "application/pdf") { "The bill file is not a PDF." }
        return InvoicePdf(
            fileName = response.optString("fileName", "$invoiceNumber.pdf"),
            mimeType = mimeType,
            bytes = Base64.decode(encoded, Base64.DEFAULT)
        )
    }

    fun generateInvoicePdf(idToken: String, invoiceNumber: String): String {
        val response = request("generateInvoicePdf", idToken, JSONObject().put("invoiceNumber", invoiceNumber))
        return response.optString("pdfUrl").also { url ->
            check(url.isNotBlank()) { "The bill was saved, but its PDF is still being prepared." }
        }
    }

    fun orderRequests(idToken: String, phone: String): List<CustomerOrderRequest> {
        val response = request("listOrderRequests", idToken, JSONObject().put("phone", phone))
        val rows = response.optJSONArray("requests") ?: JSONArray()
        return (0 until rows.length()).mapNotNull { index ->
            val row = rows.optJSONObject(index) ?: return@mapNotNull null
            val itemRows = row.optJSONArray("items") ?: JSONArray()
            val items = (0 until itemRows.length()).mapNotNull { itemIndex ->
                val item = itemRows.optJSONObject(itemIndex) ?: return@mapNotNull null
                OrderRequestItem(
                    name = item.optString("name"),
                    sku = item.optString("sku"),
                    quantity = item.optDouble("quantity")
                )
            }
            CustomerOrderRequest(
                row.optString("number"), row.optString("date"), row.optString("productName"),
                row.optDouble("quantity"), row.optString("status"), row.optString("notes"),
                row.optString("customerName"), row.optString("customerPhone"), items
            )
        }
    }

    fun createCustomer(idToken: String, name: String, phone: String, email: String, address: String, customerType: String = "Retail"): ShopCustomer {
        val payload = JSONObject().put("name", name).put("phone", phone).put("email", email).put("address", address).put("customerType", customerType)
        val row = request("createCustomer", idToken, payload).optJSONObject("customer") ?: JSONObject()
        return ShopCustomer(row.optString("id"), row.optString("name"), row.optString("phone"), row.optString("email"), row.optString("customerType", customerType))
    }

    fun productImage(idToken: String, imageId: String): ByteArray? {
        if (imageId.isBlank()) return null
        val encoded = request("productImage", idToken, JSONObject().put("imageId", imageId)).optString("data")
        if (encoded.isBlank()) return null
        return Base64.decode(encoded, Base64.DEFAULT)
    }

    fun updateProductImage(idToken: String, sku: String, imageBase64: String): String {
        val payload = JSONObject().put("sku", sku).put("imageBase64", imageBase64)
        return request("updateProductImage", idToken, payload).optString("imageId")
    }

    fun createProduct(
        idToken: String,
        name: String,
        category: String,
        sellingPrice: Double,
        unitCost: Double,
        openingStock: Double,
        imageBase64: String = "",
        fractionalQuantity: Boolean = false,
        unit: String = if (fractionalQuantity) "METRE" else "PIECE",
        pricingUnit: String = "",
        sizeVariant: String = "",
        gender: String = ""
    ): CreatedProduct {
        val body = JSONObject()
            .put("name", name)
            .put("category", category)
            .put("sellingPrice", sellingPrice)
            .put("unitCost", unitCost)
            .put("openingStock", openingStock)
            .put("fractionalQuantity", fractionalQuantity)
            .put("unit", unit)
            .put("pricingUnit", pricingUnit)
            .put("sizeVariant", sizeVariant)
            .put("gender", gender)
            .put("imageBase64", imageBase64)
        val row = request("createProduct", idToken, body)
        return CreatedProduct(row.optString("sku"), row.optString("name"), row.optDouble("price").toInt(), row.optDouble("stock"), row.optString("imageId"), row.optBoolean("fractionalQuantity", fractionalQuantity), row.optString("unit").ifBlank { unit }, row.optString("pricingUnit", pricingUnit), row.optString("sizeVariant", sizeVariant), row.optString("dateAdded"), row.optDouble("costPrice").toInt(), row.optString("gender", gender))
    }

    fun createInvoice(
        idToken: String,
        customerName: String,
        customerPhone: String,
        customerEmail: String,
        customerAddress: String,
        paymentMode: String,
        items: List<CartLine>,
        amountReceived: Int,
        paymentMethod: String,
        discountValue: Double,
        miscellaneousExtra: Int,
        splitPayments: Map<String, Int> = emptyMap(),
        invoiceNumber: String? = null,
        giftCategory: String = "",
        giftReason: String = "",
        giftRequestId: String = ""
    ): CreatedInvoice {
        val lineItems = JSONArray()
        items.forEach { line ->
            lineItems.put(
                JSONObject()
                    .put("sku", line.product.sku)
                    .put("name", line.product.name)
                    .put("sizeVariant", line.product.sizeVariant)
                    .put("category", line.product.category)
                    .put("quantity", line.quantity)
                    .put("unit", line.product.unit)
                    .put("pricingUnit", line.product.pricingUnit.ifBlank { line.product.unit })
                    .put("measureQuantity", if (line.product.requiresMeasuredQuantity()) line.measureQuantity ?: 0.0 else line.quantity)
                    .put("unitPrice", line.unitPrice)
                    .put("sellAtCost", line.sellAtCost)
                    .put("discount", 0)
            )
        }
        val body = JSONObject()
            .put("customer", JSONObject().put("name", customerName).put("phone", customerPhone).put("email", customerEmail).put("address", customerAddress))
            .put("paymentMode", paymentMode)
            .put("amountReceived", amountReceived)
            .put("paymentMethod", paymentMethod)
            .put("payments", JSONArray().apply {
                splitPayments.forEach { (method, amount) -> if (amount > 0) put(JSONObject().put("method", method).put("amount", amount)) }
            })
            .put("discountValue", discountValue)
            .put("miscellaneousExtra", miscellaneousExtra)
            .put("items", lineItems)
        if (paymentMode == "Gift") body.put("giftCategory", giftCategory).put("giftReason", giftReason).put("giftRequestId", giftRequestId)
        if (!invoiceNumber.isNullOrBlank()) body.put("invoiceNumber", invoiceNumber)
        val row = request(if (invoiceNumber.isNullOrBlank()) "createInvoice" else "updateInvoice", idToken, body)
        val createdItems = mutableListOf<InvoiceLine>()
        val responseItems = row.optJSONArray("items") ?: JSONArray()
        for (index in 0 until responseItems.length()) {
            val item = responseItems.optJSONObject(index) ?: continue
            createdItems += InvoiceLine(
                sku = item.optString("sku"), name = item.optString("name"), category = item.optString("category"),
                sizeVariant = item.optString("sizeVariant").ifBlank { item.optString("variant") },
                quantity = item.optDouble("quantity"), unitPrice = item.optDouble("unitPrice").toInt(),
                discount = item.optDouble("discount").toInt(), lineTotal = item.optDouble("lineTotal").toInt(),
                fractionalQuantity = item.optBoolean("fractionalQuantity"),
                unit = item.optString("unit").ifBlank { if (item.optBoolean("fractionalQuantity")) "METRE" else "PIECE" },
                measureQuantity = item.optDouble("measureQuantity", 0.0).takeIf { it.isFinite() } ?: 0.0,
                pricingUnit = item.optString("pricingUnit")
            )
        }
        return CreatedInvoice(
            row.optString("invoiceNumber"), row.optDouble("total").toInt(), row.optString("pdfUrl"),
            row.optDouble("paid").toInt(), row.optDouble("due").toInt(), row.optString("paymentMode"),
            row.optDouble("subtotal").toInt(), row.optDouble("discount").toInt(), createdItems,
            row.optDouble("miscellaneousExtra").toInt(),
            row.optJSONObject("paymentBreakdown")?.let { breakdown ->
                mapOf("Cash" to breakdown.optDouble("Cash").toInt(), "UPI" to breakdown.optDouble("UPI").toInt(), "Card" to breakdown.optDouble("Card").toInt(), "Wallet" to breakdown.optDouble("Wallet").toInt()).filterValues { it > 0 }
            } ?: emptyMap()
        )
    }

    fun receivePayment(idToken: String, customerPhone: String, invoiceNumber: String, amount: Int, method: String, note: String, requestId: String): BillPaymentResult {
        val body = JSONObject()
            .put("phone", customerPhone)
            .put("invoiceNumber", invoiceNumber)
            .put("amount", amount)
            .put("method", method)
            .put("note", note)
            .put("requestId", requestId)
        val response = request("receivePayment", idToken, body)
        val row = response.optJSONObject("payment") ?: JSONObject()
        val receipt = PaymentReceipt(
            id = row.optString("id"), receiptNumber = row.optString("receiptNumber"), date = row.optString("date"),
            invoiceNumber = row.optString("invoiceNumber"), amount = row.optDouble("amount").toInt(),
            method = row.optString("method"), note = row.optString("note"), requestId = row.optString("requestId", requestId)
        )
        return BillPaymentResult(receipt, response.optInt("invoiceDue"))
    }

    fun receiveCustomerPayment(idToken: String, customerPhone: String, amount: Int, method: String, note: String, requestId: String): CustomerPaymentResult {
        val body = JSONObject()
            .put("phone", customerPhone)
            .put("amount", amount)
            .put("method", method)
            .put("note", note)
            .put("requestId", requestId)
        val response = request("receiveCustomerPayment", idToken, body)
        val allocationsJson = response.optJSONArray("allocations") ?: JSONArray()
        val allocations = (0 until allocationsJson.length()).mapNotNull { index ->
            val allocation = allocationsJson.optJSONObject(index) ?: return@mapNotNull null
            CustomerPaymentAllocation(
                allocation.optString("invoiceNumber"),
                allocation.optDouble("amount").toInt(),
                allocation.optDouble("dueAfter").toInt()
            )
        }
        val receiptNumber = response.optString("receiptNumber")
        val receipt = PaymentReceipt(
            id = receiptNumber,
            receiptNumber = receiptNumber,
            date = response.optString("date"),
            invoiceNumber = allocations.joinToString(", ") { it.invoiceNumber },
            amount = response.optInt("amount", amount),
            method = response.optString("method", method),
            note = response.optString("note", note),
            requestId = response.optString("requestId", requestId),
            advanceAmount = response.optInt("advanceAmount")
        )
        return CustomerPaymentResult(receipt, allocations)
    }

    fun createOrderRequest(
        idToken: String,
        customerName: String,
        customerPhone: String,
        customerEmail: String,
        customerAddress: String,
        items: List<CartLine>,
        notes: String
    ): CreatedOrderRequest {
        val itemRows = JSONArray().apply {
            items.forEach { line ->
                put(JSONObject()
                    .put("productName", line.product.name)
                    .put("sku", line.product.sku)
                    .put("quantity", line.quantity))
            }
        }
        val body = JSONObject()
            .put("customerName", customerName)
            .put("customerPhone", customerPhone)
            .put("customerEmail", customerEmail)
            .put("customerAddress", customerAddress)
            .put("items", itemRows)
            .put("notes", notes)
        val row = request("createOrderRequest", idToken, body)
        return CreatedOrderRequest(row.optString("requestNumber"), row.optString("status"))
    }

    private fun request(action: String, idToken: String, payload: JSONObject): JSONObject {
        check(isConfigured) { "The Shop API URL is not configured on this build." }
        val body = JSONObject()
            .put("action", action)
            .put("idToken", idToken)
            .put("payload", payload)
        var connection = newConnection(URL(root), "POST")
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            var status = connection.responseCode

            // Apps Script ContentService redirects its response to a one-time
            // script.googleusercontent.com URL. Fetch that response explicitly
            // because HttpURLConnection does not reliably replay POST bodies.
            if (status in 300..399) {
                val location = connection.getHeaderField("Location")
                    ?: throw IllegalStateException("The Shop service returned an invalid redirect.")
                connection.disconnect()
                val redirectedUrl = URL(URL(root), location)
                if (redirectedUrl.protocol != "https" || !redirectedUrl.host.endsWith("googleusercontent.com")) {
                    throw IllegalStateException("The Shop service returned an unexpected redirect.")
                }
                connection = newConnection(redirectedUrl, "GET")
                status = connection.responseCode
            }

            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(response) }.getOrElse {
                throw IllegalStateException("The Shop service returned an unreadable response.")
            }
            if (status !in 200..299 || !json.optBoolean("ok", false)) {
                throw IllegalStateException(json.optString("error").ifBlank { "Shop request failed ($status)." })
            }
            return json
        } finally {
            connection.disconnect()
        }
    }

    private fun newConnection(url: URL, method: String) = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = method
        instanceFollowRedirects = false
        connectTimeout = 12_000
        readTimeout = 30_000
        setRequestProperty("Accept", "application/json")
        if (method == "POST") {
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
    }
}
