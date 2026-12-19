package com.shop.salesapp.ui.procurement

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shop.salesapp.data.remote.*
import com.shop.salesapp.ui.common.ScreenHeader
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

private enum class PurchaseStep { SUPPLIER, ITEMS, REVIEW }

private fun money(value: Double): String = "₹${BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()}"
private fun priceNumber(value: String): Double? = value.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
private fun validQuantity(value: Double?, unit: String): Boolean = value != null && value > 0 && value <= 100000 &&
    kotlin.math.abs(value * 1000 - kotlin.math.round(value * 1000)) < 0.000001 && (unit != "PIECE" || value % 1 == 0.0)

@Composable
internal fun ProcurementScreen(
    padding: PaddingValues,
    products: List<Product>,
    loadOverview: suspend () -> ProcurementOverview,
    savePurchase: suspend (PurchaseRequest) -> PurchaseResult,
    onScan: ((String) -> Unit) -> Unit,
    onBack: () -> Unit,
    onSaved: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var overview by remember { mutableStateOf(ProcurementOverview(emptyList(), emptyList())) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var step by remember { mutableStateOf(PurchaseStep.SUPPLIER) }
    var supplier by remember { mutableStateOf<Supplier?>(null) }
    var supplierQuery by remember { mutableStateOf("") }
    var newSupplier by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf(false) }
    var itemQuery by remember { mutableStateOf("") }
    var editLine by remember { mutableStateOf<PurchaseLine?>(null) }
    var editIndex by remember { mutableIntStateOf(-1) }
    val lines = remember { mutableStateListOf<PurchaseLine>() }
    var invoice by remember { mutableStateOf("") }
    var paid by remember { mutableStateOf("") }
    var method by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf<PurchaseResult?>(null) }
    val requestId = remember { UUID.randomUUID().toString() }
    val total = lines.sumOf { BigDecimal.valueOf(it.lineTotal) }.toDouble()
    val amount = if (paid.isBlank()) 0.0 else priceNumber(paid)
    LaunchedEffect(refresh) {
        loading = true
        error = null
        try { overview = loadOverview() }
        catch (cancel: CancellationException) { throw cancel }
        catch (failure: Exception) { error = failure.message ?: "Could not load procurement." }
        finally { loading = false }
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
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                if (error != null) TextButton(onClick = { refresh++ }) { Text(tr("Retry", "फिर कोशिश करें")) }
                val visible = overview.suppliers.filter { it.name.contains(supplierQuery, true) || it.phone.contains(supplierQuery) }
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
                    item {
                        OutlinedButton(onClick = { newSupplier = true }, modifier = Modifier.fillMaxWidth(), enabled = !loading && error == null) {
                            Icon(Icons.Rounded.Add, null); Text(tr("New supplier", "नया आपूर्तिकर्ता"))
                        }
                    }
                }
            }
            PurchaseStep.ITEMS -> {
                SupplierSummary(supplier, onEdit = { step = PurchaseStep.SUPPLIER })
                Button(onClick = { itemQuery = ""; picker = true }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                    Icon(Icons.Rounded.Add, null); Text(tr("Add item", "सामान जोड़ें"))
                }
                LazyColumn(Modifier.weight(1f).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(lines.size) { index ->
                        val line = lines[index]
                        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = Color.White) {
                            Column(Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(listOf(line.name, line.sizeVariant).filter(String::isNotBlank).joinToString(" · "), color = Ink, fontWeight = FontWeight.Bold)
                                        Text(if (line.sku.isBlank()) tr("New SKU", "नया SKU") else line.sku, color = Muted, fontSize = 13.sp)
                                    }
                                    IconButton(onClick = { editIndex = index; editLine = line }) { Icon(Icons.Rounded.Edit, tr("Edit item", "बदलें"), tint = Ink) }
                                    IconButton(onClick = { lines.removeAt(index) }) { Icon(Icons.Rounded.DeleteOutline, tr("Remove item", "हटाएँ"), tint = MaterialTheme.colorScheme.error) }
                                }
                                Text("${formatQuantity(line.quantity)} ${unitShort(line.unit)} · ${money(line.unitCost)}/${unitShort(line.pricingUnit)}", color = Muted)
                                if (line.unit != line.pricingUnit) Text("${formatQuantity(line.measureQuantity)} ${unitShort(line.pricingUnit)}", color = Muted)
                                Text(money(line.lineTotal), color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                Button(onClick = { step = PurchaseStep.REVIEW; error = null }, enabled = lines.isNotEmpty(), modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                    Text("${tr("Review purchase", "खरीद की समीक्षा")} · ${money(total)}")
                }
            }
            PurchaseStep.REVIEW -> {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SupplierSummary(supplier, onEdit = { if (!saving) step = PurchaseStep.SUPPLIER })
                    OutlinedTextField(invoice, { invoice = it.take(120) }, Modifier.fillMaxWidth(),
                        label = { Text(tr("Supplier invoice reference (optional)", "बिल नंबर (वैकल्पिक)")) }, enabled = !saving, singleLine = true)
                    Surface(Modifier.fillMaxWidth(), color = SoftBlue, shape = RoundedCornerShape(14.dp)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("${lines.size} ${tr("items", "सामान")}", fontWeight = FontWeight.Bold, color = Ink)
                            AmountRow(tr("Purchase total", "कुल खरीद"), money(total))
                            OutlinedTextField(paid, { paid = it }, Modifier.fillMaxWidth(), label = { Text(tr("Paid now (₹)", "अभी भुगतान (₹)")) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), enabled = !saving, singleLine = true)
                            AmountRow(tr("Balance due", "बाकी राशि"), amount?.let { money((total - it).coerceAtLeast(0.0)) } ?: "—",
                                MaterialTheme.colorScheme.error)
                        }
                    }
                    if ((amount ?: 0.0) > 0) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            listOf("Cash", "UPI", "Card").forEach { option ->
                                FilterChip(selected = method == option, onClick = { method = option }, label = { Text(option) }, enabled = !saving, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
                Button(
                    onClick = {
                        val chosen = supplier ?: return@Button
                        val request = PurchaseRequest(requestId, chosen, lines.toList(), invoice, amount ?: 0.0, method)
                        saving = true; error = null
                        scope.launch {
                            try { saved = savePurchase(request) }
                            catch (cancel: CancellationException) { throw cancel }
                            catch (failure: Exception) { error = failure.message ?: "Could not save purchase. Retry." }
                            finally { saving = false }
                        }
                    },
                    enabled = !saving && supplier != null && amount != null && amount <= total &&
                        kotlin.math.abs(amount * 100 - kotlin.math.round(amount * 100)) < 0.000001 &&
                        (amount == 0.0 || method.isNotBlank()),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                ) { Text(if (saving) tr("Saving…", "सहेज रहे हैं…") else tr("Save purchase", "खरीद सहेजें")) }
            }
        }
    }
    if (confirmDiscard) {
        AlertDialog(onDismissRequest = { confirmDiscard = false }, title = { Text(tr("Discard purchase?", "खरीद हटाएँ?")) },
            text = { Text(tr("This purchase is still unsaved.", "यह खरीद अभी सहेजी नहीं गई है।")) },
            confirmButton = { TextButton(onClick = onBack) { Text(tr("Discard", "हटाएँ")) } },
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
            confirmButton = { TextButton(onClick = { newSupplier = false; selectSupplier(Supplier("", name.trim(), phone.trim())) },
                enabled = name.isNotBlank() && (phone.isBlank() || phone.count(Char::isDigit) >= 8)) { Text(tr("Continue", "आगे बढ़ें")) } },
            dismissButton = { TextButton(onClick = { newSupplier = false }) { Text(tr("Cancel", "रद्द करें")) } })
    }
    if (picker) {
        val matches = remember(itemQuery, products) { similarCatalogProducts(itemQuery, products) }
        fun startLine(product: Product?, variant: Boolean) {
            editIndex = -1
            editLine = if (product != null) PurchaseLine(if (variant) "" else product.sku, product.name,
                if (variant) "" else product.sizeVariant, product.category, product.quantityUnit(), product.priceUnit(),
                0.0, 0.0, product.costPrice.toDouble(), product.price, sourceSku = if (variant) product.sku else "")
            else PurchaseLine("", itemQuery.trim(), "", "", "PIECE", "PIECE", 0.0, 0.0, 0.0, 0)
            picker = false
        }
        AlertDialog(onDismissRequest = { picker = false }, title = { Text(tr("Find or add item", "सामान खोजें या जोड़ें")) },
            text = { Column(Modifier.heightIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(itemQuery, { itemQuery = it }, Modifier.fillMaxWidth(), label = { Text(tr("Name, variant or SKU", "नाम, वेरिएंट या SKU")) },
                    trailingIcon = { IconButton(onClick = { onScan { itemQuery = it } }) { Icon(Icons.Rounded.QrCode2, tr("Scan SKU", "SKU स्कैन करें")) } }, singleLine = true)
                Text(tr("Catalogue matches", "मिलते-जुलते सामान"), color = Muted)
                LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(matches, key = { it.sku }) { product ->
                        Surface(Modifier.fillMaxWidth().clickable { startLine(product, false) }, color = SoftBlue, shape = RoundedCornerShape(10.dp)) {
                            Column(Modifier.padding(10.dp)) {
                                Text(listOf(product.name, product.sizeVariant).filter(String::isNotBlank).joinToString(" · "), fontWeight = FontWeight.Bold, color = Ink)
                                Text("${product.sku} · ${formatQuantity(product.stock)} ${unitShort(product.quantityUnit())}", color = Muted, fontSize = 12.sp)
                                TextButton(onClick = { startLine(product, true) }, contentPadding = PaddingValues(0.dp)) { Text(tr("Add variant", "वेरिएंट जोड़ें")) }
                            }
                        }
                    }
                }
                if (itemQuery.isNotBlank()) {
                    Text(if (matches.isEmpty()) tr("No matching item found.", "कोई मिलता-जुलता सामान नहीं मिला।") else tr("Check the matches before creating another SKU.", "नया SKU बनाने से पहले मिलते-जुलते सामान देखें।"), color = Muted, fontSize = 13.sp)
                    OutlinedButton(onClick = { startLine(null, false) }, Modifier.fillMaxWidth()) { Text(tr("Create new product", "नया सामान बनाएँ")) }
                }
            } }, confirmButton = { TextButton(onClick = { picker = false }) { Text(tr("Close", "बंद करें")) } })
    }
    editLine?.let { line ->
        PurchaseLineDialog(line, existingProducts = products, onDismiss = { editLine = null }) { updated ->
            if (editIndex >= 0) lines[editIndex] = updated else lines.add(updated)
            editLine = null
        }
    }
    if (showHistory) {
        AlertDialog(onDismissRequest = { showHistory = false }, title = { Text(tr("Purchase history", "खरीद इतिहास")) },
            text = { LazyColumn(Modifier.heightIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(overview.purchases, key = { it.number }) { purchase ->
                    Column {
                        Text(purchase.supplier, fontWeight = FontWeight.Bold, color = Ink)
                        Text("${purchase.number} · ${purchase.date}", color = Muted)
                        AmountRow(tr("Total", "कुल"), money(purchase.total))
                        AmountRow(tr("Due", "बाकी"), money(purchase.due))
                        HorizontalDivider()
                    }
                }
                if (overview.purchases.isEmpty()) item { Text(tr("No purchases yet", "अभी कोई खरीद नहीं")) }
            } }, confirmButton = { TextButton(onClick = { showHistory = false }) { Text(tr("Close", "बंद करें")) } })
    }
    saved?.let { result ->
        AlertDialog(onDismissRequest = onSaved, title = { Text(tr("Purchase saved", "खरीद सहेजी गई")) },
            text = { Text("${result.number}\n${money(result.total)} · ${tr("Due", "बाकी")} ${money(result.due)}") },
            confirmButton = { TextButton(onClick = onSaved) { Text(tr("Done", "हो गया")) } })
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

@Composable
private fun PurchaseLineDialog(line: PurchaseLine, existingProducts: List<Product>, onDismiss: () -> Unit, onSave: (PurchaseLine) -> Unit) {
    val isNew = line.sku.isBlank()
    var name by remember { mutableStateOf(line.name) }
    var variant by remember { mutableStateOf(line.sizeVariant) }
    var category by remember { mutableStateOf(line.category) }
    var categoryMenu by remember { mutableStateOf(false) }
    var unit by remember { mutableStateOf(line.unit) }
    var pricing by remember { mutableStateOf(line.pricingUnit) }
    var quantity by remember { mutableStateOf(if (line.quantity == 0.0) "" else formatQuantity(line.quantity)) }
    var measure by remember { mutableStateOf(if (line.measureQuantity == 0.0) "" else formatQuantity(line.measureQuantity)) }
    var cost by remember { mutableStateOf(if (line.unitCost == 0.0) "" else formatQuantity(line.unitCost)) }
    var sell by remember { mutableStateOf(if (line.sellingPrice == 0) "" else line.sellingPrice.toString()) }
    val qty = priceNumber(quantity)
    val measured = priceNumber(measure)
    val purchaseCost = priceNumber(cost)?.takeIf { it <= 100000000 }
    val sellingPrice = sell.toIntOrNull()
    val duplicate = isNew && existingProducts.any { it.name.trim().equals(name.trim(), true) && it.sizeVariant.trim().equals(variant.trim(), true) }
    val valid = name.isNotBlank() && category.isNotBlank() && !duplicate && validQuantity(qty, unit) && purchaseCost != null &&
        (unit == pricing || validQuantity(measured, pricing)) && (!isNew || (sellingPrice != null && sellingPrice >= 0))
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
                OutlinedTextField(sell, { sell = it }, label = { Text(tr("Selling price (₹)", "विक्रय कीमत (₹)")) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                if (duplicate) Text(tr("This product and variant already exists. Choose it from search.", "यह वेरिएंट पहले से मौजूद है।"), color = MaterialTheme.colorScheme.error)
            }
            OutlinedTextField(quantity, { quantity = it }, label = { Text("${tr("Quantity", "मात्रा")} (${unitShort(unit)})") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            if (unit != pricing) OutlinedTextField(measure, { measure = it }, label = { Text("${tr("Total measure", "कुल माप")} (${unitShort(pricing)})") },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            OutlinedTextField(cost, { cost = it }, label = { Text("${tr("Purchase cost", "खरीद लागत")}/${unitShort(pricing)} (₹)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            if (valid) AmountRow(tr("Line total", "कुल"), money((if (unit == pricing) qty!! else measured!!) * purchaseCost!!))
        } },
        confirmButton = { TextButton(onClick = {
            onSave(PurchaseLine(line.sku, name.trim(), variant.trim(), category.trim(), unit, pricing, qty!!,
                if (unit == pricing) 0.0 else measured!!, purchaseCost!!, sellingPrice ?: line.sellingPrice, line.sourceSku))
        }, enabled = valid) { Text(tr("Add item", "सामान जोड़ें")) } },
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
