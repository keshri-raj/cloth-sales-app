package com.shop.salesapp.data.local

import com.shop.salesapp.data.remote.InvoiceLine
import com.shop.salesapp.data.remote.ShopInvoice
import android.content.Context
import android.util.Log
import androidx.room.Room
import java.util.concurrent.Executors
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext

internal object BillStore {
    private val executor = Executors.newSingleThreadExecutor()
    private val dispatcher = executor.asCoroutineDispatcher()
    private var database: BillDatabase? = null

    private fun dao(context: Context): BillDao {
        val db = database ?: Room.databaseBuilder(
            context.applicationContext, BillDatabase::class.java, "shop-bills"
        ).build().also { database = it }
        return db.bills().also { dao ->
            if (!dao.imported()) replace(dao, BillCache.loadLegacy(context))
        }
    }

    suspend fun load(context: Context): List<ShopInvoice> = withContext(dispatcher) {
        read(dao(context))
    }

    fun save(context: Context, bills: List<ShopInvoice>) {
        val snapshot = BillCache.cacheable(bills)
        val appContext = context.applicationContext
        executor.execute {
            try {
                replace(dao(appContext), snapshot)
            } catch (error: Exception) {
                Log.e("BillStore", "Could not persist the bill cache", error)
            }
        }
    }

    suspend fun update(context: Context, transform: (List<ShopInvoice>) -> List<ShopInvoice>): List<ShopInvoice> =
        withContext(dispatcher) {
            val dao = dao(context)
            val updated = BillCache.cacheable(transform(read(dao)))
            replace(dao, updated)
            updated
        }

    private fun read(dao: BillDao): List<ShopInvoice> {
        val items = dao.items().groupBy { it.invoiceNumber }
        val tenders = dao.tenders().groupBy { it.invoiceNumber }
        return dao.headers().map { row ->
            ShopInvoice(
                    number = row.number,
                    date = row.date,
                    customerName = row.customerName,
                    phone = row.phone,
                    total = row.total,
                    paymentMode = row.paymentMode,
                    pdfUrl = row.pdfUrl,
                    paid = row.paid,
                    due = row.due,
                    isVoided = row.isVoided,
                    subtotal = row.subtotal,
                    discount = row.discount,
                    miscellaneousExtra = row.miscellaneousExtra,
                    returnedAmount = row.returnedAmount,
                    storeCreditIssued = row.storeCreditIssued,
                    items = items[row.number].orEmpty().map { item ->
                        InvoiceLine(
                            sku = item.sku,
                            name = item.name,
                            category = item.category,
                            quantity = item.quantity,
                            unitPrice = item.unitPrice,
                            discount = item.discount,
                            lineTotal = item.lineTotal,
                            voided = item.voided,
                            fractionalQuantity = item.fractionalQuantity,
                            unit = item.unit,
                            measureQuantity = item.measureQuantity,
                            pricingUnit = item.pricingUnit,
                            lineId = item.lineId,
                            returnedQuantity = item.returnedQuantity,
                            returnedMeasureQuantity = item.returnedMeasureQuantity,
                            returnedAmount = item.returnedAmount
                        )
                    },
                    paymentBreakdown = tenders[row.number].orEmpty().associate { it.method to it.amount }
            )
        }
    }

    private fun replace(dao: BillDao, bills: List<ShopInvoice>) {
        val headers = bills.mapIndexed { index, bill ->
            BillRow(bill.number,
                bill.date,
                bill.customerName,
                bill.phone,
                bill.total,
                bill.paymentMode,
                bill.pdfUrl,
                bill.paid,
                bill.due,
                bill.isVoided,
                bill.subtotal,
                bill.discount,
                bill.miscellaneousExtra,
                bill.returnedAmount,
                bill.storeCreditIssued, index)
        }
        val items = bills.flatMap { bill ->
            bill.items.mapIndexed { index, item ->
                BillItemRow(bill.number, index, item.sku,
                    item.name,
                    item.category,
                    item.quantity,
                    item.unitPrice,
                    item.discount,
                    item.lineTotal,
                    item.voided,
                    item.fractionalQuantity,
                    item.unit,
                    item.measureQuantity,
                    item.pricingUnit,
                    item.lineId,
                    item.returnedQuantity,
                    item.returnedMeasureQuantity,
                    item.returnedAmount)
            }
        }
        val tenders = bills.flatMap { bill ->
            bill.paymentBreakdown.map { (method, amount) -> BillTenderRow(bill.number, method, amount) }
        }
        dao.replace(headers, items, tenders)
    }
}
