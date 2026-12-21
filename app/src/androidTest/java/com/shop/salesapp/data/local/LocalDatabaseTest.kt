package com.shop.salesapp.data.local

import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalDatabaseTest {
    private val context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun billWithMeasuredItemAndFourTendersSurvivesReopen() {
        val name = "bill-test-${java.util.UUID.randomUUID()}"
        try {
            Room.databaseBuilder(context, BillDatabase::class.java, name).build().useDatabase { db ->
                val header = BillRow(
                    "INV-QA", "2026-12-18", "Test", "0000000001", 130, "Split", "",
                    130, 0, false, 130, 0, 0, 0, 0, 0
                )
                val item = BillItemRow(
                    "INV-QA", 0, "RUBY", "Ruby", "Blankets", 1.0, 260, 0, 130,
                    false, false, "PIECE", 0.5, "KG", 17, 0.0, 0.0, 0
                )
                val tenders = mapOf("Cash" to 50, "UPI" to 40, "Card" to 20, "Wallet" to 20)
                db.bills().replace(listOf(header), listOf(item), tenders.map { BillTenderRow("INV-QA", it.key, it.value) })
            }
            Room.databaseBuilder(context, BillDatabase::class.java, name).build().useDatabase { db ->
                val dao = db.bills()
                assertTrue(dao.imported())
                assertEquals(130, dao.headers().single().total)
                assertEquals(0.5, dao.items().single().measureQuantity, 0.0)
                assertEquals("KG", dao.items().single().pricingUnit)
                assertEquals(mapOf("Cash" to 50, "UPI" to 40, "Card" to 20, "Wallet" to 20), dao.tenders().associate { it.method to it.amount })
                dao.replace(emptyList(), emptyList(), emptyList())
                assertTrue(dao.items().isEmpty())
                assertTrue(dao.tenders().isEmpty())
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test fun customerSnapshotReplacesRowsWithoutResettingImportMarker() {
        Room.inMemoryDatabaseBuilder(context, CustomerDatabase::class.java).build().useDatabase { db ->
            val dao = db.customers()
            assertFalse(dao.imported())
            dao.replace(listOf(CustomerRow("0000000001", "QA", "Original", "0000000001", "", "Retail", 0)))
            dao.replace(listOf(CustomerRow("0000000001", "QA", "Updated", "0000000001", "", "Wholesale", 0)))
            assertTrue(dao.imported())
            assertEquals("Updated", dao.load().single().name)
            assertEquals("Wholesale", dao.load().single().customerType)
        }
    }

    @Test fun legacyBillMeasurementUpgradeIsIdempotent() {
        val item = JSONObject().put("quantity", 0.5).put("pricingUnit", "KG")
        val bills = JSONArray().put(JSONObject().put("items", JSONArray().put(item)))
        assertTrue(migrateBillCacheSchema(bills))
        assertEquals(0.5, item.getDouble("measureQuantity"), 0.0)
        assertFalse(migrateBillCacheSchema(bills))
    }
}

private inline fun <T : RoomDatabase, R> T.useDatabase(block: (T) -> R): R {
    return try {
        block(this)
    } finally {
        close()
    }
}
