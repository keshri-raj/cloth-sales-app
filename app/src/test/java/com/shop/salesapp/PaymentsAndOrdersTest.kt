package com.shop.salesapp

import com.shop.salesapp.data.remote.CustomerFinance
import com.shop.salesapp.data.remote.CustomerPaymentAllocation
import com.shop.salesapp.data.remote.PaymentReceipt
import com.shop.salesapp.data.remote.ShopInvoice
import com.shop.salesapp.ui.model.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class PaymentsAndOrdersTest {
    private val finance = CustomerFinance(130, 0, 130, 1, emptyList())
    private val pending = PaymentReceipt(
        "local", "local", "2026-12-18", "INV", 50, "Cash", "", "PENDING", "request"
    )
    private val confirmed = pending.copy(id = "remote", receiptNumber = "receipt", syncStatus = "SYNCED")

    @Test fun confirmingPendingPaymentDoesNotCountItTwice() {
        val optimistic = addOptimisticPayment(finance, pending)
        val result = confirmOptimisticPayment(optimistic, pending.requestId, confirmed)
        assertEquals(50, result.totalPaid)
        assertEquals(80, result.currentDue)
        assertEquals(listOf(confirmed), result.payments)
    }

    @Test fun confirmingPaymentWithoutAnOptimisticEntryUpdatesTotals() {
        val result = confirmOptimisticPayment(finance, pending.requestId, confirmed)
        assertEquals(50, result.totalPaid)
        assertEquals(80, result.currentDue)
        assertEquals(listOf(confirmed), result.payments)
    }

    @Test fun serverReceiptReplacesMatchingPendingReceipt() {
        assertEquals(listOf(confirmed), mergePaymentHistory(listOf(confirmed), listOf(pending)))
    }

    @Test fun allocationUpdatesOnlyMatchingBillAndClearsDue() {
        val invoice = ShopInvoice("INV", "2026-12-18", "Customer", "0000000001", 130, "Credit", "")
        val other = invoice.copy(number = "OTHER")
        val updated = applyPaymentAllocations(listOf(invoice, other), listOf(CustomerPaymentAllocation("INV", 130, 0)), "UPI")
        assertEquals(invoice.copy(paid = 130, due = 0, paymentMode = "UPI"), updated.first())
        assertEquals(other, updated.last())
    }

    @Test fun onlyPendingOrdersCanBeCancelled() {
        assertTrue(isOrderRequestCancellable("pending"))
        assertFalse(isOrderRequestCancellable("Completed"))
    }

    @Test fun billCancellationWindowIncludesDaySevenAndExcludesFutureDates() {
        val today = LocalDate.of(2026, 12, 18)
        assertTrue(isWithinBillCancellationWindow("2026-12-11", today))
        assertFalse(isWithinBillCancellationWindow("2026-12-10", today))
        assertFalse(isWithinBillCancellationWindow("2026-12-19", today))
        assertFalse(isWithinBillCancellationWindow("", today))
    }
}
