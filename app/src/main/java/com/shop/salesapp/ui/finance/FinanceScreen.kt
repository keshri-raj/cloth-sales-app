package com.shop.salesapp.ui.finance

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shop.salesapp.data.remote.FinanceEntry
import com.shop.salesapp.data.remote.FinanceEntryRequest
import com.shop.salesapp.data.remote.financeTotals
import com.shop.salesapp.data.remote.FinanceTotals
import java.time.LocalDate
import java.time.ZoneId
import com.shop.salesapp.ui.common.ScreenHeader
import com.shop.salesapp.ui.theme.Ink
import com.shop.salesapp.ui.theme.Muted
import com.shop.salesapp.ui.theme.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale
import java.util.UUID

private val IncomeGreen = Color(0xFF0B6B63)
private val FinanceNavy = Color(0xFF0F2942)
private val ActionMint = Color(0xFFCFEDE8)
private val FinanceBorder = Color(0xFFD3DDE2)
private val ExpenseRed = Color(0xFFB3261E)

private fun financeMoney(amount: Double): String =
    "₹" + NumberFormat.getNumberInstance(Locale("en", "IN")).apply { maximumFractionDigits = 2; minimumFractionDigits = 0 }.format(BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP))

@Composable
internal fun FinanceScreen(
    padding: PaddingValues,
    onKhata: () -> Unit,
    onCollect: () -> Unit,
    onPurchase: () -> Unit,
    customerDue: Int,
    customerCount: Int,
    customerDuesLoading: Boolean,
    loadCache: suspend () -> List<FinanceEntry>,
    loadEntries: suspend () -> List<FinanceEntry>,
    saveEntry: suspend (FinanceEntryRequest) -> Unit,
    onBack: () -> Unit
) {
    var entries by remember { mutableStateOf<List<FinanceEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var filter by remember { mutableStateOf("ALL") }
    var period by remember { mutableStateOf("Month") }
    var showAll by remember { mutableStateOf(false) }
    var editor by remember { mutableStateOf<String?>(null) }
    var settlementEntry by remember { mutableStateOf<FinanceEntry?>(null) }
    val totals = financeTotals(entries)

    LaunchedEffect(refresh) {
        loading = true
        error = null
        try {
            if (refresh == 0) entries = loadCache()
            entries = loadEntries()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = failure.message ?: "Could not sync finance entries."
        } finally {
            loading = false
        }
    }

    val today = LocalDate.now(ZoneId.of("Asia/Kolkata"))
    val start = when (period) {
        "Today" -> today
        "Week" -> today.minusDays(6)
        else -> today.withDayOfMonth(1)
    }
    val periodTotals = financeTotals(entries.filter {
        val date = runCatching { LocalDate.parse(it.date.take(10)) }.getOrNull()
        date != null && !date.isBefore(start) && !date.isAfter(today)
    })
    val outstanding = entries.filter { it.type == "EXPENSE" && it.due > 0 }
    Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(8.dp))
        ScreenHeader(if (showAll) tr("Transactions", "लेनदेन") else tr("Finance", "वित्त"),
            if (showAll) ({ showAll = false }) else onBack, { refresh++ }, loading, true)
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 16.dp)) {
            if (!showAll) {
                item {
                    RecordedFundsCard(totals)
                }
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        FinanceAction(tr("Collect", "वसूली"), Icons.Rounded.ArrowDownward, onCollect, Modifier.weight(1f))
                        FinanceAction(tr("Deposit", "जमा"), Icons.Rounded.Add, { editor = "DEPOSIT" }, Modifier.weight(1f))
                        FinanceAction(tr("Expense", "खर्च"), Icons.Rounded.ArrowUpward, { editor = "EXPENSE" }, Modifier.weight(1f))
                        FinanceAction(tr("Transfer", "ट्रांसफर"), Icons.Rounded.SwapHoriz, { editor = "TRANSFER" }, Modifier.weight(1f))
                    }
                }
                item {
                    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, FinanceBorder)) {
                        Column(Modifier.fillMaxWidth().padding(12.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("Today", "Week", "Month").forEach { value ->
                                    FilterChip(selected = period == value, onClick = { period = value }, label = { Text(value) },
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = ActionMint, selectedLabelColor = FinanceNavy))
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                PeriodMetric(tr("Money in", "आमदनी"), periodTotals.deposits, IncomeGreen, Modifier.weight(1f))
                                PeriodMetric(tr("Money out", "खर्च"), periodTotals.paidExpenses, ExpenseRed, Modifier.weight(1f))
                                PeriodMetric(tr("Net", "शेष"), periodTotals.balance, Ink, Modifier.weight(1f))
                            }
                        }
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AccountCard(tr("You'll get", "लेना है"), customerDue.toDouble(), if (customerDuesLoading) tr("Syncing dues…", "बकाया सिंक…") else tr("$customerCount customers", "$customerCount ग्राहक"),
                            IncomeGreen, onKhata, Modifier.weight(1f))
                        AccountCard(tr("You'll give", "देना है"), totals.due, tr("${outstanding.size} unpaid entries", "${outstanding.size} बकाया"),
                            ExpenseRed, { filter = "DUE"; showAll = true }, Modifier.weight(1f))
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Recent", "हाल के लेनदेन"), Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Ink)
                        TextButton(onClick = { filter = "ALL"; showAll = true }) { Text(tr("View all", "सभी देखें"), color = IncomeGreen) }
                    }
                }
            } else {
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("ALL" to tr("All", "सभी"), "DEPOSIT" to tr("In", "जमा"), "EXPENSE" to tr("Out", "खर्च"),
                            "TRANSFER" to tr("Transfer", "ट्रांसफर"), "DUE" to tr("Due", "बाकी")).forEach { (key,label) ->
                            FilterChip(selected = filter == key, onClick = { filter = key }, label = { Text(label, fontSize = 11.sp) })
                        }
                    }
                }
            }
            val visible = if (showAll) entries.filter { filter == "ALL" || (filter == "DUE" && it.due > 0) ||
                    (filter == "DEPOSIT" && it.type == "RECEIPT") || (filter == "EXPENSE" && it.type in listOf("REFUND", "EXPENSE_PAYMENT", "GIFT_EXPENSE")) || it.type == filter }
                else entries.take(5)
            items(visible, key = { it.id }) { entry ->
                FinanceEntryCard(entry, onAction = when {
                    entry.category == "Procurement" -> onPurchase
                    entry.type == "EXPENSE" && entry.due > 0 -> ({ settlementEntry = entry; editor = "EXPENSE_PAYMENT" })
                    else -> null
                })
            }
            if (visible.isEmpty()) item {
                Text(if (loading) tr("Loading finance entries…", "वित्त विवरण लोड हो रहे हैं…") else tr("No entries yet", "अभी कोई विवरण नहीं"),
                    color = Muted, modifier = Modifier.padding(vertical = 12.dp))
            }
        }
    }
    editor?.let { type ->
        FinanceEntryDialog(type, totals, settlementEntry.takeIf { type == "EXPENSE_PAYMENT" }, onDismiss = { editor = null; settlementEntry = null }, save = { request ->
            saveEntry(request)
            editor = null
            settlementEntry = null
            refresh++
        })
    }
}

@Composable
internal fun RecordedFundsCard(totals: FinanceTotals?) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp), color = FinanceNavy) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("Recorded funds", "दर्ज राशि"), color = Color(0xFFC9D6E2), fontSize = 14.sp)
            Text(totals?.balance?.let(::financeMoney) ?: "—", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 32.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BalanceMetric(tr("Cash", "नकद"), totals?.cash, Modifier.weight(1f))
                BalanceMetric(tr("Bank", "बैंक"), totals?.bank, Modifier.weight(1f))
            }
            if (totals != null && totals.unallocated != 0.0) Text(tr("Unallocated", "अनिर्धारित") + "  " + financeMoney(totals.unallocated),
                color = Color(0xFFC9D6E2), fontSize = 13.sp)
        }
    }
}

@Composable
internal fun OutstandingFundsCard(customerDue: Int?, payableDue: Double?, customerCount: Int, customerDuesLoading: Boolean) {
    Surface(Modifier.fillMaxWidth().heightIn(min = 170.dp), shape = RoundedCornerShape(26.dp), color = FinanceNavy) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("Outstanding balances", "बकाया राशि"), color = Color(0xFFC9D6E2), fontSize = 14.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutstandingMetric(tr("To collect", "लेना है"), customerDue?.toDouble(),
                    if (customerDuesLoading) tr("Syncing…", "सिंक…") else tr("$customerCount customers", "$customerCount ग्राहक"),
                    Color(0xFFB3F2DD), Modifier.weight(1f))
                OutstandingMetric(tr("To give", "देना है"), payableDue, tr("Unpaid expenses", "बकाया खर्च"),
                    Color(0xFFFFC0B8), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun OutstandingMetric(label: String, amount: Double?, detail: String, color: Color, modifier: Modifier) {
    Surface(modifier, shape = RoundedCornerShape(14.dp), color = Color.White.copy(alpha = .12f)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, color = Color(0xFFC9D6E2), fontSize = 13.sp)
            Text(amount?.let(::financeMoney) ?: "—", color = color, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(detail, color = Color(0xFFC9D6E2), fontSize = 11.sp)
        }
    }
}

@Composable
private fun BalanceMetric(label: String, amount: Double?, modifier: Modifier) {
    Surface(modifier, shape = RoundedCornerShape(14.dp), color = Color.White.copy(alpha = .12f)) {
        Column(Modifier.padding(10.dp)) {
            Text(label, color = Color(0xFFC9D6E2), fontSize = 12.sp)
            Text(amount?.let(::financeMoney) ?: "—", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun FinanceAction(label: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier) {
    Column(modifier.clickable(onClick = onClick).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(Modifier.size(50.dp), color = ActionMint, shape = RoundedCornerShape(18.dp)) {
            Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null, tint = FinanceNavy, modifier = Modifier.size(24.dp)) }
        }
        Text(label, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun PeriodMetric(label: String, amount: Double, color: Color, modifier: Modifier) {
    Column(modifier) {
        Text(label, color = Muted, fontSize = 12.sp)
        Text(financeMoney(amount), color = color, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun AccountCard(label: String, amount: Double, detail: String, color: Color, onClick: () -> Unit, modifier: Modifier) {
    Surface(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, FinanceBorder)) {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), color = Muted, fontSize = 13.sp)
                Icon(Icons.Rounded.ChevronRight, null, tint = color, modifier = Modifier.size(18.dp))
            }
            Text(financeMoney(amount), color = color, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(detail, color = Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun FinanceAmountRow(label: String, amount: Double, color: Color = Ink) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Muted, fontSize = 13.sp)
        Text(financeMoney(amount), color = color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun FinanceEntryCard(entry: FinanceEntry, onAction: (() -> Unit)?) {
    val deposit = entry.type in listOf("DEPOSIT", "RECEIPT")
    val transfer = entry.type == "TRANSFER"
    val color = if (deposit) IncomeGreen else if (transfer) Ink else ExpenseRed
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = Color.White) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (deposit) Icons.Rounded.ArrowDownward else if (transfer) Icons.Rounded.SwapHoriz else Icons.Rounded.ArrowUpward, null, tint = color)
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Text(entry.category, color = Ink, fontWeight = FontWeight.Bold)
                    Text(entry.date, color = Muted, fontSize = 12.sp)
                }
                Text((if (deposit) "+" else if (transfer) "" else if (entry.paid > 0) "−" else "") + financeMoney(if (transfer || deposit || entry.paid == 0.0) entry.amount else entry.paid), color = color, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
            if (entry.description.isNotBlank()) Text(entry.description, color = Ink, fontSize = 13.sp)
            if (entry.reference.isNotBlank()) Text(entry.reference, color = Muted, fontSize = 12.sp)
            if (!deposit && entry.due > 0) {
                FinanceAmountRow(tr("Paid", "भुगतान"), entry.paid)
                FinanceAmountRow(tr("Due", "बाकी"), entry.due, ExpenseRed)
            }
            if (entry.method.isNotBlank()) Text(entry.method, color = Muted, fontSize = 12.sp)
            if (onAction != null) TextButton(onClick = onAction) {
                Text(if (entry.category == "Procurement") tr("View purchases", "खरीद देखें") else tr("Pay outstanding", "बाकी भुगतान"), color = IncomeGreen)
            }
        }
    }
}

@Composable
private fun FinanceEntryDialog(type: String, totals: FinanceTotals, settlementEntry: FinanceEntry?, onDismiss: () -> Unit, save: suspend (FinanceEntryRequest) -> Unit) {
    val scope = rememberCoroutineScope()
    val deposit = type == "DEPOSIT"
    val transfer = type == "TRANSFER"
    val settlement = type == "EXPENSE_PAYMENT"
    var paidNow by remember { mutableStateOf(true) }
    val categories = if (deposit) listOf("Capital investment", "Other deposit") else if (transfer) listOf("Transfer") else if (settlement) listOf("Expense payment") else
        listOf("Staff", "Travel / petrol", "Transportation", "Rent", "Utilities", "Other")
    var category by remember { mutableStateOf(if (deposit || transfer || settlement) categories.first() else "") }
    var categoryOpen by remember { mutableStateOf(false) }
    var amount by remember { mutableStateOf(settlementEntry?.let { BigDecimal.valueOf(it.due).stripTrailingZeros().toPlainString() }.orEmpty()) }
    var method by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val requestId = remember { UUID.randomUUID().toString() }
    val parsed = amount.toBigDecimalOrNull()?.takeIf { it.signum() > 0 && it <= BigDecimal("100000000") && it.stripTrailingZeros().scale() <= 2 && (settlementEntry == null || it <= BigDecimal.valueOf(settlementEntry.due)) }
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(if (deposit) tr("Add money", "जमा") else if (transfer) tr("Transfer", "ट्रांसफर") else if (settlement) tr("Pay outstanding", "बाकी भुगतान") else tr("Add expense", "नया खर्च")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!transfer && !settlement) Box {
                    OutlinedButton(onClick = { categoryOpen = true }, modifier = Modifier.fillMaxWidth(), enabled = !saving) {
                        Text(category.ifBlank { tr("Choose category", "श्रेणी चुनें") })
                    }
                    DropdownMenu(expanded = categoryOpen, onDismissRequest = { categoryOpen = false }) {
                        categories.forEach { item ->
                            DropdownMenuItem(text = { Text(item) }, onClick = { category = item; categoryOpen = false })
                        }
                    }
                }
                OutlinedTextField(amount, { amount = it }, Modifier.fillMaxWidth(), label = { Text(tr("Amount (₹)", "राशि (₹)")) },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), enabled = !saving)
                if (!deposit && !transfer && !settlement) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = paidNow, onClick = { paidNow = true }, label = { Text(tr("Paid now", "अभी भुगतान")) }, modifier = Modifier.weight(1f))
                    FilterChip(selected = !paidNow, onClick = { paidNow = false; method = "" }, label = { Text(tr("Pay later", "बाद में भुगतान")) }, modifier = Modifier.weight(1f))
                }
                if (paidNow) {
                Text(if (deposit) tr("Deposit into", "जमा करें") else if (transfer) tr("Transfer from", "ट्रांसफर") else tr("Pay from", "भुगतान करें"), color = Ink, fontWeight = FontWeight.SemiBold)
                val methods = if (transfer) listOf("Cash to bank", "Bank to cash") else if (deposit) listOf("Cash", "Bank transfer") else listOf("Cash", "UPI", "Card", "Bank transfer")
                methods.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { option ->
                            FilterChip(selected = option == method, onClick = { method = option }, enabled = !saving,
                                label = { Text(if (deposit && option == "Bank transfer") tr("Bank", "बैंक") else option) }, modifier = Modifier.weight(1f))
                        }
                    }
                }
                val source = when (method) {
                    "Cash", "Cash to bank" -> totals.cash
                    "" -> null
                    else -> totals.bank
                }
                if (!deposit && source != null && parsed != null) Text(tr("Recorded balance after: ", "शेष राशि: ") + financeMoney(source - parsed.toDouble()),
                    color = if (source >= parsed.toDouble()) IncomeGreen else ExpenseRed)
                }
                OutlinedTextField(description, { description = it.take(200) }, Modifier.fillMaxWidth(),
                    label = { Text(tr("Description (optional)", "विवरण (वैकल्पिक)")) }, enabled = !saving)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
            }
        },
        confirmButton = {
            TextButton(enabled = !saving && parsed != null && category.isNotBlank() && (!paidNow || method.isNotBlank()), onClick = {
                val value = parsed ?: return@TextButton
                saving = true
                error = null
                scope.launch {
                    try {
                        save(FinanceEntryRequest(requestId, type, category, value.toDouble(), method, description.trim(), paidNow, settlementEntry?.id.orEmpty()))
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        error = failure.message ?: "Could not save entry. Retry."
                    } finally {
                        saving = false
                    }
                }
            }) { Text(if (saving) tr("Saving…", "सहेज रहे हैं…") else tr("Save", "सहेजें")) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !saving) { Text(tr("Cancel", "रद्द करें")) } }
    )
}
