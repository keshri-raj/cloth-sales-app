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
import com.shop.salesapp.data.remote.FinanceEntry
import com.shop.salesapp.data.remote.FinanceTotals
import com.shop.salesapp.data.remote.financeTotals
import com.shop.salesapp.ui.finance.RecordedFundsCard
import com.shop.salesapp.ui.finance.OutstandingFundsCard
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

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
                val pager = rememberPagerState(pageCount = { 2 })
                val scope = rememberCoroutineScope()
                HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth().heightIn(min = 170.dp),
                    verticalAlignment = Alignment.Top, pageSpacing = 12.dp) { page ->
                    if (page == 0) RecordedFundsCard(funds)
                    else OutstandingFundsCard(
                        customerDue = customerDue.takeUnless { customerDuesLoading && customerCount == 0 },
                        payableDue = funds?.due,
                        customerCount = customerCount,
                        customerDuesLoading = customerDuesLoading
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    repeat(2) { page ->
                        val description = if (page == 0) tr("Recorded funds", "दर्ज राशि") else tr("Outstanding balances", "बकाया राशि")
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
