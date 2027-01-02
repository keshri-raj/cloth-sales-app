package com.shop.salesapp.ui.finance

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalAtm
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Redeem
import androidx.compose.material.icons.automirrored.rounded.AssignmentReturn
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shop.salesapp.data.remote.FinanceEntry
import com.shop.salesapp.data.remote.FinanceEntryRequest
import com.shop.salesapp.data.remote.HomeDashboard
import com.shop.salesapp.ui.home.YearlySalesReport
import com.shop.salesapp.data.remote.financeTotals
import com.shop.salesapp.data.remote.FinanceTotals
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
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
private val ExpenseRed = Color(0xFFB3261E)

private fun financeMoney(amount: Double): String =
    "₹" + NumberFormat.getNumberInstance(Locale("en", "IN")).apply { maximumFractionDigits = 2; minimumFractionDigits = 0 }.format(BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP))

@OptIn(ExperimentalFoundationApi::class)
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
    onBack: () -> Unit,
    loadSalesDashboard: (suspend () -> HomeDashboard)? = null,
    loadSavedSalesDashboard: (suspend () -> HomeDashboard?)? = null
) {
    var hasFinanceSnapshot by remember { mutableStateOf(false) }
    var financeSnapshotIsLive by remember { mutableStateOf(false) }
    var entries by remember { mutableStateOf<List<FinanceEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var filter by remember { mutableStateOf("ALL") }
    var period by remember { mutableStateOf("Month") }
    var showYearlyReport by rememberSaveable { mutableStateOf(false) }
    var reportPeriod by rememberSaveable { mutableStateOf<FinanceReportPeriod?>(null) }
    var showAll by remember { mutableStateOf(false) }
    var editor by remember { mutableStateOf<String?>(null) }
    var selectedEntry by remember { mutableStateOf<FinanceEntry?>(null) }
    var settlementEntry by remember { mutableStateOf<FinanceEntry?>(null) }

    LaunchedEffect(refresh) {
        error = null
        if (refresh == 0) {
            val cached = loadCache()
            if (cached.isNotEmpty()) {
                entries = cached
                hasFinanceSnapshot = true
                loading = false
            }
        } else {
            if (entries.isEmpty()) loading = true
        }
        try {
            val remote = loadEntries()
            entries = remote
            hasFinanceSnapshot = true
            financeSnapshotIsLive = true
            error = null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            financeSnapshotIsLive = false
            if (entries.isEmpty()) {
                error = failure.message ?: "Could not sync finance entries."
            }
        } finally {
            loading = false
        }
    }

    val totals = remember(entries) { financeTotals(entries) }
    val today = remember { LocalDate.now(ZoneId.of("Asia/Kolkata")) }
    val start = remember(period, today) {
        when (period) {
            "Today" -> today
            "Week" -> today.minusDays(6)
            else -> today.withDayOfMonth(1)
        }
    }
    val periodTotals = remember(entries, start, today) {
        financeTotals(entries.filter {
            val date = runCatching { LocalDate.parse(it.date.take(10)) }.getOrNull()
            date != null && !date.isBefore(start) && !date.isAfter(today)
        })
    }
    val outstanding = remember(entries) { entries.filter { it.type == "EXPENSE" && it.due > 0 } }
    Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(8.dp))
        ScreenHeader(if (showAll) tr("Transactions", "लेनदेन") else tr("Finance", "वित्त"),
            if (showAll) ({ showAll = false }) else onBack, { refresh++ }, loading, true)
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 16.dp)) {
            if (!showAll) {
                item {
                    CombinedFinanceDashboardCard(
                        totals = totals,
                        period = period,
                        periodTotals = periodTotals,
                        onPeriod = { period = it },
                        customerDue = customerDue.takeUnless { customerDuesLoading && customerCount == 0 },
                        customerCount = customerCount,
                        customerDuesLoading = customerDuesLoading,
                        outstandingCount = outstanding.size,
                        onReceivables = onKhata,
                        onPayables = { filter = "DUE"; showAll = true }
                    )
                }
                item {
                    FinanceReportsRow(onSelect = { reportPeriod = it }, onYearly = { showYearlyReport = true })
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
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Recent transactions", "हाल के लेनदेन"), Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Ink)
                        TextButton(onClick = { filter = "ALL"; showAll = true }) { Text(tr("View all", "सभी देखें"), color = IncomeGreen) }
                    }
                }
            } else {
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("ALL" to tr("All", "सभी"), "DEPOSIT" to tr("In", "जमा"), "EXPENSE" to tr("Out", "खर्च"),
                            "TRANSFER" to tr("Transfer", "ट्रांसफर"), "DUE" to tr("Due", "बाकी")).forEach { (key,label) ->
                            val selected = filter == key
                            val colors = MaterialTheme.colorScheme
                            Surface(
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) colors.secondaryContainer else colors.surface,
                                contentColor = if (selected) colors.onSecondaryContainer else colors.onSurface,
                                border = BorderStroke(1.dp, if (selected) colors.secondaryContainer else colors.outlineVariant)
                            ) {
                                Box(
                                    Modifier.selectable(selected, role = Role.Tab, onClick = { filter = key })
                                        .padding(horizontal = 2.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(label, fontSize = 11.sp, maxLines = 1, softWrap = false,
                                        overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
            val visible = if (showAll) entries.filter { filter == "ALL" || (filter == "DUE" && it.due > 0) ||
                    (filter == "DEPOSIT" && it.type == "RECEIPT") || (filter == "EXPENSE" && it.type in listOf("REFUND", "EXPENSE_PAYMENT", "GIFT_EXPENSE")) || it.type == filter }
                else entries.take(5)
            visible.forEachIndexed { index, entry ->
                val day = entry.date.take(10)
                if (index == 0 || visible[index - 1].date.take(10) != day) {
                    item(key = "date-${entry.id}") {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
                            Text(financeDate(entry.date), Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                item(key = entry.id) {
                    FinanceEntryCard(entry) { selectedEntry = entry }
                }
            }
            if (visible.isEmpty()) item {
                Text(if (loading) tr("Loading finance entries…", "वित्त विवरण लोड हो रहे हैं…") else tr("No entries yet", "अभी कोई विवरण नहीं"),
                    color = Muted, modifier = Modifier.padding(vertical = 12.dp))
            }
        }
    }
    FinanceReportDownload(
        period = reportPeriod,
        onClose = { reportPeriod = null },
        snapshot = entries.takeIf { hasFinanceSnapshot },
        snapshotIsLive = financeSnapshotIsLive,
        loadSavedEntries = loadCache,
        loadEntries = loadEntries
    )
    YearlySalesReport(
        open = showYearlyReport,
        loadSavedDashboard = loadSavedSalesDashboard,
        loadDashboard = loadSalesDashboard,
        onClose = { showYearlyReport = false }
    )
    selectedEntry?.let { entry ->
        val action: (() -> Unit)? = when {
            entry.category == "Procurement" -> onPurchase
            entry.type == "EXPENSE" && entry.due > 0 -> ({
                settlementEntry = entry
                editor = "EXPENSE_PAYMENT"
            })
            else -> null
        }
        FinanceEntryDetails(entry, onDismiss = { selectedEntry = null }, onAction = action?.let {
            { selectedEntry = null; it() }
        })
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
private fun FinanceReportsRow(onSelect: (FinanceReportPeriod) -> Unit, onYearly: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        border = BorderStroke(1.dp, Color(0xFFDDE6E9))
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.FileDownload, null, tint = IncomeGreen, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(tr("Reports", "रिपोर्ट"), color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    tr("Weekly", "साप्ताहिक") to { onSelect(FinanceReportPeriod.WEEK) },
                    tr("Monthly", "मासिक") to { onSelect(FinanceReportPeriod.MONTH) },
                    tr("Yearly", "वार्षिक") to onYearly
                ).forEach { (label, action) ->
                    Button(
                        onClick = action,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE2F3EE), contentColor = IncomeGreen),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                    ) { Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CombinedFinanceDashboardCard(
    totals: FinanceTotals,
    period: String,
    periodTotals: FinanceTotals,
    onPeriod: (String) -> Unit,
    customerDue: Int?,
    customerCount: Int,
    customerDuesLoading: Boolean,
    outstandingCount: Int,
    onReceivables: () -> Unit,
    onPayables: () -> Unit
) {
    val dashboardPager = rememberPagerState(pageCount = { 3 })
    val dashboardScope = rememberCoroutineScope()
    val titles = listOf(
        tr("Recorded funds", "दर्ज राशि"),
        tr("Cash flow", "नकद प्रवाह"),
        tr("Outstanding balances", "बकाया राशि")
    )

    Surface(
        modifier = Modifier.fillMaxWidth().heightIn(min = 175.dp),
        shape = RoundedCornerShape(26.dp),
        color = FinanceNavy
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = titles[dashboardPager.currentPage],
                    color = Color(0xFFC9D6E2),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    titles.forEachIndexed { page, label ->
                        Box(
                            modifier = Modifier
                                .size(height = 14.dp, width = if (dashboardPager.currentPage == page) 20.dp else 14.dp)
                                .clickable {
                                    dashboardScope.launch { dashboardPager.animateScrollToPage(page) }
                                }
                                .semantics { contentDescription = label },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(
                                        width = if (dashboardPager.currentPage == page) 12.dp else 6.dp,
                                        height = 6.dp
                                    )
                                    .background(
                                        if (dashboardPager.currentPage == page) ActionMint else Color.White.copy(alpha = 0.35f),
                                        CircleShape
                                    )
                            )
                        }
                    }
                }
            }

            HorizontalPager(
                state = dashboardPager,
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                pageSpacing = 12.dp
            ) { page ->
                when (page) {
                    0 -> RecordedFundsContent(totals)
                    1 -> FinanceCashFlowContent(period, periodTotals, onPeriod)
                    else -> OutstandingFundsContent(
                        customerDue = customerDue,
                        payableDue = totals.due,
                        customerCount = customerCount,
                        customerDuesLoading = customerDuesLoading,
                        payableDetail = tr("$outstandingCount unpaid entries", "$outstandingCount बकाया"),
                        onReceivables = onReceivables,
                        onPayables = onPayables
                    )
                }
            }
        }
    }
}

@Composable
internal fun RecordedFundsContent(totals: FinanceTotals?) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(totals?.balance?.let(::financeMoney) ?: "—", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 32.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BalanceMetric(tr("Cash", "नकद"), totals?.cash, Modifier.weight(1f))
            BalanceMetric(tr("Bank", "बैंक"), totals?.bank, Modifier.weight(1f))
        }
        if (totals != null && totals.unallocated != 0.0) {
            Text(tr("Unallocated", "अनिर्धारित") + "  " + financeMoney(totals.unallocated),
                color = Color(0xFFC9D6E2), fontSize = 13.sp)
        }
    }
}

@Composable
private fun FinanceCashFlowContent(period: String, totals: FinanceTotals, onPeriod: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Today" to tr("Today", "आज"), "Week" to tr("Week", "सप्ताह"), "Month" to tr("Month", "महीना")).forEach { (key, label) ->
                FilterChip(
                    selected = period == key,
                    onClick = { onPeriod(key) },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = Color.White.copy(alpha = .12f), labelColor = Color.White,
                        selectedContainerColor = ActionMint, selectedLabelColor = FinanceNavy),
                    border = null,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PeriodMetric(tr("Money in", "आमदनी"), totals.deposits, Color(0xFFB3F2DD), Modifier.weight(1f))
            PeriodMetric(tr("Money out", "खर्च"), totals.paidExpenses, Color(0xFFFFC0B8), Modifier.weight(1f))
            PeriodMetric(tr("Net", "शेष"), totals.balance, Color.White, Modifier.weight(1f))
        }
    }
}

@Composable
internal fun OutstandingFundsContent(
    customerDue: Int?,
    payableDue: Double?,
    customerCount: Int,
    customerDuesLoading: Boolean,
    payableDetail: String = tr("Unpaid expenses", "बकाया खर्च"),
    onReceivables: (() -> Unit)? = null,
    onPayables: (() -> Unit)? = null
) {
    val collectAmount = customerDue?.toDouble()
    val netBalance = remember(collectAmount, payableDue) {
        if (collectAmount == null && payableDue == null) null
        else (collectAmount ?: 0.0) - (payableDue ?: 0.0)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutstandingMetric(
                label = tr("To collect", "लेना है"),
                amount = collectAmount,
                detail = if (customerDuesLoading) tr("Syncing…", "सिंक…") else tr("$customerCount customers", "$customerCount ग्राहक"),
                color = Color(0xFFB3F2DD),
                modifier = Modifier.weight(1f),
                onClick = onReceivables
            )
            OutstandingMetric(
                label = tr("To pay", "देना है"),
                amount = payableDue,
                detail = payableDetail,
                color = Color(0xFFFFC0B8),
                modifier = Modifier.weight(1f),
                onClick = onPayables
            )
        }
        netBalance?.let { net ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tr("Net position", "कुल स्थिति"),
                    color = Color(0xFFC9D6E2),
                    fontSize = 12.sp
                )
                Text(
                    text = (if (net > 0) "+ " else "") + financeMoney(net),
                    color = if (net >= 0) Color(0xFFB3F2DD) else Color(0xFFFFC0B8),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
internal fun RecordedFundsCard(totals: FinanceTotals?, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth().height(245.dp), shape = RoundedCornerShape(24.dp), color = FinanceNavy) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("Recorded funds", "दर्ज राशि"), color = Color(0xFFC9D6E2), fontSize = 14.sp)
            RecordedFundsContent(totals)
        }
    }
}

@Composable
internal fun OutstandingFundsCard(
    customerDue: Int?,
    payableDue: Double?,
    customerCount: Int,
    customerDuesLoading: Boolean,
    payableDetail: String = tr("Unpaid expenses", "बकाया खर्च"),
    onReceivables: (() -> Unit)? = null,
    onPayables: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(modifier.fillMaxWidth().height(245.dp), shape = RoundedCornerShape(24.dp), color = FinanceNavy) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("Outstanding balances", "बकाया राशि"), color = Color(0xFFC9D6E2), fontSize = 14.sp)
            OutstandingFundsContent(
                customerDue = customerDue,
                payableDue = payableDue,
                customerCount = customerCount,
                customerDuesLoading = customerDuesLoading,
                payableDetail = payableDetail,
                onReceivables = onReceivables,
                onPayables = onPayables
            )
        }
    }
}

@Composable
private fun OutstandingMetric(
    label: String,
    amount: Double?,
    detail: String,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    Surface(
        modifier = modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.12f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    modifier = Modifier.weight(1f),
                    color = Color(0xFFC9D6E2),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                if (onClick != null) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = color,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = amount?.let(::financeMoney) ?: "—",
                color = color,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = detail,
                color = Color(0xFF90A4AE),
                fontSize = 11.sp,
                maxLines = 1
            )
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
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, color = Color(0xFFC9D6E2), fontSize = 12.sp)
        Text(financeMoney(amount), color = color, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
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
private fun financeDate(date: String): String =
    runCatching { LocalDate.parse(date.take(10)).format(DateTimeFormatter.ofPattern("dd MMM yyyy")) }
        .getOrNull() ?: date.ifBlank { tr("Unknown date", "अज्ञात तारीख") }

private fun financeTime(date: String): String? =
    runCatching { LocalTime.parse(date.substring(11, 16)).format(DateTimeFormatter.ofPattern("h:mm a")) }
        .getOrNull()

@Composable
private fun FinanceEntryCard(entry: FinanceEntry, onClick: () -> Unit) {
    val incoming = entry.type in listOf("DEPOSIT", "RECEIPT", "SUPPLIER_REFUND")
    val outgoing = entry.type in listOf("EXPENSE", "REFUND", "EXPENSE_PAYMENT") && entry.paid > 0
    val color = when {
        incoming -> IncomeGreen
        outgoing -> ExpenseRed
        else -> Ink
    }
    val sign = when {
        incoming && entry.amount > 0 -> "+"
        outgoing -> "−"
        else -> ""
    }
    val icon = when {
        entry.category == "Procurement" -> Icons.Rounded.Inventory2
        entry.type == "RECEIPT" -> Icons.Rounded.AccountBalanceWallet
        entry.type == "REFUND" -> Icons.AutoMirrored.Rounded.AssignmentReturn
        entry.type in listOf("DEPOSIT", "SUPPLIER_REFUND") -> Icons.Rounded.LocalAtm
        entry.type == "TRANSFER" -> Icons.Rounded.SwapHoriz
        entry.type == "GIFT_EXPENSE" -> Icons.Rounded.Redeem
        else -> Icons.AutoMirrored.Rounded.ReceiptLong
    }
    val amount = if (outgoing) entry.paid else entry.amount
    val details = listOf(entry.description, entry.method).filter { it.isNotBlank() }.joinToString(" · ")
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 84.dp),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(36.dp).background(color.copy(alpha = 0.10f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = color)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(entry.category, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (entry.reference.isNotBlank()) {
                    Text(entry.reference, color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (details.isNotBlank()) {
                    Text(details, color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(sign + financeMoney(amount), color = color, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                financeTime(entry.date)?.let { Text(it, color = Muted, fontSize = 12.sp) }
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp), tint = Muted)
        }
    }
}

@Composable
private fun FinanceEntryDetails(entry: FinanceEntry, onDismiss: () -> Unit, onAction: (() -> Unit)?) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(entry.category) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(listOfNotNull(financeDate(entry.date), financeTime(entry.date)).joinToString(" · "))
                if (entry.reference.isNotBlank()) Text(entry.reference)
                if (entry.description.isNotBlank()) Text(entry.description)
                if (entry.method.isNotBlank()) Text(entry.method)
                FinanceAmountRow(tr("Amount", "राशि"), entry.amount)
                if (entry.due > 0) {
                    FinanceAmountRow(tr("Paid", "भुगतान"), entry.paid)
                    FinanceAmountRow(tr("Due", "बाकी"), entry.due, ExpenseRed)
                }
            }
        },
        confirmButton = {
            if (onAction != null) TextButton(onClick = onAction) {
                Text(if (entry.category == "Procurement") tr("View purchases", "खरीद देखें") else tr("Pay outstanding", "बाकी भुगतान"))
            } else TextButton(onClick = onDismiss) { Text(tr("Close", "बंद करें")) }
        },
        dismissButton = {
            if (onAction != null) TextButton(onClick = onDismiss) { Text(tr("Close", "बंद करें")) }
        }
    )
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
