package com.shop.salesapp.ui.common

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.shop.salesapp.ui.theme.tr

@Composable
internal fun SavedCsvShareDialog(uri: String?, title: String, onClose: () -> Unit) {
    if (uri == null) return
    val context = LocalContext.current
    val shareTitle = tr("Share CSV", "CSV शेयर करें")
    var shareFailed by remember(uri) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Text(
                if (shareFailed) tr("Could not open sharing. The CSV is still saved.", "शेयरिंग नहीं खुली। CSV सहेजी गई है।")
                else tr("Share the saved CSV from here.", "सहेजी गई CSV यहाँ से शेयर करें।")
            )
        },
        confirmButton = {
            TextButton(onClick = {
                try {
                    context.startActivity(createCsvShareChooser(Uri.parse(uri), shareTitle))
                    onClose()
                } catch (_: ActivityNotFoundException) {
                    shareFailed = true
                } catch (_: SecurityException) {
                    shareFailed = true
                }
            }) { Text(shareTitle) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(tr("Done", "हो गया")) } }
    )
}

internal fun createCsvShareChooser(file: Uri, title: String): Intent {
    val mimeType = "text/csv"
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, file)
        clipData = ClipData("CSV report", arrayOf(mimeType), ClipData.Item(file))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return Intent.createChooser(send, title)
}
