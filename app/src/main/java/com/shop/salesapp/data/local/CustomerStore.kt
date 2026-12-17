package com.shop.salesapp.data.local

import com.shop.salesapp.data.remote.ShopCustomer
import android.content.Context
import android.util.Log
import androidx.room.Room
import java.util.concurrent.Executors
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext

internal object CustomerStore {
    private val executor = Executors.newSingleThreadExecutor()
    private val dispatcher = executor.asCoroutineDispatcher()
    private var database: CustomerDatabase? = null

    private fun dao(context: Context): CustomerDao {
        val db = database ?: Room.databaseBuilder(
            context.applicationContext, CustomerDatabase::class.java, "shop-local"
        ).build().also { database = it }
        return db.customers()
    }

    suspend fun load(context: Context): List<ShopCustomer> = withContext(dispatcher) {
        val dao = dao(context)
        if (!dao.imported()) dao.replace(rows(CustomerCache.loadLegacy(context)))
        CustomerCache.fromServerSnapshot(dao.load().map { ShopCustomer(it.customerId, it.name, it.phone, it.email, it.customerType) }, CustomerCache.loadPending(context))
    }

    fun save(context: Context, customers: List<ShopCustomer>) {
        val snapshot = rows(customers)
        val appContext = context.applicationContext
        executor.execute {
            try {
                dao(appContext).replace(snapshot)
            } catch (error: Exception) {
                Log.e("CustomerStore", "Could not persist the customer cache", error)
            }
        }
    }

    private fun rows(customers: List<ShopCustomer>): List<CustomerRow> =
        customers.mapIndexedNotNull { index, customer ->
            val key = CustomerCache.normalizePhone(customer.phone)
            if (key.isBlank()) null else CustomerRow(
                key, customer.id, customer.name, customer.phone, customer.email, customer.customerType, index
            )
        }.distinctBy(CustomerRow::normalizedPhone)
}
