package com.shop.salesapp.ui.finance

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FinanceTransactionFiltersTest {
    @get:Rule val compose = createComposeRule()

    @Test fun filtersHaveEqualWidthsAndSingleLineLabelsOnNarrowScreen() {
        compose.setContent {
            MaterialTheme {
                Box(Modifier.width(320.dp)) {
                    FinanceScreen(
                        padding = PaddingValues(),
                        onKhata = {},
                        onCollect = {},
                        onPurchase = {},
                        customerDue = 0,
                        customerCount = 0,
                        customerDuesLoading = false,
                        loadCache = { emptyList() },
                        loadEntries = { emptyList() },
                        saveEntry = {},
                        onBack = {}
                    )
                }
            }
        }

        compose.onNodeWithText("View all").performClick()
        val tabs = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected))
        assertEquals(5, tabs.fetchSemanticsNodes().size)
        val first = tabs[0].fetchSemanticsNode().boundsInRoot
        for (index in 1..4) {
            val bounds = tabs[index].fetchSemanticsNode().boundsInRoot
            assertEquals(first.width, bounds.width, 1f)
            assertEquals(first.height, bounds.height)
        }

        for (label in listOf("All", "In", "Out", "Transfer", "Due")) {
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(label, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertEquals(label, 1, layouts.single().lineCount)
            assertFalse(label, layouts.single().isLineEllipsized(0))
        }
    }
}
