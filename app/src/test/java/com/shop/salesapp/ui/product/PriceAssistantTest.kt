package com.shop.salesapp.ui.product

import org.junit.Assert.*
import org.junit.Test

class PriceAssistantTest {
    @Test fun sellingPriceAddsMarkupToCost() {
        assertEquals(220, calculatePrice("200", "10", PriceTarget.SELLING))
    }

    @Test fun costPriceSubtractsPercentageFromSellingPrice() {
        assertEquals(209, calculatePrice("220", "5", PriceTarget.COST))
    }

    @Test fun resultRoundsToWholeRupees() {
        assertEquals(106, calculatePrice("100", "5.5", PriceTarget.SELLING))
    }

    @Test fun invalidPercentageAndOverflowAreRejected() {
        assertNull(calculatePrice("100", "101", PriceTarget.COST))
        assertNull(calculatePrice("100", "-1", PriceTarget.SELLING))
        assertNull(calculatePrice("100", "", PriceTarget.SELLING))
        assertNull(calculatePrice("2147483647", "1", PriceTarget.SELLING))
    }
}
