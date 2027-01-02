package com.shop.salesapp.ui.home

import android.app.Activity
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityOptionsCompat
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import androidx.test.platform.app.InstrumentationRegistry
import com.shop.salesapp.data.remote.FinanceEntry
import com.shop.salesapp.ui.finance.FinanceReportPeriod
import com.shop.salesapp.ui.finance.financeReportDates
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

        showHome(HomeDashboard(emptyMap(), stock, null, emptyMap(), emptyMap()))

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
    @Test fun opensEachReportFromHomeSales() {
        showHome(HomeDashboard(emptyMap(), StockAudit(0.0, 0, 0, 0), java.time.LocalDate.of(2026, 12, 31), emptyMap(), emptyMap()))

        compose.onNodeWithContentDescription("Sales").performClick()
        listOf(
            "Weekly" to "Weekly report",
            "Monthly" to "Monthly report",
            "Yearly" to "Yearly sales report"
        ).forEach { (choice, title) ->
            compose.onNodeWithText("Report").performClick()
            compose.onNodeWithText(choice).performClick()
            compose.onNodeWithText(title).assertIsDisplayed()
            compose.onNodeWithText("Save CSV").assertIsDisplayed()
            if (choice != "Yearly") {
                compose.onNodeWithContentDescription("Close report").performClick()
            }
        }
    }

    @Test fun savesAndSharesWeeklyCsv() = savesAndSharesCsv("Weekly", FinanceReportPeriod.WEEK)

    @Test fun savesAndSharesMonthlyCsv() = savesAndSharesCsv("Monthly", FinanceReportPeriod.MONTH)

    @Test fun savesAndSharesYearlyCsv() = savesAndSharesCsv("Yearly")

    private fun savesAndSharesCsv(choice: String, period: FinanceReportPeriod? = null) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.cacheDir, "shared-customer-documents").apply { mkdirs() }
        val file = File.createTempFile("report-test-", ".csv", directory)
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val export = ReportExport(uri)
            val today = LocalDate.now(ZoneId.of("Asia/Kolkata"))
            val salesDate = LocalDate.of(2026, 1, 2)
            val dates = period?.let { financeReportDates(it, today, -1) }
            val financeEntries = dates?.let {
                listOf(FinanceEntry(
                    id = "test-deposit", date = it.start.toString(), type = "DEPOSIT",
                    category = "Capital", amount = 123.45, paid = 123.45, due = 0.0,
                    method = "Cash", description = "Test deposit", reference = "test-reference",
                    cash = 123.45, bank = 0.0, unallocated = 0.0
                ))
            }.orEmpty()
            showHome(
                dashboard = HomeDashboard(
                    emptyMap(), StockAudit(0.0, 0, 0, 0), salesDate, emptyMap(),
                    mapOf(salesDate to 123.45)
                ),
                financeEntries = financeEntries,
                export = export
            )

            compose.onNodeWithContentDescription("Sales").performClick()
            compose.onNodeWithText("Report").performClick()
            compose.onNodeWithText(choice).performClick()
            compose.onNodeWithText("Save CSV").performClick()
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodes(hasText("Share CSV")).fetchSemanticsNodes().isNotEmpty()
            }

            val expectedFilename = if (period != null && dates != null) {
                "Avani-Suto-Finance-${period.name.lowercase()}-${dates.start}-to-${dates.endInclusive}.csv"
            } else {
                "Avani-Suto-Sales-2026.csv"
            }
            val save = checkNotNull(export.saveIntent)
            assertEquals(Intent.ACTION_CREATE_DOCUMENT, save.action)
            assertEquals("text/csv", save.type)
            assertEquals(expectedFilename, save.getStringExtra(Intent.EXTRA_TITLE))
            val lines = file.readLines()
            if (period == null) {
                assertEquals("Month,Through date,Net sales (INR)", lines.first())
                assertEquals("Total,2026-01-02,123.45", lines.last())
            } else {
                assertTrue(lines.first().startsWith("Date and time (IST),Transaction ID"))
                assertTrue(lines.single { it.contains("test-deposit") }.endsWith(
                    ",123.45,123.45,0.00,123.45,0.00,0.00"
                ))
            }

            compose.onNodeWithText("Share CSV").performClick()
            val chooser = checkNotNull(export.shareIntent)
            assertEquals(Intent.ACTION_CHOOSER, chooser.action)
            val send = checkNotNull(IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java))
            assertEquals(Intent.ACTION_SEND, send.action)
            assertEquals("text/csv", send.type)
            assertEquals(uri, IntentCompat.getParcelableExtra(send, Intent.EXTRA_STREAM, Uri::class.java))
            val accessFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, send.flags and accessFlags)
            assertEquals(uri, send.clipData?.getItemAt(0)?.uri)
            compose.onNodeWithText("Share CSV").assertDoesNotExist()
        } finally {
            file.delete()
        }
    }

    private class ReportExport(destination: Uri) : ActivityResultRegistryOwner {
        var saveIntent: Intent? = null
            private set
        var shareIntent: Intent? = null

        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(
                requestCode: Int,
                contract: ActivityResultContract<I, O>,
                input: I,
                options: ActivityOptionsCompat?
            ) {
                val context = InstrumentationRegistry.getInstrumentation().targetContext
                saveIntent = contract.createIntent(context, input)
                Handler(Looper.getMainLooper()).post {
                    dispatchResult(requestCode, Activity.RESULT_OK, Intent().setData(destination))
                }
            }
        }
    }

    private fun showHome(
        dashboard: HomeDashboard,
        financeEntries: List<FinanceEntry> = emptyList(),
        export: ReportExport? = null
    ) {
        compose.setContent {
            val context = LocalContext.current
            val registryOwner = LocalActivityResultRegistryOwner.current
            val reportContext = if (export == null) context else object : ContextWrapper(context) {
                override fun startActivity(intent: Intent) {
                    export.shareIntent = intent
                }
            }
            CompositionLocalProvider(
                LocalContext provides reportContext,
                LocalActivityResultRegistryOwner provides (export ?: checkNotNull(registryOwner))
            ) {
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
                        loadDashboard = { dashboard },
                        loadFinanceCache = { emptyList() },
                        loadFinanceEntries = { financeEntries }
                    )
                }
            }
        }
    }
}
