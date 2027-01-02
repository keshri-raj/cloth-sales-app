package com.shop.salesapp.ui.finance

import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shop.salesapp.ui.theme.Ink
import com.shop.salesapp.ui.theme.Muted
import com.shop.salesapp.ui.theme.Teal
import com.shop.salesapp.data.remote.FinanceEntry
import com.shop.salesapp.ui.theme.tr
import com.shop.salesapp.ui.common.SavedCsvShareDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FinanceReportDownload(
    period: FinanceReportPeriod?,
    onClose: () -> Unit,
    snapshot: List<FinanceEntry>?,
    snapshotIsLive: Boolean,
    loadSavedEntries: suspend () -> List<FinanceEntry>,
    loadEntries: suspend () -> List<FinanceEntry>
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val failed = tr("Could not download the finance report.", "वित्त रिपोर्ट डाउनलोड नहीं हो सकी।")
    val saved = tr("Finance report saved.", "वित्त रिपोर्ट सहेजी गई।")
    var offset by rememberSaveable(period) { mutableLongStateOf(-1) }
    var busy by remember { mutableStateOf(false) }
    var error by remember(period) { mutableStateOf(false) }
    var pendingStart by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingEnd by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCsv by remember { mutableStateOf<String?>(null) }
    var savedReportUri by rememberSaveable { mutableStateOf<String?>(null) }

    val createDocument = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val start = pendingStart
        val end = pendingEnd
        val csv = pendingCsv
        pendingStart = null
        pendingEnd = null
        pendingCsv = null
        if (uri != null && start != null && end != null) {
            busy = true
            scope.launch {
                try {
                    val report = csv ?: financeReportCsv(loadSavedEntries(), LocalDate.parse(start)..LocalDate.parse(end))
                    withContext(Dispatchers.IO) {
                        val stream = checkNotNull(context.contentResolver.openOutputStream(uri))
                        stream.bufferedWriter(Charsets.UTF_8).use { it.write(report) }
                    }
                    savedReportUri = uri.toString()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    Log.w("FinanceReportDownload", "Could not write finance report", failure)
                    Toast.makeText(context, failed, Toast.LENGTH_SHORT).show()
                } finally {
                    busy = false
                }
            }
        }
    }
    SavedCsvShareDialog(savedReportUri, saved, onClose = { savedReportUri = null })
    if (period == null) return

    val today = LocalDate.now(ZoneId.of("Asia/Kolkata"))
    val dates = financeReportDates(period, today, offset)
    val dateFormat = DateTimeFormatter.ofPattern("d MMM yyyy")
    val title = when (period) {
        FinanceReportPeriod.WEEK -> tr("Weekly report", "साप्ताहिक रिपोर्ट")
        FinanceReportPeriod.MONTH -> tr("Monthly report", "मासिक रिपोर्ट")
    }
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { !busy || it != SheetValue.Hidden }
    )
    ModalBottomSheet(
        onDismissRequest = { if (!busy) onClose() },
        sheetState = sheetState,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), color = Ink, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = onClose, enabled = !busy) {
                    Icon(Icons.Rounded.Close, tr("Close report", "रिपोर्ट बंद करें"), tint = Ink)
                }
            }
            Text(tr("Report period", "रिपोर्ट की अवधि"), color = Muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Row(
                Modifier.fillMaxWidth()
                    .background(Color(0xFFF4F7F9), RoundedCornerShape(12.dp))
                    .border(1.dp, Color(0xFFDCE5EB), RoundedCornerShape(12.dp))
                    .padding(horizontal = 4.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { offset-- }, enabled = !busy) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBackIos, tr("Previous period", "पिछली अवधि"),
                        modifier = Modifier.size(17.dp))
                }
                Column(Modifier.weight(1f).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${dates.start.format(dateFormat)} – ${dates.endInclusive.format(dateFormat)}",
                        color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    val caption = when (offset) {
                        0L -> if (period == FinanceReportPeriod.WEEK) tr("This week", "इस हफ़्ते")
                            else tr("This month", "इस महीने")
                        -1L -> if (period == FinanceReportPeriod.WEEK) tr("Last completed week", "पिछला पूरा हफ़्ता")
                            else tr("Last completed month", "पिछला पूरा महीना")
                        else -> null
                    }
                    caption?.let { Text(it, color = Muted, fontSize = 11.sp) }
                }
                IconButton(onClick = { offset++ }, enabled = !busy && offset < 0) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForwardIos, tr("Next period", "अगली अवधि"),
                        modifier = Modifier.size(17.dp))
                }
            }
            Text(tr("Includes transaction references and separate cash and bank movements.",
                "लेनदेन संदर्भ और अलग नकद व बैंक राशि शामिल हैं।"), color = Muted, fontSize = 14.sp)
            if (snapshot != null && !snapshotIsLive) {
                Text(tr("Using the last synced Finance data.", "आखिरी बार सिंक किया गया वित्त डेटा इस्तेमाल होगा।"),
                    color = Muted, fontSize = 12.sp)
            }
            if (error) Text(failed, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)

            Button(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Teal),
                enabled = !busy && pendingStart == null,
                onClick = {
                    busy = true
                    error = false
                    scope.launch {
                        try {
                            val entries = snapshot ?: loadEntries()
                            val source = if (snapshot != null && !snapshotIsLive) "-saved" else ""
                            pendingCsv = withContext(Dispatchers.Default) { financeReportCsv(entries, dates) }
                            pendingStart = dates.start.toString()
                            pendingEnd = dates.endInclusive.toString()
                            createDocument.launch("Avani-Suto-Finance-${period.name.lowercase()}-${dates.start}-to-${dates.endInclusive}$source.csv")
                            onClose()
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (failure: Exception) {
                            Log.w("FinanceReportDownload", "Could not prepare finance report", failure)
                            pendingCsv = null
                            pendingStart = null
                            pendingEnd = null
                            error = true
                        } finally {
                            busy = false
                        }
                    }
                }
            ) {
                Icon(Icons.Rounded.FileDownload, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (busy) tr("Preparing…", "तैयार हो रही है…") else tr("Save CSV", "CSV सहेजें"),
                    fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
