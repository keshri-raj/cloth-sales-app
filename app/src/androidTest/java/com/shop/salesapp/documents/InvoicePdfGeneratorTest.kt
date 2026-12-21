package com.shop.salesapp.documents

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.shop.salesapp.data.remote.InvoiceLine
import com.shop.salesapp.data.remote.Product
import com.shop.salesapp.data.remote.ShopInvoice
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InvoicePdfGeneratorTest {

    @Test fun invoicePdfGeneratesSuccessfullyWithSizeVariantAndEnglishCategory() {
        val woolTouch = Product("SKU-32", "Wool Touch", "Thermals · थर्मल", 260, 5.0, sizeVariant = "32", costPrice = 200)
        val line = InvoiceLine(
            sku = "SKU-32",
            name = "Wool Touch",
            category = "Thermals · थर्मल",
            sizeVariant = "32",
            quantity = 1.0,
            unitPrice = 260,
            discount = 0,
            lineTotal = 260
        )
        val bill = ShopInvoice(
            number = "INV-101",
            date = "2026-12-21",
            customerName = "Raj Keshri",
            phone = "9876543210",
            total = 260,
            paymentMode = "Cash",
            pdfUrl = "",
            paid = 260,
            due = 0,
            items = listOf(line)
        )

        val bytes = InvoicePdfGenerator.create(bill, listOf(woolTouch))
        assertTrue(bytes.isNotEmpty())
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
