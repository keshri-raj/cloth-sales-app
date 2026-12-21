package com.shop.salesapp

import com.shop.salesapp.ui.theme.englishCategory
import org.junit.Assert.assertEquals
import org.junit.Test

class BillAndInvoiceFormattingTest {

    @Test fun englishCategoryStripsHindiTranslationsAndTrims() {
        assertEquals("Shirting", englishCategory("Shirting · शर्टिंग"))
        assertEquals("Sarees", englishCategory("Sarees · साड़ियाँ"))
        assertEquals("Innerwear", englishCategory("Innerwear · बनियान / अंडरवियर"))
        assertEquals("Thermals", englishCategory("Thermals"))
        assertEquals("Suiting", englishCategory("  Suiting · सूटिंग  "))
    }
}
