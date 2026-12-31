package com.shop.salesapp.data.local

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.shop.salesapp.data.remote.HomeDashboard
import com.shop.salesapp.data.remote.SalesPeriod
import com.shop.salesapp.data.remote.StockAudit
import com.shop.salesapp.data.remote.StockAuditItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class DashboardStoreTest {
    private val context
        get() = InstrumentationRegistry.getInstrumentation().context

    @Before fun setUp() {
        context.getSharedPreferences("dashboard_cache", android.content.Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test fun savesAndRestoresHomeDashboardCache() {
        val today = LocalDate.of(2026, 3, 30)
        val dashboard = HomeDashboard(
            sales = mapOf(SalesPeriod.TODAY to 1500.0, SalesPeriod.ALL to 95000.0),
            stock = StockAudit(
                costValue = 45000.0,
                inStockSkus = 12,
                estimatedSkus = 2,
                unvaluedSkus = 1,
                items = listOf(StockAuditItem("SKU-101", "Silk Cloth", 5.0, "METRE", 2500.0, false))
            ),
            today = today,
            periodStarts = mapOf(SalesPeriod.TODAY to today),
            dailySales = mapOf(today to 1500.0)
        )

        DashboardStore.save(context, "owner@example.com", dashboard)
        val restored = DashboardStore.load(context, "OWNER@example.com")
        assertNull(DashboardStore.load(context, "other@example.com"))

        assertNotNull(restored)
        assertEquals(1500.0, restored!!.sales[SalesPeriod.TODAY])
        assertEquals(45000.0, restored.stock.costValue, 0.0)
        assertEquals(12, restored.stock.inStockSkus)
        assertEquals("SKU-101", restored.stock.items?.first()?.sku)
        assertEquals("Silk Cloth", restored.stock.items?.first()?.name)
        assertEquals(today, restored.today)
    }
}
