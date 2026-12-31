package com.shop.salesapp.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AddShoppingCart
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shop.salesapp.ui.theme.Ink
import com.shop.salesapp.ui.theme.ClothActionBlue
import com.shop.salesapp.ui.theme.Muted
import com.shop.salesapp.ui.theme.SoftGreen
import com.shop.salesapp.ui.theme.Teal
import com.shop.salesapp.ui.theme.tr
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.pm.PackageInfoCompat
import com.shop.salesapp.data.remote.HomeDashboard
import com.shop.salesapp.data.remote.SalesPeriod
import com.shop.salesapp.data.remote.StockAudit
import com.shop.salesapp.data.remote.FinanceEntry
import com.shop.salesapp.data.remote.FinanceTotals
import com.shop.salesapp.data.remote.financeTotals
import com.shop.salesapp.documents.BillPdfShare
import com.shop.salesapp.documents.InvoicePdfGenerator
import com.shop.salesapp.ui.finance.RecordedFundsCard
import com.shop.salesapp.ui.finance.OutstandingFundsCard
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    padding: PaddingValues,
    apiConfigured: Boolean,
    isSignedIn: Boolean,
    signedInEmail: String?,
    userRole: String,
    isHindi: Boolean,
    onLanguageChange: (Boolean) -> Unit,
    onSignIn: () -> Unit,
    onCreateBillOrOrder: () -> Unit,
    onMakePayment: () -> Unit,
    onCatalog: () -> Unit,
    onAddProduct: () -> Unit,
    onProcurement: (() -> Unit)?,
    customerDue: Int,
    customerCount: Int,
    customerDuesLoading: Boolean,
    loadDashboard: suspend () -> HomeDashboard,
    loadFinanceCache: suspend () -> List<FinanceEntry>,
    loadFinanceEntries: suspend () -> List<FinanceEntry>,
) {
    val context = LocalContext.current
    val installedVersion = remember(context) {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        "${info.versionName} (${PackageInfoCompat.getLongVersionCode(info)})"
    }
    var userMenuExpanded by remember { mutableStateOf(false) }
    var showAppInfo by remember { mutableStateOf(false) }
    val canViewFunds = userRole == "ADMIN" && isSignedIn
    var funds by remember(signedInEmail, canViewFunds) { mutableStateOf<FinanceTotals?>(null) }
    var fundsSyncFailed by remember(signedInEmail) { mutableStateOf(false) }
    LaunchedEffect(signedInEmail, canViewFunds) {
        if (!canViewFunds) return@LaunchedEffect
        try {
            val cached = loadFinanceCache()
            if (cached.isNotEmpty()) funds = financeTotals(cached)
            funds = financeTotals(loadFinanceEntries())
            fundsSyncFailed = false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            fundsSyncFailed = true
        }
    }
    var dashboard by remember(signedInEmail) { mutableStateOf<HomeDashboard?>(null) }
    var dashboardError by remember(signedInEmail) { mutableStateOf(false) }
    var dashboardLoading by remember(signedInEmail) { mutableStateOf(false) }
    var dashboardRefresh by remember(signedInEmail) { mutableStateOf(0) }
    var showStockDetails by rememberSaveable { mutableStateOf(false) }
    var salesPeriod by rememberSaveable { mutableStateOf(SalesPeriod.TODAY) }
    LaunchedEffect(signedInEmail, canViewFunds, dashboardRefresh) {
        if (!canViewFunds) return@LaunchedEffect
        dashboardLoading = true
        dashboardError = false
        try {
            dashboard = loadDashboard()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            dashboardError = true
        } finally {
            dashboardLoading = false
        }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp),
        contentPadding = PaddingValues(top = 14.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box {
                    Surface(shape = CircleShape, color = Color.White, border = BorderStroke(1.dp, Color(0xFFD8E1E2))) {
                        IconButton(onClick = { userMenuExpanded = true }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.AccountCircle, contentDescription = if (isHindi) "प्रोफ़ाइल और भाषा" else "Profile and language", tint = Teal, modifier = Modifier.size(32.dp))
                        }
                    }
                    DropdownMenu(expanded = userMenuExpanded, onDismissRequest = { userMenuExpanded = false }) {
                        if (signedInEmail != null) {
                            DropdownMenuItem(
                                text = { Text(signedInEmail, fontWeight = FontWeight.SemiBold) },
                                onClick = { userMenuExpanded = false },
                                enabled = false
                            )
                            DropdownMenuItem(
                                text = { Text(if (userRole == "ADMIN") tr("Administrator", "प्रशासक") else tr("Salesperson", "बिक्री कर्मचारी"), color = Teal) },
                                onClick = { userMenuExpanded = false },
                                enabled = false
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(if (isHindi) "English" else "English  ✓", color = if (!isHindi) Teal else Ink) },
                            onClick = { onLanguageChange(false); userMenuExpanded = false }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isHindi) "हिन्दी  ✓" else "हिन्दी", color = if (isHindi) Teal else Ink) },
                            onClick = { onLanguageChange(true); userMenuExpanded = false }
                        )
                        if (isSignedIn) {
                            DropdownMenuItem(
                                text = { Text(if (isHindi) "साइन इन है" else "Signed in") },
                                onClick = { userMenuExpanded = false },
                                enabled = false
                            )
                        } else if (apiConfigured) {
                            DropdownMenuItem(
                                text = { Text(if (isHindi) "Shop में साइन इन करें" else "Sign in to Shop", color = Teal, fontWeight = FontWeight.Bold) },
                                onClick = { userMenuExpanded = false; onSignIn() }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(if (isHindi) "ऐप की जानकारी" else "App info") },
                            onClick = { userMenuExpanded = false; showAppInfo = true }
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (isHindi) "अवनी सूतो" else "Avani Suto", color = Ink, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (isSignedIn) SoftGreen else Color(0xFFFFF3D7)
                        ) {
                            Text(
                                when {
                                    isSignedIn -> tr("Connected", "जुड़ा हुआ")
                                    apiConfigured -> tr("Not connected", "कनेक्ट नहीं")
                                    else -> tr("Not set up", "सेटअप नहीं")
                                },
                                color = if (isSignedIn) Color(0xFF2E7D32) else Color(0xFF76551A),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Text(
                        if (userRole == "ADMIN") tr("Administrator", "प्रशासक") else tr("Salesperson", "बिक्री कर्मचारी"),
                        color = Teal,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        if (canViewFunds) item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val pages = listOf(
                    tr("Recorded funds", "दर्ज राशि"),
                    tr("Outstanding balances", "बकाया राशि"),
                    tr("Sales", "बिक्री"),
                    tr("Stock audit", "स्टॉक का मूल्य")
                )
                val pager = rememberPagerState(pageCount = { pages.size })
                val scope = rememberCoroutineScope()
                HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth().heightIn(min = 170.dp),
                    verticalAlignment = Alignment.Top, pageSpacing = 12.dp) { page ->
                    when (page) {
                        0 -> RecordedFundsCard(funds)
                        1 -> OutstandingFundsCard(
                            customerDue = customerDue.takeUnless { customerDuesLoading && customerCount == 0 },
                            payableDue = funds?.due,
                            customerCount = customerCount,
                            customerDuesLoading = customerDuesLoading
                        )
                        2, 3 -> DashboardSnapshotCard(
                            title = pages[page],
                            loading = dashboardLoading,
                            failed = dashboardError,
                            onRefresh = { dashboardRefresh++ },
                            onOpen = if (page == 3) ({ showStockDetails = true }) else null
                        ) {
                            if (page == 2) {
                                SalesSnapshot(dashboard, salesPeriod, onPeriod = { salesPeriod = it })
                            } else {
                                StockSnapshot(dashboard?.stock)
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    pages.forEachIndexed { page, description ->
                        Box(Modifier.size(26.dp).clickable { scope.launch { pager.animateScrollToPage(page) } }
                            .semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
                            Box(Modifier.size(if (pager.currentPage == page) 9.dp else 6.dp)
                                .background(if (pager.currentPage == page) Ink else Muted.copy(alpha = .3f), CircleShape))
                        }
                    }
                }
                if (fundsSyncFailed) Text(tr("Could not refresh funds", "राशि सिंक नहीं हुई"), color = Muted, fontSize = 12.sp)
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HomeActionTile(
                    title = tr("Create bill or order", "बिल या ऑर्डर बनाएँ"),
                    icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                    onClick = onCreateBillOrOrder,
                    modifier = Modifier.weight(1f)
                )
                HomeActionTile(
                    title = if (onProcurement != null) tr("Procurement", "खरीद") else tr("Add new clothes", "नए कपड़े जोड़ें"),
                    icon = Icons.Rounded.AddShoppingCart,
                    onClick = onProcurement ?: onAddProduct,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HomeActionTile(
                    title = tr("Catalogue", "कैटलॉग"),
                    icon = Icons.Rounded.Storefront,
                    onClick = onCatalog,
                    modifier = Modifier.weight(1f)
                )
                HomeActionTile(
                    title = tr("Collect money", "पैसे जमा करें"),
                    icon = Icons.Rounded.AccountBalanceWallet,
                    onClick = onMakePayment,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
    if (canViewFunds && showStockDetails) {
        val scope = rememberCoroutineScope()
        val stock = dashboard?.stock
        val shareTitle = tr("Share Stock Audit PDF", "स्टॉक रिपोर्ट PDF शेयर करें")
        val shareFailure = tr("Could not share the stock audit PDF.", "स्टॉक रिपोर्ट PDF शेयर नहीं हो सकी।")
        var sharing by remember { mutableStateOf(false) }
        var shareError by remember { mutableStateOf<String?>(null) }
        StockAuditDetails(
            stock = stock,
            auditDate = dashboard?.today?.toString(),
            onClose = { showStockDetails = false },
            sharing = sharing,
            shareError = shareError,
            onShare = {
                if (stock != null && !sharing) {
                    sharing = true
                    shareError = null
                    val date = (dashboard?.today ?: LocalDate.now(ZoneId.of("Asia/Kolkata"))).toString()
                    scope.launch {
                        try {
                            val pdf = withContext(Dispatchers.IO) { InvoicePdfGenerator.createStockAudit(stock, date) }
                            BillPdfShare.shareStockAudit(context, date, pdf, shareTitle)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            shareError = shareFailure
                        } finally {
                            sharing = false
                        }
                    }
                }
            }
        )
    }
    if (showAppInfo) {
        AlertDialog(
            onDismissRequest = { showAppInfo = false },
            title = { Text(if (isHindi) "ऐप की जानकारी" else "App info", color = Ink, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Avani Suto", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (isHindi) "ऐप संस्करण $installedVersion"
                        else "App version $installedVersion",
                        color = Muted,
                        fontSize = 15.sp
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showAppInfo = false }) {
                    Text(if (isHindi) "बंद करें" else "Close", color = Teal)
                }
            }
        )
    }
}

@Composable
private fun DashboardSnapshotCard(
    title: String,
    loading: Boolean,
    failed: Boolean,
    onRefresh: () -> Unit,
    onOpen: (() -> Unit)?,
    content: @Composable () -> Unit
) {
    val card = Modifier.fillMaxWidth().heightIn(min = 170.dp)
    val modifier = if (onOpen == null) card else card.clickable(
        onClickLabel = tr("View stock breakdown", "स्टॉक का विवरण देखें"),
        role = Role.Button,
        onClick = onOpen
    )
    Surface(modifier, shape = RoundedCornerShape(24.dp), color = Ink) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = onRefresh, enabled = !loading) {
                    Icon(Icons.Rounded.Refresh, tr("Refresh dashboard", "डैशबोर्ड रीफ़्रेश करें"),
                        tint = Color.White.copy(alpha = if (loading) 0.45f else 1f))
                }
            }
            content()
            if (loading || failed) {
                Text(
                    if (loading) tr("Refreshing…", "रीफ़्रेश हो रहा है…")
                    else tr("Could not refresh. Tap refresh to retry.", "रीफ़्रेश नहीं हुआ। फिर से कोशिश करें।"),
                    color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun StockSnapshot(stock: StockAudit?) {
    Text(tr("On-hand value at cost", "मौजूदा स्टॉक का खरीद मूल्य"), color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
    Text(stockAuditAmount(stock), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
    if (stock != null) {
        Text(tr("${stock.inStockSkus} SKUs in stock", "स्टॉक में ${stock.inStockSkus} SKU"),
            color = Color.White, fontSize = 13.sp)
        if (stock.estimatedSkus > 0) {
            Text(tr("${stock.estimatedSkus} SKUs use estimated cost", "${stock.estimatedSkus} SKU की लागत अनुमानित है"),
                color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
        }
        if (stock.unvaluedSkus > 0) {
            Text(tr("${stock.unvaluedSkus} SKUs excluded from valuation", "${stock.unvaluedSkus} SKU मूल्य में शामिल नहीं हैं"),
                color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
        }
    }
    Text(tr("View stock breakdown ›", "स्टॉक का विवरण देखें ›"),
        Modifier.padding(vertical = 8.dp), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
}

internal fun stockAuditAmount(stock: StockAudit?): String =
    dashboardMoney(stock?.costValue?.takeUnless { stock.unvaluedSkus > 0 && it == 0.0 })

internal fun dashboardMoney(amount: Double?): String =
    amount?.let { "₹" + NumberFormat.getNumberInstance(Locale.forLanguageTag("en-IN")).format(it) } ?: "—"

@Composable
private fun HomeActionTile(title: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier) {
    Card(
        onClick = onClick,
        modifier = modifier.height(138.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = ClothActionBlue),
        border = BorderStroke(1.dp, Color(0xFFD8E1E2))
    ) {
        Column(
            Modifier.fillMaxSize().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(shape = CircleShape, color = Color(0xFFC7DFF3), modifier = Modifier.size(54.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = Ink, modifier = Modifier.size(28.dp))
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(title, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun ActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    fill: Color,
    titleColor: Color,
    detailColor: Color,
    onClick: () -> Unit,
    outline: Boolean = false,
    compact: Boolean = false
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(if (compact) 84.dp else 90.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = fill),
        border = if (outline) BorderStroke(1.dp, Color(0xFFD8E1E2)) else null,
        elevation = CardDefaults.cardElevation(defaultElevation = if (outline) 0.dp else 3.dp)
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = Color(0xFFC7DFF3), modifier = Modifier.size(58.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(icon, null, tint = Ink, modifier = Modifier.size(30.dp)) }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                Text(title, fontSize = if (compact) 19.sp else 21.sp, fontWeight = FontWeight.Bold, color = titleColor)
            }
        }
    }
}
