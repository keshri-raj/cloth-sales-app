package com.shop.salesapp

import com.shop.salesapp.data.remote.Product
import com.shop.salesapp.ui.model.CartLine
import com.shop.salesapp.ui.model.cartLineAmount
import com.shop.salesapp.ui.model.validCartPriceQuantity
import com.shop.salesapp.ui.model.validCartQuantity
import com.shop.salesapp.ui.model.validPaymentDistribution
import org.junit.Assert.*
import org.junit.Test

class BillingRulesTest {
    private val blanket = Product("RUBY", "Ruby", "Blankets", 260, 3.0, pricingUnit = "KG")

    @Test fun measuredPieceUsesWeightAndPreservesItWhenPieceCountChanges() {
        val line = CartLine(blanket, quantity = 1.0, measureQuantity = 0.5)
        assertEquals(130, cartLineAmount(line))
        assertEquals(130, cartLineAmount(line.copy(quantity = 2.0)))
        assertEquals(150, cartLineAmount(line.copy(unitPrice = 300)))
    }

    @Test fun measuredLineRejectsMissingInvalidAndOverpreciseWeight() {
        listOf(null, 0.0, -0.5, 0.5001, Double.NaN, Double.POSITIVE_INFINITY).forEach {
            assertFalse(validCartPriceQuantity(CartLine(blanket, 1.0, it)))
        }
        assertTrue(validCartPriceQuantity(CartLine(blanket, 1.0, 0.501)))
    }

    @Test fun piecesMustBeWholeAndWithinStock() {
        assertTrue(validCartQuantity(CartLine(blanket, 3.0)))
        assertFalse(validCartQuantity(CartLine(blanket, 4.0)))
        assertFalse(validCartQuantity(CartLine(blanket, 1.5)))
        assertFalse(validCartQuantity(CartLine(blanket, Double.NaN)))
    }

    @Test fun metrePricingUsesTheSaleQuantity() {
        val cloth = Product("C", "Cloth", "Shirting", 200, 10.0, fractionalQuantity = true)
        val line = CartLine(cloth, 1.75)
        assertTrue(validCartQuantity(line))
        assertEquals(350, cartLineAmount(line))
    }

    @Test fun paidBillCanCombineCashUpiCardAndWallet() {
        assertTrue(validPaymentDistribution(130, listOf("50", "40", "20", "20"), credit = false))
        assertFalse(validPaymentDistribution(130, listOf("50", "79"), credit = false))
        assertFalse(validPaymentDistribution(130, listOf("50", "81"), credit = false))
    }

    @Test fun creditBillRequiresPartialPaymentAndRemainingDue() {
        assertTrue(validPaymentDistribution(130, listOf("50", "30", ""), credit = true))
        listOf(listOf(""), listOf("0"), listOf("130"), listOf("131")).forEach {
            assertFalse(validPaymentDistribution(130, it, credit = true))
        }
    }

    @Test fun paymentValidationRejectsInvalidEntriesAndIntegerOverflow() {
        listOf(listOf("-1", "131"), listOf("abc", "130"), listOf("2147483647", "2147483647", "132")).forEach {
            assertFalse(validPaymentDistribution(130, it, credit = false))
        }
    }
}
