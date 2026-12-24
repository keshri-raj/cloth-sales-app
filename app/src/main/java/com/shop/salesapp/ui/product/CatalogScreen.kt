package com.shop.salesapp.ui.product

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shop.salesapp.data.remote.DeletionRequest
import com.shop.salesapp.data.remote.Product
import com.shop.salesapp.qr.createQrBitmap
import com.shop.salesapp.ui.common.AdminDeletionRequestsSection
import com.shop.salesapp.ui.common.BillClothThumbnail
import com.shop.salesapp.ui.model.formatQuantity
import com.shop.salesapp.ui.model.quantityUnit
import com.shop.salesapp.ui.model.priceUnit
import com.shop.salesapp.ui.model.unitPriceHindi
import com.shop.salesapp.ui.model.unitShort
import com.shop.salesapp.ui.theme.Ink
import com.shop.salesapp.ui.theme.Muted
import com.shop.salesapp.ui.theme.Teal
import com.shop.salesapp.ui.theme.tr
import java.math.BigInteger
import java.util.Locale

private enum class CatalogFilter { All, Available, OutOfStock, LowStock }

/** Stock threshold below which a product is considered "Low Stock". */
private const val LOW_STOCK_THRESHOLD = 5.0
private val sizeNormalizationPattern = Regex("[\\s._-]+")
private val naturalSizeTokenPattern = Regex("\\d+|\\D+")

private val clothingSizeRanks = mapOf(
    "xxs" to 0, "2xs" to 0, "extraextrasmall" to 0,
    "xs" to 1, "xsmall" to 1, "extrasmall" to 1,
    "s" to 2, "small" to 2,
    "m" to 3, "medium" to 3,
    "l" to 4, "large" to 4,
    "xl" to 5, "xlarge" to 5, "1xl" to 5,
    "xxl" to 6, "2xl" to 6,
    "xxxl" to 7, "3xl" to 7,
    "4xl" to 8, "5xl" to 9, "6xl" to 10
)

internal fun compareProductSizes(first: String, second: String): Int {
    val a = first.trim()
    val b = second.trim()
    if (a.isEmpty() || b.isEmpty()) return when {
        a.isEmpty() && b.isEmpty() -> 0
        a.isEmpty() -> 1
        else -> -1
    }

    fun normalizedSize(value: String) = value.lowercase(Locale.ROOT)
        .removePrefix("size")
        .trim()
        .replace(sizeNormalizationPattern, "")

    val normalizedA = normalizedSize(a)
    val normalizedB = normalizedSize(b)
    val rankA = clothingSizeRanks[normalizedA]
    val rankB = clothingSizeRanks[normalizedB]
    if (rankA != null || rankB != null) {
        if (rankA == null) return 1
        if (rankB == null) return -1
        if (rankA != rankB) return rankA.compareTo(rankB)
    }

    val numberA = normalizedA.toBigDecimalOrNull()
    val numberB = normalizedB.toBigDecimalOrNull()
    if (numberA != null && numberB != null) return numberA.compareTo(numberB)

    val tokensA = naturalSizeTokenPattern.findAll(normalizedA).map { it.value }.toList()
    val tokensB = naturalSizeTokenPattern.findAll(normalizedB).map { it.value }.toList()
    for (index in 0 until minOf(tokensA.size, tokensB.size)) {
        val tokenA = tokensA[index]
        val tokenB = tokensB[index]
        val tokenComparison = if (tokenA.first().isDigit() && tokenB.first().isDigit()) {
            BigInteger(tokenA).compareTo(BigInteger(tokenB))
        } else if (tokenA.first().isDigit() != tokenB.first().isDigit()) {
            if (tokenA.first().isDigit()) -1 else 1
        } else {
            tokenA.compareTo(tokenB)
        }
        if (tokenComparison != 0) return tokenComparison
    }
    return tokensA.size.compareTo(tokensB.size)
}

internal fun compareCatalogProducts(first: Product, second: Product): Int {
    val nameComparison = String.CASE_INSENSITIVE_ORDER.compare(first.name.trim(), second.name.trim())
    if (nameComparison != 0) return nameComparison

    val genderComparison = String.CASE_INSENSITIVE_ORDER.compare(first.gender.trim(), second.gender.trim())
    if (genderComparison != 0) return genderComparison

    val sizeComparison = compareProductSizes(first.sizeVariant, second.sizeVariant)
    if (sizeComparison != 0) return sizeComparison

    return first.sku.compareTo(second.sku, ignoreCase = true)
}

@Composable
fun CatalogScreen(
    padding: PaddingValues,
    products: List<Product>,
    live: Boolean,
    query: String,
    onQuery: (String) -> Unit,
    onScan: () -> Unit,
    syncing: Boolean,
    onSync: () -> Unit,
    isAdministrator: Boolean,
    requests: List<DeletionRequest>,
    restockRequests: List<DeletionRequest>,
    printedQrSkus: Set<String>,
    onQrPrintedChange: (List<Product>, Boolean) -> Unit,
    onRequestDeletion: (Product) -> Unit,
    onReviewRequest: (DeletionRequest, Boolean) -> Unit,
    onReviewRestockRequest: (DeletionRequest, Boolean) -> Unit,
    onAvailabilityChange: (Product, Boolean) -> Unit,
    imageLoader: suspend (String) -> ByteArray?,
    onProductQr: (Product) -> Unit,
    onProductDetails: (Product) -> Unit,
    onPrintLabels: (List<Product>) -> Unit,
    onShareCatalog: () -> Unit,
    onAddStock: (Product) -> Unit,
    onRequestRestock: (Product) -> Unit,
    onBack: () -> Unit
) {
    var showUnavailable by remember { mutableStateOf(false) }
    var showRequests by remember { mutableStateOf(false) }
    var showRestockRequests by remember { mutableStateOf(false) }
    var selectingForPrint by remember { mutableStateOf(false) }
    var selectedFilter by remember { mutableStateOf(CatalogFilter.All) }
    val selectedSkus = remember { mutableStateListOf<String>() }
    val labelCopies = remember { mutableStateMapOf<String, Int>() }
    val alphabeticalProducts = ::compareCatalogProducts
    val matchingProducts = products.filter {
        it.available && (query.isBlank() || it.name.contains(query, ignoreCase = true) || it.sku.contains(query, ignoreCase = true))
    }.sortedWith(alphabeticalProducts)
    val visibleProducts = when (selectedFilter) {
        CatalogFilter.All -> matchingProducts
        CatalogFilter.Available -> matchingProducts.filter { it.stock > 0.0 }
        CatalogFilter.OutOfStock -> matchingProducts.filter { it.stock <= 0.0 }
        CatalogFilter.LowStock -> matchingProducts.filter { it.stock > 0.0 && it.stock <= LOW_STOCK_THRESHOLD }
    }
    val selectedProducts = products.filter { it.sku in selectedSkus && it.available }.sortedWith(alphabeticalProducts)
    val selectedLabelCount = selectedProducts.sumOf { labelCopies[it.sku] ?: 1 }
    val pendingLabels = matchingProducts.count { it.sku !in printedQrSkus }
    val availableCount = matchingProducts.count { it.stock > 0.0 }
    val outOfStockCount = matchingProducts.count { it.stock <= 0.0 }
    val lowStockCount = matchingProducts.count { it.stock > 0.0 && it.stock <= LOW_STOCK_THRESHOLD }
    val pendingRequests = requests.count { it.status.equals("PENDING", ignoreCase = true) }
    val pendingRestockRequests = restockRequests.count { it.status.equals("PENDING", ignoreCase = true) }
    val unavailableProducts = products.filterNot { it.available }.filter {
        query.isBlank() || it.name.contains(query, ignoreCase = true) || it.sku.contains(query, ignoreCase = true)
    }.sortedWith(alphabeticalProducts)

    fun selectUnprintedVisible() {
        selectedSkus.clear()
        labelCopies.clear()
        visibleProducts.filter { it.sku !in printedQrSkus }.forEach { product ->
            selectedSkus.add(product.sku)
            labelCopies[product.sku] = 1
        }
        selectingForPrint = true
    }

    Column(Modifier.fillMaxSize().background(Color(0xFFFFFBF5)).padding(padding).padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr("Back", "वापस"), tint = Color(0xFF062B49), modifier = Modifier.size(24.dp))
            }
            Text(tr("Catalogue", "कैटलॉग"), Modifier.weight(1f), color = Color(0xFF062B49), fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            IconButton(onClick = onShareCatalog, modifier = Modifier.size(44.dp)) {
                Icon(Icons.Rounded.Share, contentDescription = tr("Share catalogue", "कैटलॉग शेयर करें"), tint = Color(0xFF062B49), modifier = Modifier.size(24.dp))
            }
            IconButton(onClick = onSync, enabled = live && !syncing, modifier = Modifier.size(44.dp)) {
                if (syncing) androidx.compose.material3.CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Color(0xFF062B49))
                else Icon(Icons.Rounded.Refresh, contentDescription = tr("Sync catalogue", "कैटलॉग सिंक करें"), tint = if (live) Color(0xFF062B49) else Muted, modifier = Modifier.size(24.dp))
            }
        }
        OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp),
            placeholder = { Text(tr("Search cloth name or code", "कपड़े का नाम या कोड खोजें"), fontSize = 14.sp) },
            leadingIcon = { Icon(Icons.Rounded.Search, null, modifier = Modifier.size(22.dp)) },
            trailingIcon = {
                IconButton(onClick = onScan, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Rounded.QrCode2, contentDescription = tr("Scan clothes", "कपड़े स्कैन करें"), tint = Teal, modifier = Modifier.size(22.dp))
                }
            },
            shape = RoundedCornerShape(14.dp)
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CatalogFilterChip(tr("All", "सभी"), selectedFilter == CatalogFilter.All) { selectedFilter = CatalogFilter.All }
            CatalogFilterChip("${tr("Available", "उपलब्ध")} $availableCount", selectedFilter == CatalogFilter.Available) { selectedFilter = CatalogFilter.Available }
            CatalogFilterChip("${tr("Out of stock", "स्टॉक ख़त्म")} $outOfStockCount", selectedFilter == CatalogFilter.OutOfStock, alertColor = outOfStockCount > 0) { selectedFilter = CatalogFilter.OutOfStock }
            CatalogFilterChip("${tr("Low stock", "कम स्टॉक")} $lowStockCount", selectedFilter == CatalogFilter.LowStock, alertColor = lowStockCount > 0) { selectedFilter = CatalogFilter.LowStock }
        }
        Spacer(Modifier.height(8.dp))

        if (selectingForPrint) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        tr("${selectedProducts.size} selected · $pendingLabels unprinted", "${selectedProducts.size} चुने · $pendingLabels बिना प्रिंट"),
                        color = Ink,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f),
                        maxLines = 1
                    )
                    TextButton(onClick = ::selectUnprintedVisible, contentPadding = PaddingValues(horizontal = 5.dp)) {
                        Text(tr("Select unprinted", "बिना प्रिंट चुनें"), color = Color(0xFFB64B15), fontSize = 13.sp, maxLines = 1)
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = { selectedSkus.clear(); labelCopies.clear(); selectingForPrint = false },
                        contentPadding = PaddingValues(horizontal = 7.dp)
                    ) { Text(tr("Cancel", "रद्द करें"), color = Color(0xFFB64B15)) }
                    TextButton(
                        onClick = {
                            val markPrinted = !selectedProducts.all { it.sku in printedQrSkus }
                            onQrPrintedChange(selectedProducts, markPrinted)
                        },
                        enabled = selectedProducts.isNotEmpty(),
                        contentPadding = PaddingValues(horizontal = 7.dp)
                    ) {
                        Text(
                            if (selectedProducts.isNotEmpty() && selectedProducts.all { it.sku in printedQrSkus }) tr("Mark unprinted", "बिना प्रिंट चिह्नित करें")
                            else tr("Mark printed", "प्रिंट चिह्नित करें"),
                            color = Color(0xFFB64B15)
                        )
                    }
                }
                Button(
                    onClick = {
                        val productsToPrint = selectedProducts.flatMap { product -> List(labelCopies[product.sku] ?: 1) { product } }
                        onPrintLabels(productsToPrint)
                    },
                    enabled = selectedLabelCount > 0,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(13.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(7.dp))
                    Text(tr("Create label PDF · $selectedLabelCount labels", "लेबल PDF बनाएँ · $selectedLabelCount लेबल"), fontSize = 14.sp, maxLines = 1)
                }
            }
        } else {
            Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("$pendingLabels labels pending", "$pendingLabels लेबल बाकी"), color = Ink, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                TextButton(onClick = { selectingForPrint = true; selectedSkus.clear(); labelCopies.clear() }, contentPadding = PaddingValues(horizontal = 4.dp)) {
                    Icon(Icons.Rounded.Print, contentDescription = null, tint = Color(0xFFB64B15), modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tr("Print labels", "लेबल प्रिंट करें"), color = Color(0xFFB64B15), fontSize = 13.sp)
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            items(visibleProducts, key = { "catalog:${it.sku}" }) { product ->
                CatalogProductRow(
                    product = product,
                    imageLoader = imageLoader,
                    selectionMode = selectingForPrint,
                    selected = product.sku in selectedSkus,
                    labelCopies = labelCopies[product.sku] ?: 1,
                    isAdministrator = isAdministrator,
                    onLabelCopiesChange = { labelCopies[product.sku] = it },
                    onToggleSelection = {
                        if (product.sku in selectedSkus) {
                            selectedSkus.remove(product.sku)
                            labelCopies.remove(product.sku)
                        } else {
                            selectedSkus.add(product.sku)
                            labelCopies[product.sku] = 1
                        }
                    },
                    onDetails = { onProductDetails(product) },
                    onShowQr = { onProductQr(product) },
                    onAddStock = { onAddStock(product) },
                    onRequestRestock = { onRequestRestock(product) }
                )
            }
            if (visibleProducts.isEmpty()) item {
                Text(
                    when {
                        !live -> tr("Connect to Shop to load the catalogue.", "कैटलॉग लोड करने के लिए Shop से जुड़ें।")
                        query.isNotBlank() -> tr("No clothes match this search.", "इस खोज से कोई कपड़ा नहीं मिला।")
                        selectedFilter == CatalogFilter.Available -> tr("No in-stock clothes.", "स्टॉक में कपड़े नहीं हैं।")
                        selectedFilter == CatalogFilter.OutOfStock -> tr("No out-of-stock clothes.", "स्टॉक ख़त्म वाला कोई कपड़ा नहीं है।")
                        selectedFilter == CatalogFilter.LowStock -> tr("No low-stock clothes. All items are well stocked.", "कम स्टॉक वाला कोई कपड़ा नहीं है।")
                        else -> tr("No available clothes found.", "कोई उपलब्ध कपड़ा नहीं मिला।")
                    },
                    color = Muted,
                    fontSize = 15.sp,
                    modifier = Modifier.padding(10.dp)
                )
            }
            if (isAdministrator && unavailableProducts.isNotEmpty()) item {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { showUnavailable = !showUnavailable },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(if (showUnavailable) tr("Hide unavailable clothes", "अनुपलब्ध कपड़े छिपाएँ") else tr("Unavailable clothes (${unavailableProducts.size})", "अनुपलब्ध कपड़े (${unavailableProducts.size})"))
                }
            }
            if (showUnavailable && isAdministrator) items(unavailableProducts, key = { "unavailable:${it.sku}" }) { product ->
                Card(shape = RoundedCornerShape(13.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFFF5F6F7))) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(product.name, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            val priceUnit = product.priceUnit()
                            Text("${product.sku} · ₹${product.price}${if (priceUnit == "PIECE") "" else "/${unitShort(priceUnit)}"}", color = Muted, fontSize = 12.sp)
                        }
                        TextButton(onClick = { onAvailabilityChange(product, true) }) { Text(tr("Restore", "वापस लाएँ"), color = Teal) }
                    }
                }
            }
            // Restock requests section (admin only)
            if (isAdministrator && restockRequests.isNotEmpty()) item {
                Spacer(Modifier.height(8.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth().clickable { showRestockRequests = !showRestockRequests },
                    shape = RoundedCornerShape(15.dp),
                    color = Color(0xFFFFFBF0),
                    border = BorderStroke(1.dp, Color(0xFFE8D090))
                ) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Warning, contentDescription = null, tint = Color(0xFFB27A00), modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(tr("Restock requests", "री-स्टॉक अनुरोध"), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Surface(shape = CircleShape, color = Color(0xFFFDE8B0)) {
                            Text(pendingRestockRequests.toString(), modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp), color = Color(0xFF7A5100), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = if (showRestockRequests) tr("Hide", "छिपाएँ") else tr("Show", "दिखाएँ"), tint = Muted)
                    }
                }
                if (showRestockRequests) {
                    Spacer(Modifier.height(8.dp))
                    AdminDeletionRequestsSection("RESTOCK", restockRequests, onReviewRestockRequest)
                }
            }
            // Deletion requests section (admin only)
            if (isAdministrator) item {
                Spacer(Modifier.height(8.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth().clickable { showRequests = !showRequests },
                    shape = RoundedCornerShape(15.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, Color(0xFFE1E7EE))
                ) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Cloth removal requests", "कपड़ा हटाने के अनुरोध"), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Surface(shape = CircleShape, color = Color(0xFFEDF1F6)) {
                            Text(pendingRequests.toString(), modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp), color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = if (showRequests) tr("Hide requests", "अनुरोध छिपाएँ") else tr("Show requests", "अनुरोध दिखाएँ"), tint = Muted)
                    }
                }
                if (showRequests) {
                    Spacer(Modifier.height(8.dp))
                    AdminDeletionRequestsSection("PRODUCT", requests, onReviewRequest)
                }
            }
        }
    }
}

@Composable
private fun CatalogFilterChip(label: String, selected: Boolean, alertColor: Boolean = false, onClick: () -> Unit) {
    val bgColor = when {
        selected -> Color(0xFF173B60)
        alertColor -> Color(0xFFFFF3CD)
        else -> Color.White
    }
    val textColor = when {
        selected -> Color.White
        alertColor -> Color(0xFF7A5100)
        else -> Color(0xFF31465D)
    }
    val borderColor = when {
        selected -> null
        alertColor -> Color(0xFFE8D090)
        else -> Color(0xFFD9E0E8)
    }
    Surface(
        modifier = Modifier.height(34.dp).clickable(onClick = onClick),
        shape = CircleShape,
        color = bgColor,
        border = if (borderColor != null) BorderStroke(1.dp, borderColor) else null
    ) {
        Box(Modifier.height(34.dp), contentAlignment = Alignment.Center) {
            Text(label, modifier = Modifier.padding(horizontal = 10.dp), color = textColor, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}

@Composable
internal fun CatalogProductRow(
    product: Product,
    imageLoader: suspend (String) -> ByteArray?,
    selectionMode: Boolean,
    selected: Boolean,
    labelCopies: Int,
    isAdministrator: Boolean,
    onLabelCopiesChange: (Int) -> Unit,
    onToggleSelection: () -> Unit,
    onDetails: () -> Unit,
    onShowQr: () -> Unit,
    onAddStock: () -> Unit,
    onRequestRestock: () -> Unit,
    actionLabel: String = tr("Stock", "स्टॉक"),
    showStockAndQr: Boolean = true,
    onAddVariant: (() -> Unit)? = null,
    stockSelected: Boolean = false,
    variantSelected: Boolean = false,
    showLeftCheckbox: Boolean = false,
    mappedSelected: Boolean = false,
    activeMapMode: Boolean = false
) {
    val qrBitmap = if (showStockAndQr) remember(product.sku) { createQrBitmap(product.sku).asImageBitmap() } else null
    val priceUnit = product.priceUnit()
    val stockUnit = product.quantityUnit()
    val stockAmount = "${formatQuantity(product.stock)} ${if (stockUnit == "PIECE") "pcs" else unitShort(stockUnit)}"
    val stockBackground = when {
        product.stock <= 0.0 -> Color(0xFFFEE2E2)
        product.stock <= LOW_STOCK_THRESHOLD -> Color(0xFFFEF0C3)
        else -> Color(0xFFDCFCE7)
    }
    val stockText = when {
        product.stock <= 0.0 -> Color(0xFF991B1B)
        product.stock <= LOW_STOCK_THRESHOLD -> Color(0xFF7A5100)
        else -> Color(0xFF166534)
    }
    val activeRowSelected = if (activeMapMode) mappedSelected else stockSelected
    val rowSelected = if (showLeftCheckbox) stockSelected || mappedSelected || variantSelected else selectionMode && selected
    val rowColor = if (rowSelected) Color(0xFFEAF3FF) else Color(0xFFFFFFFF)
    val rowBorder = if (rowSelected) Color(0xFF2E78B7) else Color(0xFFDDE2E8)
    val isOutOfStock = product.stock <= 0.0
    val isLowStock = product.stock > 0.0 && product.stock <= LOW_STOCK_THRESHOLD
    BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom = if (showLeftCheckbox) 6.dp else 8.dp)) {
        val scale = ((maxWidth.value / 366f)).coerceIn(0.85f, 1.15f)
        fun dpSize(value: Float) = (value * scale).dp
        fun spSize(value: Float) = value.sp
        val thumbSize = if (showLeftCheckbox) 84.dp else 110.dp
        val actionWidth = 70.dp
        val qrSize = 60.dp
        val padding = if (showLeftCheckbox) 8.dp else 10.dp

        Surface(
            modifier = Modifier.fillMaxWidth().heightIn(min = if (showLeftCheckbox) 100.dp else 132.dp).clickable {
                if (selectionMode) onToggleSelection() else onDetails()
            },
            shape = RoundedCornerShape(14.dp),
            color = rowColor,
            border = BorderStroke(1.dp, rowBorder),
            shadowElevation = 0.dp
        ) {
            Column(Modifier.padding(padding)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(Modifier.size(thumbSize).clip(RoundedCornerShape(10.dp))) {
                        BillClothThumbnail(product, imageLoader, Modifier.fillMaxSize())
                        if (showLeftCheckbox && (stockSelected || mappedSelected)) Row(
                            Modifier.align(Alignment.TopEnd).padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (stockSelected) Surface(shape = RoundedCornerShape(5.dp), color = Color(0xFFDCFCE7)) {
                                Text(tr("Receive", "रिसीव"), color = Color(0xFF166534), fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp), maxLines = 1)
                            }
                            if (mappedSelected) Surface(shape = RoundedCornerShape(5.dp), color = Color(0xFFE1EEFF)) {
                                Text(tr("Map", "मैप"), color = Color(0xFF103D68), fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp), maxLines = 1)
                            }
                        }
                        if (showStockAndQr || showLeftCheckbox) Surface(
                            modifier = Modifier.align(Alignment.BottomStart).padding(start = 5.dp, bottom = 5.dp),
                            shape = RoundedCornerShape(11.dp), color = stockBackground
                        ) {
                            Text(stockAmount, Modifier.height(22.dp).padding(horizontal = 8.dp), color = stockText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f).align(Alignment.CenterVertically), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(product.name, color = Color(0xFF062B49), fontSize = if (showLeftCheckbox) 15.sp else 16.sp, lineHeight = if (showLeftCheckbox) 17.sp else 19.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(product.sku, color = Color(0xFF656D78), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(shape = RoundedCornerShape(5.dp), color = Color(0xFFF0F1F3)) {
                                Text(product.sizeVariant.ifBlank { tr("One size", "एक साइज़") }, Modifier.heightIn(min = 20.dp).padding(horizontal = 6.dp), color = Color(0xFF41464D), fontSize = if (showLeftCheckbox) 11.sp else 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                            if (product.gender.isNotBlank()) Surface(shape = RoundedCornerShape(5.dp), color = Color(0xFFE1EEFF)) {
                                Text(product.gender, Modifier.heightIn(min = 20.dp).padding(horizontal = 6.dp), color = Color(0xFF103D68), fontSize = if (showLeftCheckbox) 11.sp else 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                        }
                        Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("₹${product.price}", color = Color(0xFFB9470A), fontSize = if (showLeftCheckbox) 16.sp else 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text("/ ${if (priceUnit == "PIECE") "pc" else unitShort(priceUnit)}", color = Color(0xFF41464D), fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                        }
                    }
                    if (showLeftCheckbox) {
                        Spacer(Modifier.width(4.dp))
                        Column(Modifier.width(82.dp).height(84.dp), horizontalAlignment = Alignment.End) {
                            Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                                Checkbox(
                                    checked = activeRowSelected,
                                    onCheckedChange = { onDetails() },
                                    modifier = Modifier.size(30.dp),
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = Color(0xFF087236),
                                        uncheckedColor = Color(0xFF41464D),
                                        checkmarkColor = Color.White
                                    )
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            if (onAddVariant != null) Box(
                                Modifier.width(82.dp).height(48.dp).clickable(onClick = onAddVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    Modifier.width(78.dp).height(28.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color.White,
                                    border = BorderStroke(1.5.dp, Color(0xFF087236))
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                        Icon(Icons.Rounded.Add, null, tint = Color(0xFF087236), modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(1.dp))
                                        Text(tr("Variant", "वेरिएंट"), color = Color(0xFF087236), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    }
                                }
                            }
                            else Spacer(Modifier.height(48.dp))
                        }
                    } else {
                    Spacer(Modifier.width(9.dp))
                    Box(Modifier.width(1.dp).height(100.dp).background(Color(0xFFDDE2E8)).align(Alignment.CenterVertically))
                    Spacer(Modifier.width(9.dp))
                    Column(Modifier.width(actionWidth), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        when {
                            selectionMode -> Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
                                Checkbox(checked = selected, onCheckedChange = { onToggleSelection() }, modifier = Modifier.size(30.dp))
                            }
                            onAddVariant != null -> Box(Modifier.fillMaxWidth().height(48.dp).clickable(onClick = onAddVariant), contentAlignment = Alignment.Center) {
                                Surface(Modifier.fillMaxWidth().height(32.dp), shape = RoundedCornerShape(16.dp), color = Color(0xFF062F53)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                        Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(2.dp))
                                        Text(tr("Variant", "वेरिएंट"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    }
                                }
                            }
                            isAdministrator -> Box(Modifier.fillMaxWidth().height(48.dp).clickable(onClick = onAddStock), contentAlignment = Alignment.Center) {
                                Surface(Modifier.fillMaxWidth().height(32.dp), shape = RoundedCornerShape(16.dp), color = Color(0xFF062F53)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                        Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(2.dp))
                                        Text(actionLabel, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    }
                                }
                            }
                            isOutOfStock || isLowStock -> Box(Modifier.fillMaxWidth().height(48.dp).clickable(onClick = onRequestRestock), contentAlignment = Alignment.Center) {
                                Surface(Modifier.fillMaxWidth().height(32.dp), shape = RoundedCornerShape(16.dp), color = Color(0xFFFEF0C3)) {
                                    Box(contentAlignment = Alignment.Center) { Text(tr("Restock", "स्टॉक"), color = Color(0xFF7A5100), fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                                }
                            }
                            else -> Spacer(Modifier.height(48.dp))
                        }
                        if (qrBitmap != null) Surface(
                            modifier = Modifier.size(qrSize).clickable(onClick = onShowQr),
                            shape = RoundedCornerShape(8.dp), color = Color.White,
                            border = BorderStroke(1.dp, Color(0xFFDDE2E8))
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Image(qrBitmap, contentDescription = tr("Show QR code", "QR कोड दिखाएँ"), modifier = Modifier.size(50.dp))
                            }
                        }
                    }
                    }
                }

                if (selectionMode && selected) {
                    Spacer(Modifier.height(dpSize(8f)))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Surface(
                            shape = RoundedCornerShape(dpSize(20f)),
                            color = Color(0xFFFFF2E4),
                            border = BorderStroke(dpSize(1f), Color(0xFFFFDFC3))
                        ) {
                            Row(
                                Modifier.padding(start = dpSize(6f), top = dpSize(2f), end = dpSize(3f), bottom = dpSize(2f)),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Print, contentDescription = tr("Label copies", "लेबल संख्या"), tint = Color(0xFFB64B15), modifier = Modifier.size(dpSize(16f)))
                                IconButton(
                                    onClick = { onLabelCopiesChange((labelCopies - 1).coerceAtLeast(1)) },
                                    enabled = labelCopies > 1,
                                    modifier = Modifier.size(dpSize(28f))
                                ) {
                                    Icon(Icons.Rounded.Remove, contentDescription = tr("Remove one label", "एक लेबल घटाएँ"), modifier = Modifier.size(dpSize(16f)))
                                }
                                Text(labelCopies.toString(), color = Ink, fontSize = spSize(14f), fontWeight = FontWeight.Bold, modifier = Modifier.width(dpSize(21f)), textAlign = TextAlign.Center)
                                IconButton(
                                    onClick = { onLabelCopiesChange(labelCopies + 1) },
                                    modifier = Modifier.size(dpSize(28f))
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = tr("Add one label", "एक लेबल बढ़ाएँ"), modifier = Modifier.size(dpSize(16f)))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
