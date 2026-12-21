package com.shop.salesapp.ui.bill

import com.shop.salesapp.ui.model.validPaymentDistribution
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Redeem
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shop.salesapp.data.local.CustomerCache
import com.shop.salesapp.data.local.WalletBalanceCache
import com.shop.salesapp.data.remote.Product
import com.shop.salesapp.data.remote.ShopCustomer
import com.shop.salesapp.ui.common.BillClothThumbnail
import com.shop.salesapp.ui.common.DetailLine
import com.shop.salesapp.ui.common.ScreenHeader
import com.shop.salesapp.ui.model.CartLine
import com.shop.salesapp.ui.model.formatQuantity
import com.shop.salesapp.ui.model.quantityUnit
import com.shop.salesapp.ui.model.unitHindi
import com.shop.salesapp.ui.model.unitEnglish
import com.shop.salesapp.ui.model.unitPriceEnglish
import com.shop.salesapp.ui.model.unitPriceHindi
import com.shop.salesapp.ui.model.unitShort
import com.shop.salesapp.ui.model.lineAmount
import com.shop.salesapp.ui.model.cartLineAmount
import com.shop.salesapp.ui.model.cartLineCostAmount
import com.shop.salesapp.ui.model.priceUnit
import com.shop.salesapp.ui.model.requiresMeasuredQuantity
import com.shop.salesapp.ui.model.validCartPriceQuantity
import com.shop.salesapp.ui.model.validCartQuantity
import com.shop.salesapp.ui.theme.Ink
import com.shop.salesapp.ui.theme.Muted
import com.shop.salesapp.ui.theme.Paper
import com.shop.salesapp.ui.theme.SoftBlue
import com.shop.salesapp.ui.theme.SoftGreen
import com.shop.salesapp.ui.theme.Teal
import com.shop.salesapp.ui.theme.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.cos
import kotlin.math.PI

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CartQuantityControl(
    line: CartLine,
    onChange: (String, Double) -> Unit,
    onSet: (String, Double) -> Unit,
    compact: Boolean = false,
    stockLimit: Boolean = true
) {
    var quantityText by remember(line.product.sku) { mutableStateOf(formatQuantity(line.quantity)) }
    var showQuantityEditor by remember(line.product.sku) { mutableStateOf(false) }
    var quantityDraft by remember(line.product.sku) {
        val initial = formatQuantity(line.quantity)
        mutableStateOf(TextFieldValue(initial, selection = TextRange(initial.length)))
    }
    val quantityFocusRequester = remember(line.product.sku) { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(line.quantity) { if (!showQuantityEditor) quantityText = formatQuantity(line.quantity) }
    val step = if (line.product.fractionalQuantity) 0.1 else 1.0
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = {
            val next = (line.quantity - step).coerceAtLeast(0.0)
            quantityText = formatQuantity(next)
            onChange(line.product.sku, -step)
        }, modifier = if (compact) Modifier.size(26.dp) else Modifier) { Icon(Icons.Rounded.Remove, contentDescription = tr("Decrease quantity", "मात्रा घटाएँ"), modifier = Modifier.size(if (compact) 16.dp else 24.dp)) }
        Surface(
            modifier = Modifier.width(if (compact) 44.dp else 82.dp).clickable {
                val initial = formatQuantity(line.quantity)
                quantityDraft = TextFieldValue(initial, selection = TextRange(initial.length))
                showQuantityEditor = true
            },
            shape = RoundedCornerShape(10.dp),
            color = Color.Transparent,
            border = BorderStroke(1.dp, Color(0xFFD5DDE9))
        ) {
            Box(Modifier.padding(horizontal = if (compact) 2.dp else 8.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                Text(quantityText, fontSize = if (compact) 15.sp else 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
        IconButton(onClick = {
            val next = if (stockLimit) minOf(line.product.stock, line.quantity + step) else line.quantity + step
            quantityText = formatQuantity(next)
            onChange(line.product.sku, step)
        }, modifier = if (compact) Modifier.size(26.dp) else Modifier) { Icon(Icons.Rounded.Add, contentDescription = tr("Increase quantity", "मात्रा बढ़ाएँ"), modifier = Modifier.size(if (compact) 16.dp else 24.dp)) }
    }
    if (showQuantityEditor) {
        LaunchedEffect(line.product.sku) {
            delay(180)
            quantityFocusRequester.requestFocus()
            keyboard?.show()
        }
        AlertDialog(
            onDismissRequest = { showQuantityEditor = false; keyboard?.hide() },
            title = { Text(tr("Edit quantity", "मात्रा बदलें"), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${line.product.name} · ${line.product.quantityUnit()}", color = Muted)
                    OutlinedTextField(
                        value = quantityDraft,
                        onValueChange = { input ->
                            val allowDecimal = line.product.fractionalQuantity
                            val filtered = input.text.filter { it.isDigit() || (allowDecimal && it == '.') }
                            if (!allowDecimal || filtered.count { it == '.' } <= 1) {
                                val start = input.selection.start.coerceAtMost(filtered.length)
                                val end = input.selection.end.coerceAtMost(filtered.length)
                                quantityDraft = input.copy(text = filtered, selection = TextRange(start, end))
                            }
                        },
                        modifier = Modifier.fillMaxWidth().focusRequester(quantityFocusRequester),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = if (line.product.fractionalQuantity) KeyboardType.Decimal else KeyboardType.Number),
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val newQuantity = quantityDraft.text.toDoubleOrNull()
                    if (newQuantity != null && newQuantity >= 0 && (!stockLimit || newQuantity <= line.product.stock)) {
                        quantityText = formatQuantity(newQuantity)
                        onSet(line.product.sku, newQuantity)
                    }
                    showQuantityEditor = false
                    keyboard?.hide()
                }) { Text(tr("Done", "हो गया")) }
            },
            dismissButton = {
                TextButton(onClick = { showQuantityEditor = false; keyboard?.hide() }) { Text(tr("Cancel", "रद्द करें")) }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MeasuredQuantityControl(line: CartLine, onSet: (String, Double) -> Unit) {
    var showEditor by remember(line.product.sku) { mutableStateOf(false) }
    var draft by remember(line.product.sku) {
        val initial = line.measureQuantity?.let(::formatQuantity).orEmpty()
        mutableStateOf(TextFieldValue(initial, selection = TextRange(initial.length)))
    }
    var kilogramsDraft by remember(line.product.sku) { mutableStateOf(TextFieldValue("")) }
    var gramsDraft by remember(line.product.sku) { mutableStateOf(TextFieldValue("")) }
    val focusRequester = remember(line.product.sku) { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    if (showEditor) {
        LaunchedEffect(line.product.sku) {
            delay(180)
            focusRequester.requestFocus()
            keyboard?.show()
        }
        val priceUnit = line.product.priceUnit()
        val kilogramPrice = priceUnit == "KG"
        AlertDialog(
            onDismissRequest = { showEditor = false; keyboard?.hide() },
            title = {
                Text(
                    if (kilogramPrice) tr("Enter weight", "वज़न दर्ज करें")
                    else tr("Enter total ${unitShort(priceUnit)}", "कुल ${unitHindi(priceUnit)} दर्ज करें"),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(tr("Weight for ${formatQuantity(line.quantity)} pieces", "${formatQuantity(line.quantity)} पीस का वज़न"), color = Muted)
                    if (kilogramPrice) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = kilogramsDraft,
                                onValueChange = { input ->
                                    val filtered = input.text.filter(Char::isDigit).take(7)
                                    kilogramsDraft = input.copy(text = filtered, selection = TextRange(filtered.length))
                                },
                                modifier = Modifier.weight(1f).focusRequester(focusRequester),
                                singleLine = true,
                                placeholder = { Text("0") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold),
                                shape = RoundedCornerShape(12.dp)
                            )
                            Text("kg", color = Ink, fontWeight = FontWeight.SemiBold)
                            OutlinedTextField(
                                value = gramsDraft,
                                onValueChange = { input ->
                                    val filtered = input.text.filter(Char::isDigit).take(3)
                                    gramsDraft = input.copy(text = filtered, selection = TextRange(filtered.length))
                                },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                placeholder = { Text("0") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold),
                                shape = RoundedCornerShape(12.dp)
                            )
                            Text("g", color = Ink, fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { input ->
                                val filtered = input.text.filter { it.isDigit() || it == '.' }
                                if (filtered.count { it == '.' } <= 1) {
                                    val start = input.selection.start.coerceAtMost(filtered.length)
                                    val end = input.selection.end.coerceAtMost(filtered.length)
                                    draft = input.copy(text = filtered, selection = TextRange(start, end))
                                }
                            },
                            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                            singleLine = true,
                            placeholder = { Text("e.g. 4.5 ${unitShort(priceUnit)}") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val measuredValue = if (kilogramPrice) {
                        val kg = kilogramsDraft.text.toIntOrNull() ?: 0
                        val grams = gramsDraft.text.toIntOrNull() ?: 0
                        if (grams < 1000) kg + grams / 1000.0 else null
                    } else draft.text.toDoubleOrNull()
                    measuredValue?.takeIf { it > 0 && it <= 100000 }?.let { onSet(line.product.sku, it) }
                    showEditor = false
                    keyboard?.hide()
                }) { Text(tr("Done", "हो गया")) }
            },
            dismissButton = { TextButton(onClick = { showEditor = false; keyboard?.hide() }) { Text(tr("Cancel", "रद्द करें")) } }
        )
    }
    val display = line.measureQuantity?.let {
        if (line.product.priceUnit() == "KG") {
            val totalGrams = (it * 1000).roundToInt().coerceAtLeast(0)
            "${totalGrams / 1000} kg ${totalGrams % 1000} g"
        } else "${formatQuantity(it)} ${unitShort(line.product.priceUnit())}"
    } ?: if (line.product.priceUnit() == "KG") tr("Enter weight", "वज़न दर्ज करें ")
    else tr("Enter ${unitShort(line.product.priceUnit())}", "${unitShort(line.product.priceUnit())} दर्ज करें")
    Surface(
        modifier = Modifier.fillMaxWidth().clickable {
            val measure = line.measureQuantity
            if (line.product.priceUnit() == "KG") {
                val totalGrams = ((measure ?: 0.0) * 1000).roundToInt().coerceAtLeast(0)
                val kgText = (totalGrams / 1000).takeIf { measure != null || it > 0 }?.toString().orEmpty()
                val gramsText = (totalGrams % 1000).takeIf { measure != null || it > 0 }?.toString().orEmpty()
                kilogramsDraft = TextFieldValue(kgText, selection = TextRange(kgText.length))
                gramsDraft = TextFieldValue(gramsText, selection = TextRange(gramsText.length))
            } else {
                val initial = measure?.let(::formatQuantity).orEmpty()
                draft = TextFieldValue(initial, selection = TextRange(initial.length))
            }
            showEditor = true
        },
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFFEFF6FA),
        border = BorderStroke(1.dp, Color(0xFFD5DDE9))
    ) {
        Text(display, Modifier.padding(horizontal = 12.dp, vertical = 9.dp), color = if (line.measureQuantity == null) Muted else Ink, fontWeight = FontWeight.SemiBold)
    }
}
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun BillScreen(
    padding: PaddingValues,
    shouldScrollToDiscount: Boolean,
    onDiscountScrollComplete: () -> Unit,
    connected: Boolean,
    orderMode: Boolean,
    onModeChange: (Boolean) -> Unit,
    editingExistingBill: Boolean,
    giftEnabled: Boolean,
    giftCategory: String,
    giftReason: String,
    onGiftChange: (String, String) -> Unit,
    customerName: String,
    customerPhone: String,
    customerEmail: String,
    customerAddress: String,
    customerExists: Boolean?,
    customerSearching: Boolean,
    customerMatches: List<ShopCustomer>,
    customers: List<ShopCustomer>,
    saving: Boolean,
    savingCustomer: Boolean,
    paymentMode: String,
    discountValue: String,
    discountEnabled: Boolean,
    miscellaneousExtraValue: String,
    miscellaneousExtraEnabled: Boolean,
    creditAmountReceived: String,
    creditPaymentMethod: String,
    splitCashAmount: String,
    splitUpiAmount: String,
    splitCardAmount: String,
    splitWalletAmount: String,
    walletBalance: Int?,
    walletBalanceLoading: Boolean,
    cart: List<CartLine>,
    onName: (String) -> Unit,
    onPhone: (String) -> Unit,
    onCustomerEmail: (String) -> Unit,
    onCustomerAddress: (String) -> Unit,
    onSaveCustomer: () -> Unit,
    onPaymentMode: (String) -> Unit,
    onDiscountValue: (String) -> Unit,
    onDiscountEnabled: (Boolean) -> Unit,
    onMiscellaneousExtraValue: (String) -> Unit,
    onMiscellaneousExtraEnabled: (Boolean) -> Unit,
    onCreditAmountReceived: (String) -> Unit,
    onCreditPaymentMethod: (String) -> Unit,
    onSplitCashAmount: (String) -> Unit,
    onSplitUpiAmount: (String) -> Unit,
    onSplitCardAmount: (String) -> Unit,
    onSplitWalletAmount: (String) -> Unit,
    onSelectCustomer: (ShopCustomer) -> Unit,
    onPickContact: () -> Unit,
    onScan: () -> Unit,
    onFindProduct: () -> Unit,
    imageLoader: suspend (String) -> ByteArray?,
    onQuantity: (String, Double) -> Unit,
    onSetQuantity: (String, Double) -> Unit,
    onSetMeasuredQuantity: (String, Double) -> Unit,
    onRemoveCartItem: (String) -> Unit,
    onSetUnitPrice: (String, Int, Boolean) -> Unit,
    onSellAllAtCost: (Boolean) -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit,
    onClear: () -> Unit
) {
    val context = LocalContext.current
    var selectedProductDetails by remember { mutableStateOf<Product?>(null) }
    var showNewCustomerDialog by remember { mutableStateOf(false) }
    var showDiscountDialog by remember { mutableStateOf(false) }
    val giftMode = giftEnabled && giftCategory.isNotBlank() && !orderMode
    var showGiftDialog by remember { mutableStateOf(false) }
    var showGiftCelebration by remember { mutableStateOf(false) }
    var giftCategoryDraft by remember { mutableStateOf("Staff gift") }
    var giftReasonDraft by remember { mutableStateOf("") }
    var showPremiumConfirmation by remember { mutableStateOf(false) }
    var showPremiumCelebration by remember { mutableStateOf(false) }
    var discountDraft by remember { mutableStateOf("") }
    var showMiscellaneousExtraDialog by remember { mutableStateOf(false) }
    var miscellaneousExtraDraft by remember { mutableStateOf("") }
    var showPaymentDistributionDialog by remember { mutableStateOf(false) }
    var editingPriceSku by remember { mutableStateOf<String?>(null) }
    var priceDraft by remember { mutableStateOf(TextFieldValue("")) }
    var manualPriceDraft by remember { mutableStateOf("") }
    var sellAtCostDraft by remember { mutableStateOf(false) }
    var showSavedCustomerPicker by remember { mutableStateOf(false) }
    var savedCustomerQuery by remember { mutableStateOf("") }
    var promptedCustomerPhone by remember { mutableStateOf("") }
    var showClearConfirmation by remember { mutableStateOf(false) }
    var showSaveChangesConfirmation by remember { mutableStateOf(false) }
    var pendingRemoveItem by remember { mutableStateOf<CartLine?>(null) }
    var showCreditAmountExceededDialog by remember { mutableStateOf(false) }
    var creditAmountFocused by remember { mutableStateOf(false) }
    var cartExpanded by remember { mutableStateOf(true) }
    var paymentStepOpen by remember { mutableStateOf(editingExistingBill && paymentMode.isNotBlank()) }
    var previousPaymentTargetSignature by remember { mutableStateOf<String?>(null) }
    var previousCartQuantities by remember { mutableStateOf<Map<String, Double>?>(null) }
    val subtotal = cart.sumOf { cartLineAmount(it) }
    val costSubtotal = cart.sumOf(::cartLineCostAmount)
    val maxDiscount = (subtotal - costSubtotal).coerceAtLeast(0)
    val editingPriceLine = cart.firstOrNull { it.product.sku == editingPriceSku }
    val billWideAtCost = cart.isNotEmpty() && cart.all { it.sellAtCost }
    val canSellAllAtCost = cart.isNotEmpty() && cart.all { it.product.costPrice > 0 }
    val parsedDiscount = discountValue.toDoubleOrNull() ?: 0.0
    val discountAmount = if (billWideAtCost) 0 else parsedDiscount.roundToInt()
    val miscellaneousExtraAmount = if (miscellaneousExtraEnabled) miscellaneousExtraValue.toIntOrNull() ?: 0 else 0
    val total = subtotal - discountAmount + miscellaneousExtraAmount
    val cartQuantities = cart.associate { it.product.sku to it.quantity }
    val paymentTargetSignature = buildString {
        append(CustomerCache.normalizePhone(customerPhone))
        append('|')
        cart.forEach { line ->
            append(line.product.sku).append(':')
            append(line.quantity).append(':')
            append(line.measureQuantity).append(':')
            append(line.unitPrice).append(':')
            append(line.sellAtCost).append(';')
        }
        append('|').append(discountAmount).append('|').append(miscellaneousExtraAmount)
    }
    fun amountExceedsBill(amount: String): Boolean {
        val normalizedAmount = amount.filter(Char::isDigit).trimStart('0').ifBlank { "0" }
        val billTotalText = total.coerceAtLeast(0).toString()
        return normalizedAmount.length > billTotalText.length ||
            (normalizedAmount.length == billTotalText.length && normalizedAmount > billTotalText)
    }
    LaunchedEffect(paymentMode, creditAmountReceived, splitCashAmount, splitUpiAmount, splitCardAmount, splitWalletAmount, total) {
        val enteredSplitAmounts = listOf(splitCashAmount, splitUpiAmount, splitCardAmount, splitWalletAmount)
        val hasEnteredSplit = enteredSplitAmounts.any(String::isNotBlank)
        val enteredSplitTotal = enteredSplitAmounts.sumOf { it.toIntOrNull() ?: 0 }
        when {
            paymentMode !in setOf("Credit", "Paid", "Split", "Cash", "UPI", "Card", "Wallet") -> showCreditAmountExceededDialog = false
            hasEnteredSplit && enteredSplitTotal > total -> showCreditAmountExceededDialog = true
            paymentMode == "Credit" && creditAmountReceived.isNotBlank() && amountExceedsBill(creditAmountReceived) -> showCreditAmountExceededDialog = true
            else -> showCreditAmountExceededDialog = false
        }
    }
    LaunchedEffect(paymentTargetSignature) {
        val previousSignature = previousPaymentTargetSignature
        if (previousSignature != null && previousSignature != paymentTargetSignature) {
            onPaymentMode("")
            onCreditAmountReceived("")
            onCreditPaymentMethod("")
            onSplitCashAmount("")
            onSplitUpiAmount("")
            onSplitCardAmount("")
            onSplitWalletAmount("")
        }
        previousPaymentTargetSignature = paymentTargetSignature
    }
    LaunchedEffect(cartQuantities) {
        val previousQuantities = previousCartQuantities
        val addedQuantity = previousQuantities?.let { previous ->
            cartQuantities.any { (sku, quantity) -> quantity > (previous[sku] ?: 0.0) }
        } == true
        if (addedQuantity) {
            if (discountEnabled || discountValue.isNotBlank()) onDiscountEnabled(false)
            if (miscellaneousExtraEnabled || miscellaneousExtraValue.isNotBlank()) onMiscellaneousExtraEnabled(false)
        }
        previousCartQuantities = cartQuantities
    }
    val validDiscount = billWideAtCost || !discountEnabled || (
        cart.isNotEmpty() && discountValue.toDoubleOrNull() != null && parsedDiscount >= 0 &&
            discountAmount <= maxDiscount && subtotal - discountAmount >= costSubtotal
        )
    val canApplyDiscount = cart.isNotEmpty() && !billWideAtCost && maxDiscount > 0
    val validCartQuantityAndPrice = cart.all {
        validCartQuantity(it, enforceStock = !orderMode) && (orderMode || validCartPriceQuantity(it)) && (giftMode || it.unitPrice > 0) &&
            (giftMode || orderMode || (it.unitPrice >= it.product.costPrice && (!it.sellAtCost || it.unitPrice == it.product.costPrice)))
    }
    val validCart = cart.isNotEmpty() && validCartQuantityAndPrice
    val customerReady = customerPhone.isNotBlank() && customerExists != null && !customerSearching &&
        (customerExists == true || customerName.isNotBlank())
    val selectableCustomers = remember(customers, savedCustomerQuery) {
        val query = savedCustomerQuery.trim()
        val phoneQuery = CustomerCache.normalizePhone(query)
        customers
            .filter {
                query.isBlank() || it.name.contains(query, ignoreCase = true) ||
                    (phoneQuery.isNotBlank() && CustomerCache.normalizePhone(it.phone).contains(phoneQuery))
            }
            .sortedBy { it.name.lowercase() }
    }
    val hasBelowCostPrice = !orderMode && cart.any { it.unitPrice < it.product.costPrice }
    val paidPaymentMethods = setOf("Cash", "UPI", "Card", "Wallet")
    val isCredit = paymentMode == "Credit"
    val paidStatusSelected = paymentMode == "Paid" || paymentMode == "Split" || paymentMode in paidPaymentMethods
    val splitAmounts = listOf(splitCashAmount, splitUpiAmount, splitCardAmount, splitWalletAmount)
    val splitValues = splitAmounts.map { it.toIntOrNull() ?: 0 }
    val splitPaidNow = splitValues.sum()
    val hasSplitEntries = splitAmounts.any(String::isNotBlank)
    val paidNow = if (hasSplitEntries) splitPaidNow else creditAmountReceived.toIntOrNull() ?: 0
    val validPaidAmount = paidStatusSelected && validPaymentDistribution(total, splitAmounts, credit = false)
    val validCreditAmount = isCredit && validPaymentDistribution(total, splitAmounts, credit = true)
    val hasCreditPaymentReceived = isCredit && paidNow > 0
    val validPaymentSelection = orderMode || (paidStatusSelected && validPaidAmount) || (isCredit && validCreditAmount)
    val canSubmit = !saving && customerReady && validCart &&
        (orderMode || (validPaymentSelection && validDiscount))
    val submitHint = when {
        saving -> if (orderMode) tr("Sending order request…", "ऑर्डर अनुरोध भेज रहे हैं…") else tr("Creating bill…", "बिल बना रहे हैं…")
        customerPhone.isBlank() -> tr("Enter customer phone to continue", "आगे बढ़ने के लिए ग्राहक का फ़ोन नंबर लिखें")
        customerExists == null -> tr("Checking customer details…", "ग्राहक की जानकारी जाँची जा रही है…")
        customerExists == false && customerName.isBlank() -> tr("Enter customer name to continue", "आगे बढ़ने के लिए ग्राहक का नाम लिखें")
        cart.isEmpty() -> tr("Add at least one cloth to continue", "आगे बढ़ने के लिए कम से कम एक कपड़ा जोड़ें")
        !validCart && hasBelowCostPrice -> tr("A unit price cannot be below cost. Use Sell at cost price to charge cost.", "यूनिट कीमत लागत से कम नहीं हो सकती। लागत पर बेचने के लिए लागत वाला विकल्प चुनें।")
        !validCart -> tr("Check each quantity and enter weight/length where needed", "मात्रा जाँचें और जहाँ ज़रूरी हो वज़न/लंबाई लिखें")
        !orderMode && !validDiscount -> tr("Enter a valid discount", "सही छूट दर्ज करें")
        !orderMode && paidStatusSelected && !validPaidAmount -> tr("Payment amounts must add up to ₹$total", "भुगतान की कुल राशि ₹$total होनी चाहिए")
        !orderMode && isCredit && !validCreditAmount -> tr("Enter a payment below ₹$total; the rest will remain due", "₹$total से कम भुगतान दर्ज करें; बाकी उधार रहेगा")
        !orderMode && !validPaymentSelection -> tr("Choose payment status and payment method", "भुगतान की स्थिति और तरीका चुनें")
        else -> when {
            orderMode -> tr("Ready to send the order request", "ऑर्डर अनुरोध भेजने के लिए तैयार")
            connected -> tr("Ready to create this bill", "बिल बनाने के लिए तैयार")
            else -> tr("Preview only — connect to Shop before saving", "केवल पूर्वावलोकन — सहेजने से पहले Shop से जुड़ें")
        }
    }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val discountDialogFocusRequester = remember { FocusRequester() }
    val miscellaneousExtraFocusRequester = remember { FocusRequester() }
    val priceDialogFocusRequester = remember { FocusRequester() }
    val phoneFocusRequester = remember { FocusRequester() }
    val creditAmountFocusRequester = remember { FocusRequester() }
    val phoneBringIntoViewRequester = remember { BringIntoViewRequester() }
    val billListState = rememberLazyListState()
    val screenScope = rememberCoroutineScope()
    val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val dialogContentMaxHeight = (LocalConfiguration.current.screenHeightDp * 0.34f).coerceAtLeast(180f).dp
    fun focusCreditAmount() {
        cartExpanded = false
        focusManager.clearFocus(force = true)
        onPaymentMode("Credit")
        showPaymentDistributionDialog = true
    }
    fun selectPaidInFull() {
        cartExpanded = false
        focusManager.clearFocus(force = true)
        onPaymentMode("Paid")
        showPaymentDistributionDialog = true
    }
    fun openProductPicker() {
        paymentStepOpen = false
        cartExpanded = true
        onFindProduct()
    }
    LaunchedEffect(cart.size) {
        if (cart.isNotEmpty()) cartExpanded = !paymentStepOpen
    }
    LaunchedEffect(showPaymentDistributionDialog) {
        if (showPaymentDistributionDialog) {
            delay(250)
            creditAmountFocusRequester.requestFocus()
            keyboard?.show()
        } else {
            creditAmountFocused = false
        }
    }
    LaunchedEffect(shouldScrollToDiscount, orderMode, cart.size) {
        if (shouldScrollToDiscount && !orderMode && cart.isNotEmpty()) {
            delay(250)
            billListState.animateScrollToItem(3)
            onDiscountScrollComplete()
        }
    }
    LaunchedEffect(showDiscountDialog) {
        if (showDiscountDialog) {
            delay(180)
            discountDialogFocusRequester.requestFocus()
            keyboard?.show()
        }
    }
    LaunchedEffect(showPremiumCelebration) {
        if (showPremiumCelebration) {
            delay(1_800)
            showPremiumCelebration = false
        }
    }
    LaunchedEffect(showMiscellaneousExtraDialog) {
        if (showMiscellaneousExtraDialog) {
            delay(180)
            miscellaneousExtraFocusRequester.requestFocus()
            keyboard?.show()
        }
    }
    LaunchedEffect(editingPriceSku, sellAtCostDraft) {
        if (editingPriceSku != null) {
            if (sellAtCostDraft) {
                keyboard?.hide()
                focusManager.clearFocus()
            } else {
                delay(180)
                priceDialogFocusRequester.requestFocus()
                keyboard?.show()
            }
        }
    }
    LaunchedEffect(customerExists, customerSearching, customerPhone, customerMatches.size) {
        val normalizedPhone = CustomerCache.normalizePhone(customerPhone)
        if (customerExists == false && !customerSearching && normalizedPhone.length >= 8 &&
            promptedCustomerPhone != normalizedPhone
        ) {
            promptedCustomerPhone = normalizedPhone
            keyboard?.hide()
            focusManager.clearFocus()
            showNewCustomerDialog = true
        }
    }
    LaunchedEffect(customerExists) {
        if (customerExists == true) {
            showNewCustomerDialog = false
            keyboard?.hide()
            focusManager.clearFocus()
        }
    }
    Box(Modifier.fillMaxSize().padding(padding).imePadding()) {
      LazyColumn(
        state = billListState,
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
        contentPadding = PaddingValues(
            top = 8.dp,
            bottom = if (keyboardVisible) 24.dp else if (giftMode) 180.dp else if (!orderMode && cart.isNotEmpty()) {
                when {
                    !paymentStepOpen -> 120.dp
                    isCredit && hasCreditPaymentReceived -> 360.dp
                    hasSplitEntries -> 320.dp
                    else -> 280.dp
                }
            } else 142.dp
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        item {
            ScreenHeader(
                if (orderMode) tr("Place an order", "ऑर्डर भेजें") else if (editingExistingBill) tr("Edit bill", "बिल संपादित करें") else if (giftMode) tr("Gift bill", "उपहार बिल") else tr("New bill", "नया बिल"),
                onBack,
                onClear = if (editingExistingBill) null else ({ showClearConfirmation = true }),
                clearAsIcon = true,
                trailingAction = if (giftEnabled && !orderMode && !editingExistingBill) ({
                    IconButton(onClick = {
                        giftCategoryDraft = giftCategory.ifBlank { "Staff gift" }
                        giftReasonDraft = giftReason
                        showGiftCelebration = true
                        showGiftDialog = true
                    }, enabled = !saving, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Rounded.Redeem, contentDescription = tr("Gift bill", "उपहार बिल"),
                            tint = if (giftMode) Color(0xFF0B6B63) else Ink, modifier = Modifier.size(26.dp))
                    }
                }) else null,
                clearEnabled = !editingExistingBill && !saving && (giftMode || customerName.isNotBlank() || customerPhone.isNotBlank() || customerEmail.isNotBlank() ||
                    customerAddress.isNotBlank() || cart.isNotEmpty() || paymentMode.isNotBlank() ||
                    discountValue.isNotBlank() || miscellaneousExtraValue.isNotBlank() || creditAmountReceived != "0" || creditPaymentMethod.isNotBlank()
                ),
                premiumActive = billWideAtCost,
                premiumEnabled = !saving && (canSellAllAtCost || billWideAtCost),
                onPremiumClick = if (orderMode) null else ({
                    if (billWideAtCost) onSellAllAtCost(false) else showPremiumConfirmation = true
                })
            )
        }
        if (!editingExistingBill) item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFFE8EEF4)
            ) {
                Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf(true to tr("Order", "ऑर्डर"), false to tr("Bill", "बिल")).forEach { (isOrder, label) ->
                        val selected = orderMode == isOrder
                        Surface(
                            modifier = Modifier.weight(1f).clickable(enabled = !saving) { if (!selected) onModeChange(isOrder) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) Color(0xFF173B63) else Color.Transparent
                        ) {
                            Text(
                                label,
                                modifier = Modifier.padding(vertical = 11.dp),
                                color = if (selected) Color.White else Ink,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
        item {
          Surface(
              modifier = Modifier.fillMaxWidth(),
              shape = RoundedCornerShape(18.dp),
              color = Color(0xFFF0F6FF),
              border = BorderStroke(1.dp, Color(0xFFD8E6F7))
          ) {
          if (customerReady) {
              Row(
                  Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp)
              ) {
                  Text("✓", color = Teal, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                  Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                      Text(customerName, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                      Row(
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.spacedBy(6.dp)
                      ) {
                          Text(customerPhone, color = Muted, fontSize = 14.sp, maxLines = 1)
                          if (walletBalanceLoading) {
                              Text("• " + tr("Wallet checking…", "वॉलेट जाँच रहे हैं…"), color = Teal, fontSize = 12.sp)
                          } else if (walletBalance != null) {
                              Surface(
                                  shape = RoundedCornerShape(6.dp),
                                  color = if (walletBalance > 0) Color(0xFFE8F5E9) else Color(0xFFF5F5F5)
                              ) {
                                  Row(
                                      Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                      verticalAlignment = Alignment.CenterVertically,
                                      horizontalArrangement = Arrangement.spacedBy(3.dp)
                                  ) {
                                      Icon(
                                          Icons.Rounded.AccountBalanceWallet,
                                          contentDescription = null,
                                          tint = if (walletBalance > 0) Color(0xFF2E7D32) else Muted,
                                          modifier = Modifier.size(13.dp)
                                      )
                                      Text(
                                          "₹$walletBalance",
                                          color = if (walletBalance > 0) Color(0xFF2E7D32) else Muted,
                                          fontSize = 12.sp,
                                          fontWeight = FontWeight.Bold
                                      )
                                  }
                              }
                          }
                      }
                  }
                  IconButton(onClick = {
                      keyboard?.hide()
                      focusManager.clearFocus()
                      savedCustomerQuery = ""
                      paymentStepOpen = false
                      cartExpanded = true
                      onPhone("")
                  }) {
                      Icon(Icons.Rounded.Edit, contentDescription = tr("Change customer", "ग्राहक बदलें"), tint = Ink)
                  }
              }
          } else {
          Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                tr("Customer phone", "ग्राहक का फ़ोन"),
                modifier = Modifier.clickable {
                    phoneFocusRequester.requestFocus()
                    keyboard?.show()
                },
                color = Ink,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = customerPhone,
                    onValueChange = onPhone,
                    modifier = Modifier
                        .weight(if (customerExists == true) 0.5f else 1f)
                        .focusRequester(phoneFocusRequester)
                        .bringIntoViewRequester(phoneBringIntoViewRequester)
                        .onFocusChanged { focusState ->
                            if (focusState.isFocused) screenScope.launch {
                                delay(320)
                                phoneBringIntoViewRequester.bringIntoView()
                                delay(120)
                                phoneBringIntoViewRequester.bringIntoView()
                                keyboard?.show()
                            }
                        },
                    placeholder = { Text(tr("Enter phone number", "फ़ोन नंबर लिखें")) },
                    singleLine = true,
                    readOnly = customerExists == true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 16.sp),
                    shape = RoundedCornerShape(14.dp),
                    trailingIcon = {
                        if (customerExists == true) {
                            IconButton(onClick = {
                                keyboard?.hide()
                                focusManager.clearFocus()
                                savedCustomerQuery = ""
                                paymentStepOpen = false
                                cartExpanded = true
                                onPhone("")
                            }) { Icon(Icons.Rounded.Edit, tr("Change customer", "ग्राहक बदलें")) }
                        } else {
                            IconButton(onClick = {
                                savedCustomerQuery = ""
                                showSavedCustomerPicker = true
                            }) { Icon(Icons.Rounded.Contacts, tr("Choose customer or contact", "ग्राहक या संपर्क चुनें")) }
                        }
                    }
                )
                if (customerExists == true) {
                    Surface(
                        modifier = Modifier.weight(0.5f).height(56.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = SoftGreen
                    ) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.AccountCircle, contentDescription = null, tint = Teal, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(5.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                                Text(customerName, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                if (walletBalance != null) {
                                    Text("👛 ₹$walletBalance", color = Color(0xFF2E7D32), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
            if (customerPhone.isBlank()) {
                Text(tr("Required to create bill", "बिल बनाने के लिए ज़रूरी"), color = Muted, fontSize = 14.sp)
            }
            if (customerSearching) Text(tr("Checking saved customers…", "सहेजे ग्राहक खोज रहे हैं…"), color = Muted, fontSize = 14.sp)
            if (customerExists == false && !customerSearching && !showNewCustomerDialog) {
                TextButton(onClick = { showNewCustomerDialog = true }, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)) {
                    Text(tr("Add customer details", "ग्राहक की जानकारी जोड़ें"), color = Teal, fontSize = 14.sp)
                }
            }
            if (customerMatches.isNotEmpty() && customerExists != true) {
                Spacer(Modifier.height(4.dp))
                Text(tr("Matching customers · tap to select", "मिलते-जुलते ग्राहक · चुनने के लिए दबाएँ"), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                customerMatches.forEach { match ->
                    Card(
                        onClick = {
                            keyboard?.hide()
                            focusManager.clearFocus()
                            onSelectCustomer(match)
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, Color(0xFFE1E8E7))
                    ) {
                        Column(Modifier.fillMaxWidth().padding(12.dp)) {
                            Text(match.name, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            val cachedWallet = WalletBalanceCache.load(context, CustomerCache.normalizePhone(match.phone))
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(match.phone, color = Teal, fontSize = 15.sp)
                                if (cachedWallet != null && cachedWallet.amount > 0) {
                                    Text("👛 ₹${cachedWallet.amount}", color = Color(0xFF2E7D32), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
            if (customerPhone.isBlank()) {
                if (customers.isNotEmpty()) {
                    Text(tr("Choose a saved customer", "सहेजे ग्राहक चुनें"), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = savedCustomerQuery,
                        onValueChange = { savedCustomerQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(tr("Search customers", "ग्राहक खोजें"), color = Muted) },
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 15.sp),
                        shape = RoundedCornerShape(12.dp)
                    )
                    if (selectableCustomers.isEmpty()) {
                        Text(tr("No matching customers", "कोई मिलता-जुलता ग्राहक नहीं"), color = Muted, fontSize = 14.sp)
                    } else {
                        Column(
                            Modifier.fillMaxWidth().heightIn(max = 250.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            selectableCustomers.forEach { customer ->
                                Surface(
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        keyboard?.hide()
                                        focusManager.clearFocus()
                                        savedCustomerQuery = ""
                                        onSelectCustomer(customer)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.White,
                                    border = BorderStroke(1.dp, Color(0xFFD8E6F7))
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(customer.name, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                            Text(customer.phone, color = Muted, fontSize = 13.sp, maxLines = 1)
                                        }
                                        Text("›", color = Teal, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Text(tr("No saved customers yet. Enter a phone number to add one.", "अभी कोई सहेजा ग्राहक नहीं है। नया ग्राहक जोड़ने के लिए फ़ोन नंबर लिखें।"), color = Muted, fontSize = 14.sp)
                }
            }
          }
          }
          }
        }
        if (orderMode || customerReady) item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFFF5F1FF),
                border = BorderStroke(1.dp, Color(0xFFBCC9DD))
            ) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (cart.isEmpty() || cartExpanded) {
                    Surface(
                        modifier = Modifier.fillMaxWidth().height(54.dp).clickable(enabled = customerReady, onClick = ::openProductPicker),
                        shape = RoundedCornerShape(13.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, Muted)
                    ) {
                        Row(Modifier.fillMaxSize().padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Search, contentDescription = null, tint = Ink)
                            Spacer(Modifier.width(10.dp))
                            Text(tr("Select cloths", "कपड़े चुनें"), Modifier.weight(1f), color = Muted, fontSize = 16.sp, maxLines = 1)
                            IconButton(onClick = onScan, enabled = customerReady, modifier = Modifier.size(46.dp)) {
                                Icon(Icons.Rounded.QrCode2, contentDescription = tr("Scan cloth QR", "कपड़े का QR स्कैन करें"), tint = Teal)
                            }
                        }
                    }
                    if (!customerReady && cart.isEmpty()) {
                        Text(
                            tr("Enter and confirm customer details first", "पहले ग्राहक की जानकारी भरकर पुष्टि करें"),
                            color = Muted,
                            fontSize = 13.sp
                        )
                    }
                    }
                    if (cart.isEmpty()) {
                        Surface(shape = RoundedCornerShape(13.dp), color = SoftBlue) {
                            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.ShoppingBag, null, tint = Ink)
                                Spacer(Modifier.width(10.dp))
                                Text(tr("No items added yet", "अभी कोई सामान नहीं जोड़ा गया"), fontSize = 16.sp, color = Ink)
                            }
                        }
                    } else {
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable { cartExpanded = !cartExpanded },
                            shape = RoundedCornerShape(13.dp),
                            color = if (cartExpanded) Color(0xFFF7F9FC) else SoftBlue,
                            border = BorderStroke(1.dp, Color(0xFFD9E3EE))
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(tr("${cart.size} products added", "${cart.size} सामान जोड़े"), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                    if (!cartExpanded) Text(tr("Tap to review or edit", "देखने या बदलने के लिए टैप करें"), color = Muted, fontSize = 12.sp)
                                }
                                Text("₹${total.coerceAtLeast(0)}", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Icon(
                                    Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = if (cartExpanded) tr("Collapse products", "सामान समेटें") else tr("Expand products", "सामान खोलें"),
                                    tint = Muted,
                                    modifier = Modifier.size(24.dp).rotate(if (cartExpanded) 180f else 0f)
                                )
                            }
                        }
                        if (cartExpanded) {
                        Divider(color = Color(0xFFDDE5E4))
                        cart.forEachIndexed { index, line ->
                            key(line.product.sku) {
                                if (index > 0) Divider(color = Color(0xFFE8EBF0))
                                Row(
                                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                BillClothThumbnail(
                                    line.product,
                                    imageLoader,
                                    Modifier.weight(1f).aspectRatio(1f).clickable { selectedProductDetails = line.product }
                                )
                                Column(Modifier.weight(2f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    val priceUnit = line.product.priceUnit()
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                line.product.name,
                                                modifier = Modifier.clickable { selectedProductDetails = line.product },
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 16.sp,
                                                color = Ink,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                listOf(line.product.sizeVariant, line.product.sku).filter { it.isNotBlank() }.joinToString(" · "),
                                                color = Muted,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Surface(
                                            modifier = Modifier.width(76.dp).then(
                                                if (!orderMode) Modifier.clickable {
                                                    sellAtCostDraft = line.sellAtCost
                                                    manualPriceDraft = (
                                                        if (line.sellAtCost) line.unitPriceBeforeCost ?: line.product.price
                                                        else line.unitPrice
                                                    ).toString()
                                                    val initialPrice = line.unitPrice.toString()
                                                    priceDraft = TextFieldValue(initialPrice, selection = TextRange(initialPrice.length))
                                                    editingPriceSku = line.product.sku
                                                } else Modifier
                                            ),
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (orderMode) Color(0xFFF3F6FA) else Color(0xFFEFF6FA),
                                            border = BorderStroke(1.dp, Color(0xFFD5DDE9))
                                        ) {
                                            Column(Modifier.padding(horizontal = 6.dp, vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text(tr("Price / ${unitShort(priceUnit)}", "कीमत / ${unitHindi(priceUnit)}"), color = Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(
                                                    "₹${line.unitPrice}${if (priceUnit == "PIECE") "" else "/${unitShort(priceUnit)}"}",
                                                    color = Ink,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 15.sp,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = { pendingRemoveItem = line },
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.DeleteOutline,
                                                contentDescription = tr("Remove item", "सामान हटाएँ"),
                                                tint = Color(0xFFB3261E),
                                                modifier = Modifier.size(51.dp)
                                            )
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            tr("Qty (${unitShort(line.product.quantityUnit())})", "मात्रा (${unitHindi(line.product.quantityUnit())})"),
                                            color = Muted,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Surface(
                                            shape = RoundedCornerShape(13.dp),
                                            color = Color.White,
                                            border = BorderStroke(1.dp, Color(0xFFD5DDE9))
                                        ) {
                                            CartQuantityControl(line, onQuantity, onSetQuantity, compact = true, stockLimit = !orderMode)
                                        }
                                        Spacer(Modifier.weight(1f))
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(tr("Final price", "अंतिम कीमत"), color = Muted, fontSize = 12.sp, maxLines = 1)
                                        Text("₹${cartLineAmount(line)}", color = Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, softWrap = false)
                                        }
                                    }
                                    if (!orderMode && line.requiresMeasuredQuantity()) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(tr("Total ${unitShort(priceUnit)}", "कुल ${unitHindi(priceUnit)}"), color = Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                            MeasuredQuantityControl(line, onSetMeasuredQuantity)
                                        }
                                    }
                                }
                                }
                            }
                        }
                        }
                    }
                    Surface(
                        modifier = Modifier.align(Alignment.End).size(50.dp).clickable(enabled = customerReady, onClick = ::openProductPicker),
                        shape = CircleShape,
                        color = if (customerReady) Color.White else Color(0xFFE9EDF2),
                        border = BorderStroke(2.dp, if (customerReady) Teal else Color(0xFFD4DAE2))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("+", color = if (customerReady) Teal else Muted, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 40.sp)
                        }
                    }
                }
            }
        }
        if (!orderMode && !giftMode && customerReady && cart.isNotEmpty()) item(key = "bill.discount") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFFFF8E8),
                    border = BorderStroke(1.dp, Color(0xFFE0E6EE))
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(tr("Price", "कीमत"), color = Ink, fontSize = 15.sp)
                            Spacer(Modifier.weight(1f))
                            Text("₹$subtotal", Modifier.width(92.dp), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
                        }
                        if (paymentStepOpen) {
                        if (!billWideAtCost) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(tr("Discount", "छूट"), color = Ink, fontSize = 15.sp)
                                Spacer(Modifier.width(7.dp))
                                IconButton(
                                    onClick = {
                                        discountDraft = discountValue
                                        showDiscountDialog = true
                                    },
                                    enabled = canApplyDiscount || discountEnabled,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = tr("Edit discount", "छूट बदलें"),
                                        tint = Teal,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                Text(
                                    "₹$discountAmount",
                                    Modifier.width(92.dp).clickable(enabled = canApplyDiscount || discountEnabled) {
                                        discountDraft = discountValue
                                        showDiscountDialog = true
                                    },
                                    color = if (discountAmount > 0) Color(0xFFB64B15) else Muted,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.End
                                )
                            }
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(tr("Extra", "अतिरिक्त"), color = Ink, fontSize = 15.sp)
                            Spacer(Modifier.width(7.dp))
                            IconButton(
                                onClick = {
                                    miscellaneousExtraDraft = miscellaneousExtraValue
                                    showMiscellaneousExtraDialog = true
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Edit,
                                    contentDescription = tr("Edit extra", "अतिरिक्त बदलें"),
                                    tint = Teal,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            Text(
                                "₹$miscellaneousExtraAmount",
                                Modifier.width(92.dp).clickable {
                                    miscellaneousExtraDraft = miscellaneousExtraValue
                                    showMiscellaneousExtraDialog = true
                                },
                                color = if (miscellaneousExtraAmount > 0) Teal else Muted,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.End
                            )
                        }
                        Divider(color = Color(0xFFE7EBF0), thickness = 1.dp)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(tr("Total", "कुल"), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            Text("₹${total.coerceAtLeast(0)}", Modifier.width(92.dp), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Teal, textAlign = TextAlign.End)
                        }
                        if (walletBalance != null && walletBalance > 0) {
                            Divider(color = Color(0xFFE7EBF0), thickness = 1.dp)
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, tint = Color(0xFF2E7D32), modifier = Modifier.size(16.dp))
                                    Text(tr("Available wallet balance", "उपलब्ध वॉलेट बैलेंस"), color = Color(0xFF2E7D32), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                }
                                Spacer(Modifier.weight(1f))
                                Text("₹$walletBalance", Modifier.width(92.dp), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2E7D32), textAlign = TextAlign.End)
                            }
                        }
                        }
                    }
                }
                if (paymentStepOpen && !validDiscount) Text(
                    tr("Discount cannot exceed ₹$maxDiscount or reduce the bill below cost.", "छूट ₹$maxDiscount से अधिक नहीं हो सकती और बिल लागत से कम नहीं होना चाहिए।"),
                    color = Color(0xFFB42318),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
      }
      if (!keyboardVisible && !creditAmountFocused) Column(
          Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Paper).padding(horizontal = 14.dp, vertical = 8.dp),
          verticalArrangement = Arrangement.spacedBy(5.dp)
      ) {
          if (giftMode && customerReady && cart.isNotEmpty()) {
              Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFE5F3EF), modifier = Modifier.fillMaxWidth()) {
                  Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                          Text(giftCategory, color = Ink, fontWeight = FontWeight.Bold)
                          Text(tr("Amount payable ₹0", "देय राशि ₹0"), color = Color(0xFF0B6B63), fontWeight = FontWeight.Bold)
                      }
                      if (giftReason.isNotBlank()) Text(giftReason, color = Muted, fontSize = 13.sp)
                  }
              }
              Button(onClick = onSave, enabled = !saving && connected && customerReady && validCart,
                  modifier = Modifier.fillMaxWidth().height(58.dp), shape = RoundedCornerShape(16.dp)) {
                  if (saving) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White)
                  else Icon(Icons.Rounded.Redeem, null)
                  Spacer(Modifier.width(8.dp))
                  Text(tr("Create gift bill", "उपहार बिल बनाएँ"), fontWeight = FontWeight.Bold, fontSize = 19.sp)
              }
          } else if (!giftMode && !orderMode && cart.isNotEmpty()) {
              if (!paymentStepOpen) {
                  Button(
                      onClick = {
                          onDiscountEnabled(false)
                          onMiscellaneousExtraEnabled(false)
                          onPaymentMode("")
                          onCreditAmountReceived("")
                          onCreditPaymentMethod("")
                          onSplitCashAmount("")
                          onSplitUpiAmount("")
                          onSplitCardAmount("")
                          onSplitWalletAmount("")
                          paymentStepOpen = true
                          cartExpanded = false
                      },
                      enabled = validCart && customerReady,
                      modifier = Modifier.fillMaxWidth().height(54.dp),
                      shape = RoundedCornerShape(14.dp)
                  ) {
                      Text(tr("Go to payment", "भुगतान पर जाएँ"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                  }
                  if (!customerReady) {
                      Text(
                          if (customerPhone.isBlank()) tr("Add a customer phone to continue", "आगे बढ़ने के लिए ग्राहक का फ़ोन जोड़ें")
                          else if (customerSearching || customerExists == null) tr("Checking customer details…", "ग्राहक की जानकारी जाँची जा रही है…")
                          else tr("Add the customer name to continue", "आगे बढ़ने के लिए ग्राहक का नाम जोड़ें"),
                          modifier = Modifier.align(Alignment.CenterHorizontally),
                          color = Muted,
                          fontSize = 13.sp
                      )
                  }
              } else {
              val walletSelected = splitWalletAmount.toIntOrNull()?.let { it > 0 } == true
              val previouslyAppliedWallet = if (editingExistingBill) splitWalletAmount.toIntOrNull() ?: 0 else 0
              val usableWalletBalance = (walletBalance ?: 0).plus(previouslyAppliedWallet).coerceAtLeast(0)
              Surface(
                  modifier = Modifier.fillMaxWidth(),
                  shape = RoundedCornerShape(13.dp),
                  color = if (walletSelected) Color(0xFFE8F5E9) else Color(0xFFF6F8FA),
                  border = BorderStroke(1.dp, if (walletSelected) Color(0xFF81C784) else Color(0xFFD9E3EE))
              ) {
                  Row(
                      Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(9.dp)
                  ) {
                      Icon(Icons.Rounded.AccountBalanceWallet, null, tint = if (walletSelected) Color(0xFF2E7D32) else Ink, modifier = Modifier.size(22.dp))
                      Text(
                          tr("Use wallet balance", "वॉलेट बैलेंस इस्तेमाल करें"),
                          modifier = Modifier.weight(1f),
                          color = Ink,
                          fontSize = 14.sp,
                          fontWeight = FontWeight.SemiBold,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis
                      )
                      Text(
                          when {
                              walletBalanceLoading -> tr("Checking…", "जाँच रहे हैं…")
                              walletBalance == null -> tr("Unavailable", "उपलब्ध नहीं")
                              else -> tr("₹$usableWalletBalance available", "₹$usableWalletBalance उपलब्ध")
                          },
                          color = Muted,
                          fontSize = 12.sp,
                          fontWeight = FontWeight.Medium,
                          maxLines = 1
                      )
                      Switch(
                          checked = walletSelected,
                          enabled = !walletBalanceLoading && usableWalletBalance > 0 && walletBalance != null,
                          onCheckedChange = { enabled ->
                              onSplitWalletAmount(if (enabled) minOf(usableWalletBalance, total.coerceAtLeast(0)).toString() else "")
                          }
                      )
                  }
              }
              Surface(
                  modifier = Modifier.fillMaxWidth(),
                  shape = RoundedCornerShape(14.dp),
                  color = Color(0xFFF0F4F8),
                  border = BorderStroke(1.dp, Color(0xFFD9E3EE))
              ) {
                  Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                      Text(tr("Payment", "भुगतान"), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                      Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                          val neutralPaymentColor = Color(0xFFE9EDF2)
                          val neutralPaymentBorder = Color(0xFFD4DAE2)
                          Surface(
                              modifier = Modifier.weight(1f).height(48.dp).clickable(onClick = { selectPaidInFull() }),
                              shape = RoundedCornerShape(12.dp),
                              color = if (paidStatusSelected) Color(0xFF1B5E20) else neutralPaymentColor,
                              border = BorderStroke(1.dp, if (paidStatusSelected) Color(0xFF1B5E20) else neutralPaymentBorder)
                          ) {
                              Box(contentAlignment = Alignment.Center) {
                                  Text(tr("Paid in full", "पूरा भुगतान"), color = if (paidStatusSelected) Color.White else Muted, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                              }
                          }
                          Surface(
                              modifier = Modifier.weight(1f).height(48.dp).clickable(onClick = { focusCreditAmount() }),
                              shape = RoundedCornerShape(12.dp),
                              color = if (isCredit) Color(0xFFB71C1C) else neutralPaymentColor,
                              border = BorderStroke(1.dp, if (isCredit) Color(0xFFB71C1C) else neutralPaymentBorder)
                          ) {
                              Box(contentAlignment = Alignment.Center) {
                                  Text(tr("Due / credit", "बाकी / उधार"), color = if (isCredit) Color.White else Muted, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                              }
                          }
                      }
                      if ((paidStatusSelected || isCredit) && hasSplitEntries) {
                          Row(
                              Modifier.fillMaxWidth(),
                              horizontalArrangement = Arrangement.spacedBy(6.dp)
                          ) {
                              listOf(
                                  Triple(tr("Cash", "नकद") to splitCashAmount, Color(0xFF9A5700), Color(0xFFFFF4D6)),
                                  Triple("UPI" to splitUpiAmount, Color(0xFF1565C0), Color(0xFFE3F2FD)),
                                  Triple(tr("Card", "कार्ड") to splitCardAmount, Color(0xFF7B1FA2), Color(0xFFF3E5F5)),
                                  Triple(tr("Wallet", "वॉलेट") to splitWalletAmount, Color(0xFF2E7D32), Color(0xFFE8F5E9))
                              ).forEach { (entry, methodColor, methodTint) ->
                                  val (method, amount) = entry
                                  Surface(
                                      modifier = Modifier.weight(1f),
                                      shape = RoundedCornerShape(10.dp),
                                      color = methodTint
                                  ) {
                                      Column(
                                          Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp),
                                          verticalArrangement = Arrangement.spacedBy(2.dp)
                                      ) {
                                          Text(method, color = methodColor, fontSize = 12.sp, maxLines = 1)
                                          Text(
                                              "₹${amount.toIntOrNull() ?: 0}",
                                              color = methodColor,
                                              fontSize = 15.sp,
                                              fontWeight = FontWeight.Bold,
                                              maxLines = 1
                                          )
                                      }
                                  }
                              }
                          }
                      }
                      if (isCredit) {
                          Surface(
                              modifier = Modifier.fillMaxWidth(),
                              shape = RoundedCornerShape(10.dp),
                              color = Color(0xFFFFEBEE)
                          ) {
                              Row(
                                  Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                                  horizontalArrangement = Arrangement.SpaceBetween,
                                  verticalAlignment = Alignment.CenterVertically
                              ) {
                                  Text(
                                      tr("Balance due", "बाकी उधार"),
                                      color = Color(0xFFB71C1C),
                                      fontSize = 13.sp,
                                      fontWeight = FontWeight.SemiBold
                                  )
                                  Text(
                                      "₹${(total - splitPaidNow).coerceAtLeast(0)}",
                                      color = Color(0xFFB71C1C),
                                      fontSize = 17.sp,
                                      fontWeight = FontWeight.ExtraBold
                                  )
                              }
                          }
                      }
                  }
              }
              }
          }
          if (!giftMode && (orderMode || paymentStepOpen)) {
              Text(submitHint, Modifier.padding(horizontal = 4.dp), fontSize = 13.sp, color = if (canSubmit) Teal else Muted, maxLines = 1)
              Button(
                  onClick = {
                      if (editingExistingBill) showSaveChangesConfirmation = true else onSave()
                  },
                  enabled = canSubmit,
                  modifier = Modifier.fillMaxWidth().height(58.dp),
                  shape = RoundedCornerShape(16.dp)
              ) {
                  if (saving) CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = Color.White)
                  else Icon(if (orderMode) Icons.Rounded.ShoppingBag else Icons.AutoMirrored.Rounded.ReceiptLong, null)
                  Spacer(Modifier.width(10.dp))
                  Text(if (orderMode) tr("Send order request", "ऑर्डर अनुरोध भेजें") else if (editingExistingBill) tr("Save changes", "बदलाव सहेजें") else tr("Create bill", "बिल बनाएँ"), fontSize = 19.sp, fontWeight = FontWeight.Bold)
              }
          }
      }
      if (showPremiumCelebration) PremiumCelebrationOverlay()
      if (showGiftCelebration) GiftCelebrationOverlay { showGiftCelebration = false }
    }
    if (showGiftDialog) {
        AlertDialog(
            onDismissRequest = { showGiftDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val reveal = remember { Animatable(0f) }
                    LaunchedEffect(Unit) {
                        reveal.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
                    }
                    Surface(shape = RoundedCornerShape(16.dp), color = Color(0xFFE5F3EF), modifier = Modifier.size(52.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Redeem, contentDescription = null, tint = Color(0xFF0B6B63),
                                modifier = Modifier.size(33.dp).graphicsLayer {
                                    val scale = 0.55f + 0.45f * reveal.value + 0.2f * sin(reveal.value * PI).toFloat()
                                    scaleX = scale
                                    scaleY = scale
                                    rotationZ = -18f * (1f - reveal.value)
                                })
                        }
                    }
                    Text(tr("Gift bill", "उपहार बिल"), color = Ink, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Staff gift", "Promotional gift", "Other gift").forEach { category ->
                        Row(Modifier.fillMaxWidth().clickable { giftCategoryDraft = category }, verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.RadioButton(selected = giftCategoryDraft == category, onClick = { giftCategoryDraft = category })
                            Text(category, color = Ink)
                        }
                    }
                    if (giftCategoryDraft == "Other gift") {
                        OutlinedTextField(giftReasonDraft, { giftReasonDraft = it.take(200) }, Modifier.fillMaxWidth(),
                            label = { Text(tr("Reason (optional)", "कारण (वैकल्पिक)")) })
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (billWideAtCost) onSellAllAtCost(false)
                    onGiftChange(giftCategoryDraft, if (giftCategoryDraft == "Other gift") giftReasonDraft.trim() else "")
                    showGiftDialog = false
                    paymentStepOpen = false
                    showPaymentDistributionDialog = false
                }) { Text(tr("Continue", "जारी रखें")) }
            },
            dismissButton = {
                TextButton(onClick = {
                    if (giftMode) onGiftChange("", "")
                    showGiftDialog = false
                }) { Text(if (giftMode) tr("Return to sale", "बिक्री पर लौटें") else tr("Cancel", "रद्द करें")) }
            }
        )
    }
    if (showPremiumConfirmation) {
        AlertDialog(
            onDismissRequest = { showPremiumConfirmation = false },
            title = { Text(tr("Set this bill as Premium?", "इस बिल को प्रीमियम बनाएं?"), color = Ink, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    tr(
                        "Every item will be sold at its cost price, and the bill discount will be turned off. Continue?",
                        "हर सामान उसकी लागत कीमत पर बेचा जाएगा और बिल की छूट बंद हो जाएगी। क्या जारी रखें?"
                    ),
                    color = Ink
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showPremiumConfirmation = false
                    if (giftMode) onGiftChange("", "")
                    onSellAllAtCost(true)
                    showPremiumCelebration = true
                }) { Text(tr("Continue", "जारी रखें"), color = Teal) }
            },
            dismissButton = {
                TextButton(onClick = { showPremiumConfirmation = false }) { Text(tr("Cancel", "रद्द करें"), color = Muted) }
            }
        )
    }
    if (showPaymentDistributionDialog) {
        val paymentIsValid = if (isCredit) validCreditAmount else validPaidAmount
        AlertDialog(
            onDismissRequest = {
                showPaymentDistributionDialog = false
                keyboard?.hide()
                focusManager.clearFocus()
            },
            title = {
                Text(
                    if (isCredit) tr("Payment distribution · Due / credit", "भुगतान वितरण · बाकी / उधार")
                    else tr("Payment distribution · Paid in full", "भुगतान वितरण · पूरा भुगतान"),
                    color = Ink,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    Modifier.heightIn(max = dialogContentMaxHeight).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFF1F5F9)) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(tr("Bill total", "बिल का कुल"), color = Muted, fontWeight = FontWeight.SemiBold)
                            Text("₹${total.coerceAtLeast(0)}", color = Ink, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    SplitPaymentFields(
                        splitCashAmount,
                        splitUpiAmount,
                        splitCardAmount,
                        onSplitCashAmount,
                        onSplitUpiAmount,
                        onSplitCardAmount,
                        cashModifier = Modifier
                            .focusRequester(creditAmountFocusRequester)
                            .onFocusChanged { state -> creditAmountFocused = state.isFocused }
                    )
                    if ((splitWalletAmount.toIntOrNull() ?: 0) > 0) {
                        Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFFE8F5E9)) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(tr("Wallet", "वॉलेट"), color = Color(0xFF2E7D32), fontWeight = FontWeight.SemiBold)
                                Text("₹${splitWalletAmount.toIntOrNull() ?: 0}", color = Color(0xFF2E7D32), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    val amountLeftToDistribute = (total - splitPaidNow).coerceAtLeast(0)
                    if (amountLeftToDistribute > 0) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = if (isCredit) Color(0xFFFFF3E0) else Color(0xFFE8F5E9)
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    if (isCredit) tr("Balance still due", "बाकी उधार") else tr("Amount left to distribute", "बाकी भुगतान राशि"),
                                    color = if (isCredit) Color(0xFF8D4B00) else Color(0xFF1B5E20),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "₹$amountLeftToDistribute",
                                    color = if (isCredit) Color(0xFF8D4B00) else Color(0xFF1B5E20),
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                    val paymentDistributionHint = when {
                            isCredit && validCreditAmount -> tr("₹$splitPaidNow received · ₹${(total - splitPaidNow).coerceAtLeast(0)} remains due", "₹$splitPaidNow प्राप्त · ₹${(total - splitPaidNow).coerceAtLeast(0)} बाकी")
                            isCredit && splitPaidNow >= total -> tr("For credit, the amount paid now must be less than ₹$total.", "उधार में अभी दी गई राशि ₹$total से कम होनी चाहिए।")
                            isCredit -> tr("Enter an amount greater than ₹0 and below ₹$total.", "₹0 से अधिक और ₹$total से कम राशि भरें।")
                            validPaidAmount -> null
                            splitPaidNow > total -> tr("Amounts exceed the bill total by ₹${splitPaidNow - total}.", "राशि बिल के कुल से ₹${splitPaidNow - total} अधिक है।")
                            else -> tr("Payment amounts must add up to ₹$total.", "भुगतान की कुल राशि ₹$total होनी चाहिए।")
                    }
                    paymentDistributionHint?.let { hint ->
                        Text(
                            hint,
                            color = if (paymentIsValid) Color(0xFF1B5E20) else Color(0xFFB3261E),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPaymentDistributionDialog = false
                        keyboard?.hide()
                        focusManager.clearFocus()
                    },
                    enabled = paymentIsValid
                ) { Text(tr("Done", "हो गया"), color = if (paymentIsValid) Teal else Muted) }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showPaymentDistributionDialog = false
                        keyboard?.hide()
                        focusManager.clearFocus()
                    }
                ) { Text(tr("Close", "बंद करें")) }
            }
        )
    }
    if (showSaveChangesConfirmation) {
        AlertDialog(
            onDismissRequest = { showSaveChangesConfirmation = false },
            title = { Text(tr("Save bill changes?", "बिल में बदलाव सहेजें?"), fontWeight = FontWeight.Bold) },
            text = { Text(tr("This will update the saved bill, stock, and customer balance.", "इससे सेव किया हुआ बिल, स्टॉक और ग्राहक का बकाया अपडेट होगा।")) },
            confirmButton = {
                TextButton(onClick = {
                    showSaveChangesConfirmation = false
                    onSave()
                }) { Text(tr("Save changes", "बदलाव सहेजें")) }
            },
            dismissButton = {
                TextButton(onClick = { showSaveChangesConfirmation = false }) { Text(tr("Keep editing", "संपादन जारी रखें")) }
            }
        )
    }
    pendingRemoveItem?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingRemoveItem = null },
            title = { Text(tr("Remove item?", "सामान हटाएँ?"), fontWeight = FontWeight.Bold) },
            text = { Text(tr("Remove ${item.product.name} from this bill?", "${item.product.name} को इस बिल से हटाएँ?")) },
            confirmButton = {
                TextButton(onClick = {
                    onRemoveCartItem(item.product.sku)
                    pendingRemoveItem = null
                }) { Text(tr("Remove", "हटाएँ"), color = Color(0xFFB3261E)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemoveItem = null }) { Text(tr("Cancel", "रद्द करें")) }
            }
        )
    }
    if (editingPriceSku != null && editingPriceLine != null) {
        val editedUnitPrice = priceDraft.text.toIntOrNull()
        val belowCost = editedUnitPrice != null && editedUnitPrice < editingPriceLine.product.costPrice
        val editedLineTotal = editedUnitPrice?.let { price ->
            lineAmount(price, editingPriceLine.quantity)
        }
        AlertDialog(
            onDismissRequest = {
                editingPriceSku = null
                keyboard?.hide()
                focusManager.clearFocus()
            },
            title = { Text(tr("Price per unit", "एक यूनिट की कीमत"), color = Ink, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    Modifier.heightIn(max = dialogContentMaxHeight).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(editingPriceLine.product.name, color = Muted, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(tr("Sell at cost price", "लागत कीमत पर बेचें"), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (editingPriceLine.product.costPrice > 0) tr("Sets price to ₹${editingPriceLine.product.costPrice} exactly", "कीमत ठीक ₹${editingPriceLine.product.costPrice} कर देगा")
                                else tr("Cost price is not set for this cloth", "इस कपड़े की लागत कीमत दर्ज नहीं है"),
                                color = Muted,
                                fontSize = 12.sp
                            )
                        }
                        Switch(
                            checked = sellAtCostDraft,
                            enabled = editingPriceLine.product.costPrice > 0,
                            onCheckedChange = { enabled ->
                                sellAtCostDraft = enabled
                                val nextPrice = if (enabled) editingPriceLine.product.costPrice.toString() else manualPriceDraft
                                priceDraft = TextFieldValue(nextPrice, selection = TextRange(nextPrice.length))
                            }
                        )
                    }
                    OutlinedTextField(
                        value = priceDraft,
                        onValueChange = { value ->
                            if (!sellAtCostDraft) {
                                val filtered = value.text.filter { it.isDigit() }
                                manualPriceDraft = filtered
                                priceDraft = value.copy(text = filtered)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().focusRequester(priceDialogFocusRequester),
                        placeholder = { Text(tr("Enter unit price (₹)", "यूनिट कीमत लिखें (₹)"), color = Muted) },
                        enabled = !sellAtCostDraft,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 20.sp),
                        shape = RoundedCornerShape(14.dp)
                    )
                    if (belowCost) {
                        Text(
                            tr("Price cannot be below cost (₹${editingPriceLine.product.costPrice}).", "कीमत लागत (₹${editingPriceLine.product.costPrice}) से कम नहीं हो सकती।"),
                            color = Color(0xFFB3261E), fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (editedLineTotal != null && editedLineTotal > 0) {
                        Text(tr("Final item price: ₹$editedLineTotal", "सामान की अंतिम कीमत: ₹$editedLineTotal"), color = Teal, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        editedUnitPrice?.let { onSetUnitPrice(editingPriceLine.product.sku, it, sellAtCostDraft) }
                        editingPriceSku = null
                        keyboard?.hide()
                        focusManager.clearFocus()
                    },
                    enabled = editedUnitPrice != null && editedUnitPrice > 0 && editedUnitPrice >= editingPriceLine.product.costPrice &&
                        (!sellAtCostDraft || editedUnitPrice == editingPriceLine.product.costPrice)
                ) { Text(tr("Update price", "कीमत बदलें")) }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        editingPriceSku = null
                        keyboard?.hide()
                        focusManager.clearFocus()
                    }
                ) { Text(tr("Cancel", "रद्द करें")) }
            }
        )
    }
    if (showDiscountDialog) {
        val draftAmount = discountDraft.toDoubleOrNull()?.roundToInt()
        val validDraft = discountDraft.toDoubleOrNull()?.let { amount ->
            cart.isNotEmpty() && amount >= 0 && draftAmount != null &&
                draftAmount <= maxDiscount && subtotal - draftAmount >= costSubtotal
        } == true
        AlertDialog(
            onDismissRequest = {
                showDiscountDialog = false
                keyboard?.hide()
                focusManager.clearFocus()
            },
            title = { Text(tr("Bill discount", "बिल में छूट"), color = Ink, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    Modifier.heightIn(max = dialogContentMaxHeight).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        tr(
                            "Enter a discount up to ₹$maxDiscount. The bill total cannot go below cost price.",
                            "₹$maxDiscount तक छूट लिखें। बिल का कुल लागत कीमत से कम नहीं हो सकता।"
                        ),
                        color = Muted,
                        fontSize = 14.sp
                    )
                    OutlinedTextField(
                        value = discountDraft,
                        onValueChange = { value ->
                            val filtered = value.filter { it.isDigit() || it == '.' }
                            if (filtered.count { it == '.' } <= 1) discountDraft = filtered
                        },
                        modifier = Modifier.fillMaxWidth().focusRequester(discountDialogFocusRequester),
                        placeholder = { Text(tr("Discount amount (₹)", "छूट की राशि (₹)"), color = Muted) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 20.sp),
                        shape = RoundedCornerShape(14.dp)
                    )
                    if (draftAmount != null && draftAmount > 0) {
                        Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFFFFF0E7)) {
                            Text(
                                tr("Discount: − ₹$draftAmount · New total: ₹${(subtotal - draftAmount).coerceAtLeast(0)} · Cost: ₹$costSubtotal", "छूट: − ₹$draftAmount · नया कुल: ₹${(subtotal - draftAmount).coerceAtLeast(0)} · लागत: ₹$costSubtotal"),
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                color = Color(0xFFB64B15),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (validDraft) {
                            onDiscountValue(discountDraft)
                            onDiscountEnabled(true)
                        }
                        showDiscountDialog = false
                        keyboard?.hide()
                        focusManager.clearFocus()
                    },
                    enabled = validDraft
                ) { Text(tr("Apply", "लागू करें")) }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showDiscountDialog = false
                        keyboard?.hide()
                        focusManager.clearFocus()
                    }
                ) { Text(tr("Cancel", "रद्द करें")) }
            }
        )
    }
    if (showMiscellaneousExtraDialog) {
        val extraAmount = miscellaneousExtraDraft.toIntOrNull()
        val validExtra = cart.isNotEmpty() && extraAmount != null && extraAmount > 0
        AlertDialog(
            onDismissRequest = {
                showMiscellaneousExtraDialog = false
                keyboard?.hide()
                focusManager.clearFocus()
            },
            title = { Text(tr("Extra", "अतिरिक्त"), color = Ink, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    Modifier.heightIn(max = dialogContentMaxHeight).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        tr("Add transport, packing, or other bill charges.", "बिल में परिवहन, पैकिंग या अन्य खर्च जोड़ें।"),
                        color = Muted,
                        fontSize = 14.sp
                    )
                    OutlinedTextField(
                        value = miscellaneousExtraDraft,
                        onValueChange = { value -> miscellaneousExtraDraft = value.filter(Char::isDigit) },
                        modifier = Modifier.fillMaxWidth().focusRequester(miscellaneousExtraFocusRequester),
                        placeholder = { Text(tr("Extra amount (₹)", "अतिरिक्त राशि (₹)"), color = Muted) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 20.sp),
                        shape = RoundedCornerShape(14.dp)
                    )
                    if (extraAmount != null && extraAmount > 0) {
                        Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFFEAF4F7)) {
                            Text(
                                tr("Extra: + ₹$extraAmount · New total: ₹${total - miscellaneousExtraAmount + extraAmount}", "अतिरिक्त: + ₹$extraAmount · नया कुल: ₹${total - miscellaneousExtraAmount + extraAmount}"),
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                color = Teal,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (validExtra) {
                            onMiscellaneousExtraValue(extraAmount.toString())
                            onMiscellaneousExtraEnabled(true)
                        }
                        showMiscellaneousExtraDialog = false
                        keyboard?.hide()
                        focusManager.clearFocus()
                    },
                    enabled = validExtra
                ) { Text(tr("Apply", "लागू करें")) }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showMiscellaneousExtraDialog = false
                        keyboard?.hide()
                        focusManager.clearFocus()
                    }
                ) { Text(tr("Cancel", "रद्द करें")) }
            }
        )
    }
    if (showSavedCustomerPicker) {
        val matchingCustomers = customers.filter {
            savedCustomerQuery.isBlank() ||
                it.name.contains(savedCustomerQuery, ignoreCase = true) ||
                it.phone.contains(savedCustomerQuery)
        }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showSavedCustomerPicker = false },
            title = { Text(tr("Choose customer", "ग्राहक चुनें"), color = Ink, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = savedCustomerQuery,
                        onValueChange = { savedCustomerQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(tr("Search saved customers", "सहेजे ग्राहक खोजें")) },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        shape = RoundedCornerShape(14.dp)
                    )
                    if (matchingCustomers.isEmpty()) {
                        Text(tr("No saved customers found.", "कोई सहेजा ग्राहक नहीं मिला।"), color = Muted)
                    } else {
                        LazyColumn(Modifier.heightIn(max = 220.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            itemsIndexed(matchingCustomers, key = { _, customer -> "saved:${customer.id}:${customer.phone}" }) { _, customer ->
                                Card(
                                    onClick = {
                                        onSelectCustomer(customer)
                                        showSavedCustomerPicker = false
                                        keyboard?.hide()
                                        focusManager.clearFocus()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, Color(0xFFE1E8E7))
                                ) {
                                    val cachedWallet = WalletBalanceCache.load(context, CustomerCache.normalizePhone(customer.phone))
                                    Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(customer.name, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                            Text(customer.phone, color = Teal, fontSize = 13.sp, maxLines = 1)
                                        }
                                        if (cachedWallet != null && cachedWallet.amount > 0) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = Color(0xFFE8F5E9)
                                            ) {
                                                Row(
                                                    Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.AccountBalanceWallet,
                                                        contentDescription = null,
                                                        tint = Color(0xFF2E7D32),
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                    Text(
                                                        "₹${cachedWallet.amount}",
                                                        color = Color(0xFF2E7D32),
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            showSavedCustomerPicker = false
                            onPickContact()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Contacts, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(tr("Choose from phone contacts", "फ़ोन संपर्कों से चुनें"))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSavedCustomerPicker = false }) { Text(tr("Close", "बंद करें")) }
            }
        )
    }
    if (showNewCustomerDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { if (!savingCustomer) showNewCustomerDialog = false },
            title = { Text(tr("Add customer", "ग्राहक जोड़ें"), color = Ink, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    Modifier.heightIn(max = dialogContentMaxHeight).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        tr("No saved customer found for $customerPhone. Add their details to continue.", "$customerPhone के लिए ग्राहक नहीं मिला। आगे बढ़ने के लिए जानकारी जोड़ें।"),
                        color = Muted,
                        fontSize = 14.sp
                    )
                    OutlinedTextField(
                        value = customerName,
                        onValueChange = onName,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(tr("Customer name", "ग्राहक का नाम")) },
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 17.sp),
                        shape = RoundedCornerShape(14.dp)
                    )
                    OutlinedTextField(
                        value = customerEmail,
                        onValueChange = onCustomerEmail,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(tr("Email (optional)", "ईमेल (वैकल्पिक)")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 16.sp),
                        shape = RoundedCornerShape(14.dp)
                    )
                    OutlinedTextField(
                        value = customerAddress,
                        onValueChange = onCustomerAddress,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(tr("City or address (optional)", "शहर या पता (वैकल्पिक)")) },
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 16.sp),
                        shape = RoundedCornerShape(14.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = onSaveCustomer,
                    enabled = customerName.isNotBlank() && !savingCustomer
                ) { Text(if (savingCustomer) tr("Saving…", "सहेज रहे हैं…") else tr("Save customer", "ग्राहक सहेजें")) }
            },
            dismissButton = {
                TextButton(onClick = { showNewCustomerDialog = false }, enabled = !savingCustomer) { Text(tr("Cancel", "रद्द करें")) }
            }
        )
    }
    if (showClearConfirmation) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showClearConfirmation = false },
            title = { Text(if (orderMode) tr("Clear order request?", "ऑर्डर अनुरोध साफ़ करें?") else tr("Clear bill?", "बिल साफ़ करें?")) },
            text = { Text(tr("This will remove the current entries and saved draft.", "इससे मौजूदा जानकारी और सेव किया हुआ ड्राफ़्ट हट जाएगा।")) },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirmation = false
                    showDiscountDialog = false
                    showNewCustomerDialog = false
                    showSavedCustomerPicker = false
                    editingPriceSku = null
                    promptedCustomerPhone = ""
                    keyboard?.hide()
                    focusManager.clearFocus()
                    onClear()
                }) { Text(tr("Clear form", "फ़ॉर्म साफ़ करें")) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmation = false }) { Text(tr("Keep editing", "एडिट जारी रखें")) }
            }
        )
    }
    if (showCreditAmountExceededDialog) {
        AlertDialog(
            onDismissRequest = { showCreditAmountExceededDialog = false },
            title = { Text(tr("Amount exceeded", "राशि सीमा से अधिक"), color = Ink, fontWeight = FontWeight.Bold) },
            text = { Text(tr("The amount paid now cannot exceed the bill total of ₹$total.", "अभी भुगतान की राशि बिल की कुल राशि ₹$total से अधिक नहीं हो सकती।"), color = Ink) },
            confirmButton = {
                TextButton(onClick = { showCreditAmountExceededDialog = false }) { Text(tr("Okay", "ठीक है")) }
            }
        )
    }
    selectedProductDetails?.let { product ->
        val quantityInBill = cart.firstOrNull { it.product.sku == product.sku }?.quantity ?: 0.0
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { selectedProductDetails = null },
            title = { Text(tr("Cloth details", "कपड़े की जानकारी"), color = Ink, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(product.name, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Divider(color = Color(0xFFDDE5E4))
                    DetailLine(tr("Cloth ID", "कपड़े की आईडी"), product.sku)
                    DetailLine(tr("Category", "श्रेणी"), com.shop.salesapp.ui.theme.englishCategory(product.category))
                    val priceUnit = product.quantityUnit()
                    DetailLine(tr(unitPriceEnglish(priceUnit), unitPriceHindi(priceUnit)), "₹${product.price}${if (priceUnit == "PIECE") "" else "/${unitShort(priceUnit)}"}")
                    DetailLine(tr("In this bill", "इस बिल में मात्रा"), formatQuantity(quantityInBill) + " ${tr(unitEnglish(product.quantityUnit()), unitHindi(product.quantityUnit()))}")
                    val selectedLine = cart.firstOrNull { it.product.sku == product.sku }
                    DetailLine(tr("Line total", "कुल कीमत"), "₹${selectedLine?.let(::cartLineAmount) ?: 0}")
                    DetailLine(tr("Available stock", "उपलब्ध स्टॉक"), formatQuantity(product.stock) + " ${tr(unitEnglish(product.quantityUnit()), unitHindi(product.quantityUnit()))}")
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedProductDetails = null }) { Text(tr("Close", "बंद करें")) }
            }
        )
    }
}

@Composable
private fun SplitPaymentFields(
    cash: String,
    upi: String,
    card: String,
    onCash: (String) -> Unit,
    onUpi: (String) -> Unit,
    onCard: (String) -> Unit,
    cashModifier: Modifier = Modifier
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(Triple("Cash", cash, onCash), Triple("UPI", upi, onUpi), Triple("Card", card, onCard)).forEach { (label, value, onChange) ->
            val amountColor = when (label) {
                "Cash" -> Color(0xFF9A5700)
                "UPI" -> Color(0xFF1565C0)
                else -> Color(0xFF7B1FA2)
            }
            val amountTint = when (label) {
                "Cash" -> Color(0xFFFFF4D6)
                "UPI" -> Color(0xFFE3F2FD)
                else -> Color(0xFFF3E5F5)
            }
            OutlinedTextField(
                value = value,
                onValueChange = { onChange(it.filter(Char::isDigit)) },
                modifier = Modifier.weight(1f).then(if (label == "Cash") cashModifier else Modifier),
                placeholder = { Text(label, fontSize = 14.sp) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                textStyle = androidx.compose.ui.text.TextStyle(
                    fontSize = 18.sp,
                    color = if (value.isNotBlank()) amountColor else Ink,
                    fontWeight = if (value.isNotBlank()) FontWeight.Bold else FontWeight.Normal
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = amountTint,
                    unfocusedContainerColor = amountTint,
                    focusedBorderColor = amountColor,
                    unfocusedBorderColor = amountColor.copy(alpha = 0.65f),
                    cursorColor = amountColor
                ),
                shape = RoundedCornerShape(12.dp)
            )
        }
    }
}

@Composable
private fun PremiumCelebrationOverlay() {
    val sparkle = rememberInfiniteTransition()
    val pulse by sparkle.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(420), repeatMode = RepeatMode.Reverse)
    )
    val rotation by sparkle.animateFloat(
        initialValue = -7f,
        targetValue = 7f,
        animationSpec = infiniteRepeatable(tween(650), repeatMode = RepeatMode.Reverse)
    )
    val twinkle by sparkle.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(360), repeatMode = RepeatMode.Reverse)
    )
    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.10f)),
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(240.dp), contentAlignment = Alignment.Center) {
            Icon(
                Icons.Rounded.Star,
                contentDescription = null,
                tint = Color(0xFFFFC107).copy(alpha = 0.92f),
                modifier = Modifier.size(156.dp).graphicsLayer(scaleX = pulse, scaleY = pulse, rotationZ = rotation)
            )
            Icon(
                Icons.Rounded.StarOutline,
                contentDescription = null,
                tint = Color(0xFFFFE082).copy(alpha = twinkle),
                modifier = Modifier.align(Alignment.TopStart).size(42.dp).graphicsLayer(rotationZ = -rotation)
            )
            Icon(
                Icons.Rounded.Star,
                contentDescription = null,
                tint = Color.White.copy(alpha = twinkle),
                modifier = Modifier.align(Alignment.TopEnd).size(32.dp).graphicsLayer(scaleX = pulse, scaleY = pulse)
            )
            Icon(
                Icons.Rounded.StarOutline,
                contentDescription = null,
                tint = Color(0xFFFFE082).copy(alpha = twinkle),
                modifier = Modifier.align(Alignment.BottomStart).size(34.dp).graphicsLayer(rotationZ = rotation)
            )
            Icon(
                Icons.Rounded.Star,
                contentDescription = null,
                tint = Color.White.copy(alpha = twinkle),
                modifier = Modifier.align(Alignment.BottomEnd).size(44.dp).graphicsLayer(scaleX = pulse, scaleY = pulse)
            )
            Text(
                tr("PREMIUM", "प्रीमियम"),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp),
                color = Color(0xFF684900),
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}


@Composable
private fun GiftCelebrationOverlay(onFinished: () -> Unit) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(durationMillis = 1900, easing = LinearEasing))
        onFinished()
    }
    val elapsed = progress.value
    val opacity = (1f - ((elapsed - 0.74f) / 0.26f).coerceIn(0f, 1f))
    val pop = (elapsed / 0.25f).coerceIn(0f, 1f)
    val iconScale = 0.45f + 0.55f * pop + 0.2f * sin(pop * PI).toFloat()
    val palette = listOf(Color(0xFF0B6B63), Color(0xFFFFC107), Color(0xFFF06C4D), Color(0xFF478CDC), Color(0xFFE36AA5))
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            // Emit across the whole screen so confetti remains visible around
            // the modal dialog, including its top, bottom, and side margins.
            repeat(48) { index ->
                val phase = ((elapsed - (index % 6) * 0.018f) / 0.85f).coerceIn(0f, 1f)
                val lane = index % 12
                val row = index / 12
                val startX = size.width * (0.08f + lane * 0.076f)
                val drift = sin((phase * 2f + index) * PI).toFloat() * size.width * 0.045f
                val startY = size.height * (-0.12f + row * 0.18f)
                val position = Offset(startX + drift, startY + size.height * phase * 0.75f)
                val tint = palette[index % palette.size].copy(alpha = opacity)
                val angle = (index * 0.8f + phase * 5f)
                if (index % 3 == 0) {
                    val length = 10.dp.toPx()
                    drawLine(tint, position,
                        position + Offset(cos(angle) * length, sin(angle) * length),
                        strokeWidth = 4.dp.toPx())
                } else {
                    drawCircle(tint, radius = (if (index % 2 == 0) 4.dp else 5.dp).toPx(), center = position)
                }
            }
        }
        Surface(
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 74.dp).size(96.dp).graphicsLayer {
                alpha = opacity
                scaleX = iconScale
                scaleY = iconScale
                rotationZ = 12f * sin(pop * PI).toFloat()
            },
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFFE5F3EF)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Redeem, contentDescription = null, tint = Color(0xFF0B6B63), modifier = Modifier.size(64.dp))
            }
        }
    }
}
