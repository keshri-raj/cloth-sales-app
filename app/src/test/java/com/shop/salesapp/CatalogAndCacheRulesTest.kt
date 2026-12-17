package com.shop.salesapp

import com.shop.salesapp.data.local.BillCache
import com.shop.salesapp.data.local.CustomerCache
import com.shop.salesapp.data.local.PendingCustomer
import com.shop.salesapp.data.local.WalletBalanceSnapshot
import com.shop.salesapp.data.remote.ShopCustomer
import com.shop.salesapp.data.remote.ShopInvoice
import com.shop.salesapp.ui.product.compareProductSizes
import org.junit.Assert.*
import org.junit.Test

class CatalogAndCacheRulesTest {
    @Test fun numericVariantsSortNumericallyAndBlankIsLast() {
        val variants = listOf("30", "", "8", "28", "10")
        assertEquals(listOf("8", "10", "28", "30", ""), variants.sortedWith(::compareProductSizes))
    }

    @Test fun namedSizesFollowClothingSizeOrder() {
        assertEquals(listOf("S", "M", "L", "XL", "XXL"), listOf("XL", "L", "XXL", "M", "S").sortedWith(::compareProductSizes))
    }

    @Test fun serverSnapshotRetainsPendingCustomersAndDeduplicatesPhoneFormats() {
        val remote = ShopCustomer("SERVER", "Old", "+91 98765 43210", "")
        val pending = PendingCustomer("Updated", "9876543210", "", "", "Wholesale")
        val result = CustomerCache.fromServerSnapshot(listOf(remote), listOf(pending))
        assertEquals(1, result.size)
        assertEquals("Updated", result.single().name)
        assertEquals("Wholesale", result.single().customerType)
    }

    @Test fun invoiceMergeUpdatesExistingBillWithoutMakingADuplicate() {
        val original = ShopInvoice("INV", "2026-12-18", "Customer", "0000000001", 130, "Credit", "")
        val updated = original.copy(paymentMode = "Split", paid = 130, due = 0, paymentBreakdown = mapOf("Cash" to 50, "UPI" to 80))
        assertEquals(listOf(updated), BillCache.merge(listOf(original), listOf(updated)))
    }

    @Test fun walletCacheExpiresAfterTenMinutesAndRejectsFutureTimestamps() {
        val snapshot = WalletBalanceSnapshot(100, 1_000)
        assertTrue(snapshot.isFresh(601_000))
        assertFalse(snapshot.isFresh(601_001))
        assertFalse(snapshot.isFresh(999))
    }
}
