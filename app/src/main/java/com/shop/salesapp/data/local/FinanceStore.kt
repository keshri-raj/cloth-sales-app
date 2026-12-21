package com.shop.salesapp.data.local

import android.content.Context
import androidx.room.Room
import com.shop.salesapp.data.remote.FinanceEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal object FinanceStore {
    @Volatile private var database: FinanceDatabase? = null
    @Volatile private var memoryCache: List<FinanceEntry>? = null

    private fun dao(context: Context): FinanceDao = (database ?: synchronized(this) {
        database ?: Room.databaseBuilder(context.applicationContext, FinanceDatabase::class.java, "shop-finance")
            .build().also { database = it }
    }).entries()

    suspend fun load(context: Context): List<FinanceEntry> = withContext(Dispatchers.IO) {
        memoryCache?.let { return@withContext it }
        val loaded = dao(context).load().map { FinanceEntry(it.id, it.date, it.type, it.category, it.amount, it.paid,
            it.due, it.method, it.description, it.reference, it.cash, it.bank, it.unallocated) }
        memoryCache = loaded
        loaded
    }

    suspend fun save(context: Context, entries: List<FinanceEntry>) = withContext(Dispatchers.IO) {
        memoryCache = entries
        dao(context).replace(entries.mapIndexed { index, entry ->
            FinanceRow(entry.id, entry.date, entry.type, entry.category, entry.amount, entry.paid, entry.due,
                entry.method, entry.description, entry.reference, entry.cash, entry.bank, entry.unallocated, index)
        })
    }
}
