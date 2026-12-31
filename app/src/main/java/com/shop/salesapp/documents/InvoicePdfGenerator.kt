package com.shop.salesapp.documents

import com.shop.salesapp.data.remote.ShopInvoice
import com.shop.salesapp.data.remote.StockAudit
import com.shop.salesapp.ui.model.priceUnit
import com.shop.salesapp.ui.model.quantityUnit
import com.shop.salesapp.ui.model.requiresMeasuredQuantity
import com.shop.salesapp.ui.model.unitShort
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.shop.salesapp.qr.InvoiceQr
import java.io.ByteArrayOutputStream
import java.text.NumberFormat
import java.util.Locale

/** Builds a standard Tax Invoice / Gift Bill PDF following industry-standard invoice structures with full variant details. */
object InvoicePdfGenerator {
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val LEFT = 32f
    private const val RIGHT = PAGE_WIDTH - 32f
    private val navy = 0xFF102F50.toInt()
    private val muted = 0xFF586574.toInt()
    private val line = 0xFFD8E1E2.toInt()
    private val paleBlue = 0xFFF0F4F8.toInt()
    private val orange = 0xFFC62828.toInt()
    private val green = 0xFF2E7D32.toInt()
    private val paper = 0xFFFFFFFF.toInt()

    fun createStockAudit(audit: StockAudit, date: String): ByteArray {
        val items = requireNotNull(audit.items) { "Stock breakdown is unavailable." }
        require(items.isNotEmpty()) { "No stock to share." }
        val numbers = NumberFormat.getNumberInstance(Locale.forLanguageTag("en-IN"))
        val pages = items.chunked(18)
        val document = PdfDocument()
        return try {
            pages.forEachIndexed { pageIndex, rows ->
                val page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageIndex + 1).create())
                val canvas = page.canvas
                canvas.drawColor(paper)
                drawText(canvas, "Stock Audit", LEFT, 42f, 20f, navy, bold = true)
                val metadata = RectF(355f, 22f, RIGHT, 75f)
                canvas.drawRoundRect(metadata, 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = paleBlue })
                canvas.drawRoundRect(metadata, 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = line
                    style = Paint.Style.STROKE
                    strokeWidth = 0.8f
                })
                drawText(canvas, "Audit date", 365f, 42f, 9f, muted, bold = true)
                drawText(canvas, date, RIGHT - 10f, 42f, 9f, navy, align = Paint.Align.RIGHT)
                drawText(canvas, "Valuation", 365f, 60f, 9f, muted, bold = true)
                drawText(canvas, "Purchase cost", RIGHT - 10f, 60f, 9f, navy, align = Paint.Align.RIGHT)

                val shop = RectF(LEFT, 85f, RIGHT, 141f)
                canvas.drawRoundRect(shop, 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = line
                    style = Paint.Style.STROKE
                    strokeWidth = 0.8f
                })
                drawText(canvas, "INVENTORY FOR", LEFT + 10f, 101f, 8f, muted, bold = true)
                drawText(canvas, "AVANI SUTO CLOTHING & TEXTILES", LEFT + 10f, 116f, 10.5f, navy, bold = true)
                drawText(canvas, "Main Road, Ward No 11, Simri Bakhtiarpur, Saharsa, Bihar - 852127",
                    LEFT + 10f, 130f, 8.5f, muted)

                val header = RectF(LEFT, 141f, RIGHT, 165f)
                canvas.drawRoundRect(header, 4f, 4f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = navy })
                drawText(canvas, "#", LEFT + 8f, 157f, 8f, paper, bold = true)
                drawText(canvas, "CLOTH DESCRIPTION / SKU", LEFT + 29f, 157f, 8f, paper, bold = true)
                drawText(canvas, "QTY LEFT", 421f, 157f, 8f, paper, bold = true, align = Paint.Align.RIGHT)
                drawText(canvas, "VALUE AT COST", RIGHT - 8f, 157f, 8f, paper, bold = true, align = Paint.Align.RIGHT)

                rows.forEachIndexed { index, item ->
                    val y = 182f + index * 31f
                    drawText(canvas, (pageIndex * 18 + index + 1).toString(), LEFT + 8f, y, 8f, muted)
                    canvas.save()
                    canvas.clipRect(LEFT + 29f, y - 12f, 352f, y + 15f)
                    drawText(canvas, item.name.ifBlank { item.sku }, LEFT + 29f, y, 9f, navy, bold = true)
                    if (item.name.isNotBlank()) drawText(canvas, item.sku, LEFT + 29f, y + 12f, 8f, muted)
                    canvas.restore()
                    val quantity = item.quantity?.let { "${numbers.format(it)} ${unitShort(item.unit)}" } ?: "—"
                    drawText(canvas, quantity, 421f, y, 9f, navy, align = Paint.Align.RIGHT)
                    val value = item.costValue?.let { "₹${numbers.format(it)}" } ?: "Unvalued"
                    drawText(canvas, value, RIGHT - 8f, y, 9f, navy, bold = true, align = Paint.Align.RIGHT)
                    if (item.estimated) drawText(canvas, "Estimated", RIGHT - 8f, y + 12f, 8f, muted, align = Paint.Align.RIGHT)
                    drawRule(canvas, y + 18f)
                }

                if (pageIndex == pages.lastIndex) {
                    val summaryTop = 177f + rows.size * 31f
                    val summary = RectF(LEFT, summaryTop, RIGHT, summaryTop + 24f)
                    canvas.drawRect(summary, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = paleBlue })
                    drawText(canvas, "${audit.inStockSkus} SKUs IN STOCK", LEFT + 8f, summaryTop + 15f, 9f, navy, bold = true)
                    val amount = if (audit.costValue == 0.0 && audit.unvaluedSkus > 0) "—" else "₹${numbers.format(audit.costValue)}"
                    drawText(canvas, "TOTAL AT COST: $amount", RIGHT - 8f, summaryTop + 15f, 10f, navy,
                        bold = true, align = Paint.Align.RIGHT)
                    drawText(canvas, "${audit.estimatedSkus} estimated  ·  ${audit.unvaluedSkus} unvalued",
                        LEFT + 8f, summaryTop + 38f, 8.5f, muted)
                }
                drawRule(canvas, PAGE_HEIGHT - 38f)
                drawText(canvas, "Avani Suto  ·  Stock Audit", LEFT, PAGE_HEIGHT - 22f, 8f, muted)
                drawText(canvas, "Page ${pageIndex + 1} of ${pages.size}", RIGHT, PAGE_HEIGHT - 22f, 8f, muted,
                    align = Paint.Align.RIGHT)
                document.finishPage(page)
            }
            ByteArrayOutputStream().use { output ->
                document.writeTo(output)
                output.toByteArray()
            }
        } finally {
            document.close()
        }
    }

    fun create(bill: ShopInvoice, products: List<com.shop.salesapp.data.remote.Product> = emptyList()): ByteArray {
        require(!bill.isVoided) { "This bill has been cancelled." }
        require(bill.items.isNotEmpty()) { "Bill items are not available on this phone. Sync bills and try again." }

        val gift = bill.paymentMode == "Gift"
        val document = PdfDocument()
        val output = ByteArrayOutputStream()
        var page: PdfDocument.Page? = null
        var canvas: Canvas? = null
        var pageNumber = 0
        var y = 0f

        fun startPage() {
            pageNumber++
            page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
            canvas = page!!.canvas
            canvas!!.drawColor(paper)

            if (pageNumber == 1) {
                // Header Title
                drawText(canvas!!, if (gift) "Bill of Supply" else "Tax Invoice", LEFT, 42f, 20f, navy, bold = true)

                // Top Right Invoice Metadata Box
                val metaBox = RectF(340f, 22f, RIGHT, 88f)
                canvas!!.drawRoundRect(metaBox, 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = paleBlue })
                canvas!!.drawRoundRect(metaBox, 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = line; style = Paint.Style.STROKE; strokeWidth = 0.8f })

                drawText(canvas!!, "Invoice No:", 350f, 42f, 9f, muted, bold = true)
                drawText(canvas!!, bill.number, RIGHT - 10f, 42f, 9.5f, navy, bold = true, align = Paint.Align.RIGHT)

                drawText(canvas!!, "Invoice Date:", 350f, 60f, 9f, muted, bold = true)
                drawText(canvas!!, bill.date, RIGHT - 10f, 60f, 9f, navy, align = Paint.Align.RIGHT)

                drawText(canvas!!, "Payment Mode:", 350f, 78f, 9f, muted, bold = true)
                drawText(canvas!!, bill.paymentMode, RIGHT - 10f, 78f, 9f, if (gift) green else navy, bold = true, align = Paint.Align.RIGHT)

                // 2-Column Addresses Grid (Sold By & Billing / Shipping Address)
                val gridTop = 98f
                val gridBottom = 186f
                val midX = LEFT + (RIGHT - LEFT) / 2f
                val gridRect = RectF(LEFT, gridTop, RIGHT, gridBottom)
                canvas!!.drawRoundRect(gridRect, 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = paper })
                canvas!!.drawRoundRect(gridRect, 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = line; style = Paint.Style.STROKE; strokeWidth = 0.8f })
                canvas!!.drawLine(midX, gridTop, midX, gridBottom, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = line; strokeWidth = 0.8f })

                // Left Column: Sold By
                drawText(canvas!!, "SOLD BY", LEFT + 10f, gridTop + 16f, 8f, muted, bold = true)
                drawText(canvas!!, "AVANI SUTO CLOTHING & TEXTILES", LEFT + 10f, gridTop + 32f, 10.5f, navy, bold = true)
                drawText(canvas!!, "Main Road, Ward No 11, Simri Bakhtiarpur", LEFT + 10f, gridTop + 47f, 8.5f, muted)
                drawText(canvas!!, "Saharsa, Bihar - 852127", LEFT + 10f, gridTop + 60f, 8.5f, muted)
                drawText(canvas!!, "Place of Supply: Bihar (10)", LEFT + 10f, gridTop + 74f, 8f, muted, bold = true)

                // Right Column: Billing Address / Shipped To
                drawText(canvas!!, if (gift) "RECIPIENT / SHIPPED TO" else "BILLING / SHIPPING ADDRESS", midX + 10f, gridTop + 16f, 8f, muted, bold = true)
                drawText(canvas!!, bill.customerName.ifBlank { "Customer" }, midX + 10f, gridTop + 32f, 10.5f, navy, bold = true)
                if (bill.phone.isNotBlank()) drawText(canvas!!, "Phone: ${bill.phone}", midX + 10f, gridTop + 47f, 8.5f, muted)
                val statusLabel = if (gift) "COMPLIMENTARY GIFT (₹0 Payable)" else if (bill.due > 0) "Balance Due: ${money(bill.due)}" else "PAID IN FULL"
                drawText(canvas!!, statusLabel, midX + 10f, gridTop + 62f, 9f, if (bill.due > 0) orange else green, bold = true)
                if (bill.paymentBreakdown.isNotEmpty()) {
                    val methods = bill.paymentBreakdown.entries.joinToString(" · ") { "${it.key} ${money(it.value)}" }
                    drawText(canvas!!, methods.take(40), midX + 10f, gridTop + 75f, 7.5f, muted)
                }

                y = gridBottom + 14f
            } else {
                drawText(canvas!!, "AVANI SUTO  ·  Invoice: ${bill.number}", LEFT, 38f, 10f, navy, bold = true)
                drawText(canvas!!, "Continued (Page $pageNumber)", RIGHT, 38f, 8.5f, muted, align = Paint.Align.RIGHT)
                y = 52f
            }

            drawTableHeader(canvas!!, y)
            y += 26f
        }

        fun finishPage() {
            val active = page ?: return
            drawRule(active.canvas, PAGE_HEIGHT - 38f)
            drawText(active.canvas, "Avani Suto  ·  Invoice ${bill.number}", LEFT, PAGE_HEIGHT - 22f, 8f, muted)
            drawText(active.canvas, "Page $pageNumber", RIGHT, PAGE_HEIGHT - 22f, 8f, muted, align = Paint.Align.RIGHT)
            document.finishPage(active)
            page = null
            canvas = null
        }

        try {
            startPage()
            var totalQuantityCount = 0.0
            bill.items.forEachIndexed { itemIndex, item ->
                totalQuantityCount += item.quantity
                val name = item.name.ifBlank { item.sku }
                val nameLines = wrap(name, 30).take(2)

                val variantDetails = mutableListOf<String>()
                val sizeVal = item.sizeVariant.ifBlank {
                    products.firstOrNull { it.sku == item.sku }?.sizeVariant.orEmpty()
                }
                if (sizeVal.isNotBlank()) {
                    val sizeLabel = if (sizeVal.startsWith("size", ignoreCase = true)) sizeVal else "Size: $sizeVal"
                    variantDetails += sizeLabel
                } else if (item.requiresMeasuredQuantity() && item.measureQuantity > 0) {
                    variantDetails += "Size: ${formatQuantity(item.measureQuantity)} ${unitShort(item.priceUnit())}"
                }
                val catText = com.shop.salesapp.ui.theme.englishCategory(item.category)
                if (catText.isNotBlank()) {
                    variantDetails += "Category: $catText"
                }
                if (item.sku.isNotBlank()) {
                    variantDetails += "SKU: ${item.sku}"
                }
                val variantSubtext = variantDetails.joinToString("  ·  ")

                val rowHeight = if (variantSubtext.isNotBlank()) (24f + nameLines.size * 11f) else (18f + nameLines.size * 11f)
                if (y + rowHeight > PAGE_HEIGHT - 68f) {
                    finishPage()
                    startPage()
                }

                val c = canvas!!
                val topY = y + 4f

                // Row Number
                drawText(c, (itemIndex + 1).toString(), LEFT + 8f, topY + 10f, 8.5f, muted)

                // Product Description & Variant
                var nameY = topY + 10f
                nameLines.forEach { lineText ->
                    drawText(c, lineText, LEFT + 28f, nameY, 8.5f, navy, bold = true)
                    nameY += 11.5f
                }
                if (variantSubtext.isNotBlank()) {
                    drawText(c, variantSubtext, LEFT + 28f, nameY + 1f, 7.5f, muted)
                }

                // Quantity
                val quantityLabel = "${formatQuantity(item.quantity)} ${unitShort(item.quantityUnit())}"
                drawText(c, quantityLabel, 280f, topY + 10f, 8.5f, muted, align = Paint.Align.RIGHT)

                // Rates & Amounts
                drawText(c, money(item.unitPrice), 350f, topY + 10f, 8.5f, muted, align = Paint.Align.RIGHT)
                drawText(c, if (item.discount > 0) money(item.discount) else "0.00", 415f, topY + 10f, 8.5f, muted, align = Paint.Align.RIGHT)

                val taxableVal = (item.lineTotal).coerceAtLeast(0)
                drawText(c, money(taxableVal), 480f, topY + 10f, 8.5f, muted, align = Paint.Align.RIGHT)
                drawText(c, money(item.lineTotal), RIGHT - 6f, topY + 10f, 8.5f, navy, bold = true, align = Paint.Align.RIGHT)

                y += rowHeight
                drawRule(c, y - 2f)
            }

            // Summary Block Height Check
            val needsDiscountRow = bill.discount > 0 || bill.items.any { it.discount > 0 }
            val needsExtraRow = bill.miscellaneousExtra > 0
            val summaryHeight = 234f + (if (needsDiscountRow) 18f else 0f) + (if (needsExtraRow) 18f else 0f)
            if (y + summaryHeight > PAGE_HEIGHT - 50f) {
                finishPage()
                startPage()
            }

            // Table Summary Bar (TOTAL QTY & TOTAL PRICE)
            val summaryBarRect = RectF(LEFT, y, RIGHT, y + 22f)
            canvas!!.drawRect(summaryBarRect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = paleBlue })
            canvas!!.drawRect(summaryBarRect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = line; style = Paint.Style.STROKE; strokeWidth = 0.8f })

            drawText(canvas!!, "TOTAL QTY: ${formatQuantity(totalQuantityCount)}", LEFT + 10f, y + 15f, 9f, navy, bold = true)
            drawText(canvas!!, "TOTAL PRICE: ${money(bill.total)}", RIGHT - 10f, y + 15f, 9f, navy, bold = true, align = Paint.Align.RIGHT)
            drawText(canvas!!, "All values are in INR (₹)", 290f, y + 15f, 8f, muted, align = Paint.Align.CENTER)

            y += 32f

            // Subtotal / Discounts / Balance Box
            val subtotal = bill.subtotal.takeIf { it > 0 } ?: bill.items.sumOf { it.lineTotal + it.discount }
            val discount = bill.discount.takeIf { it > 0 } ?: bill.items.sumOf { it.discount }

            if (needsDiscountRow || needsExtraRow) {
                summaryRow(canvas!!, "Gross Subtotal", money(subtotal), y); y += 18f
                if (needsDiscountRow) {
                    summaryRow(canvas!!, "Discount", "− ${money(discount)}", y, orange); y += 18f
                }
                if (needsExtraRow) {
                    summaryRow(canvas!!, "Miscellaneous Extra", "+ ${money(bill.miscellaneousExtra)}", y, navy); y += 18f
                }
            }

            drawRule(canvas!!, y)
            y += 20f
            summaryRow(canvas!!, if (gift) "TOTAL AMOUNT PAYABLE" else "FINAL AMOUNT", money(bill.total), y, navy, bold = true, size = 13f)
            y += 22f

            if (!gift) {
                summaryRow(canvas!!, "Amount Received", money(bill.paid), y); y += 18f
                summaryRow(canvas!!, "Balance Due", money(bill.due), y, if (bill.due > 0) orange else green, bold = true)
            }

            y += 28f

            // Bottom Declaration & Authorized Signature Block
            val footerTop = y
            drawText(canvas!!, "Declaration & Terms", LEFT, footerTop, 8.5f, navy, bold = true)
            drawText(canvas!!, if (gift) "With compliments from Avani Suto." else "Thank you for shopping with Avani Suto.", LEFT, footerTop + 14f, 8.5f, muted)
            if (!gift) drawText(canvas!!, "Goods once sold are subject to the shop's exchange policy. E. & O.E.", LEFT, footerTop + 26f, 7.5f, muted)

            // Authorized Signature
            drawText(canvas!!, "For AVANI SUTO", RIGHT, footerTop, 8.5f, navy, bold = true, align = Paint.Align.RIGHT)
            drawText(canvas!!, "Authorized Signature", RIGHT, footerTop + 32f, 8f, muted, align = Paint.Align.RIGHT)

            drawInvoiceQr(canvas!!, bill.number, footerTop + 35f)

            finishPage()
            document.writeTo(output)
            return output.toByteArray()
        } finally {
            document.close()
        }
    }

    private fun drawInvoiceQr(canvas: Canvas, number: String, top: Float) {
        // The writer's default four-module white margin is part of the printed code.
        val matrix = QRCodeWriter().encode(InvoiceQr.encode(number), BarcodeFormat.QR_CODE, 1, 1)
        val size = 72f
        val module = size / matrix.width
        canvas.drawRect(LEFT, top, LEFT + size, top + size, Paint().apply { color = paper })
        val ink = Paint().apply { color = android.graphics.Color.BLACK }
        for (row in 0 until matrix.height) {
            for (column in 0 until matrix.width) {
                if (matrix[column, row]) {
                    canvas.drawRect(
                        LEFT + column * module, top + row * module,
                        LEFT + (column + 1) * module, top + (row + 1) * module, ink
                    )
                }
            }
        }
        drawText(canvas, "Scan to find bill", LEFT + size / 2, top + size + 8f, 8f, muted, align = Paint.Align.CENTER)
    }

    private fun drawTableHeader(canvas: Canvas, y: Float) {
        val rect = RectF(LEFT, y - 14f, RIGHT, y + 10f)
        canvas.drawRoundRect(rect, 4f, 4f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = navy })
        drawText(canvas, "#", LEFT + 8f, y + 2f, 8f, paper, bold = true)
        drawText(canvas, "PRODUCT DESCRIPTION", LEFT + 28f, y + 2f, 8f, paper, bold = true)
        drawText(canvas, "QTY", 280f, y + 2f, 8f, paper, bold = true, align = Paint.Align.RIGHT)
        drawText(canvas, "GROSS RATE", 350f, y + 2f, 8f, paper, bold = true, align = Paint.Align.RIGHT)
        drawText(canvas, "DISCOUNT", 415f, y + 2f, 8f, paper, bold = true, align = Paint.Align.RIGHT)
        drawText(canvas, "TAXABLE VAL", 480f, y + 2f, 8f, paper, bold = true, align = Paint.Align.RIGHT)
        drawText(canvas, "TOTAL", RIGHT - 6f, y + 2f, 8f, paper, bold = true, align = Paint.Align.RIGHT)
    }

    private fun summaryRow(canvas: Canvas, label: String, value: String, y: Float, color: Int = muted, bold: Boolean = false, size: Float = 9.5f) {
        drawText(canvas, label, 350f, y, size, color, bold)
        drawText(canvas, value, RIGHT, y, size, color, bold, Paint.Align.RIGHT)
    }

    private fun drawRule(canvas: Canvas, y: Float) {
        canvas.drawLine(LEFT, y, RIGHT, y, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = line; strokeWidth = 0.8f })
    }

    private fun drawText(canvas: Canvas, value: String, x: Float, baseline: Float, size: Float, color: Int, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            textAlign = align
            typeface = if (bold) Typeface.create("sans-serif", Typeface.BOLD) else Typeface.create("sans-serif", Typeface.NORMAL)
        }
        canvas.drawText(value, x, baseline, paint)
    }

    private fun wrap(value: String, limit: Int): List<String> {
        val result = mutableListOf<String>()
        var current = ""
        value.split(Regex("\\s+")).filter(String::isNotBlank).forEach { word ->
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (candidate.length > limit && current.isNotEmpty()) { result += current; current = word } else current = candidate
        }
        if (current.isNotEmpty()) result += current
        return result.ifEmpty { listOf(value) }
    }

    private fun money(value: Int): String = "₹" + NumberFormat.getNumberInstance(Locale("en", "IN")).format(value)
    private fun formatQuantity(value: Double): String = if (value % 1.0 == 0.0) value.toInt().toString() else String.format(Locale.ROOT, "%.2f", value).trimEnd('0').trimEnd('.')
}
