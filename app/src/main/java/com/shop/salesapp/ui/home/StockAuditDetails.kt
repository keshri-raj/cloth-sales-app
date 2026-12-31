package com.shop.salesapp.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shop.salesapp.data.remote.StockAudit
import com.shop.salesapp.data.remote.StockAuditItem
import com.shop.salesapp.ui.model.unitShort
import com.shop.salesapp.ui.theme.Ink
import com.shop.salesapp.ui.theme.Muted
import com.shop.salesapp.ui.theme.tr
import java.text.NumberFormat
import java.util.Locale

@Composable
internal fun StockAuditDetails(
    stock: StockAudit?,
    auditDate: String?,
    onClose: () -> Unit,
    sharing: Boolean,
    shareError: String?,
    onShare: () -> Unit
) {
    val rows = stock?.items
    AlertDialog(
        onDismissRequest = onClose,
        modifier = Modifier.fillMaxWidth(0.94f),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        containerColor = Color.White,
        title = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("Stock audit", "स्टॉक का मूल्य"), Modifier.weight(1f), color = Ink,
                    fontSize = 23.sp, fontWeight = FontWeight.Bold)
                if (!auditDate.isNullOrBlank()) {
                    Column(Modifier.background(Color(0xFFEEF3F7), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Text(tr("Audit date", "ऑडिट की तारीख"), color = Muted, fontSize = 10.sp)
                        Text(auditDate, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (rows.isNullOrEmpty()) {
                    Text(
                        if (rows == null) tr("Stock breakdown is unavailable.", "स्टॉक का विवरण उपलब्ध नहीं है।")
                        else tr("No stock to show.", "दिखाने के लिए स्टॉक नहीं है।")
                    )
                } else {
                    Column(Modifier.fillMaxWidth().border(1.dp, Color(0xFFD8E1E2), RoundedCornerShape(8.dp)).padding(10.dp)) {
                        Text(tr("Inventory for", "इन्वेंट्री"), color = Muted, fontSize = 10.sp)
                        Text(tr("Avani Suto Clothing & Textiles", "अवनी सूतो क्लोदिंग एंड टेक्सटाइल्स"),
                            color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(Modifier.fillMaxWidth().background(Ink, RoundedCornerShape(5.dp))
                        .padding(horizontal = 7.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(tr("Cloth / SKU", "कपड़ा / SKU"), Modifier.weight(1.35f), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(tr("Qty left", "शेष मात्रा"), Modifier.weight(0.8f), color = Color.White, textAlign = TextAlign.End,
                            fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(tr("Value at cost", "खरीद मूल्य"), Modifier.weight(1f), color = Color.White, textAlign = TextAlign.End,
                            fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    LazyColumn(Modifier.heightIn(max = 340.dp)) {
                        items(rows, key = { it.sku }) { item ->
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 7.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(Modifier.weight(1.35f)) {
                                    Text(item.name.ifBlank { item.sku }, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    if (item.name.isNotBlank()) Text(item.sku, color = Muted, fontSize = 11.sp)
                                }
                                Text(stockAuditQuantity(item), Modifier.weight(0.8f), textAlign = TextAlign.End, fontSize = 12.sp)
                                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                    Text(dashboardMoney(item.costValue), textAlign = TextAlign.End, fontSize = 12.sp)
                                    if (item.estimated) Text(tr("Estimated", "अनुमानित"), color = Muted, fontSize = 11.sp)
                                    if (item.costValue == null) Text(tr("Unvalued", "मूल्य अनुपलब्ध"), color = Muted, fontSize = 11.sp)
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                    Row(Modifier.fillMaxWidth().background(Color(0xFFEEF3F7), RoundedCornerShape(5.dp))
                        .padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val skuCount = stock?.inStockSkus ?: rows.size
                        Text(tr("${skuCount} SKUs in stock", "स्टॉक में ${skuCount} SKU"),
                            Modifier.weight(1f), color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text(tr("Total at cost · ${stockAuditAmount(stock)}", "कुल खरीद मूल्य · ${stockAuditAmount(stock)}"),
                            color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
                    }
                }
                shareError?.let { Text(it, color = androidx.compose.material3.MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            if (!rows.isNullOrEmpty()) {
                TextButton(onClick = onShare, enabled = !sharing) {
                    Text(if (sharing) tr("Preparing PDF…", "PDF तैयार हो रही है…") else tr("Share PDF", "PDF शेयर करें"))
                }
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(tr("Close", "बंद करें")) } }
    )
}

internal fun stockAuditQuantity(item: StockAuditItem): String =
    item.quantity?.let {
        val quantity = NumberFormat.getNumberInstance(Locale.forLanguageTag("en-IN")).format(it)
        "$quantity ${unitShort(item.unit)}"
    } ?: "—"
