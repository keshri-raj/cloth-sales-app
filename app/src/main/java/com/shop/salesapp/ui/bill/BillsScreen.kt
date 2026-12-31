package com.shop.salesapp.ui.bill

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.automirrored.rounded.AssignmentReturn
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.shop.salesapp.qr.InvoiceQr
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.shop.salesapp.data.local.CustomerCache
import com.shop.salesapp.data.remote.DeletionRequest
import com.shop.salesapp.data.remote.ShopInvoice
import com.shop.salesapp.data.remote.PartialReturnRequest
import com.shop.salesapp.data.remote.InvoiceLine
import com.shop.salesapp.ui.common.AdminDeletionRequestsSection
import com.shop.salesapp.ui.common.DetailLine
import com.shop.salesapp.ui.common.ScreenHeader
import com.shop.salesapp.ui.model.formatQuantity
import com.shop.salesapp.ui.model.stepReturnPieces
import com.shop.salesapp.ui.model.quantityUnit
import com.shop.salesapp.ui.model.priceUnit
import com.shop.salesapp.ui.model.requiresMeasuredQuantity
import com.shop.salesapp.ui.model.unitShort
import com.shop.salesapp.ui.model.isWithinBillCancellationWindow
import com.shop.salesapp.ui.theme.Ink
import com.shop.salesapp.ui.theme.ClothActionBlue
import com.shop.salesapp.ui.theme.Muted
import com.shop.salesapp.ui.theme.SoftBlue
import com.shop.salesapp.ui.theme.Teal
import com.shop.salesapp.ui.theme.tr
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

@Composable
fun WhatsAppShareIconButton(onClick: () -> Unit, enabled: Boolean, sharing: Boolean) {
    IconButton(onClick = onClick, enabled = enabled) {
        WhatsAppShareIcon(sharing)
    }
}

@Composable
fun WhatsAppShareIcon(sharing: Boolean, contentDescription: String = tr("Share on WhatsApp", "WhatsApp पर साझा करें")) {
    val context = LocalContext.current
    val icon = remember(context) {
        runCatching { context.packageManager.getApplicationIcon("com.whatsapp").toBitmap().asImageBitmap() }.getOrNull()
    }
    when {
        sharing -> CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.dp)
        icon != null -> Image(icon, contentDescription = contentDescription, modifier = Modifier.size(26.dp))
        else -> Icon(Icons.Rounded.Share, contentDescription = contentDescription, tint = Color(0xFF25D366), modifier = Modifier.size(26.dp))
    }
}

@Composable
fun BillsScreen(
    padding: PaddingValues,
    phone: String,
    bills: List<ShopInvoice>,
    loading: Boolean,
    isAdministrator: Boolean,
    requests: List<DeletionRequest>,
    onRequestDeletion: (ShopInvoice) -> Unit,
    onEditBill: (ShopInvoice) -> Unit,
    onReviewRequest: (DeletionRequest, Boolean) -> Unit,
    onPhone: (String) -> Unit,
    onBack: () -> Unit,
    onSync: () -> Unit,
    onScanInvoice: ((String) -> Unit) -> Unit,
    onLookupInvoice: (String, (ShopInvoice) -> Unit) -> Unit,
    onInvalidInvoiceQr: () -> Unit,
    onOpenPdf: (ShopInvoice) -> Unit,
    onShareBill: (ShopInvoice) -> Unit,
    sharingBillNumber: String?,
    onPartialReturn: (PartialReturnRequest, (String?) -> Unit) -> Unit,
    returnsMode: Boolean = false
) {
    val latestBills by rememberUpdatedState(bills)
    val searchText = phone.trim()
    val searchDigits = CustomerCache.normalizePhone(searchText)
    var typeFilter by remember { mutableStateOf("Bills") }
    var statusFilter by remember(returnsMode) { mutableStateOf(if (returnsMode) "Eligible bills" else "All") }
    var selectedBillDetails by remember { mutableStateOf<ShopInvoice?>(null) }
    var billToEdit by remember { mutableStateOf<ShopInvoice?>(null) }
    var returnTarget by remember { mutableStateOf<Pair<ShopInvoice, InvoiceLine>?>(null) }
    var returnQuantity by remember { mutableStateOf("") }
    var returnMeasureQuantity by remember { mutableStateOf("") }
    var refundMethod by remember { mutableStateOf("Cash") }
    var returnReason by remember { mutableStateOf("") }
    var returnError by remember { mutableStateOf<String?>(null) }
    var submittingReturn by remember { mutableStateOf(false) }
    val searchedBills = if (searchText.isBlank()) bills else bills.filter {
        it.number.contains(searchText, ignoreCase = true) ||
            it.customerName.contains(searchText, ignoreCase = true) ||
            (searchDigits.isNotBlank() && CustomerCache.normalizePhone(it.phone).contains(searchDigits))
    }
    val typeFilteredBills = when {
        returnsMode && statusFilter == "History" -> searchedBills.filter { it.hasRecordedReturn() }
        returnsMode -> searchedBills.filter { !it.number.startsWith("ORD") && !it.isVoided && it.items.any { line -> !line.voided && it.paymentMode != "Gift" && line.lineId > 0 && line.quantity - line.returnedQuantity > 0.0001 } }
        typeFilter == "Orders" -> searchedBills.filter { it.number.startsWith("ORD") }
        else -> searchedBills.filter { !it.number.startsWith("ORD") }
    }
    val visibleBills = if (returnsMode) typeFilteredBills else when (statusFilter) {
        "Paid" -> typeFilteredBills.filter { !it.isVoided && it.due <= 0 && it.paymentMode != "Gift" }
        "Gift" -> typeFilteredBills.filter { !it.isVoided && it.paymentMode == "Gift" }
        "Due" -> typeFilteredBills.filter { !it.isVoided && it.due > 0 }
        "Cancelled" -> typeFilteredBills.filter { it.isVoided }
        else -> typeFilteredBills
    }
    Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(14.dp))
        ScreenHeader(if (returnsMode) tr("Returns", "रिटर्न") else tr("Bills & Orders", "बिल और ऑर्डर"), onBack, onSync, loading, true)
        OutlinedTextField(
            value = phone,
            onValueChange = onPhone,
            modifier = Modifier.fillMaxWidth(),
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = Muted) },
            trailingIcon = {
                IconButton(onClick = {
                    onScanInvoice { value ->
                        val number = InvoiceQr.decode(value)
                        if (number == null) {
                            onInvalidInvoiceQr()
                        } else {
                            val match = latestBills.firstOrNull { it.number == number }
                            if (match != null) selectedBillDetails = match
                            else onLookupInvoice(number) { selectedBillDetails = it }
                        }
                    }
                }) {
                    Icon(Icons.Rounded.QrCodeScanner, contentDescription = tr("Scan invoice QR", "बिल का QR स्कैन करें"), tint = Ink)
                }
            },
            placeholder = { Text(tr("Search name, phone, bill or order no.", "नाम, फ़ोन, बिल या ऑर्डर नंबर खोजें")) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            shape = RoundedCornerShape(16.dp),
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 17.sp)
        )
        if (returnsMode) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().height(44.dp).background(Color(0xFFE8EDF2), RoundedCornerShape(12.dp)).padding(3.dp)) {
                listOf("Eligible bills" to tr("Start return", "रिटर्न शुरू करें"), "History" to tr("Return history", "रिटर्न इतिहास")).forEach { (key, label) ->
                    val selected = statusFilter == key
                    Surface(
                        modifier = Modifier.weight(1f).fillMaxHeight().clickable { statusFilter = key },
                        shape = RoundedCornerShape(10.dp), color = if (selected) Color.White else Color.Transparent
                    ) {
                        Box(contentAlignment = Alignment.Center) { Text(label, color = if (selected) Ink else Muted, fontSize = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) }
                    }
                }
            }
            Text(
                if (statusFilter == "History") tr("Recorded returns are grouped by original bill. Open a bill to see returned items.", "दर्ज रिटर्न मूल बिल के अनुसार हैं। लौटाए गए सामान देखने के लिए बिल खोलें।")
                else tr("Choose the original bill, then select the item you want to return.", "मूल बिल चुनें, फिर वह सामान चुनें जिसे लौटाना है।"),
                modifier = Modifier.padding(top = 8.dp), color = Muted, fontSize = 13.sp
            )
        }
        Spacer(Modifier.height(12.dp))
        if (!returnsMode) Surface(
            modifier = Modifier.fillMaxWidth().height(44.dp),
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFFE2E7ED)
        ) {
            Row(Modifier.padding(3.dp)) {
                listOf(
                    "Bills" to tr("Bills", "बिल"),
                    "Orders" to tr("Orders", "ऑर्डर")
                ).forEach { (key, label) ->
                    val selected = typeFilter == key
                    Surface(
                        modifier = Modifier.weight(1f).fillMaxHeight().clickable { typeFilter = key },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) Color(0xFF1862B5) else Color.Transparent
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                label,
                                color = if (selected) Color.White else Color(0xFF475569),
                                fontSize = 14.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        if (!returnsMode) Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("All", "Paid", "Due", "Gift", "Cancelled").forEach { filter ->
                val selected = statusFilter == filter
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clickable { statusFilter = filter },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) Color.Black else Color.Transparent,
                    border = if (selected) null else BorderStroke(1.dp, Color(0xFFD0D5DD))
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tr(filter, when (filter) { "Paid" -> "चुका हुआ"; "Due" -> "बाकी"; "Cancelled" -> "रद्द"; "Gift" -> "उपहार"; else -> "सभी" }),
                            color = if (selected) Color.White else Ink,
                            fontSize = 11.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
            Text(if (returnsMode && statusFilter == "History") tr("Recent returns", "हाल के रिटर्न") else if (returnsMode) tr("Bills eligible for return", "रिटर्न योग्य बिल") else tr("Recent bills & orders", "हाल के बिल और ऑर्डर"), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Ink)
            }
            Surface(shape = RoundedCornerShape(50), color = Color(0xFFE5F3E7)) {
                Text(
                    tr("Total: ${visibleBills.size}", "कुल: ${visibleBills.size}"),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    color = Color(0xFF176B3A),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 18.dp)) {
            if (!returnsMode && isAdministrator) item { AdminDeletionRequestsSection("BILL", requests, onReviewRequest) }
            itemsIndexed(visibleBills, key = { index, bill -> "bill:$index:${bill.number}" }) { _, bill ->
                val gift = bill.paymentMode == "Gift"
                val paid = bill.due <= 0 && !bill.isVoided && !gift
                val statusColor = when { bill.isVoided -> Color(0xFFB3261E); gift -> Color(0xFF0B6B63); paid -> Color(0xFF188038); else -> Color(0xFFB05A00) }
                val statusBackground = when { bill.isVoided -> Color(0xFFFFE7E5); gift -> Color(0xFFE0F2E3); paid -> Color(0xFFE0F2E3); else -> Color(0xFFFFF0D9) }
                Card(
                    onClick = { selectedBillDetails = bill },
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = if (bill.isVoided) Color(0xFFFFF1F0) else Color.White),
                    border = BorderStroke(1.dp, if (bill.isVoided) Color(0xFFD96C65) else Color(0xFFE3E7E8))
                ) {
                    if (returnsMode) {
                        ReturnBillSummary(bill)
                    } else Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        Box(Modifier.fillMaxHeight().width(6.dp).background(statusColor))
                        Column(Modifier.weight(1f).padding(start = 12.dp, end = 10.dp, top = 12.dp, bottom = 6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f).padding(end = 6.dp)) {
                                    Text(bill.customerName.ifBlank { tr("Customer", "ग्राहक") }, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 1)
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                                        Icon(Icons.Rounded.CalendarToday, contentDescription = null, tint = Muted, modifier = Modifier.size(17.dp))
                                        Text(bill.date, modifier = Modifier.padding(start = 6.dp), fontSize = 14.sp, color = Muted, maxLines = 1)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 3.dp)) {
                                        Icon(Icons.Rounded.Description, contentDescription = null, tint = Muted, modifier = Modifier.size(17.dp))
                                        Text(bill.number, modifier = Modifier.padding(start = 6.dp), fontSize = 13.sp, color = Muted, maxLines = 1)
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Surface(shape = RoundedCornerShape(50), color = statusBackground) {
                                        Row(Modifier.padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                            if (paid) Icon(Icons.Rounded.CheckCircle, null, tint = statusColor, modifier = Modifier.size(16.dp))
                                            Text(
                                                when { bill.isVoided -> tr("CANCELLED", "रद्द"); gift -> tr("GIFT", "उपहार"); paid -> tr("PAID", "चुका"); else -> tr("DUE", "बाकी") },
                                                modifier = Modifier.padding(start = if (paid) 4.dp else 0.dp),
                                                color = statusColor,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    Text("₹${bill.total}", modifier = Modifier.padding(top = 5.dp), fontSize = 21.sp, fontWeight = FontWeight.Bold, color = statusColor)
                                    if (bill.isVoided) Text(tr("Wrong entry", "गलत प्रविष्टि"), fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = statusColor)
                                    else if (gift) Text(tr("₹0 payable", "₹0 देय"), fontSize = 11.sp, color = statusColor)
                                    else if (!paid) Text(tr("₹${bill.due} due", "₹${bill.due} बाकी"), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = statusColor)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Divider(color = Color(0xFFE5E8E9))
                            Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { billToEdit = bill }, enabled = !bill.isVoided && !gift && isWithinBillCancellationWindow(bill.date), modifier = Modifier.weight(0.45f)) {
                                    Icon(Icons.Rounded.Edit, contentDescription = tr("Edit bill", "बिल संपादित करें"), tint = if (bill.isVoided) Muted else Ink, modifier = Modifier.size(26.dp))
                                }
                                IconButton(onClick = { onOpenPdf(bill) }, enabled = !bill.isVoided, modifier = Modifier.weight(0.45f)) {
                                    Icon(
                                        Icons.Rounded.PictureAsPdf,
                                        contentDescription = tr("View PDF", "PDF देखें"),
                                        tint = if (bill.isVoided) Muted else Ink,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onShareBill(bill) },
                                    enabled = sharingBillNumber == null && !bill.isVoided,
                                    modifier = Modifier.weight(0.45f)
                                ) {
                                    if (sharingBillNumber == bill.number) CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 2.dp, color = Color(0xFF176B3A))
                                    else WhatsAppShareIcon(sharing = false)
                                }
                                IconButton(
                                    onClick = { onRequestDeletion(bill) },
                                    enabled = !bill.isVoided && isWithinBillCancellationWindow(bill.date),
                                    modifier = Modifier.weight(0.45f)
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = tr("Request bill deletion", "बिल हटाने का अनुरोध"), tint = if (bill.isVoided) Muted else Color(0xFFB3261E), modifier = Modifier.size(26.dp))
                                }
                            }
                        }
                    }
                }
            }
            if (visibleBills.isEmpty() && !loading) {
                item {
                    Text(
                        if (returnsMode && statusFilter == "History") tr("No returns have been recorded yet.", "अभी कोई रिटर्न दर्ज नहीं हुआ है।")
                        else if (returnsMode) tr("No eligible bills found. Sync bills or check the search.", "कोई योग्य बिल नहीं मिला। बिल सिंक करें या खोज जाँचें।")
                        else if (bills.isEmpty()) tr("No saved bills or orders yet. Tap Sync to load them from Shop.", "अभी कोई बिल या ऑर्डर सहेजा नहीं गया। Shop से लोड करने के लिए ‘सिंक’ दबाएँ।")
                        else tr("No saved bill or order matches your search.", "आपकी खोज से कोई सहेजा हुआ बिल या ऑर्डर नहीं मिला।"),
                        color = Muted, fontSize = 16.sp, modifier = Modifier.padding(8.dp)
                    )
                }
            }
        }
    }
    selectedBillDetails?.let { selectedBill ->
        val bill = bills.firstOrNull { it.number == selectedBill.number } ?: selectedBill
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { selectedBillDetails = null },
            title = { Text(tr("Bill details", "बिल की जानकारी"), color = Ink, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(bill.customerName.ifBlank { tr("Customer", "ग्राहक") }, color = Ink, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    DetailLine(tr("Bill number", "बिल नंबर"), bill.number)
                    DetailLine(tr("Date", "तारीख"), bill.date)
                    DetailLine(tr("Payment", "भुगतान"), bill.paymentMode)
                    if (bill.paymentBreakdown.isNotEmpty()) DetailLine(
                        tr("Payment split", "भुगतान का विवरण"),
                        bill.paymentBreakdown.entries.joinToString(" · ") { "${it.key} ₹${it.value}" }
                    )
                    DetailLine(tr("Paid", "मिला"), "₹${bill.paid}")
                    DetailLine(tr("Due", "बाकी"), "₹${bill.due}")
                    Divider(color = Color(0xFFDDE5E4))
                    Text(tr("Clothes in this bill", "इस बिल के कपड़े"), color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    if (bill.items.isEmpty()) {
                        OutlinedButton(onClick = onSync, enabled = !loading, modifier = Modifier.fillMaxWidth()) {
                            if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            else Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (loading) tr("Syncing bills…", "बिल सिंक हो रहे हैं…") else tr("Sync bills", "बिल सिंक करें"))
                        }
                    } else {
                        bill.items.forEachIndexed { index, line ->
                            Surface(
                                color = if (line.voided) Color(0xFFFFF1F0) else SoftBlue,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (line.voided) Color(0xFFD96C65) else Color(0xFFD5E5EA))
                            ) {
                                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    val remainingQuantity = (line.quantity - line.returnedQuantity).coerceAtLeast(0.0)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("${index + 1}. ${line.name}", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                        if (line.voided) Text(tr("VOIDED", "रद्द"), color = Color(0xFFB3261E), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        else if (!bill.isVoided && !bill.number.startsWith("ORD") && bill.paymentMode != "Gift" && line.lineId > 0 && remainingQuantity > 0.0001) {
                                            val openReturn = {
                                                    returnTarget = bill to line
                                                    returnQuantity = ""
                                                    returnMeasureQuantity = ""
                                                    refundMethod = "Cash"
                                                    returnReason = ""
                                                    returnError = null
                                            }
                                            if (returnsMode) {
                                                OutlinedButton(onClick = openReturn, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)) {
                                                    Icon(Icons.AutoMirrored.Rounded.AssignmentReturn, contentDescription = null, tint = Color(0xFF9B4E22), modifier = Modifier.size(18.dp))
                                                    Spacer(Modifier.width(5.dp))
                                                    Text(tr("Return", "रिटर्न"), color = Color(0xFF9B4E22), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                                }
                                            } else {
                                                IconButton(onClick = openReturn, modifier = Modifier.size(42.dp).background(Color(0xFFFFF1DF), CircleShape)) {
                                                    Icon(Icons.AutoMirrored.Rounded.AssignmentReturn, contentDescription = tr("Return item", "सामान वापस करें"), tint = Color(0xFF9B4E22))
                                                }
                                            }
                                        }
                                    }
                                    Text("${line.sku} · ${com.shop.salesapp.ui.theme.englishCategory(line.category)}", color = Muted, fontSize = 13.sp)
                                    val unit = line.quantityUnit()
                                    val measured = line.requiresMeasuredQuantity()
                                    val priceUnit = line.priceUnit()
                                    val quantityLabel = if (measured) "${formatQuantity(line.quantity)} ${unitShort(unit)} · ${formatQuantity(line.measureQuantity)} ${unitShort(priceUnit)}" else "${formatQuantity(line.quantity)}${if (unit == "PIECE") "" else " ${unitShort(unit)}"}"
                                    val priceLabelUnit = priceUnit
                                    Text("$quantityLabel × ₹${line.unitPrice}${if (priceLabelUnit == "PIECE") "" else "/${unitShort(priceLabelUnit)}"} = ₹${line.lineTotal}", color = Teal, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                    if (line.discount > 0) Text(tr("Discount: ₹${line.discount}", "छूट: ₹${line.discount}"), color = Muted, fontSize = 13.sp)
                                    if (line.returnedQuantity > 0) {
                                        val returnedLabel = if (measured) "${formatQuantity(line.returnedQuantity)} ${unitShort(unit)} · ${formatQuantity(line.returnedMeasureQuantity)} ${unitShort(priceUnit)}" else "${formatQuantity(line.returnedQuantity)}${if (unit == "PIECE") "" else " ${unitShort(unit)}"}"
                                        Text(tr("Returned: $returnedLabel · ₹${line.returnedAmount}", "वापस: $returnedLabel · ₹${line.returnedAmount}"), color = Color(0xFF9B4E22), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                    Divider(color = Color(0xFFDDE5E4))
                    DetailLine(tr("Bill total", "कुल बिल"), "₹${bill.total}")
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedBillDetails = null }) { Text(tr("Close", "बंद करें")) }
            }
        )
    }
    returnTarget?.let { (bill, line) ->
        val unit = line.quantityUnit()
        val measured = line.requiresMeasuredQuantity()
        val priceUnit = line.priceUnit()
        val remainingQuantity = (line.quantity - line.returnedQuantity).coerceAtLeast(0.0)
        val remainingMeasure = (line.measureQuantity - line.returnedMeasureQuantity).coerceAtLeast(0.0)
        val usePieceStepper = unit == "PIECE" && !line.fractionalQuantity
        val selectedPieces = stepReturnPieces(returnQuantity.toIntOrNull() ?: 0, 0, remainingQuantity)
        val fewerPieces = stepReturnPieces(selectedPieces, -1, remainingQuantity)
        val morePieces = stepReturnPieces(selectedPieces, 1, remainingQuantity)
        val qty = if (usePieceStepper) selectedPieces.toDouble() else returnQuantity.toDoubleOrNull() ?: 0.0
        val measure = returnMeasureQuantity.toDoubleOrNull() ?: 0.0
        val amountBasis = if (measured) measure else qty
        val remainingBasis = if (measured) remainingMeasure else remainingQuantity
        val remainingValue = (line.lineTotal - line.returnedAmount).coerceAtLeast(0)
        val estimatedAmount = if (amountBasis > 0 && remainingBasis > 0) {
            (remainingValue * amountBasis / remainingBasis).roundToInt().coerceAtMost(remainingValue)
        } else 0
        val invalidReturnMessage = tr("Enter a valid amount within the returnable quantity and weight.", "वापसी योग्य मात्रा और वजन के भीतर सही मान दर्ज करें।")
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { if (!submittingReturn) returnTarget = null },
            title = { Text(tr("Return quantity", "वापसी की मात्रा"), color = Ink, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(line.name, color = Ink, fontWeight = FontWeight.SemiBold)
                    Text(tr("Sold: ${formatQuantity(line.quantity)} ${unitShort(unit)} · Returnable: ${formatQuantity(remainingQuantity)} ${unitShort(unit)}", "बिका: ${formatQuantity(line.quantity)} ${unitShort(unit)} · वापसी योग्य: ${formatQuantity(remainingQuantity)} ${unitShort(unit)}"), color = Muted, fontSize = 13.sp)
                    if (usePieceStepper) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(tr("Pieces to return", "वापस करने के पीस"), Modifier.weight(1f), color = Ink)
                            Surface(shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFD5DDE9))) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(enabled = !submittingReturn && fewerPieces < selectedPieces, onClick = {
                                        returnQuantity = fewerPieces.toString()
                                        returnError = null
                                    }) {
                                        Icon(Icons.Rounded.Remove, tr("Decrease return quantity", "वापसी की मात्रा घटाएँ"))
                                    }
                                    Box(Modifier.width(36.dp), contentAlignment = Alignment.Center) {
                                        Text(selectedPieces.toString(), color = Ink, fontWeight = FontWeight.Bold)
                                    }
                                    IconButton(enabled = !submittingReturn && morePieces > selectedPieces, onClick = {
                                        returnQuantity = morePieces.toString()
                                        returnError = null
                                    }) {
                                        Icon(Icons.Rounded.Add, tr("Increase return quantity", "वापसी की मात्रा बढ़ाएँ"))
                                    }
                                }
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = returnQuantity,
                            onValueChange = { returnQuantity = it.filter { char -> char.isDigit() || char == '.' } ; returnError = null },
                            modifier = Modifier.fillMaxWidth(), singleLine = true,
                            label = { Text(tr("Quantity to return (${unitShort(unit)})", "वापस की मात्रा (${unitShort(unit)})")) },
                            keyboardOptions = KeyboardOptions(keyboardType = if (line.fractionalQuantity) KeyboardType.Decimal else KeyboardType.Number)
                        )
                    }
                    if (measured) {
                        Text(tr("Original measured amount: ${formatQuantity(line.measureQuantity)} ${unitShort(priceUnit)} · Still returnable: ${formatQuantity(remainingMeasure)} ${unitShort(priceUnit)}", "मूल वजन/लंबाई: ${formatQuantity(line.measureQuantity)} ${unitShort(priceUnit)} · वापसी योग्य: ${formatQuantity(remainingMeasure)} ${unitShort(priceUnit)}"), color = Muted, fontSize = 13.sp)
                        OutlinedTextField(
                            value = returnMeasureQuantity,
                            onValueChange = { returnMeasureQuantity = it.filter { char -> char.isDigit() || char == '.' }; returnError = null },
                            modifier = Modifier.fillMaxWidth(), singleLine = true,
                            label = { Text(tr("Actual returned ${unitShort(priceUnit)}", "वापस किया गया ${unitShort(priceUnit)}")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                    }
                    Text(tr("Estimated amount: ₹$estimatedAmount", "अनुमानित राशि: ₹$estimatedAmount"), color = Teal, fontWeight = FontWeight.Bold)
                    Text(tr("Refund to", "रिफंड का तरीका"), color = Ink, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Cash", "UPI", "Card", "Wallet").forEach { method ->
                            val selected = refundMethod == method
                            Surface(
                                modifier = Modifier.weight(1f).height(38.dp).clickable { refundMethod = method },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) Color(0xFFFFE8DC) else Color.White,
                                border = BorderStroke(1.dp, if (selected) Color(0xFFC45126) else Color(0xFFD5D5DB))
                            ) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(method, color = if (selected) Color(0xFF9B3F1C) else Ink, fontSize = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = returnReason, onValueChange = { returnReason = it }, modifier = Modifier.fillMaxWidth(),
                        singleLine = true, label = { Text(tr("Reason (optional)", "कारण (ज़रूरी नहीं)")) }
                    )
                    returnError?.let { Text(it, color = Color(0xFFB3261E), fontSize = 13.sp) }
                }
            },
            confirmButton = {
                TextButton(enabled = !submittingReturn && (!usePieceStepper || selectedPieces > 0), onClick = {
                    val validQty = qty > 0 && qty <= remainingQuantity + 0.0001 && (line.fractionalQuantity || kotlin.math.abs(qty - kotlin.math.round(qty)) < 0.0001)
                    val validMeasure = !measured || (measure > 0 && measure <= remainingMeasure + 0.0001)
                    if (!validQty || !validMeasure) {
                        returnError = invalidReturnMessage
                        return@TextButton
                    }
                    submittingReturn = true
                    returnError = null
                    onPartialReturn(
                        PartialReturnRequest(bill.number, line.lineId, qty, if (measured) measure else 0.0, "REFUND", refundMethod, returnReason.trim(), UUID.randomUUID().toString())
                    ) { error ->
                        submittingReturn = false
                        if (error == null) {
                            returnTarget = null
                            onSync()
                        } else returnError = error
                    }
                }) {
                    if (submittingReturn) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Text(tr("Confirm return", "वापसी की पुष्टि करें"))
                }
            },
            dismissButton = { TextButton(enabled = !submittingReturn, onClick = { returnTarget = null }) { Text(tr("Cancel", "रद्द करें")) } }
        )
    }
    billToEdit?.let { bill ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { billToEdit = null },
            title = { Text(tr("Edit this bill?", "यह बिल संपादित करें?"), fontWeight = FontWeight.Bold) },
            text = {
                Text(tr("Open ${bill.number} for editing? Your saved bill will change only after you confirm Save changes.", "${bill.number} को संपादित करने के लिए खोलें? सेव किया हुआ बिल तभी बदलेगा जब आप ‘बदलाव सहेजें’ की पुष्टि करेंगे।"))
            },
            confirmButton = {
                TextButton(onClick = {
                    billToEdit = null
                    onEditBill(bill)
                }) { Text(tr("Edit bill", "बिल संपादित करें")) }
            },
            dismissButton = {
                TextButton(onClick = { billToEdit = null }) { Text(tr("Cancel", "रद्द करें")) }
            }
        )
    }
}

private fun ShopInvoice.hasRecordedReturn(): Boolean =
    returnedAmount > 0 || items.any { !it.voided && it.returnedQuantity > 0.0 }

@Composable
private fun ReturnBillSummary(bill: ShopInvoice) {
    val purchasedItems = bill.items.filterNot { it.voided }
    val itemCount = purchasedItems.size
    val hasReturns = bill.hasRecordedReturn()
    val partiallyReturned = hasReturns && purchasedItems.any { it.quantity - it.returnedQuantity > 0.0001 }
    val originalAmount = bill.total.toLong() + bill.returnedAmount
    val amount = NumberFormat.getIntegerInstance(Locale.forLanguageTag("en-IN")).format(originalAmount)
    val date = runCatching {
        LocalDate.parse(bill.date.take(10)).format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH))
    }.getOrDefault(bill.date)

    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(bill.number, Modifier.weight(1f), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text("₹$amount", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(bill.customerName.ifBlank { tr("Customer", "ग्राहक") }, Modifier.weight(1f),
                color = Ink, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(date, color = Muted, fontSize = 13.sp)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val itemLabel = if (itemCount == 1) tr("1 item", "1 सामान") else tr("$itemCount items", "$itemCount सामान")
            val summary = when {
                !hasReturns -> itemLabel + " · " + tr("No previous returns", "कोई पिछला रिटर्न नहीं")
                !partiallyReturned && purchasedItems.isNotEmpty() -> itemLabel + " · " + tr("Fully returned", "पूरा लौटाया गया")
                else -> itemLabel
            }
            Text(summary, Modifier.weight(1f), color = Muted, fontSize = 13.sp)
            if (partiallyReturned) {
                Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFFFF1DF)) {
                    Text(tr("Partially returned", "आंशिक रिटर्न"), Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        color = Color(0xFF9B4E22), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Ink, modifier = Modifier.size(20.dp))
        }
    }
}
