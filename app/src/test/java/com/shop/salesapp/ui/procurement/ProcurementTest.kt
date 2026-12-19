package com.shop.salesapp.ui.procurement

import com.shop.salesapp.data.remote.Product
import com.shop.salesapp.data.remote.PurchaseLine
import org.junit.Assert.*
import org.junit.Test

class ProcurementTest {
    private val products = listOf(
        Product("SKU-28", "Wool Touch", "Thermals", 250, 4.0, sizeVariant = "28"),
        Product("SKU-32", "Wool Touch", "Thermals", 260, 4.0, sizeVariant = "32"),
        Product("SKU-RUBY", "Ruby", "Blankets", 300, 2.0)
    )

    @Test fun exactSkuIsRankedFirst() {
        assertEquals("SKU-32", similarCatalogProducts("sku-32", products).first().sku)
    }

    @Test fun spellingMistakeFindsExistingProductAndPrefersCorrectSize() {
        val matches = similarCatalogProducts("wool toch 32", products)
        assertEquals("SKU-32", matches.first().sku)
        assertTrue(matches.any { it.sku == "SKU-28" })
    }

    @Test fun unrelatedNameHasNoMatches() {
        assertTrue(similarCatalogProducts("Banarasi", products).isEmpty())
    }

    @Test fun purchaseTotalUsesActualMeasureForPiecePricedByWeight() {
        val line = PurchaseLine("SKU-RUBY", "Ruby", "", "Blankets", "PIECE", "KG", 2.0, 9.25, 110.0, 260)
        assertEquals(1017.50, line.lineTotal, 0.0)
        assertEquals(220.0, line.copy(pricingUnit = "PIECE").lineTotal, 0.0)
    }
}
