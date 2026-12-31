package com.shop.salesapp.ui.home

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.shop.salesapp.data.remote.HomeDashboard
import com.shop.salesapp.data.remote.StockAudit
import com.shop.salesapp.data.remote.StockAuditItem
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StockAuditDetailsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun opensStockBreakdownFromHome() {
        val stock = StockAudit(
            costValue = 450.0,
            inStockSkus = 2,
            estimatedSkus = 1,
            unvaluedSkus = 1,
            items = listOf(
                StockAuditItem("SKU-1", "Ruby", 3.0, "PIECE", 450.0, true),
                StockAuditItem("SKU-2", "Naz", 1.25, "METRE", null, false)
            )
        )

        compose.setContent {
            MaterialTheme {
                HomeScreen(
                    padding = PaddingValues(),
                    apiConfigured = true,
                    isSignedIn = true,
                    signedInEmail = null,
                    userRole = "ADMIN",
                    isHindi = false,
                    onLanguageChange = {},
                    onSignIn = {},
                    onCreateBillOrOrder = {},
                    onMakePayment = {},
                    onCatalog = {},
                    onAddProduct = {},
                    onProcurement = null,
                    customerDue = 0,
                    customerCount = 0,
                    customerDuesLoading = false,
                    loadDashboard = { HomeDashboard(emptyMap(), stock, null, emptyMap(), emptyMap()) },
                    loadFinanceCache = { emptyList() },
                    loadFinanceEntries = { emptyList() }
                )
            }
        }

        compose.onNodeWithContentDescription("Stock audit").performClick()
        compose.onNodeWithText("View stock breakdown", substring = true).performClick()
        compose.onNodeWithText("SKU-1").assertIsDisplayed()
        compose.onNodeWithText("3 pcs").assertIsDisplayed()
        compose.onNode(hasText("₹450") and hasAnyAncestor(isDialog())).assertIsDisplayed()
        compose.onNodeWithText("Estimated").assertIsDisplayed()
        compose.onNodeWithText("SKU-2").assertIsDisplayed()
        compose.onNodeWithText("1.25 m").assertIsDisplayed()
        compose.onNodeWithText("Unvalued").assertIsDisplayed()
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("SKU-1").assertDoesNotExist()
    }
}
