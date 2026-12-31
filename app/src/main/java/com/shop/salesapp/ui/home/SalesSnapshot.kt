package com.shop.salesapp.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shop.salesapp.data.remote.HomeDashboard
import com.shop.salesapp.data.remote.SalesPeriod
import com.shop.salesapp.ui.theme.tr
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val TrendTeal = Color(0xFF8EE4CD)
private val DisplayPeriods = listOf(
    SalesPeriod.ALL,
    SalesPeriod.YEARS_5,
    SalesPeriod.YTD,
    SalesPeriod.YEAR_1,
    SalesPeriod.MONTH_1,
    SalesPeriod.DAYS_7,
    SalesPeriod.TODAY
)
private val RangeLabels = listOf("All", "5Y", "YTD", "1Y", "1M", "7D", "1D")

@Composable
internal fun SalesSnapshot(dashboard: HomeDashboard?, period: SalesPeriod, onPeriod: (SalesPeriod) -> Unit) {
    val points = remember(dashboard, period) { dashboard?.salesPoints(period).orEmpty() }
    var selectedIndex by remember(points) { mutableStateOf<Int?>(null) }
    val selected = selectedIndex?.let(points::getOrNull)
    val amount = dashboard?.sales?.get(period)
    val dateFormat = remember { DateTimeFormatter.ofPattern("d MMM yy") }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text(periodLabel(period), color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
                Text(
                    selected?.let { dashboardMoney(it.amount) } ?: dashboardMoney(amount),
                    color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold
                )
            }
            if (selected != null) {
                val dateLabel = if (selected.start == selected.end) selected.start.format(dateFormat)
                else "${selected.start.format(dateFormat)} – ${selected.end.format(dateFormat)}"
                Text(dateLabel, color = TrendTeal, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }

        Row(Modifier.fillMaxWidth().selectableGroup().padding(vertical = 4.dp)) {
            DisplayPeriods.forEachIndexed { index, option ->
                val active = option == period
                val accessibilityLabel = periodLabel(option)
                Column(
                    Modifier.weight(1f)
                        .selectable(active, role = Role.Tab, onClick = { onPeriod(option); selectedIndex = null })
                        .height(28.dp)
                        .semantics { contentDescription = accessibilityLabel },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        RangeLabels[index],
                        color = if (active) TrendTeal else Color.White.copy(alpha = 0.7f),
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (active) {
                        Spacer(Modifier.height(2.dp))
                        Box(Modifier.fillMaxWidth().padding(horizontal = 4.dp).height(2.dp).background(TrendTeal, CircleShape))
                    }
                }
            }
        }

        if (points.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                if (dashboard != null) Text(
                    tr("Trend unavailable", "बिक्री का रुझान उपलब्ध नहीं है"),
                    color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp
                )
            }
        } else {
            val chartDescription = tr("Net sales trend. Tap to inspect a data point.", "बिक्री का रुझान। राशि देखने के लिए टैप करें।")
            Canvas(
                Modifier.fillMaxWidth().weight(1f).padding(vertical = 2.dp)
                    .semantics { contentDescription = chartDescription }
                    .pointerInput(points) {
                        detectTapGestures { position ->
                            selectedIndex = ((position.x / size.width) * points.lastIndex).roundToInt()
                                .coerceIn(0, points.lastIndex)
                        }
                    }
            ) {
                val maxAmount = points.maxOf { it.amount }.coerceAtLeast(1.0)
                val bottom = size.height - 2.dp.toPx()
                val top = 2.dp.toPx()
                val coordinates = points.mapIndexed { index, point ->
                    Offset(
                        if (points.size == 1) size.width / 2 else size.width * index / points.lastIndex,
                        bottom - (bottom - top) * (point.amount / maxAmount).toFloat()
                    )
                }
                repeat(2) { index ->
                    val y = top + (bottom - top) * (index + 1) / 3
                    drawLine(Color.White.copy(alpha = 0.12f), Offset(0f, y), Offset(size.width, y))
                }
                if (coordinates.size == 1) {
                    drawCircle(TrendTeal, radius = 4.dp.toPx(), center = coordinates.single())
                } else {
                    val line = Path().apply {
                        moveTo(coordinates.first().x, coordinates.first().y)
                        coordinates.drop(1).forEach { lineTo(it.x, it.y) }
                    }
                    val area = Path().apply {
                        addPath(line)
                        lineTo(coordinates.last().x, bottom)
                        lineTo(coordinates.first().x, bottom)
                        close()
                    }
                    drawPath(area, Brush.verticalGradient(listOf(TrendTeal.copy(alpha = 0.25f), Color.Transparent)))
                    drawPath(line, TrendTeal, style = Stroke(2.dp.toPx()))
                }
                selectedIndex?.let { index ->
                    val point = coordinates[index]
                    drawLine(TrendTeal.copy(alpha = 0.5f), Offset(point.x, top), Offset(point.x, bottom))
                    drawCircle(TrendTeal, radius = 4.dp.toPx(), center = point)
                }
            }
        }
    }
}

@Composable
private fun periodLabel(period: SalesPeriod): String = when (period) {
    SalesPeriod.TODAY -> tr("Net sales today", "आज की शुद्ध बिक्री")
    SalesPeriod.DAYS_7 -> tr("Net sales · Last 7 days", "शुद्ध बिक्री · पिछले 7 दिन")
    SalesPeriod.MONTH_1 -> tr("Net sales · Last month", "शुद्ध बिक्री · पिछला 1 महीना")
    SalesPeriod.YEAR_1 -> tr("Net sales · Last year", "शुद्ध बिक्री · पिछला 1 साल")
    SalesPeriod.YTD -> tr("Net sales · Year to date", "शुद्ध बिक्री · इस साल अब तक")
    SalesPeriod.YEARS_5 -> tr("Net sales · Last 5 years", "शुद्ध बिक्री · पिछले 5 साल")
    SalesPeriod.ALL -> tr("Net sales to date", "अब तक की शुद्ध बिक्री")
}

internal data class SalesPoint(val start: LocalDate, val end: LocalDate, val amount: Double)

internal fun HomeDashboard.salesPoints(period: SalesPeriod): List<SalesPoint> {
    val end = today ?: return emptyList()
    val start = periodStarts[period] ?: dailySales.keys.minOrNull() ?: end
    if (start > end) return emptyList()
    fun nextBoundary(date: LocalDate): LocalDate = when {
        end <= start.plusDays(31) -> date.plusDays(1)
        end <= start.plusYears(1) -> date.withDayOfMonth(1).plusMonths(1)
        else -> date.withDayOfMonth(1).minusMonths(((date.monthValue - 1) % 3).toLong()).plusMonths(3)
    }
    return buildList {
        var from = start
        while (from <= end) {
            val to = minOf(end, nextBoundary(from).minusDays(1))
            val amount = dailySales.entries.filter { it.key in from..to }.sumOf { it.value }
            add(SalesPoint(from, to, amount))
            from = to.plusDays(1)
        }
    }
}
