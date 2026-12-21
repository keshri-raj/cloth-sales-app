package com.shop.salesapp.ui.product

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shop.salesapp.data.remote.Product
import com.shop.salesapp.data.remote.ProductHistoryEvent
import com.shop.salesapp.data.remote.ShopInvoice
import com.shop.salesapp.ui.model.formatQuantity
import com.shop.salesapp.ui.model.quantityUnit
import com.shop.salesapp.ui.model.priceUnit
import com.shop.salesapp.ui.model.requiresMeasuredQuantity
import com.shop.salesapp.ui.model.unitShort
import com.shop.salesapp.ui.theme.Ink
import com.shop.salesapp.ui.theme.Muted
import com.shop.salesapp.ui.theme.tr
import kotlinx.coroutines.CancellationException
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun ProductHistoryPage(
    product: Product,
    loadHistory: suspend (String) -> List<ProductHistoryEvent>,
    loadBill: suspend (String) -> ShopInvoice
) {
    var events by remember(product.sku) { mutableStateOf<List<ProductHistoryEvent>>(emptyList()) }
    var loading by remember(product.sku) { mutableStateOf(true) }
    var error by remember(product.sku) { mutableStateOf<String?>(null) }
    var refresh by remember(product.sku) { mutableIntStateOf(0) }
    var filter by remember(product.sku) { mutableStateOf("all") }
    var days by remember(product.sku) { mutableIntStateOf(0) }
    var dateMenu by remember { mutableStateOf(false) }
    var selectedBill by remember(product.sku) { mutableStateOf<String?>(null) }
    LaunchedEffect(product.sku, refresh) {
        loading = true
        error = null
        try {
            events = loadHistory(product.sku)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: Exception) {
            error = failure.message ?: "Could not load history."
        } finally {
            loading = false
        }
    }
    val cutoff = if (days > 0) LocalDate.now(ZoneId.of("Asia/Kolkata")).minusDays(days.toLong() - 1).toString() else ""
    val visible = events.filter {
        (filter == "all" || (filter == "sale" && it.type == "sale") || (filter == "gift" && it.type == "gift") ||
            (filter == "restock" && it.type in setOf("restock", "opening")) || (filter == "price" && it.type == "price")) &&
            (cutoff.isEmpty() || (it.date.isNotEmpty() && it.date >= cutoff))
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 4.dp)) {
        Text(tr("Stock history", "स्टॉक का इतिहास"), color = Ink, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Text("${product.name} · ${formatQuantity(product.stock)} ${unitShort(product.quantityUnit())}",
            color = Muted, fontSize = 15.sp)
        Row(Modifier.fillMaxWidth().padding(top = 10.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("all" to tr("All", "सभी"), "sale" to tr("Sales", "बिक्री"), "gift" to tr("Gifts", "उपहार"),
                "restock" to tr("Restock", "री-स्टॉक"), "price" to tr("Price changes", "कीमत बदलाव")).forEach { (value, label) ->
                FilterChip(selected = filter == value, onClick = { filter = value }, label = { Text(label) })
            }
        }
        Box {
            TextButton(onClick = { dateMenu = true }) {
                Text(when (days) {
                    7 -> tr("Last 7 days", "पिछले 7 दिन")
                    30 -> tr("Last 30 days", "पिछले 30 दिन")
                    else -> tr("All dates", "सभी तारीखें")
                } + " ▾", color = Ink)
            }
            DropdownMenu(expanded = dateMenu, onDismissRequest = { dateMenu = false }) {
                listOf(0 to tr("All dates", "सभी तारीखें"), 7 to tr("Last 7 days", "पिछले 7 दिन"),
                    30 to tr("Last 30 days", "पिछले 30 दिन")).forEach { (value, label) ->
                    DropdownMenuItem(text = { Text(label) }, onClick = { days = value; dateMenu = false })
                }
            }
        }
        when {
            loading -> Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            error != null -> Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                OutlinedButton(onClick = { refresh++ }) { Text(tr("Retry", "फिर कोशिश करें")) }
            }
            visible.isEmpty() -> Text(tr("No matching stock history.", "कोई मिलती हुई स्टॉक जानकारी नहीं मिली।"),
                Modifier.padding(12.dp), color = Muted)
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                items(visible, key = { it.id }) { event ->
                    val sale = event.type in setOf("sale", "gift")
                    val label = when (event.type) {
                        "sale" -> tr("Sold", "बिका")
                        "gift" -> tr("Gift", "उपहार")
                        "restock" -> tr("Restocked", "री-स्टॉक")
                        "opening" -> tr("Opening stock", "शुरुआती स्टॉक")
                        "price" -> tr("Price changed", "कीमत बदली")
                        "return" -> tr("Returned", "वापस")
                        else -> tr("Stock adjustment", "स्टॉक समायोजन")
                    }
                    val click = sale && event.invoiceNumber.isNotBlank()
                    Surface(
                        modifier = Modifier.fillMaxWidth().then(if (click) Modifier.clickable { selectedBill = event.invoiceNumber } else Modifier),
                        shape = RoundedCornerShape(14.dp), color = Color.White,
                        border = BorderStroke(1.dp, Color(0xFFD7DFE6))
                    ) {
                        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Surface(shape = RoundedCornerShape(20.dp), color = if (sale) Color(0xFFF9E7D6) else Color(0xFFE0F0E5)) {
                                Text(if (event.type == "price") "₹" else if (sale || event.quantity < 0) "−" else "+", Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    color = if (sale) Color(0xFF91440E) else Color(0xFF226344), fontWeight = FontWeight.Bold)
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(label, color = Ink, fontWeight = FontWeight.Bold)
                                    if (event.type != "price") Text("${if (event.quantity < 0) "−" else "+"}${formatQuantity(kotlin.math.abs(event.quantity))} ${unitShort(product.quantityUnit())}",
                                        color = Ink, fontWeight = FontWeight.Bold)
                                }
                                if (sale) {
                                    Text(event.customer.ifBlank { tr("Customer unavailable", "ग्राहक उपलब्ध नहीं") },
                                        color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                                    if (event.invoiceNumber.isNotBlank()) Text(
                                        tr("View bill · ${event.invoiceNumber}", "बिल देखें · ${event.invoiceNumber}"),
                                        color = Color(0xFF275F91), fontSize = 13.sp)
                                } else if (event.reason.isNotBlank()) Text(event.reason, color = Muted, fontSize = 14.sp)
                                if (event.type == "price" && event.customer.isNotBlank()) Text(event.customer, color = Muted, fontSize = 13.sp)
                                Text((if (event.type == "price") event.reference.ifBlank { event.date } else event.date).ifBlank { tr("Date unavailable", "तारीख उपलब्ध नहीं") }, color = Muted, fontSize = 13.sp)
                                if (event.type != "price") event.dayEndStock?.let {
                                    Text(tr("Stock at day end: ${formatQuantity(it)}", "दिन के अंत में स्टॉक: ${formatQuantity(it)}"),
                                        color = Muted, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    selectedBill?.let { number ->
        var bill by remember(number) { mutableStateOf<ShopInvoice?>(null) }
        var billError by remember(number) { mutableStateOf<String?>(null) }
        LaunchedEffect(number) {
            try {
                bill = loadBill(number)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                billError = failure.message ?: "Could not load bill."
            }
        }
        AlertDialog(
            onDismissRequest = { selectedBill = null },
            title = { Text(tr("Bill details", "बिल की जानकारी"), color = Ink, fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.fillMaxWidth().heightIn(max = 450.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val current = bill
                    if (current != null) {
                        Text(current.customerName, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text("${current.number} · ${current.date}", color = Muted)
                        Text("${tr("Payment", "भुगतान")}: ${current.paymentMode}", color = Muted)
                        HorizontalDivider()
                        current.items.filterNot { it.voided }.forEach { line ->
                            Text(line.name, color = Ink, fontWeight = FontWeight.SemiBold)
                            val quantity = "${formatQuantity(line.quantity)} ${unitShort(line.quantityUnit())}"
                            val measure = if (line.requiresMeasuredQuantity())
                                " · ${formatQuantity(line.measureQuantity)} ${unitShort(line.priceUnit())}" else ""
                            Text("$quantity$measure · ₹${line.unitPrice}/${unitShort(line.priceUnit())} · ₹${line.lineTotal}", color = Muted)
                        }
                        HorizontalDivider()
                        Text("${tr("Bill total", "कुल बिल")}: ₹${current.total}", color = Ink, fontWeight = FontWeight.Bold)
                        Text("${tr("Paid", "मिला")}: ₹${current.paid} · ${tr("Due", "बाकी")}: ₹${current.due}", color = Muted)
                    } else if (billError != null) Text(billError.orEmpty(), color = MaterialTheme.colorScheme.error)
                    else CircularProgressIndicator()
                }
            },
            confirmButton = { TextButton(onClick = { selectedBill = null }) { Text(tr("Close", "बंद करें")) } }
        )
    }
}
