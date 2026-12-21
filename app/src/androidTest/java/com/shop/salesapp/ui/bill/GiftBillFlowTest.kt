package com.shop.salesapp.ui.bill

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.shop.salesapp.data.remote.Product
import com.shop.salesapp.data.remote.ShopCustomer
import com.shop.salesapp.ui.model.CartLine
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GiftBillFlowTest {
    @get:Rule val compose = createComposeRule()

    @Test fun giftCategoryControlsReasonAndGiftModeBypassesPayment() {
        val recipient = ShopCustomer("C-TEST", "Test recipient", "0000000001", "")
        val cloth = Product("TEST", "Test cloth", "Cloth", 200, 3.0, costPrice = 100)
        var submitted: Pair<String, String>? = null
        compose.setContent {
            var giftCategory by remember { mutableStateOf("") }
            var giftReason by remember { mutableStateOf("") }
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
                    onGiftChange = { category, reason -> giftCategory = category; giftReason = reason },
                    customerName = recipient.name,
                    customerPhone = recipient.phone,
                    customerEmail = "",
                    customerAddress = "",
                    customerExists = true,
                    customerSearching = false,
                    customerMatches = emptyList(),
                    customers = listOf(recipient),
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
                    walletBalance = 500,
                    walletBalanceLoading = false,
                    cart = listOf(CartLine(cloth, 1.0)),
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
                    onSellAllAtCost = {},
                    onSave = { submitted = giftCategory to giftReason },
                    onBack = {},
                    onClear = {}
                )
            }
        }

        compose.onNodeWithContentDescription("Gift bill").performClick()
        compose.onNodeWithText("Staff gift").assertIsDisplayed()
        compose.onNodeWithText("Reason (optional)").assertDoesNotExist()
        compose.onNodeWithText("Promotional gift").performClick()
        compose.onNodeWithText("Reason (optional)").assertDoesNotExist()
        compose.onNodeWithText("Other gift").performClick()
        compose.onNodeWithText("Reason (optional)").assertIsDisplayed()
        compose.onNodeWithText("Reason (optional)").performTextInput("Festival gift")
        compose.onNodeWithText("Staff gift").performClick()
        compose.onNodeWithText("Reason (optional)").assertDoesNotExist()
        compose.onNodeWithText("Continue").performClick()
        compose.onNodeWithText("Amount payable ₹0").assertIsDisplayed()
        compose.onNodeWithText("Use wallet balance").assertDoesNotExist()
        compose.onNodeWithText("Go to payment").assertDoesNotExist()
        compose.onNodeWithText("Paid in full").assertDoesNotExist()
        compose.onNodeWithText("Due / credit").assertDoesNotExist()
        compose.onNodeWithText("Create gift bill").performClick()
        compose.runOnIdle { assertEquals("Staff gift" to "", submitted) }
    }
}
