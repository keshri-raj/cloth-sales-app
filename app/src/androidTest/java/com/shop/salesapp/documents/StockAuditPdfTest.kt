package com.shop.salesapp.documents

import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.shop.salesapp.data.remote.StockAudit
import com.shop.salesapp.data.remote.StockAuditItem
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StockAuditPdfTest {
    @Test fun stockAuditWithAFullInventoryGeneratesAnA4MultiPagePdf() {
        val rows = List(33) { index ->
            StockAuditItem("SKU-$index", "Cloth $index", 2.0, "PIECE",
                if (index == 0) null else 125.0, estimated = index == 1)
        }
        val stock = StockAudit(4000.0, 33, 1, 1, rows)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File.createTempFile("stock-audit", ".pdf", context.cacheDir)
        try {
            file.writeBytes(InvoicePdfGenerator.createStockAudit(stock, "2026-12-31"))
            val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            PdfRenderer(descriptor).use { renderer ->
                assertEquals(2, renderer.pageCount)
                repeat(renderer.pageCount) { index ->
                    renderer.openPage(index).use { page ->
                        assertEquals(595, page.width)
                        assertEquals(842, page.height)
                    }
                }
            }
        } finally {
            file.delete()
        }
    }
}
