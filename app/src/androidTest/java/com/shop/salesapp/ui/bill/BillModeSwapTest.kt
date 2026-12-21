package com.shop.salesapp.ui.bill

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.shop.salesapp.data.remote.Product
import com.shop.salesapp.data.remote.ShopCustomer
import com.shop.salesapp.ui.model.CartLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BillModeSwapTest {
    @get:Rule val compose = createComposeRule()

    @Test fun canSwapBetweenGiftModeAndPremiumAtCostMode() {
        val customer = ShopCustomer("C-1", "Test Customer", "9876543210", "")
        val product = Product("SKU-32", "Wool Touch", "Thermals", 260, 5.0, sizeVariant = "32", costPrice = 200)

        var giftCategory by mutableStateOf("Staff gift")
        var giftReason by mutableStateOf("")
        var sellAllAtCost by mutableStateOf(false)

        compose.setContent {
            MaterialTheme {
                BillScreen(
                    padding = PaddingValues(),
                    shouldScrollToDiscount = false,
                    onDiscountScrollComplete = {},
                    connected = true,
                    orderMode = false,
                    onModeChange = {},
                    editingExistingBill = false,
                    giftEnabled = true,
                    giftCategory = giftCategory,
                    giftReason = giftReason,
                    onGiftChange = { cat, reason -> giftCategory = cat; giftReason = reason },
                    customerName = customer.name,
                    customerPhone = customer.phone,
                    customerEmail = "",
                    customerAddress = "",
                    customerExists = true,
                    customerSearching = false,
                    customerMatches = emptyList(),
                    customers = listOf(customer),
                    saving = false,
                    savingCustomer = false,
                    paymentMode = "",
                    discountValue = "",
                    discountEnabled = false,
                    miscellaneousExtraValue = "",
                    miscellaneousExtraEnabled = false,
                    creditAmountReceived = "",
                    creditPaymentMethod = "",
                    splitCashAmount = "",
                    splitUpiAmount = "",
                    splitCardAmount = "",
                    splitWalletAmount = "",
                    walletBalance = 0,
                    walletBalanceLoading = false,
                    cart = listOf(CartLine(product, quantity = 1.0, sellAtCost = sellAllAtCost)),
                    onName = {},
                    onPhone = {},
                    onCustomerEmail = {},
                    onCustomerAddress = {},
                    onSaveCustomer = {},
                    onPaymentMode = {},
                    onDiscountValue = {},
                    onDiscountEnabled = {},
                    onMiscellaneousExtraValue = {},
                    onMiscellaneousExtraEnabled = {},
                    onCreditAmountReceived = {},
                    onCreditPaymentMethod = {},
                    onSplitCashAmount = {},
                    onSplitUpiAmount = {},
                    onSplitCardAmount = {},
                    onSplitWalletAmount = {},
                    onSelectCustomer = {},
                    onPickContact = {},
                    onScan = {},
                    onFindProduct = {},
                    imageLoader = { null },
                    onQuantity = { _, _ -> },
                    onSetQuantity = { _, _ -> },
                    onSetMeasuredQuantity = { _, _ -> },
                    onRemoveCartItem = {},
                    onSetUnitPrice = { _, _, _ -> },
                    onSellAllAtCost = { sellAllAtCost = it },
                    onSave = {},
                    onBack = {},
                    onClear = { giftCategory = ""; giftReason = ""; sellAllAtCost = false }
                )
            }
        }

        // Verify Star (Enable Premium) icon is enabled while in Gift mode
        compose.onNodeWithContentDescription("Enable Premium").assertIsDisplayed().assertIsEnabled()

        // Click Star icon to trigger swap from Gift mode to Premium (At Cost) mode
        compose.onNodeWithContentDescription("Enable Premium").performClick()
        compose.onNodeWithText("Set this bill as Premium?").assertIsDisplayed()
        compose.onNodeWithText("Continue").performClick()

        // Assert Gift mode is turned off and At-Cost mode is turned on
        compose.runOnIdle {
            assertEquals("", giftCategory)
            assertTrue(sellAllAtCost)
        }
    }
}
