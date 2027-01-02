package com.shop.salesapp.ui.common

import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SavedCsvShareTest {
    @Test fun reportChooserSharesTheSavedCsvWithReadOnlyAccess() {
        val uri = Uri.parse("content://test.documents/report.csv")
        val chooser = createCsvShareChooser(uri, "Share CSV")

        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        assertEquals("Share CSV", chooser.getCharSequenceExtra(Intent.EXTRA_TITLE))
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, chooser.flags and uriPermissionFlags)
        assertEquals(uri, chooser.clipData?.getItemAt(0)?.uri)

        val send = IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java)
        assertNotNull(send)
        requireNotNull(send)
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("text/csv", send.type)
        assertEquals(uri, IntentCompat.getParcelableExtra(send, Intent.EXTRA_STREAM, Uri::class.java))
        assertEquals(uri, send.clipData?.getItemAt(0)?.uri)
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, send.flags and uriPermissionFlags)
    }

    private val uriPermissionFlags =
        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
}
