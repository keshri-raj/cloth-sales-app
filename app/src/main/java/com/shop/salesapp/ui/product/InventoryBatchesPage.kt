package com.shop.salesapp.ui.product

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shop.salesapp.data.remote.InventoryBatch
import com.shop.salesapp.data.remote.Product
import com.shop.salesapp.ui.model.formatQuantity
import com.shop.salesapp.ui.model.quantityUnit
import com.shop.salesapp.ui.model.unitShort
import com.shop.salesapp.ui.theme.Ink
import com.shop.salesapp.ui.theme.Muted
import com.shop.salesapp.ui.theme.tr
import kotlinx.coroutines.CancellationException

@Composable
internal fun InventoryBatchesPage(product: Product, loadBatches: suspend (String) -> List<InventoryBatch>) {
    var batches by remember(product.sku) { mutableStateOf<List<InventoryBatch>>(emptyList()) }
    var error by remember(product.sku) { mutableStateOf<String?>(null) }
    var loading by remember(product.sku) { mutableStateOf(true) }
    var refresh by remember(product.sku) { mutableIntStateOf(0) }
    LaunchedEffect(product.sku, product.stock, refresh) {
        loading = true
        error = null
        try {
            batches = loadBatches(product.sku)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: Exception) {
            error = failure.message ?: "Could not load purchase batches."
        } finally {
            loading = false
        }
    }
    Column(Modifier.fillMaxSize().padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr("Purchase batches", "खरीद बैच"), color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("${tr("Total stock", "कुल स्टॉक")}: ${formatQuantity(product.stock)} ${unitShort(product.quantityUnit())}", color = Muted)
        when {
            loading -> CircularProgressIndicator(Modifier.padding(12.dp))
            error != null -> {
                Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                OutlinedButton(onClick = { refresh++ }) { Text(tr("Retry", "फिर कोशिश करें")) }
            }
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(batches, key = { it.id }) { batch ->
                    Surface(shape = RoundedCornerShape(14.dp), color = Color.White, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("₹${formatQuantity(batch.unitCost)}/${unitShort(batch.pricingUnit)}", color = Ink, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                                Text("${formatQuantity(batch.remaining)} / ${formatQuantity(batch.quantity)} ${unitShort(product.quantityUnit())}", color = Ink, fontWeight = FontWeight.Bold)
                            }
                            Text(batch.date.ifBlank { tr("Existing stock", "मौजूदा स्टॉक") }, color = Muted)
                            if (batch.reference.isNotBlank()) Text(batch.reference, color = Muted, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}
