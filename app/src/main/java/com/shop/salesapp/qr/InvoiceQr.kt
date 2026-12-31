package com.shop.salesapp.qr

internal object InvoiceQr {
    private const val PREFIX = "avani-suto:invoice:"

    fun encode(number: String): String = PREFIX + number.trim()

    fun decode(value: String): String? =
        value.trim().takeIf { it.startsWith(PREFIX) }
            ?.removePrefix(PREFIX)?.trim()?.takeIf { it.isNotEmpty() }
}
