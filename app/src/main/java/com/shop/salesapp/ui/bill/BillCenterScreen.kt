package com.shop.salesapp.ui.bill

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.automirrored.rounded.AssignmentReturn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shop.salesapp.ui.home.ActionCard
import com.shop.salesapp.ui.theme.Ink
import com.shop.salesapp.ui.theme.ClothActionBlue
import com.shop.salesapp.ui.theme.Muted
import com.shop.salesapp.ui.theme.tr

@Composable
fun BillCenterScreen(padding: PaddingValues, onCreateBillOrOrder: () -> Unit, onFindBill: () -> Unit, onReturns: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Spacer(Modifier.height(14.dp)); Text(tr("Bills & Orders", "बिल और ऑर्डर"), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Ink)
        ActionCard(tr("Create bill or order", "बिल या ऑर्डर बनाएँ"), tr("Choose Bill or Order", "बिल या ऑर्डर चुनें"), Icons.AutoMirrored.Rounded.ReceiptLong, ClothActionBlue, Ink, Muted, onCreateBillOrOrder, outline = true)
        ActionCard(tr("Search bills & orders", "बिल और ऑर्डर खोजें"), tr("Search by bill/order number, customer name, or phone", "बिल या ऑर्डर नंबर, ग्राहक नाम या फ़ोन से खोजें"), Icons.Rounded.Search, ClothActionBlue, Ink, Muted, onFindBill, outline = true)
        ActionCard(tr("Returns", "रिटर्न"), tr("Find a bill, return eligible items, and review past returns", "बिल खोजें, सामान वापस करें और पुराने रिटर्न देखें"), Icons.AutoMirrored.Rounded.AssignmentReturn, ClothActionBlue, Ink, Muted, onReturns, outline = true)
    }
}
