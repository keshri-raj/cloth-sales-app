package com.shop.salesapp.ui.product

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shop.salesapp.ui.theme.Ink
import com.shop.salesapp.ui.theme.SoftBlue
import com.shop.salesapp.ui.theme.tr
import java.math.BigDecimal
import java.math.RoundingMode

internal enum class PriceTarget { COST, SELLING }

internal fun calculatePrice(base: String, percentage: String, target: PriceTarget): Int? {
    val amount = base.toBigDecimalOrNull() ?: return null
    val percent = percentage.toBigDecimalOrNull() ?: return null
    if (amount.signum() < 0 || percent.signum() < 0) return null
    if (target == PriceTarget.COST && percent > BigDecimal(100)) return null
    val adjustment = amount.multiply(percent).movePointLeft(2)
    val result = if (target == PriceTarget.SELLING) amount + adjustment else amount - adjustment
    return runCatching { result.setScale(0, RoundingMode.HALF_UP).intValueExact() }.getOrNull()
}

@Composable
internal fun PriceAssistantIcon(target: PriceTarget, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(
            Icons.Rounded.AutoAwesome,
            contentDescription = if (target == PriceTarget.SELLING) tr("Calculate selling price", "विक्रय कीमत की गणना") else tr("Calculate cost price", "लागत कीमत की गणना"),
            tint = if (enabled) Ink else Ink.copy(alpha = 0.38f)
        )
    }
}

@Composable
internal fun PriceAssistantDialog(
    target: PriceTarget,
    sourcePrice: String,
    onDismiss: () -> Unit,
    isValidResult: (Int) -> Boolean = { true },
    onApply: (String) -> Unit
) {
    val base = sourcePrice
    var percentage by remember(target) { mutableStateOf("") }
    val selling = target == PriceTarget.SELLING
    val result = calculatePrice(base, percentage, target)?.takeIf(isValidResult)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (selling) tr("Calculate selling price", "विक्रय कीमत की गणना") else tr("Calculate cost price", "लागत कीमत की गणना"), color = Ink, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    base, {}, Modifier.fillMaxWidth(),
                    readOnly = true,
                    label = { Text(if (selling) tr("Cost price (₹)", "लागत कीमत (₹)") else tr("Selling price (₹)", "विक्रय कीमत (₹)")) },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                OutlinedTextField(
                    percentage, { value ->
                        if (value.length <= 12 && value.all { it.isDigit() || it == '.' } && value.count { it == '.' } <= 1) percentage = value
                    }, Modifier.fillMaxWidth(),
                    label = { Text(if (selling) tr("Add (%)", "जोड़ें (%)") else tr("Subtract (%)", "घटाएँ (%)")) },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = SoftBlue) {
                    Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (selling) tr("Selling price", "विक्रय कीमत") else tr("Cost price", "लागत कीमत"), color = Ink)
                        Text(result?.let { "₹$it" } ?: "—", color = Ink, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                        if (result != null) Text("₹$base ${if (selling) "+" else "−"} $percentage%", color = Ink)
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = result != null, onClick = { result?.let { onApply(it.toString()) } }) { Text(tr("Apply", "लागू करें")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel", "रद्द करें")) } }
    )
}
