package com.shop.salesapp.data.local

import android.content.Context
import androidx.room.Room
import com.shop.salesapp.data.remote.Supplier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal object SupplierStore {
    @Volatile private var database: SupplierDatabase? = null

    private fun dao(context: Context): SupplierDao = (database ?: synchronized(this) {
        database ?: Room.databaseBuilder(context.applicationContext, SupplierDatabase::class.java, "shop-suppliers")
            .build().also { database = it }
    }).suppliers()

    suspend fun load(context: Context): List<Supplier> = withContext(Dispatchers.IO) {
        dao(context).load().map { Supplier(it.id, it.name, it.phone, it.due) }
    }

    suspend fun save(context: Context, suppliers: List<Supplier>) = withContext(Dispatchers.IO) {
        dao(context).upsert(suppliers.map { SupplierRow(it.id, it.name, it.phone, it.due) })
    }

    suspend fun replaceSynced(context: Context, suppliers: List<Supplier>) = withContext(Dispatchers.IO) {
        dao(context).replaceSynced(suppliers.map { SupplierRow(it.id, it.name, it.phone, it.due) })
    }

    suspend fun resolve(context: Context, localId: String, supplier: Supplier) = withContext(Dispatchers.IO) {
        dao(context).resolve(localId, SupplierRow(supplier.id, supplier.name, supplier.phone, supplier.due))
    }
}
