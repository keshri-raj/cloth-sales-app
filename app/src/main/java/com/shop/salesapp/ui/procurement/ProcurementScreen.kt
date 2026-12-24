package com.shop.salesapp.ui.procurement

import android.app.DatePickerDialog
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shop.salesapp.data.local.ProcurementDraft
import com.shop.salesapp.data.local.ProcurementDraftCache
import com.shop.salesapp.data.remote.*
import com.shop.salesapp.ui.common.ScreenHeader
import com.shop.salesapp.ui.bill.CartQuantityControl
import com.shop.salesapp.ui.model.CartLine
import com.shop.salesapp.ui.product.AddProductScreen
import com.shop.salesapp.ui.product.CatalogProductRow
import com.shop.salesapp.ui.product.PriceAssistantDialog
import com.shop.salesapp.ui.product.PriceAssistantIcon
import com.shop.salesapp.ui.product.PriceTarget
import com.shop.salesapp.ui.product.calculatePrice
import com.shop.salesapp.ui.model.formatQuantity
import com.shop.salesapp.ui.model.priceUnit
import com.shop.salesapp.ui.model.quantityUnit
import com.shop.salesapp.ui.model.unitShort
import com.shop.salesapp.ui.theme.Ink
import com.shop.salesapp.ui.theme.Muted
import com.shop.salesapp.ui.theme.SoftBlue
import com.shop.salesapp.ui.theme.tr
import com.shop.salesapp.ui.theme.clothCategories
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private enum class PurchaseStep { SUPPLIER, ITEMS, REVIEW }

private fun money(value: Double): String = "₹${BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()}"
private fun priceNumber(value: String): Double? = value.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
private fun validQuantity(value: Double?, unit: String): Boolean = value != null && value > 0 && value <= 100000 &&
    kotlin.math.abs(value * 1000 - kotlin.math.round(value * 1000)) < 0.000001 && (unit != "PIECE" || value % 1 == 0.0)

internal fun toggleProcurementSelection(selectedLines: MutableList<PurchaseLine>, candidate: PurchaseLine) {
    val candidateSku = candidate.sku.ifBlank { candidate.sourceSku }
    val existingIndex = selectedLines.indexOfFirst { (it.sku.ifBlank { it.sourceSku }) == candidateSku }
    if (existingIndex < 0) {
        selectedLines.add(candidate)
    } else if (selectedLines[existingIndex].mapExistingStock == candidate.mapExistingStock) {
        selectedLines.removeAt(existingIndex)
    } else {
        selectedLines[existingIndex] = candidate
    }
}

internal fun uniqueProcurementLines(lines: List<PurchaseLine>): List<PurchaseLine> {
    val seen = mutableSetOf<String>()
    return lines.filter { line ->
        val sku = line.sku.ifBlank { line.sourceSku }
        sku.isBlank() || seen.add(sku)
    }
}

internal fun addUniqueProcurementLines(existingLines: MutableList<PurchaseLine>, selectedLines: List<PurchaseLine>) {
    val combinedLines = existingLines.toList() + selectedLines
    existingLines.clear()
    existingLines.addAll(uniqueProcurementLines(combinedLines))
}

internal data class LandedPurchaseLine(val transportation: BigDecimal, val unitCost: BigDecimal, val sellingPrice: Long)

internal fun allocatePurchaseTransportation(lines: List<PurchaseLine>, transportation: BigDecimal): List<LandedPurchaseLine> {
    val values = lines.map { BigDecimal.valueOf(it.lineTotal) }
    val total = values.fold(BigDecimal.ZERO, BigDecimal::add)
    val eligible = lines.indices.filter { index ->
        val line = lines[index]
        (if (line.unit == line.pricingUnit) line.quantity else line.measureQuantity) > 0
    }
    val weights = if (total.signum() > 0) values else lines.indices.map { if (it in eligible) BigDecimal.ONE else BigDecimal.ZERO }
    val denominator = weights.fold(BigDecimal.ZERO, BigDecimal::add)
    var cumulative = BigDecimal.ZERO
    var allocated = BigDecimal.ZERO
    return lines.mapIndexed { index, line ->
        cumulative += weights[index]
        val next = if (denominator.signum() > 0) transportation.multiply(cumulative).divide(denominator, 2, RoundingMode.HALF_UP) else BigDecimal.ZERO
        val share = next - allocated
        allocated = next
        val basis = BigDecimal.valueOf(if (line.unit == line.pricingUnit) line.quantity else line.measureQuantity)
        val perUnit = if (basis.signum() > 0) share.divide(basis, 8, RoundingMode.HALF_UP) else BigDecimal.ZERO
        val roundedCost = (BigDecimal.valueOf(line.unitCost) + perUnit).setScale(0, RoundingMode.CEILING)
        val roundedSelling = (BigDecimal.valueOf(line.sellingPrice.toLong()) + perUnit).setScale(0, RoundingMode.CEILING).longValueExact()
        LandedPurchaseLine(share, roundedCost, roundedSelling)
    }
}

@Composable
internal fun ProcurementScreen(
    padding: PaddingValues,
    products: List<Product>,
    initialOverview: ProcurementOverview?,
    localSuppliers: List<Supplier>,
    loadInvoicePhoto: suspend (String) -> ByteArray?,
    onTakeProductPhoto: ((String, Bitmap) -> Unit) -> Unit,
    onChooseProductPhoto: ((String, Bitmap) -> Unit) -> Unit,
    imageLoader: suspend (String) -> ByteArray?,
    createLocalSupplier: suspend (String, String) -> Supplier,
    loadOverview: suspend () -> ProcurementOverview,
    savePurchase: suspend (PurchaseRequest) -> PurchaseResult,
    deletePurchase: suspend (String) -> Unit,
    onScan: ((String) -> Unit) -> Unit,
    onBack: () -> Unit,
    onSaved: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val restoredDraft = remember(context) { ProcurementDraftCache.load(context) }
    var overview by remember { mutableStateOf(initialOverview ?: ProcurementOverview(emptyList(), emptyList())) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var step by remember { mutableStateOf(restoredDraft?.step?.let { runCatching { PurchaseStep.valueOf(it) }.getOrNull() } ?: PurchaseStep.SUPPLIER) }
    var supplier by remember { mutableStateOf(restoredDraft?.supplier) }
    var supplierQuery by remember { mutableStateOf(restoredDraft?.supplierQuery.orEmpty()) }
    var newSupplier by remember { mutableStateOf(false) }
    var savingSupplier by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<PurchaseSummary?>(null) }
    var deletingPurchase by remember { mutableStateOf(false) }
    var deletePurchaseError by remember { mutableStateOf<String?>(null) }
    val genericDeleteError = tr("Could not delete purchase history.", "खरीद इतिहास नहीं हट सका।")
    var confirmDiscard by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf(restoredDraft?.picker ?: false) }
    var mapExistingStock by remember { mutableStateOf(restoredDraft?.mapExistingStock ?: false) }
    var newProductForm by remember { mutableStateOf(false) }
    var itemQuery by remember { mutableStateOf(restoredDraft?.itemQuery.orEmpty()) }
    var editLine by remember { mutableStateOf<PurchaseLine?>(null) }
    var editIndex by remember { mutableIntStateOf(-1) }
    var priceEdit by remember { mutableStateOf<Pair<Int, PriceTarget>?>(null) }
    var measureEditIndex by remember { mutableIntStateOf(-1) }
    var variantProduct by remember { mutableStateOf<Product?>(null) }
    val pendingLines = remember { mutableStateListOf<PurchaseLine>().apply { addAll(restoredDraft?.pendingLines.orEmpty()) } }
    val lines = remember { mutableStateListOf<PurchaseLine>().apply { addAll(uniqueProcurementLines(restoredDraft?.lines.orEmpty())) } }
    var invoiceDate by remember { mutableStateOf(restoredDraft?.supplierInvoiceDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now(ZoneId.of("Asia/Kolkata"))) }
    var invoiceImageBase64 by remember { mutableStateOf(restoredDraft?.invoiceImageBase64.orEmpty()) }
    var invoicePhoto by remember { mutableStateOf<Bitmap?>(null) }
    var viewedInvoice by remember { mutableStateOf<String?>(null) }
    var transportationText by remember { mutableStateOf(restoredDraft?.transportationText.orEmpty()) }
    var transportationPaidSeparately by remember { mutableStateOf(restoredDraft?.transportationPaidSeparately ?: false) }
    var transportationPaymentMethod by remember { mutableStateOf(restoredDraft?.transportationPaymentMethod.orEmpty()) }
    var supplierDiscountText by remember { mutableStateOf(restoredDraft?.supplierDiscountText.orEmpty()) }
    var paid by remember { mutableStateOf(restoredDraft?.paid.orEmpty()) }
    var method by remember { mutableStateOf(restoredDraft?.method.orEmpty()) }
    var saving by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf<PurchaseResult?>(null) }
    val requestId = remember { restoredDraft?.requestId ?: UUID.randomUUID().toString() }
    val merchandiseTotal = lines.sumOf { BigDecimal.valueOf(it.lineTotal) }
    val transportation = if (transportationText.isBlank()) BigDecimal.ZERO else transportationText.toBigDecimalOrNull()
        ?.takeIf { it.signum() >= 0 && it <= BigDecimal("100000000") && it.stripTrailingZeros().scale() <= 2 }
    val landedLines = allocatePurchaseTransportation(lines, transportation ?: BigDecimal.ZERO)
    val supplierDiscount = if (supplierDiscountText.isBlank()) BigDecimal.ZERO else supplierDiscountText.toBigDecimalOrNull()
        ?.takeIf { it.signum() >= 0 && it <= BigDecimal("100000000") && it.stripTrailingZeros().scale() <= 2 }
    val discountValid = supplierDiscount != null && supplierDiscount <= merchandiseTotal
    val discountAmount = supplierDiscount ?: BigDecimal.ZERO
    val total = (merchandiseTotal + (transportation ?: BigDecimal.ZERO) - discountAmount).toDouble()
    val landedPricesValid = landedLines.all { it.unitCost <= BigDecimal("100000000") && it.sellingPrice <= Int.MAX_VALUE }
    val supplierTotal = if (transportationPaidSeparately) (merchandiseTotal - discountAmount).toDouble() else total
    val amount = if (paid.isBlank()) 0.0 else priceNumber(paid)
    LaunchedEffect(refresh) {
        loading = true
        error = null
        try { overview = loadOverview() }
        catch (cancel: CancellationException) { throw cancel }
        catch (failure: Exception) { error = failure.message ?: "Could not load procurement." }
        finally { loading = false }
    }
    LaunchedEffect(
        requestId, supplier, step, picker, mapExistingStock, itemQuery,
        pendingLines.toList(), lines.toList(), supplierQuery, transportationText,
        transportationPaidSeparately, transportationPaymentMethod, supplierDiscountText,
        paid, method, invoiceDate, invoiceImageBase64, saved?.number
    ) {
        if (saved != null) {
            ProcurementDraftCache.clear(context)
        } else {
            ProcurementDraftCache.save(
                context,
                ProcurementDraft(
                    requestId = requestId,
                    supplier = supplier,
                    step = step.name,
                    picker = picker,
                    mapExistingStock = mapExistingStock,
                    itemQuery = itemQuery,
                    pendingLines = pendingLines.toList(),
                    lines = lines.toList(),
                    supplierQuery = supplierQuery,
                    transportationText = transportationText,
                    transportationPaidSeparately = transportationPaidSeparately,
                    transportationPaymentMethod = transportationPaymentMethod,
                    supplierDiscountText = supplierDiscountText,
                    paid = paid,
                    method = method,
                    supplierInvoiceDate = invoiceDate.toString(),
                    invoiceImageBase64 = invoiceImageBase64
                )
            )
        }
    }
    fun goBack() {
        when (step) {
            PurchaseStep.SUPPLIER -> if (lines.isEmpty()) onBack() else confirmDiscard = true
            PurchaseStep.ITEMS -> step = PurchaseStep.SUPPLIER
            PurchaseStep.REVIEW -> step = PurchaseStep.ITEMS
        }
    }
    BackHandler { if (!saving && saved == null) goBack() }
    fun selectSupplier(value: Supplier) {
        supplier = value
        step = PurchaseStep.ITEMS
        itemQuery = ""
        picker = true
    }
    if (newProductForm) {
        BackHandler {
            newProductForm = false
            variantProduct = null
        }
        ProcurementNewProductForm(
            padding = padding,
            initialName = variantProduct?.name ?: itemQuery.trim(),
            parentProduct = variantProduct,
            products = products,
            lines = lines,
            onTakePhoto = onTakeProductPhoto,
            onChoosePhoto = onChooseProductPhoto,
            onBack = {
                newProductForm = false
                variantProduct = null
            },
            onAdd = { line ->
                lines.add(line)
                newProductForm = false
                variantProduct = null
                picker = false
            }
        )
        return
    }
    if (picker) {
        val matches = remember(itemQuery, products) { similarCatalogProducts(itemQuery, products) }
        fun createLine(product: Product, variant: Boolean): PurchaseLine {
            return PurchaseLine(if (variant) "" else product.sku, product.name,
                if (variant) "" else product.sizeVariant, product.category, product.quantityUnit(), product.priceUnit(),
                1.0, 0.0, product.lastPurchaseRate ?: product.costPrice.toDouble(), product.baseSellingPrice ?: product.price, sourceSku = if (variant) product.sku else "",
                originalSellingPrice = if (variant) null else product.price, fractionalQuantity = product.fractionalQuantity,
                mapExistingStock = mapExistingStock && !variant)
        }
        fun toggleLine(product: Product, variant: Boolean) {
            val line = createLine(product, variant)
            toggleProcurementSelection(pendingLines, line)
        }
        fun startSelected() {
            if (pendingLines.isEmpty()) {
                picker = false
                return
            }
            addUniqueProcurementLines(lines, pendingLines)
            pendingLines.clear()
            picker = false
        }
        fun closePicker() {
            pendingLines.clear()
            picker = false
        }
        BackHandler { closePicker() }
        val receivedSelectionCount = pendingLines.count { !it.mapExistingStock }
        val mappedSelectionCount = pendingLines.count { it.mapExistingStock }
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp)) {
            Spacer(Modifier.height(10.dp))
            ScreenHeader(
                tr("Catalogue", "कैटलॉग"),
                onBack = { closePicker() },
                trailingAction = {
                    Button(
                        onClick = { variantProduct = null; newProductForm = true },
                        enabled = !mapExistingStock,
                        modifier = Modifier.height(36.dp),
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF087236))
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(tr("New product", "नया सामान"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            )
            OutlinedTextField(
                itemQuery,
                { itemQuery = it },
                Modifier.fillMaxWidth().height(48.dp),
                placeholder = { Text(tr("Name, variant or SKU", "नाम, वेरिएंट या SKU"), fontSize = 14.sp) },
                trailingIcon = { IconButton(onClick = { onScan { itemQuery = it } }) { Icon(Icons.Rounded.QrCode2, tr("Scan SKU", "SKU स्कैन करें")) } },
                singleLine = true
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp).height(36.dp)
                    .background(Color(0xFFE7E8EA), RoundedCornerShape(12.dp)).padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Surface(
                    Modifier.weight(1f).fillMaxHeight().clickable { mapExistingStock = false },
                    shape = RoundedCornerShape(10.dp),
                    color = if (!mapExistingStock) Color(0xFF087236) else Color.Transparent
                ) { Box(contentAlignment = Alignment.Center) { Text(tr("Receive stock", "स्टॉक लें"), color = if (!mapExistingStock) Color.White else Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) } }
                Surface(
                    Modifier.weight(1f).fillMaxHeight().clickable { mapExistingStock = true },
                    shape = RoundedCornerShape(10.dp),
                    color = if (mapExistingStock) Color(0xFF087236) else Color.Transparent
                ) { Box(contentAlignment = Alignment.Center) { Text(tr("Map opening stock", "मौजूदा स्टॉक दर्ज करें"), color = if (mapExistingStock) Color.White else Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) } }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "${matches.size} ${tr("items", "सामान")}",
                    color = Muted,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    "${pendingLines.size} ${tr("selected", "चुने")} · $receivedSelectionCount ${tr("receive", "रिसीव")} · $mappedSelectionCount ${tr("mapped", "मैप")}",
                    color = Muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                items(matches, key = { it.sku }) { product ->
                    CatalogProductRow(
                        product = product,
                        imageLoader = imageLoader,
                        selectionMode = false,
                        selected = false,
                        labelCopies = 1,
                        isAdministrator = true,
                        onLabelCopiesChange = {},
                        onToggleSelection = {},
                        onDetails = { toggleLine(product, false) },
                        onShowQr = {},
                        onAddStock = { toggleLine(product, false) },
                        onRequestRestock = {},
                        actionLabel = tr("Stock", "स्टॉक"),
                        showStockAndQr = false,
                        onAddVariant = if (mapExistingStock) null else ({
                            variantProduct = product
                            newProductForm = true
                        }),
                        stockSelected = pendingLines.any { it.sku == product.sku && !it.mapExistingStock && it.sourceSku.isBlank() },
                        mappedSelected = pendingLines.any { it.sku == product.sku && it.mapExistingStock },
                        activeMapMode = mapExistingStock,
                        variantSelected = false,
                        showLeftCheckbox = true
                    )
                }
            }
            Button(onClick = { startSelected() }, modifier = Modifier.fillMaxWidth().height(44.dp).padding(bottom = 4.dp),
                shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF087236)), contentPadding = PaddingValues(0.dp)) {
                Text(if (pendingLines.isEmpty()) tr("Done", "हो गया") else "${tr("Add selected", "चुने हुए जोड़ें")} (${pendingLines.size})")
            }
        }
        return
    }
    Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(8.dp))
        ScreenHeader(
            if (step == PurchaseStep.REVIEW) tr("Review purchase", "खरीद की समीक्षा") else tr("New purchase", "नई खरीद"),
            onBack = { if (!saving) goBack() }
        )
        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 8.dp))
        }
        when (step) {
            PurchaseStep.SUPPLIER -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Supplier", "आपूर्तिकर्ता"), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
                    TextButton(onClick = { showHistory = true }) { Text(tr("Purchase history", "खरीद इतिहास")) }
                }
                OutlinedTextField(supplierQuery, { supplierQuery = it }, Modifier.fillMaxWidth(),
                    label = { Text(tr("Search supplier by name or phone", "नाम या फोन से खोजें")) }, singleLine = true)
                OutlinedButton(onClick = { newSupplier = true }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Icon(Icons.Rounded.Add, null); Text(tr("New supplier", "नया आपूर्तिकर्ता"))
                }
                if (error != null) TextButton(onClick = { refresh++ }) { Text(tr("Retry", "फिर कोशिश करें")) }
                val visible = localSuppliers.filter { it.name.contains(supplierQuery, true) || it.phone.contains(supplierQuery) }
                    .sortedBy { it.name.lowercase() }
                LazyColumn(Modifier.weight(1f).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(visible, key = { it.id }) { item ->
                        Surface(Modifier.fillMaxWidth().clickable { selectSupplier(item) }, shape = RoundedCornerShape(14.dp), color = Color.White) {
                            Column(Modifier.padding(14.dp)) {
                                Text(item.name, color = Ink, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                if (item.phone.isNotBlank()) Text(item.phone, color = Muted)
                                if (item.due > 0) Text("${tr("Due", "बाकी")}: ${money(item.due)}", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    if (loading && localSuppliers.isEmpty()) item {
                        Text(tr("Loading saved suppliers…", "आपूर्तिकर्ता लोड हो रहे हैं…"), color = Muted)
                    }
                }
            }
            PurchaseStep.ITEMS -> {
                SupplierSummary(supplier, onEdit = { step = PurchaseStep.SUPPLIER })
                OutlinedTextField(transportationText, { transportationText = it }, Modifier.fillMaxWidth().padding(top = 8.dp),
                    label = { Text(tr("Transportation cost (₹)", "परिवहन लागत (₹)")) },
                    placeholder = { Text("0") }, singleLine = true, isError = transportation == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp),
                    contentPadding = PaddingValues(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(lines.size) { index ->
                        val line = lines[index]
                        val landed = landedLines[index]
                        ProcurementLineCard(
                            line = line,
                            landed = landed,
                            showTransportPrices = (transportation?.signum() ?: 0) > 0,
                            onEditFull = { editIndex = index; editLine = line },
                            onQuantityChange = { quantity ->
                                val rounded = BigDecimal.valueOf(quantity.coerceIn(0.0, 100000.0)).setScale(3, RoundingMode.HALF_UP).toDouble()
                                lines[index] = line.copy(quantity = rounded)
                            },
                            onEditCost = { priceEdit = index to PriceTarget.COST },
                            onEditSelling = { priceEdit = index to PriceTarget.SELLING },
                            onEditMeasure = { measureEditIndex = index },
                            onRemove = { lines.removeAt(index) }
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { step = PurchaseStep.REVIEW; error = null },
                        enabled = transportation != null && landedPricesValid && lines.isNotEmpty() &&
                            lines.all { validQuantity(it.quantity, it.unit) && (it.fractionalQuantity || it.quantity % 1.0 == 0.0) &&
                                (it.unit == it.pricingUnit || validQuantity(it.measureQuantity, it.pricingUnit)) &&
                                (it.sourceSku.isBlank() || it.sizeVariant.isNotBlank()) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("${tr("Review purchase", "खरीद की समीक्षा")}${if (lines.isNotEmpty()) " · ${money(total)}" else ""}")
                    }
                    Surface(
                        modifier = Modifier.size(56.dp).clickable { itemQuery = ""; picker = true },
                        shape = CircleShape,
                        color = Color.White,
                        shadowElevation = 6.dp,
                        border = BorderStroke(2.dp, Color(0xFF217A45))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Add,
                                contentDescription = tr("Add item", "सामान जोड़ें"),
                                tint = Color(0xFF217A45),
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }
            }
            PurchaseStep.REVIEW -> {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SupplierSummary(supplier, onEdit = { if (!saving) step = PurchaseStep.SUPPLIER })
                    OutlinedButton(
                        onClick = {
                            DatePickerDialog(context, { _, year, month, day ->
                                invoiceDate = LocalDate.of(year, month + 1, day)
                            }, invoiceDate.year, invoiceDate.monthValue - 1, invoiceDate.dayOfMonth).show()
                        },
                        enabled = !saving, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(tr("Supplier invoice date", "आपूर्तिकर्ता बिल की तारीख"), color = Muted, fontSize = 12.sp)
                            Text(invoiceDate.format(DateTimeFormatter.ofPattern("dd MMM yyyy")), color = Ink, fontWeight = FontWeight.SemiBold)
                        }
                        Icon(Icons.Rounded.CalendarToday, contentDescription = null, tint = Ink)
                    }
                    PurchaseInvoiceItems(lines, merchandiseTotal.toDouble())
                    SupplierInvoiceAttachment(
                        photo = invoicePhoto, enabled = !saving,
                        onTake = { onTakeProductPhoto { base64, bitmap -> invoiceImageBase64 = base64; invoicePhoto = bitmap } },
                        onChoose = { onChooseProductPhoto { base64, bitmap -> invoiceImageBase64 = base64; invoicePhoto = bitmap } },
                        onRemove = { invoiceImageBase64 = ""; invoicePhoto = null }
                    )
                    Surface(Modifier.fillMaxWidth(), color = SoftBlue, shape = RoundedCornerShape(14.dp)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("${lines.size} ${tr("items", "सामान")}", fontWeight = FontWeight.Bold, color = Ink)
                            if ((transportation?.signum() ?: 0) > 0 || discountAmount.signum() > 0) {
                                AmountRow(tr("Items", "सामान"), money(merchandiseTotal.toDouble()))
                                if ((transportation?.signum() ?: 0) > 0) {
                                    AmountRow(tr("Transportation", "परिवहन"), money(transportation!!.toDouble()))
                                }
                            }
                            OutlinedTextField(
                                value = supplierDiscountText,
                                onValueChange = { text ->
                                    val filtered = text.filter { char -> char.isDigit() || char == '.' }.take(12)
                                    if (filtered.count { it == '.' } <= 1 && filtered.substringAfter('.', "").length <= 2) supplierDiscountText = filtered
                                },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(tr("Supplier discount (₹)", "आपूर्तिकर्ता छूट (₹)")) },
                                supportingText = if (discountValid) null else ({
                                    Text(tr("Enter a discount no greater than the items total.", "सामान के कुल से कम या बराबर छूट लिखें।"))
                                }),
                                isError = !discountValid,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                enabled = !saving,
                                singleLine = true
                            )
                            if (discountAmount.signum() > 0) AmountRow(tr("Supplier discount", "आपूर्तिकर्ता छूट"), "−${money(discountAmount.toDouble())}")
                            AmountRow(tr("Purchase total", "कुल खरीद"), money(total))
                            if ((transportation?.signum() ?: 0) > 0) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(transportationPaidSeparately, { transportationPaidSeparately = it }, enabled = !saving)
                                    Text(tr("Transportation paid separately", "परिवहन का भुगतान अलग से"), color = Ink)
                                }
                                if (transportationPaidSeparately) {
                                    Text(tr("Transportation payment", "परिवहन भुगतान"), color = Ink, fontWeight = FontWeight.SemiBold)
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        listOf("Cash", "UPI", "Card").forEach { option ->
                                            FilterChip(selected = transportationPaymentMethod == option,
                                                onClick = { transportationPaymentMethod = option }, label = { Text(option) },
                                                enabled = !saving, modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                            OutlinedTextField(paid, { paid = it }, Modifier.fillMaxWidth(), label = { Text(if (transportationPaidSeparately) tr("Paid to supplier (₹)", "आपूर्तिकर्ता को भुगतान (₹)") else tr("Paid now (₹)", "अभी भुगतान (₹)")) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), enabled = !saving, singleLine = true)
                            Text(tr("Payment method", "भुगतान का तरीका"), color = Ink, fontWeight = FontWeight.SemiBold)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                listOf("Cash", "UPI", "Card").forEach { option ->
                                    FilterChip(selected = method == option, onClick = { method = option }, label = { Text(option) },
                                        enabled = !saving, modifier = Modifier.weight(1f))
                                }
                            }
                            AmountRow(tr("Balance due", "बाकी राशि"), amount?.let { money((supplierTotal - it).coerceAtLeast(0.0)) } ?: "—",
                                MaterialTheme.colorScheme.error)
                        }
                    }
                }
                Button(
                    onClick = {
                        val chosen = supplier ?: return@Button
                        val request = PurchaseRequest(
                            requestId, chosen, lines.toList(), "", amount ?: 0.0, method,
                            transportation?.toDouble() ?: 0.0, transportationPaidSeparately,
                            invoiceDate.toString(), invoiceImageBase64, transportationPaymentMethod,
                            discountAmount.toDouble()
                        )
                        saving = true; error = null
                        scope.launch {
                            try {
                                val result = savePurchase(request)
                                ProcurementDraftCache.clear(context)
                                saved = result
                            }
                            catch (cancel: CancellationException) { throw cancel }
                            catch (failure: Exception) { error = failure.message ?: "Could not save purchase. Retry." }
                            finally { saving = false }
                        }
                    },
                    enabled = !saving && supplier != null && discountValid && amount != null && amount <= supplierTotal &&
                        kotlin.math.abs(amount * 100 - kotlin.math.round(amount * 100)) < 0.000001 &&
                        (amount == 0.0 || method.isNotBlank()) &&
                        (!transportationPaidSeparately || (transportation?.signum() ?: 0) == 0 || transportationPaymentMethod.isNotBlank()),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                ) { Text(if (saving) tr("Saving…", "सहेज रहे हैं…") else tr("Save purchase", "खरीद सहेजें")) }
            }
        }
    }
    if (confirmDiscard) {
        AlertDialog(onDismissRequest = { confirmDiscard = false }, title = { Text(tr("Discard purchase?", "खरीद हटाएँ?")) },
            text = { Text(tr("This purchase is still unsaved.", "यह खरीद अभी सहेजी नहीं गई है।")) },
            confirmButton = { TextButton(onClick = { ProcurementDraftCache.clear(context); onBack() }) { Text(tr("Discard", "हटाएँ")) } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text(tr("Keep editing", "बदलते रहें")) } })
    }
    if (newSupplier) {
        var name by remember { mutableStateOf(supplierQuery) }
        var phone by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { newSupplier = false }, title = { Text(tr("New supplier", "नया आपूर्तिकर्ता")) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text(tr("Supplier name", "आपूर्तिकर्ता का नाम")) }, singleLine = true)
                OutlinedTextField(phone, { phone = it }, label = { Text(tr("Phone (optional)", "फोन (वैकल्पिक)")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true)
            } },
            confirmButton = { TextButton(onClick = {
                savingSupplier = true
                scope.launch {
                    try {
                        val existing = localSuppliers.firstOrNull { it.name.equals(name.trim(), true) ||
                            (phone.isNotBlank() && it.phone.filter(Char::isDigit) == phone.filter(Char::isDigit)) }
                        val selected = existing ?: createLocalSupplier(name.trim(), phone.trim())
                        newSupplier = false
                        selectSupplier(selected)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        error = failure.message ?: "Could not save supplier on this phone."
                    } finally { savingSupplier = false }
                }
            }, enabled = !savingSupplier && name.isNotBlank() && name.trim().length <= 120 && (phone.isBlank() || phone.count(Char::isDigit) >= 8)) { Text(tr("Continue", "आगे बढ़ें")) } },
            dismissButton = { TextButton(onClick = { newSupplier = false }) { Text(tr("Cancel", "रद्द करें")) } })
    }
    priceEdit?.let { (index, target) ->
        lines.getOrNull(index)?.let { line ->
            PurchasePriceDialog(line, target, transportationIncluded = (transportation?.signum() ?: 0) > 0, onDismiss = { priceEdit = null }) { updated ->
                lines[index] = updated
                priceEdit = null
            }
        }
    }
    if (measureEditIndex in lines.indices) {
        val line = lines[measureEditIndex]
        PurchaseMeasureDialog(line = line, onDismiss = { measureEditIndex = -1 }) { updated ->
            lines[measureEditIndex] = updated
            measureEditIndex = -1
        }
    }
    editLine?.let { line ->
        key(line) {
            PurchaseLineDialog(line, existingProducts = products, editing = editIndex >= 0, onDismiss = {
                editLine = null
            }) { updated ->
                if (editIndex >= 0) lines[editIndex] = updated else lines.add(updated)
                editLine = null
            }
        }
    }
    if (showHistory) {
        AlertDialog(onDismissRequest = { showHistory = false }, title = { Text(tr("Purchase history", "खरीद इतिहास")) },
            text = { LazyColumn(Modifier.heightIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(overview.purchases, key = { it.number }) { purchase ->
                    Column {
                        Text(purchase.supplier, fontWeight = FontWeight.Bold, color = Ink)
                        Text("${purchase.number} · ${purchase.date}", color = Muted)
                        if (purchase.supplierInvoiceDate.isNotBlank()) {
                            Text("${tr("Invoice date", "बिल की तारीख")}: ${purchase.supplierInvoiceDate}", color = Muted, fontSize = 12.sp)
                        }
                        if (purchase.hasInvoicePhoto) {
                            TextButton(onClick = { viewedInvoice = purchase.number }) { Text(tr("View supplier bill", "आपूर्तिकर्ता बिल देखें")) }
                        }
                        if (purchase.supplierDiscount > 0) {
                            AmountRow(tr("Supplier discount", "आपूर्तिकर्ता छूट"), "−${money(purchase.supplierDiscount)}")
                        }
                        AmountRow(tr("Total", "कुल"), money(purchase.total))
                        AmountRow(tr("Due", "बाकी"), money(purchase.due))
                        TextButton(
                            onClick = { deleteTarget = purchase; deletePurchaseError = null },
                            enabled = !deletingPurchase
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(4.dp))
                            Text(tr("Delete purchase history", "खरीद इतिहास हटाएँ"), color = MaterialTheme.colorScheme.error)
                        }
                        HorizontalDivider()
                    }
                }
                if (overview.purchases.isEmpty()) item {
                    Text(if (loading) tr("Loading purchases…", "खरीद लोड हो रही है…") else if (error != null) tr("Could not load purchases", "खरीद लोड नहीं हुई") else tr("No purchases yet", "अभी कोई खरीद नहीं"))
                }
            } }, confirmButton = { TextButton(onClick = { showHistory = false }) { Text(tr("Close", "बंद करें")) } })
    }
    viewedInvoice?.let { number ->
        SupplierInvoicePhotoDialog(number, loadInvoicePhoto, onDismiss = { viewedInvoice = null })
    }
    deleteTarget?.let { purchase ->
        AlertDialog(
            onDismissRequest = { if (!deletingPurchase) deleteTarget = null },
            title = { Text(tr("Delete purchase history?", "खरीद इतिहास हटाएँ?")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${purchase.number} · ${purchase.supplier}\n${money(purchase.total)}")
                    Text(tr(
                        "This removes the purchase, its payment records, and its procurement finance entry. It is allowed only when every line maps existing stock and no supplier invoice is attached; inventory and current product prices stay unchanged.",
                        "इससे खरीद, भुगतान रिकॉर्ड और खरीद की वित्तीय एंट्री हटेगी। यह तभी होगा जब सभी लाइन मौजूदा स्टॉक से mapped हों और बिल की तस्वीर न जुड़ी हो; स्टॉक और मौजूदा कीमतें नहीं बदलेंगी।"
                    ))
                    deletePurchaseError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !deletingPurchase,
                    onClick = {
                        deletingPurchase = true
                        deletePurchaseError = null
                        scope.launch {
                            try {
                                deletePurchase(purchase.number)
                                deleteTarget = null
                                refresh++
                            } catch (cancel: CancellationException) {
                                throw cancel
                            } catch (failure: Exception) {
                                deletePurchaseError = failure.message ?: genericDeleteError
                            } finally {
                                deletingPurchase = false
                            }
                        }
                    }
                ) { Text(if (deletingPurchase) tr("Deleting…", "हटा रहे हैं…") else tr("Delete", "हटाएँ"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { if (!deletingPurchase) deleteTarget = null }) { Text(tr("Cancel", "रद्द करें")) } }
        )
    }
    saved?.let { result ->
        AlertDialog(onDismissRequest = onSaved, title = { Text(tr("Purchase saved", "खरीद सहेजी गई")) },
            text = { Text("${result.number}\n${money(result.total)} · ${tr("Due", "बाकी")} ${money(result.due)}") },
            confirmButton = { TextButton(onClick = onSaved) { Text(tr("Done", "हो गया")) } })
    }
}

@Composable
private fun PurchaseInvoiceItems(lines: List<PurchaseLine>, merchandiseTotal: Double) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = Color.White,
        border = BorderStroke(1.dp, Color(0xFFE2E8F0))) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Item", "सामान"), Modifier.weight(1.6f), color = Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(tr("Qty", "मात्रा"), Modifier.weight(0.8f), color = Muted, fontSize = 12.sp, textAlign = TextAlign.End)
                Text(tr("Price", "कीमत"), Modifier.weight(1f), color = Muted, fontSize = 12.sp, textAlign = TextAlign.End)
                Text(tr("Total", "कुल"), Modifier.weight(1f), color = Muted, fontSize = 12.sp, textAlign = TextAlign.End)
            }
            HorizontalDivider()
            lines.forEach { line ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1.6f).padding(end = 3.dp)) {
                        Text(line.name, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        if (line.sizeVariant.isNotBlank()) Text(line.sizeVariant, color = Muted, fontSize = 11.sp)
                    }
                    Column(Modifier.weight(0.8f), horizontalAlignment = Alignment.End) {
                        Text("${formatQuantity(line.quantity)} ${unitShort(line.unit)}", color = Ink, fontSize = 12.sp)
                        if (line.unit != line.pricingUnit) Text("${formatQuantity(line.measureQuantity)} ${unitShort(line.pricingUnit)}", color = Muted, fontSize = 11.sp)
                    }
                    Text("${money(line.unitCost)}/${unitShort(line.pricingUnit)}", Modifier.weight(1f), color = Ink, fontSize = 12.sp, textAlign = TextAlign.End)
                    Text(money(line.lineTotal), Modifier.weight(1f), color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
                }
                HorizontalDivider(color = Color(0xFFF1F5F9))
            }
            AmountRow(tr("Items total", "सामान का कुल"), money(merchandiseTotal))
        }
    }
}

@Composable
private fun SupplierInvoiceAttachment(photo: Bitmap?, enabled: Boolean, onTake: () -> Unit, onChoose: () -> Unit, onRemove: () -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = Color.White,
        border = BorderStroke(1.dp, Color(0xFFE2E8F0))) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Supplier bill attachment", "आपूर्तिकर्ता बिल की तस्वीर"), Modifier.weight(1f), color = Ink, fontWeight = FontWeight.SemiBold)
                if (photo != null) IconButton(onClick = onRemove, enabled = enabled, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = tr("Remove attachment", "तस्वीर हटाएँ"), tint = MaterialTheme.colorScheme.error)
                }
            }
            if (photo != null) Image(photo.asImageBitmap(), contentDescription = tr("Supplier bill", "आपूर्तिकर्ता बिल"),
                modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp), contentScale = ContentScale.Fit)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onTake, enabled = enabled, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.AddAPhoto, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(5.dp)); Text(tr("Camera", "कैमरा"))
                }
                OutlinedButton(onClick = onChoose, enabled = enabled, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.PhotoLibrary, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(5.dp)); Text(tr("Gallery", "गैलरी"))
                }
            }
        }
    }
}

@Composable
private fun SupplierInvoicePhotoDialog(number: String, loadPhoto: suspend (String) -> ByteArray?, onDismiss: () -> Unit) {
    var photo by remember(number) { mutableStateOf<Bitmap?>(null) }
    var loading by remember(number) { mutableStateOf(true) }
    LaunchedEffect(number) {
        try {
            photo = loadPhoto(number)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            photo = null
        } finally { loading = false }
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(tr("Supplier bill", "आपूर्तिकर्ता बिल")) },
        text = {
            val bitmap = photo
            if (bitmap != null) Image(bitmap.asImageBitmap(), contentDescription = tr("Supplier invoice", "आपूर्तिकर्ता बिल"),
                modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp), contentScale = ContentScale.Fit)
            else Text(if (loading) tr("Loading bill…", "बिल लोड हो रहा है…") else tr("Could not load bill", "बिल लोड नहीं हुआ"))
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Close", "बंद करें")) } })
}

@Composable
private fun ProcurementNewProductForm(
    padding: PaddingValues,
    initialName: String,
    parentProduct: Product? = null,
    products: List<Product>,
    lines: List<PurchaseLine>,
    onTakePhoto: ((String, Bitmap) -> Unit) -> Unit,
    onChoosePhoto: ((String, Bitmap) -> Unit) -> Unit,
    onBack: () -> Unit,
    onAdd: (PurchaseLine) -> Unit
) {
    var name by remember { mutableStateOf(parentProduct?.name ?: initialName) }
    var variant by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(parentProduct?.category.orEmpty()) }
    var gender by remember { mutableStateOf(parentProduct?.gender.orEmpty()) }
    var price by remember { mutableStateOf(parentProduct?.baseSellingPrice?.toString() ?: parentProduct?.price?.toString().orEmpty()) }
    var cost by remember { mutableStateOf(parentProduct?.lastPurchaseRate?.let(::formatQuantity) ?: parentProduct?.costPrice?.takeIf { it > 0 }?.toDouble()?.let(::formatQuantity).orEmpty()) }
    var quantity by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf(parentProduct?.quantityUnit().orEmpty()) }
    var pricingUnit by remember { mutableStateOf(parentProduct?.priceUnit().orEmpty()) }
    var fractional by remember { mutableStateOf(parentProduct?.fractionalQuantity ?: false) }
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var imageBase64 by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val duplicateMessage = tr("This product and variant already exists. Select it from the catalogue.", "यह सामान और वेरिएंट पहले से मौजूद है।")
    val invalidMessage = tr("Enter a valid quantity, purchase cost and whole-rupee selling price.", "सही मात्रा, खरीद लागत और पूर्ण रुपये की विक्रय कीमत भरें।")
    val genderRequiredMessage = tr("Choose a gender.", "लिंग चुनें।")
    val usePhoto: (String, Bitmap) -> Unit = { encoded, bitmap ->
        imageBase64 = encoded
        photo = bitmap
    }

    AddProductScreen(
        padding = padding, connected = true, saving = false,
        name = name, sizeVariant = variant, category = category, price = price, cost = cost, gender = gender,
        stock = quantity, fractionalQuantity = fractional, unit = unit, pricingUnit = pricingUnit,
        photo = photo, assistantUsesSourceField = true,
        onTakePhoto = { onTakePhoto(usePhoto) }, onChoosePhoto = { onChoosePhoto(usePhoto) },
        onName = { name = it }, onSizeVariant = { variant = it }, onCategory = { category = it },
        onPrice = { price = it }, onCost = { cost = it }, onStock = { quantity = it },
        onFractionalQuantity = { fractional = it },
        onUnit = { selected ->
            unit = selected
            fractional = selected != "PIECE"
            if (selected != "PIECE" && pricingUnit != selected) pricingUnit = ""
        },
        onPricingUnit = { pricingUnit = it },
        onGender = { gender = it },
        onBack = onBack,
        onClear = {
            name = ""; variant = ""; category = ""; gender = ""; price = ""; cost = ""; quantity = ""
            unit = ""; pricingUnit = ""; fractional = false; photo = null; imageBase64 = ""
        },
        onSave = {
            val productName = name.trim()
            val productVariant = variant.trim()
            val qty = priceNumber(quantity)
            val purchaseCost = priceNumber(cost)?.takeIf { it <= 100000000 }
            val selling = price.toBigDecimalOrNull()?.let { runCatching { it.intValueExact() }.getOrNull() }?.takeIf { it >= 0 }
            val duplicate = products.any { it.name.trim().equals(productName, true) && it.sizeVariant.trim().equals(productVariant, true) && it.gender.equals(gender, true) } ||
                lines.any { it.sku.isBlank() && it.name.trim().equals(productName, true) && it.sizeVariant.trim().equals(productVariant, true) && it.gender.equals(gender, true) }
            when {
                duplicate -> error = duplicateMessage
                productName.length > 120 || category.length > 100 || !validQuantity(qty, unit) || (!fractional && qty!! % 1.0 != 0.0) || purchaseCost == null || selling == null ->
                    error = invalidMessage
                gender.isBlank() -> error = genderRequiredMessage
                else -> onAdd(PurchaseLine("", productName, productVariant, category, unit, pricingUnit, qty!!, 0.0,
                    purchaseCost, selling, sourceSku = parentProduct?.sku.orEmpty(), imageBase64 = imageBase64, fractionalQuantity = fractional, gender = gender))
            }
        }
    )
    error?.let { message ->
        AlertDialog(onDismissRequest = { error = null }, title = { Text(tr("Check product details", "सामान की जानकारी जाँचें")) },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { error = null }) { Text(tr("OK", "ठीक है")) } })
    }
}

@Composable
private fun ProcurementLineCard(
    line: PurchaseLine,
    landed: LandedPurchaseLine,
    showTransportPrices: Boolean,
    onEditFull: () -> Unit,
    onQuantityChange: (Double) -> Unit,
    onEditCost: () -> Unit,
    onEditSelling: () -> Unit,
    onEditMeasure: () -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickable(onClick = onEditFull)) {
                    Text(
                        listOf(line.name, line.sizeVariant).filter(String::isNotBlank).joinToString(" · "),
                        color = Ink,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Spacer(Modifier.height(3.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(0xFFF1F5F9)
                    ) {
                        Text(
                            if (line.sku.isBlank()) tr("New SKU", "नया SKU") else line.sku,
                            color = Muted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (line.mapExistingStock) {
                        Text(
                            tr("Mapped from opening stock", "पहले से दर्ज स्टॉक से जोड़ा"),
                            color = Color(0xFF1E5B37),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                val quantityProduct = Product(
                    "purchase-card", line.name, line.category, line.sellingPrice, 0.0,
                    fractionalQuantity = line.fractionalQuantity, unit = line.unit
                )
                CartQuantityControl(
                    CartLine(quantityProduct, line.quantity),
                    onChange = { _, delta -> onQuantityChange(line.quantity + delta) },
                    onSet = { _, quantity -> onQuantityChange(quantity) },
                    compact = true,
                    stockLimit = false
                )
                IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = tr("Remove item", "हटाएँ"),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (line.unit != line.pricingUnit) {
                val labelText = if (line.pricingUnit == "KG") {
                    if (line.measureQuantity > 0) {
                        val totalGrams = (line.measureQuantity * 1000).roundToInt().coerceAtLeast(0)
                        val kg = totalGrams / 1000
                        val grams = totalGrams % 1000
                        val weightStr = if (grams == 0) "$kg kg" else "$kg kg $grams g"
                        "${tr("Total weight", "कुल वज़न")}: $weightStr"
                    } else {
                        "${tr("Total weight", "कुल वज़न")}: ${tr("Tap to enter weight", "वज़न दर्ज करने के लिए दबाएँ")}"
                    }
                } else {
                    if (line.measureQuantity > 0) {
                        "${tr("Total measure", "कुल माप")}: ${formatQuantity(line.measureQuantity)} ${unitShort(line.pricingUnit)}"
                    } else {
                        "${tr("Total measure", "कुल माप")}: ${tr("Tap to enter measure", "माप दर्ज करने के लिए दबाएँ")}"
                    }
                }
                Surface(
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onEditMeasure),
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFEBF4EF),
                    border = BorderStroke(1.dp, Color(0xFFC3E2D1))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            labelText,
                            color = Color(0xFF1E5B37),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                        Icon(
                            Icons.Rounded.Edit,
                            contentDescription = tr("Edit measure", "माप बदलें"),
                            tint = Color(0xFF1E5B37),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ProcurementPriceBox(
                    label = "${tr("Cost price", "खरीद कीमत")} / ${unitShort(line.pricingUnit)}",
                    base = line.unitCost,
                    adjusted = if (showTransportPrices) landed.unitCost.toDouble() else null,
                    modifier = Modifier.weight(1.15f),
                    onEdit = onEditCost
                )
                ProcurementPriceBox(
                    label = "${tr("Selling price", "विक्रय कीमत")} / ${unitShort(line.pricingUnit)}",
                    base = line.sellingPrice.toDouble(),
                    adjusted = if (showTransportPrices) landed.sellingPrice.toDouble() else null,
                    modifier = Modifier.weight(1.15f),
                    onEdit = onEditSelling
                )
                ProcurementPriceBox(
                    label = tr("Total", "कुल"),
                    base = line.lineTotal,
                    adjusted = null,
                    modifier = Modifier.weight(0.85f)
                )
            }

            if (line.sourceSku.isNotBlank() && line.sizeVariant.isBlank()) {
                Text(
                    tr("Enter variant name", "वेरिएंट का नाम भरें"),
                    modifier = Modifier.clickable(onClick = onEditFull),
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun ProcurementPriceBox(
    label: String,
    base: Double,
    adjusted: Double?,
    modifier: Modifier = Modifier,
    onEdit: (() -> Unit)? = null
) {
    Surface(
        modifier = if (onEdit != null) modifier.clickable(onClick = onEdit) else modifier,
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFFF8FAFC),
        border = BorderStroke(1.dp, Color(0xFFEDF2F7))
    ) {
        Column(Modifier.padding(horizontal = 7.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, color = Muted, fontSize = 11.sp)
            Text(
                buildAnnotatedString {
                    append(money(base))
                    if (adjusted != null) withStyle(SpanStyle(color = Color(0xFF217A45))) {
                        append(" [${money(adjusted).removePrefix("₹")}]")
                    }
                },
                color = Ink,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun SupplierSummary(supplier: Supplier?, onEdit: () -> Unit) {
    Surface(Modifier.fillMaxWidth(), color = SoftBlue, shape = RoundedCornerShape(14.dp)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(supplier?.name.orEmpty(), Modifier.weight(1f), color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            IconButton(onClick = onEdit) { Icon(Icons.Rounded.Edit, tr("Change supplier", "आपूर्तिकर्ता बदलें"), tint = Ink) }
        }
    }
}

@Composable
private fun AmountRow(label: String, value: String, color: Color = Ink) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = color)
        Text(value, color = color, fontWeight = FontWeight.Bold)
    }
}

internal fun updatePurchasePrices(line: PurchaseLine, source: PriceTarget, value: String, calculatedPrice: String? = null): PurchaseLine? {
    val costText = if (source == PriceTarget.COST) value else calculatedPrice ?: line.unitCost.toString()
    val sellingText = if (source == PriceTarget.SELLING) value else calculatedPrice ?: line.sellingPrice.toString()
    val cost = priceNumber(costText)?.takeIf { it <= 100000000 } ?: return null
    val selling = sellingText.toIntOrNull()?.takeIf { it >= 0 } ?: return null
    return line.copy(unitCost = cost, sellingPrice = selling)
}

@Composable
private fun PurchasePriceDialog(line: PurchaseLine, target: PriceTarget, transportationIncluded: Boolean, onDismiss: () -> Unit, onSave: (PurchaseLine) -> Unit) {
    val editingCost = target == PriceTarget.COST
    val label = if (editingCost) tr("Cost price", "खरीद कीमत") else tr("Selling price", "विक्रय कीमत")
    val calculatedTarget = if (editingCost) PriceTarget.SELLING else PriceTarget.COST
    var value by remember { mutableStateOf(if (editingCost) formatQuantity(line.unitCost) else line.sellingPrice.toString()) }
    var showAssistant by remember { mutableStateOf(false) }
    val result = updatePurchasePrices(line, target, value)
    if (showAssistant) {
        PriceAssistantDialog(
            calculatedTarget,
            value,
            onDismiss = { showAssistant = false },
            isValidResult = { updatePurchasePrices(line, target, value, it.toString()) != null }
        ) { calculated ->
            updatePurchasePrices(line, target, value, calculated)?.let(onSave)
        }
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(label) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value, { value = it }, Modifier.fillMaxWidth(),
                    label = { Text(if (transportationIncluded) "$label (₹, ${tr("before freight", "परिवहन से पहले")})" else "$label (₹)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = if (editingCost) KeyboardType.Decimal else KeyboardType.Number),
                    trailingIcon = {
                        PriceAssistantIcon(calculatedTarget, updatePurchasePrices(line, target, value) != null && calculatePrice(value, "0", calculatedTarget) != null) { showAssistant = true }
                    })
            }
        },
        confirmButton = { TextButton(onClick = { result?.let(onSave) }, enabled = result != null) { Text(tr("Save", "सहेजें")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel", "रद्द करें")) } }
    )
}

@Composable
private fun PurchaseMeasureDialog(line: PurchaseLine, onDismiss: () -> Unit, onSave: (PurchaseLine) -> Unit) {
    val isKg = line.pricingUnit == "KG"
    if (isKg) {
        val totalGrams = (line.measureQuantity * 1000).roundToInt().coerceAtLeast(0)
        val initialKg = if (line.measureQuantity > 0) (totalGrams / 1000).toString() else ""
        val initialGrams = if (line.measureQuantity > 0 && totalGrams % 1000 > 0) (totalGrams % 1000).toString() else ""
        var kilogramsText by remember { mutableStateOf(initialKg) }
        var gramsText by remember { mutableStateOf(initialGrams) }

        val kg = kilogramsText.toIntOrNull() ?: 0
        val grams = gramsText.toIntOrNull() ?: 0
        val validGrams = grams in 0..999
        val totalKg = kg + grams / 1000.0
        val isValid = validGrams && totalKg > 0 && totalKg <= 100000

        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(tr("Enter weight", "वज़न दर्ज करें")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        listOf(line.name, line.sizeVariant).filter(String::isNotBlank).joinToString(" · ") +
                            " (${formatQuantity(line.quantity)} ${unitShort(line.unit)})",
                        color = Muted,
                        fontSize = 14.sp
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = kilogramsText,
                            onValueChange = { input -> kilogramsText = input.filter(Char::isDigit).take(6) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text(tr("kg", "किलो")) },
                            placeholder = { Text("0") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                            shape = RoundedCornerShape(12.dp)
                        )
                        Text("kg", color = Ink, fontWeight = FontWeight.SemiBold)
                        OutlinedTextField(
                            value = gramsText,
                            onValueChange = { input -> gramsText = input.filter(Char::isDigit).take(3) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text(tr("g", "ग्राम")) },
                            placeholder = { Text("0") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                            shape = RoundedCornerShape(12.dp)
                        )
                        Text("g", color = Ink, fontWeight = FontWeight.SemiBold)
                    }
                    if (isValid) {
                        val lineTotal = totalKg * line.unitCost
                        Text(
                            "${tr("Weight cost", "वज़न की लागत")}: ${money(lineTotal)}",
                            color = Color(0xFF217A45),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (isValid) {
                            onSave(line.copy(measureQuantity = totalKg))
                        }
                    },
                    enabled = isValid
                ) {
                    Text(tr("Save", "सहेजें"))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(tr("Cancel", "रद्द करें"))
                }
            }
        )
    } else {
        var measureText by remember { mutableStateOf(if (line.measureQuantity == 0.0) "" else formatQuantity(line.measureQuantity)) }
        val measured = priceNumber(measureText)
        val isValid = validQuantity(measured, line.pricingUnit)

        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("${tr("Enter total measure", "कुल माप दर्ज करें")} (${unitShort(line.pricingUnit)})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        listOf(line.name, line.sizeVariant).filter(String::isNotBlank).joinToString(" · ") +
                            " (${formatQuantity(line.quantity)} ${unitShort(line.unit)})",
                        color = Muted,
                        fontSize = 14.sp
                    )
                    OutlinedTextField(
                        value = measureText,
                        onValueChange = { measureText = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("${tr("Total measure", "कुल माप")} (${unitShort(line.pricingUnit)})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (isValid && measured != null) {
                            onSave(line.copy(measureQuantity = measured))
                        }
                    },
                    enabled = isValid
                ) {
                    Text(tr("Save", "सहेजें"))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(tr("Cancel", "रद्द करें"))
                }
            }
        )
    }
}

@Composable
private fun PurchaseLineDialog(line: PurchaseLine, existingProducts: List<Product>, editing: Boolean, onDismiss: () -> Unit, onSave: (PurchaseLine) -> Unit) {
    val isNew = line.sku.isBlank()
    var name by remember { mutableStateOf(line.name) }
    var variant by remember { mutableStateOf(line.sizeVariant) }
    var category by remember { mutableStateOf(line.category) }
    var categoryMenu by remember { mutableStateOf(false) }
    var unit by remember { mutableStateOf(line.unit) }
    var pricing by remember { mutableStateOf(line.pricingUnit) }
    var quantity by remember { mutableStateOf(if (line.quantity == 0.0) "" else formatQuantity(line.quantity)) }
    var measure by remember { mutableStateOf(if (line.measureQuantity == 0.0) "" else formatQuantity(line.measureQuantity)) }
    val totalGrams = (line.measureQuantity * 1000).roundToInt().coerceAtLeast(0)
    var kgText by remember { mutableStateOf(if (line.measureQuantity > 0 && line.pricingUnit == "KG") (totalGrams / 1000).toString() else "") }
    var gText by remember { mutableStateOf(if (line.measureQuantity > 0 && line.pricingUnit == "KG" && totalGrams % 1000 > 0) (totalGrams % 1000).toString() else "") }
    var cost by remember { mutableStateOf(formatQuantity(line.unitCost)) }
    var sell by remember { mutableStateOf(line.sellingPrice.toString()) }
    var priceTarget by remember { mutableStateOf<PriceTarget?>(null) }
    val qty = priceNumber(quantity)
    val kgVal = kgText.toIntOrNull() ?: 0
    val gVal = gText.toIntOrNull() ?: 0
    val measured = if (pricing == "KG") {
        (kgVal + gVal / 1000.0).takeIf { it > 0 && gVal in 0..999 }
    } else {
        priceNumber(measure)
    }
    val purchaseCost = priceNumber(cost)?.takeIf { it <= 100000000 }
    val sellingPrice = sell.toIntOrNull()
    val duplicate = isNew && existingProducts.any { it.name.trim().equals(name.trim(), true) && it.sizeVariant.trim().equals(variant.trim(), true) && it.gender.equals(line.gender, true) }
    val valid = name.isNotBlank() && category.isNotBlank() && !duplicate && validQuantity(qty, unit) && purchaseCost != null &&
        (unit == pricing || validQuantity(measured, pricing)) && (sellingPrice != null && sellingPrice >= 0) && (line.sourceSku.isBlank() || variant.isNotBlank())
    priceTarget?.let { target ->
        PriceAssistantDialog(target, if (target == PriceTarget.COST) sell else cost, onDismiss = { priceTarget = null }) { result ->
            if (target == PriceTarget.COST) cost = result else sell = result
            priceTarget = null
        }
        return
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (isNew) tr("New SKU", "नया SKU") else line.name) },
        text = { Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (isNew) {
                OutlinedTextField(name, { name = it.take(120) }, label = { Text(tr("Product name", "सामान का नाम")) }, singleLine = true)
                OutlinedTextField(variant, { variant = it.take(80) }, label = { Text(tr("Size / variant", "साइज़ / वेरिएंट")) }, singleLine = true)
                Box {
                    OutlinedButton(onClick = { categoryMenu = true }, Modifier.fillMaxWidth()) {
                        Text(category.ifBlank { tr("Choose category", "श्रेणी चुनें") })
                    }
                    DropdownMenu(expanded = categoryMenu, onDismissRequest = { categoryMenu = false }) {
                        (clothCategories + existingProducts.map { it.category } + "Other").filter(String::isNotBlank).distinct().forEach { choice ->
                            DropdownMenuItem(text = { Text(choice) }, onClick = { category = choice; categoryMenu = false })
                        }
                    }
                }
                Text(tr("Sold in", "बेचने की इकाई"), color = Ink, fontWeight = FontWeight.Bold)
                UnitChoices(unit, listOf("PIECE", "METRE", "KG")) { unit = it; if (unit != "PIECE") pricing = unit }
                Text(tr("Price in", "कीमत की इकाई"), color = Ink, fontWeight = FontWeight.Bold)
                UnitChoices(pricing, if (unit == "PIECE") listOf("PIECE", "METRE", "KG") else listOf(unit)) { pricing = it }
                if (duplicate) Text(tr("This product and variant already exists. Choose it from search.", "यह वेरिएंट पहले से मौजूद है।"), color = MaterialTheme.colorScheme.error)
            }
            OutlinedTextField(quantity, { quantity = it }, label = { Text("${tr("Quantity", "मात्रा")} (${unitShort(unit)})") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            if (unit != pricing) {
                if (pricing == "KG") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = kgText,
                            onValueChange = { input -> kgText = input.filter(Char::isDigit).take(6) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text(tr("Weight (kg)", "वज़न (किलो)")) },
                            placeholder = { Text("0") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        Text("kg", color = Ink, fontWeight = FontWeight.SemiBold)
                        OutlinedTextField(
                            value = gText,
                            onValueChange = { input -> gText = input.filter(Char::isDigit).take(3) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text(tr("Weight (g)", "वज़न (ग्राम)")) },
                            placeholder = { Text("0") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        Text("g", color = Ink, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    OutlinedTextField(measure, { measure = it }, label = { Text("${tr("Total measure", "कुल माप")} (${unitShort(pricing)})") },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                }
            }
            OutlinedTextField(cost, { cost = it }, label = { Text("${tr("Purchase cost", "खरीद लागत")}/${unitShort(pricing)} (₹)") }, singleLine = true,
                trailingIcon = {
                    PriceAssistantIcon(PriceTarget.SELLING, purchaseCost != null && calculatePrice(cost, "0", PriceTarget.SELLING) != null) { priceTarget = PriceTarget.SELLING }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            OutlinedTextField(sell, { sell = it }, label = { Text(tr("Selling price (₹)", "विक्रय कीमत (₹)")) }, singleLine = true,
                trailingIcon = {
                    PriceAssistantIcon(PriceTarget.COST, sellingPrice != null && sellingPrice >= 0 && calculatePrice(sell, "0", PriceTarget.COST) != null) { priceTarget = PriceTarget.COST }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            if (valid) AmountRow(tr("Line total", "कुल"), money((if (unit == pricing) qty!! else measured!!) * purchaseCost!!))
        } },
        confirmButton = { TextButton(onClick = {
            onSave(line.copy(name = name.trim(), sizeVariant = variant.trim(), category = category.trim(), unit = unit,
                pricingUnit = pricing, quantity = qty!!, measureQuantity = if (unit == pricing) 0.0 else measured!!,
                unitCost = purchaseCost!!, sellingPrice = sellingPrice ?: line.sellingPrice,
                fractionalQuantity = unit != "PIECE" && line.fractionalQuantity))
        }, enabled = valid) { Text(if (editing) tr("Save", "सहेजें") else tr("Add item", "सामान जोड़ें")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel", "रद्द करें")) } })
}

@Composable
private fun UnitChoices(selected: String, options: List<String>, onSelect: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        options.forEach { unit ->
            FilterChip(selected = selected == unit, onClick = { onSelect(unit) }, label = { Text(unitShort(unit)) })
        }
    }
}
