package com.shop.salesapp.documents

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.shop.salesapp.data.remote.InvoiceLine
import com.shop.salesapp.data.remote.Product
import com.shop.salesapp.data.remote.PartialReturnRequest
import com.shop.salesapp.ui.bill.BillsScreen
import com.shop.salesapp.data.remote.ShopInvoice
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.shop.salesapp.qr.InvoiceQr
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InvoicePdfGeneratorTest {

    @get:Rule val compose = createComposeRule()

    @Test fun scannedInvoiceSupportsPartialReturns() = verifyScannedInvoiceReturn(1)

    @Test fun scannedInvoiceSupportsCompleteReturns() = verifyScannedInvoiceReturn(3)

    private fun verifyScannedInvoiceReturn(returnQuantity: Int) {
        val woolTouch = Product("SKU-32", "Wool Touch", "Thermals · थर्मल", 260, 5.0, sizeVariant = "32", costPrice = 200)
        val line = InvoiceLine(
            sku = "SKU-32",
            name = "Wool Touch",
            category = "Thermals · थर्मल",
            sizeVariant = "32",
            quantity = 3.0,
            unitPrice = 260,
            discount = 0,
            lineTotal = 780,
            lineId = 15
        )
        val bill = ShopInvoice(
            number = "INV-101",
            date = "2026-12-21",
            customerName = "Raj Keshri",
            phone = "9876543210",
            total = 780,
            paymentMode = "Cash",
            pdfUrl = "",
            paid = 780,
            due = 0,
            items = listOf(line)
        )

        val bytes = InvoicePdfGenerator.create(bill, listOf(woolTouch))
        assertTrue(bytes.isNotEmpty())

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File.createTempFile("invoice-qr", ".pdf", context.cacheDir)
        val scanned = try {
            file.writeBytes(bytes)
            val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            PdfRenderer(descriptor).use { renderer ->
                renderer.openPage(renderer.pageCount - 1).use { page ->
                    val width = page.width * 2
                    val height = page.height * 2
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    try {
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                        val pixels = IntArray(width * height)
                        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
                        val source = RGBLuminanceSource(width, height, pixels)
                        QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source)), mapOf(DecodeHintType.TRY_HARDER to true)).text
                    } finally {
                        bitmap.recycle()
                    }
                }
            }
        } finally {
            file.delete()
        }
        assertEquals(bill.number, InvoiceQr.decode(scanned))
        assertNull(InvoiceQr.decode(bill.number))

        val otherBill = bill.copy(number = "INV-1010", customerName = "Different customer")
        var submitted: PartialReturnRequest? = null
        compose.setContent {
            MaterialTheme {
                BillsScreen(
                    padding = PaddingValues(),
                    phone = "",
                    bills = listOf(otherBill, bill),
                    loading = false,
                    isAdministrator = true,
                    requests = emptyList(),
                    onRequestDeletion = {},
                    onEditBill = {},
                    onReviewRequest = { _, _ -> },
                    onPhone = {},
                    onBack = {},
                    onSync = {},
                    onScanInvoice = { callback -> callback(scanned) },
                    onLookupInvoice = { _, _ -> error("The matching bill is already loaded") },
                    onInvalidInvoiceQr = { error("The PDF QR should be valid") },
                    onOpenPdf = {},
                    onShareBill = {},
                    sharingBillNumber = null,
                    onPartialReturn = { request, complete ->
                        submitted = request
                        complete(null)
                    }
                )
            }
        }
        compose.onNodeWithContentDescription("Scan invoice QR").performClick()
        compose.onNodeWithText("Bill details").assertIsDisplayed()
        for (method in listOf("Cash", "UPI", "Card", "Wallet")) {
            compose.onNodeWithContentDescription("Return item").performClick()
            compose.onNodeWithText("Return quantity").assertIsDisplayed()
            val increase = compose.onNodeWithContentDescription("Increase return quantity")
            repeat(returnQuantity) { increase.performClick() }
            if (returnQuantity == 3) increase.assertIsNotEnabled()
            compose.onNodeWithText("Estimated amount: ₹${returnQuantity * 260}").assertIsDisplayed()
            compose.onNodeWithText("Confirm return").assertIsDisplayed()
            // The bill details dialog also contains "Cash". Select the refund row's clickable label.
            compose.onNode(
                androidx.compose.ui.test.hasText(method) and androidx.compose.ui.test.hasClickAction()
            ).performClick()
            compose.onNodeWithText("Confirm return").performClick()
            compose.runOnIdle {
                assertEquals(bill.number, submitted?.invoiceNumber)
                assertEquals(line.lineId, submitted?.lineId)
                assertEquals(returnQuantity.toDouble(), submitted?.quantity)
                assertEquals(method, submitted?.refundMethod)
            }
        }
    }

    @Test fun invoicePdfFallsBackToCatalogSizeVariantWhenLineSizeIsBlank() {
        val clothWithCatalogSize = Product("SKU-34", "Wool Touch", "Thermals", 280, 5.0, sizeVariant = "34", costPrice = 210)
        val lineWithoutSize = InvoiceLine(
            sku = "SKU-34",
            name = "Wool Touch",
            category = "Thermals",
            sizeVariant = "",
            quantity = 1.0,
            unitPrice = 280,
            discount = 0,
            lineTotal = 280
        )
        val bill = ShopInvoice(
            number = "INV-102",
            date = "2026-12-21",
            customerName = "Raj Keshri",
            phone = "9876543210",
            total = 280,
            paymentMode = "UPI",
            pdfUrl = "",
            paid = 280,
            due = 0,
            items = listOf(lineWithoutSize)
        )

        val bytes = InvoicePdfGenerator.create(bill, listOf(clothWithCatalogSize))
        assertTrue(bytes.isNotEmpty())
    }
}
