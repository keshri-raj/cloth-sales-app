package com.shop.salesapp.ui.procurement

import com.shop.salesapp.data.remote.Product
import com.shop.salesapp.data.remote.PurchaseLine
import com.shop.salesapp.ui.product.compareCatalogProducts
import com.shop.salesapp.ui.product.PriceTarget
import com.shop.salesapp.ui.product.calculatePrice
import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal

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

    @Test fun procurementPickerUsesCatalogueNameGenderSizeOrdering() {
        val variants = listOf(
            Product("W-40", "Blouse", "Tops", 150, 4.0, sizeVariant = "40", gender = "Women"),
            Product("M-32", "Blouse", "Tops", 150, 4.0, sizeVariant = "32", gender = "Men"),
            Product("W-32", "Blouse", "Tops", 150, 4.0, sizeVariant = "32", gender = "Women"),
            Product("A-1", "Angora", "Caps", 150, 4.0, sizeVariant = "One size", gender = "Unisex")
        )

        val expected = variants.sortedWith(::compareCatalogProducts).map { it.sku }
        assertEquals(expected, similarCatalogProducts("", variants).map { it.sku })
        val blouseOrder = variants.filter { it.name == "Blouse" }.sortedWith(::compareCatalogProducts).map { it.sku }
        assertEquals(blouseOrder, similarCatalogProducts("Blouse", variants).map { it.sku })
    }

    @Test fun allCatalogueItemsAndMatchesRemainAccessible() {
        val catalogue = (1..1500).map { index ->
            Product("SKU-$index", "Wool Touch", "Thermals", 250, 4.0, sizeVariant = index.toString())
        }
        assertEquals(1500, similarCatalogProducts("", catalogue).size)
        assertEquals(1500, similarCatalogProducts("Wool Touch", catalogue).size)
        assertEquals("SKU-1500", similarCatalogProducts("SKU-1500", catalogue).first().sku)
    }

    @Test fun unrelatedNameHasNoMatches() {
        assertTrue(similarCatalogProducts("Banarasi", products).isEmpty())
    }

    @Test fun priceAssistantUsesTheEnteredPriceAndUpdatesTheOppositePrice() {
        val line = PurchaseLine("SKU-28", "Wool Touch", "28", "Thermals", "PIECE", "PIECE", 2.0, 0.0, 100.0, 120)
        val enteredCost = "150"
        val selling = calculatePrice(enteredCost, "20", PriceTarget.SELLING)!!
        val costEdit = updatePurchasePrices(line, PriceTarget.COST, enteredCost, selling.toString())!!
        assertEquals(150.0, costEdit.unitCost, 0.0)
        assertEquals(180, costEdit.sellingPrice)
        val enteredSelling = "200"
        val cost = calculatePrice(enteredSelling, "10", PriceTarget.COST)!!
        val sellingEdit = updatePurchasePrices(line, PriceTarget.SELLING, enteredSelling, cost.toString())!!
        assertEquals(180.0, sellingEdit.unitCost, 0.0)
        assertEquals(200, sellingEdit.sellingPrice)
        val manual = updatePurchasePrices(line, PriceTarget.COST, "150")!!
        assertEquals(150.0, manual.unitCost, 0.0)
        assertEquals(120, manual.sellingPrice)
    }

    @Test fun transportationIsAllocatedByPurchaseValueAndIncludedOnce() {
        val first = PurchaseLine("A", "A", "", "Blankets", "PIECE", "PIECE", 10.0, 0.0, 100.0, 120)
        val second = first.copy(sku = "B", quantity = 5.0, unitCost = 200.0, sellingPrice = 250)
        val landed = allocatePurchaseTransportation(listOf(first, second), BigDecimal("100.00"))
        assertEquals(50.0, landed[0].transportation.toDouble(), 0.0)
        assertEquals(105.0, landed[0].unitCost.toDouble(), 0.0)
        assertEquals(125L, landed[0].sellingPrice)
        assertEquals(210.0, landed[1].unitCost.toDouble(), 0.0)
        assertEquals(260L, landed[1].sellingPrice)
        val ceil = allocatePurchaseTransportation(listOf(first.copy(unitCost = 126.0)), BigDecimal("4.00")).single()
        assertEquals(127.0, ceil.unitCost.toDouble(), 0.0)
        assertEquals(121L, ceil.sellingPrice)
        val rounded = allocatePurchaseTransportation(listOf(first, second, first), BigDecimal("0.01"))
        assertEquals(0.01, rounded.sumOf { it.transportation.toDouble() }, 0.000001)
        val measured = first.copy(unit = "PIECE", pricingUnit = "KG", measureQuantity = 20.0)
        assertEquals(105.0, allocatePurchaseTransportation(listOf(measured), BigDecimal("100")).single().unitCost.toDouble(), 0.0)
    }

    @Test fun purchaseTotalUsesActualMeasureForPiecePricedByWeight() {
        val line = PurchaseLine("SKU-RUBY", "Ruby", "", "Blankets", "PIECE", "KG", 2.0, 9.25, 110.0, 260)
        assertEquals(1017.50, line.lineTotal, 0.0)
        assertEquals(220.0, line.copy(pricingUnit = "PIECE").lineTotal, 0.0)
    }

    @Test fun sameSkuHasOneSelectionAndChangingModeReplacesItsMode() {
        val receive = PurchaseLine("SKU-RUBY", "Ruby", "", "Blankets", "PIECE", "PIECE", 1.0, 0.0, 100.0, 150)
        val mapped = receive.copy(mapExistingStock = true)
        val selected = mutableListOf<PurchaseLine>()

        toggleProcurementSelection(selected, receive)
        toggleProcurementSelection(selected, mapped)
        assertEquals(listOf(mapped), selected)

        toggleProcurementSelection(selected, receive)
        assertEquals(listOf(receive), selected)

        toggleProcurementSelection(selected, receive)
        assertTrue(selected.isEmpty())
    }

    @Test fun addingRepeatedPickerBatchDoesNotDuplicateSkuAcrossModes() {
        val receive = PurchaseLine("SKU-RUBY", "Ruby", "", "Blankets", "PIECE", "PIECE", 1.0, 0.0, 100.0, 150)
        val mapped = receive.copy(mapExistingStock = true)
        val draft = mutableListOf<PurchaseLine>()

        addUniqueProcurementLines(draft, listOf(mapped))
        addUniqueProcurementLines(draft, listOf(mapped)) // Reopen picker and select the same SKU again.
        assertEquals(listOf(mapped), draft)

        // A later pick in another mode cannot create another row for the same SKU.
        addUniqueProcurementLines(draft, listOf(receive))
        addUniqueProcurementLines(draft, listOf(receive))
        assertEquals(listOf(mapped), draft)
    }

    @Test fun onePurchaseCanMixReceiveAndMapForDifferentSkus() {
        val ruby = PurchaseLine("SKU-RUBY", "Ruby", "", "Blankets", "PIECE", "PIECE", 1.0, 0.0, 100.0, 150, mapExistingStock = true)
        val angora = ruby.copy(sku = "SKU-ANGORA", name = "Angora", mapExistingStock = false)
        val draft = mutableListOf<PurchaseLine>()

        addUniqueProcurementLines(draft, listOf(ruby, angora))

        assertEquals(listOf(ruby, angora), draft)
        assertTrue(draft.single { it.sku == "SKU-RUBY" }.mapExistingStock)
        assertFalse(draft.single { it.sku == "SKU-ANGORA" }.mapExistingStock)
    }

    @Test fun purchaseDraftContainsOnlyOneRowPerRepeatedSku() {
        val ruby = PurchaseLine("SKU-RUBY", "Ruby", "", "Blankets", "PIECE", "PIECE", 1.0, 0.0, 100.0, 150)
        val angora = ruby.copy(sku = "SKU-ANGORA", name = "Angora")
        val draft = mutableListOf<PurchaseLine>()

        addUniqueProcurementLines(draft, listOf(ruby, angora))
        addUniqueProcurementLines(draft, listOf(ruby, angora, ruby))

        assertEquals(listOf("SKU-RUBY", "SKU-ANGORA"), draft.map { it.sku })
        assertEquals(draft.size, draft.map { it.sku }.distinct().size)
    }

    @Test fun restoredPurchaseDraftRemovesAlreadyPersistedDuplicateSkuRows() {
        val ruby = PurchaseLine("SKU-RUBY", "Ruby", "", "Blankets", "PIECE", "PIECE", 1.0, 0.0, 100.0, 150)
        val angora = ruby.copy(sku = "SKU-ANGORA", name = "Angora")

        val restored = uniqueProcurementLines(listOf(ruby, angora, ruby.copy(quantity = 3.0)))

        assertEquals(listOf(ruby, angora), restored)
        assertEquals(restored.size, restored.map { it.sku }.distinct().size)
    }
}
