package com.shop.salesapp.ui.home

import com.shop.salesapp.data.remote.StockAudit
import com.shop.salesapp.data.remote.StockAuditItem
import org.junit.Assert.assertEquals
import org.junit.Test

class StockAuditTest {
    @Test fun showsPlaceholderBeforeTheAuditLoads() {
        assertEquals("—", stockAuditAmount(null))
    }

    @Test fun emptyInventoryShowsAConfirmedZeroValue() {
        assertEquals("₹0", stockAuditAmount(StockAudit(0.0, 0, 0, 0)))
    }

    @Test fun showsTheKnownValueWhenOtherSkusAreExcludedOrEstimated() {
        val stock = StockAudit(65676.75, inStockSkus = 33, estimatedSkus = 21, unvaluedSkus = 3)
        assertEquals("₹65,676.75", stockAuditAmount(stock))
    }

    @Test fun missingValuationsWithNoKnownValueShowAPlaceholder() {
        assertEquals("—", stockAuditAmount(StockAudit(0.0, 3, 0, 3)))
    }

    @Test fun breakdownFormatsPieceCountsAndFractionalQuantitiesWithTheirUnits() {
        val piece = StockAuditItem("SKU-1", "Ruby", 3.0, "PIECE", 450.0, false)
        assertEquals("3 pcs", stockAuditQuantity(piece))
        assertEquals("1.25 m", stockAuditQuantity(piece.copy(quantity = 1.25, unit = "METRE")))
        assertEquals("0.125 kg", stockAuditQuantity(piece.copy(quantity = 0.125, unit = "KG")))
    }

    @Test fun breakdownDistinguishesUnknownQuantityFromZeroStock() {
        val unknown = StockAuditItem("SKU-1", "Ruby", null, "PIECE", null, false)
        assertEquals("—", stockAuditQuantity(unknown))
        assertEquals("0 pcs", stockAuditQuantity(unknown.copy(quantity = 0.0)))
    }
}
