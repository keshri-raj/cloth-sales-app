package com.shop.salesapp.ui.home

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shop.salesapp.data.remote.HomeDashboard
import com.shop.salesapp.ui.theme.Ink
import com.shop.salesapp.ui.theme.Muted
import com.shop.salesapp.ui.theme.tr
import com.shop.salesapp.ui.common.SavedCsvShareDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth

internal fun availableSalesYears(today: LocalDate, dailySales: Map<LocalDate, Double>): IntProgression {
    val first = dailySales.keys.filter { it <= today }.minOfOrNull { it.year } ?: today.year
    return today.year downTo first
}

internal fun yearlySalesCsv(year: Int, today: LocalDate, dailySales: Map<LocalDate, Double>): String {
    require(year <= today.year)
    val monthCount = if (year == today.year) today.monthValue else 12
    val totals = MutableList(monthCount) { BigDecimal.ZERO }
    dailySales.forEach { (date, amount) ->
        if (date.year == year && date <= today) {
            totals[date.monthValue - 1] += BigDecimal.valueOf(amount)
        }
    }
    fun BigDecimal.money() = setScale(2, RoundingMode.HALF_UP).toPlainString()
    return buildString {
        append("Month,Through date,Net sales (INR)\r\n")
        totals.forEachIndexed { index, total ->
            val month = YearMonth.of(year, index + 1)
            append("$month,${minOf(month.atEndOfMonth(), today)},${total.money()}\r\n")
        }
        val lastDay = minOf(LocalDate.of(year, 12, 31), today)
        append("Total,$lastDay,${totals.fold(BigDecimal.ZERO, BigDecimal::add).money()}\r\n")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun YearlySalesReport(
    open: Boolean,
    dashboard: HomeDashboard? = null,
    usingSavedData: Boolean = false,
    loadSavedDashboard: (suspend () -> HomeDashboard?)?,
    loadDashboard: (suspend () -> HomeDashboard)? = null,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loadedDashboard by remember { mutableStateOf<HomeDashboard?>(null) }
    var loadedLive by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(open, retry) {
        if (!open || loadDashboard == null) return@LaunchedEffect
        loading = true
        loadedLive = false
        try {
            if (loadedDashboard == null) loadedDashboard = loadSavedDashboard?.invoke()
            loadedDashboard = loadDashboard()
            loadedLive = true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // A previously saved dashboard is still available for export.
        } finally {
            loading = false
        }
    }
    val reportDashboard = dashboard ?: loadedDashboard
    val saved = if (dashboard != null) usingSavedData else !loadedLive
    val today = reportDashboard?.today
    val years = remember(reportDashboard, today) { today?.let { availableSalesYears(it, reportDashboard.dailySales) } }
    var selectedYear by rememberSaveable { mutableStateOf<Int?>(null) }
    val year = selectedYear?.takeIf { years?.contains(it) == true } ?: today?.year
    var expanded by remember { mutableStateOf(false) }
    var pendingYear by rememberSaveable { mutableStateOf<Int?>(null) }
    var pendingCsv by remember { mutableStateOf<String?>(null) }
    var savedReportUri by rememberSaveable { mutableStateOf<String?>(null) }
    val success = tr("Sales report saved.", "बिक्री रिपोर्ट सहेजी गई।")
    val failure = tr("Could not save the sales report.", "बिक्री रिपोर्ट सहेजी नहीं जा सकी।")

    val createDocument = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val data = pendingCsv
        val reportYear = pendingYear
        pendingYear = null
        pendingCsv = null
        if (uri != null && reportYear != null) scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val csv = data ?: run {
                        val restored = reportDashboard ?: requireNotNull(loadSavedDashboard?.invoke())
                        yearlySalesCsv(reportYear, requireNotNull(restored.today), restored.dailySales)
                    }
                    checkNotNull(context.contentResolver.openOutputStream(uri))
                        .bufferedWriter(Charsets.UTF_8).use { it.write(csv) }
                }
                savedReportUri = uri.toString()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                Toast.makeText(context, failure, Toast.LENGTH_SHORT).show()
            }
        }
    }

    SavedCsvShareDialog(savedReportUri, success, onClose = { savedReportUri = null })
    if (!open) return
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr("Yearly sales report", "वार्षिक बिक्री रिपोर्ट"), color = Ink, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            if (reportDashboard == null || today == null || year == null || years == null) {
                Text(if (loading) tr("Loading sales…", "बिक्री लोड हो रही है…")
                    else tr("Sales data is unavailable.", "बिक्री डेटा उपलब्ध नहीं है।"), color = Muted)
                if (!loading) TextButton(onClick = { retry++ }) { Text(tr("Retry", "फिर कोशिश करें")) }
            } else {
                Box {
                    TextButton(onClick = { expanded = true }) {
                        Text(tr("Year: $year ▾", "साल: $year ▾"))
                    }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        years.forEach {
                            DropdownMenuItem(text = { Text(it.toString()) }, onClick = {
                                selectedYear = it
                                expanded = false
                            })
                        }
                    }
                }
                Text(tr("Monthly net sales and the total for the selected year.", "चुने हुए साल की मासिक शुद्ध बिक्री और कुल राशि।"), color = Muted)
                if (saved) Text(tr("Using the last synced Sales data.", "आखिरी बार सिंक किया गया बिक्री डेटा इस्तेमाल होगा।"), color = Muted, fontSize = 12.sp)
                Button(
                    onClick = {
                        pendingCsv = yearlySalesCsv(year, today, reportDashboard.dailySales)
                        pendingYear = year
                        val suffix = if (saved) "-saved" else ""
                        createDocument.launch("Avani-Suto-Sales-$year$suffix.csv")
                        onClose()
                    },
                    enabled = pendingYear == null,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(tr("Save CSV", "CSV सहेजें")) }
            }
        }
    }
}
