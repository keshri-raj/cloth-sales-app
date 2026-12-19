package com.shop.salesapp.data.local

import com.shop.salesapp.data.remote.Product
import org.junit.Assert.*
import org.junit.Test

class NewVariantDraftTest {
    @Test fun sharedDetailsAreCopiedButSizeAndStockStartEmpty() {
        val original = Product("SKU-A", "Wool Touch", "Thermal", 255, 8.0,
            imageId = "image-a", unit = "PIECE", pricingUnit = "KG",
            sizeVariant = "28", costPrice = 200)
        val draft = newVariantDraft(original)
        assertEquals("Wool Touch", draft.name)
        assertEquals("Thermal", draft.category)
        assertEquals("255", draft.price)
        assertEquals("200", draft.cost)
        assertEquals("PIECE", draft.unit)
        assertEquals("KG", draft.pricingUnit)
        assertTrue(draft.sizeVariant.isEmpty())
        assertTrue(draft.stock.isEmpty())
    }

    @Test fun oldProductWithoutPricingUnitUsesItsSellingUnit() {
        val original = Product("SKU-A", "Cloth", "Shirting", 100, 4.0, fractionalQuantity = true)
        assertEquals("METRE", newVariantDraft(original).pricingUnit)
    }
}
