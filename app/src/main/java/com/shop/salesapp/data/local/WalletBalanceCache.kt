package com.shop.salesapp.data.local

import com.shop.salesapp.data.local.CustomerCache
import android.content.Context
import java.util.concurrent.TimeUnit

data class WalletBalanceSnapshot(val amount: Int, val savedAtMillis: Long) {
    fun isFresh(nowMillis: Long = System.currentTimeMillis()): Boolean =
        savedAtMillis > 0L && nowMillis >= savedAtMillis && nowMillis - savedAtMillis <= WalletBalanceCache.maxAgeMillis
}

object WalletBalanceCache {
    private const val PREFS = "sales_app_wallet_balances"
    internal val maxAgeMillis = TimeUnit.MINUTES.toMillis(10)

    fun load(context: Context, normalizedPhone: String): WalletBalanceSnapshot? {
        val key = key(normalizedPhone) ?: return null
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.contains("$key.amount")) return null
        val savedAt = prefs.getLong("$key.savedAt", 0L)
        if (savedAt <= 0L || System.currentTimeMillis() < savedAt) {
            invalidate(context, normalizedPhone)
            return null
        }
        return WalletBalanceSnapshot(prefs.getInt("$key.amount", 0).coerceAtLeast(0), savedAt)
    }

    fun save(context: Context, normalizedPhone: String, amount: Int, nowMillis: Long = System.currentTimeMillis()) {
        val key = key(normalizedPhone) ?: return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("$key.amount", amount.coerceAtLeast(0))
            .putLong("$key.savedAt", nowMillis)
            .apply()
    }

    fun invalidate(context: Context, normalizedPhone: String) {
        val key = key(normalizedPhone) ?: return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove("$key.amount")
            .putLong("$key.savedAt", System.currentTimeMillis())
            .apply()
    }

    fun seed(context: Context, balances: Map<String, Int>, requestedAt: Long) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        balances.forEach { (phone, amount) ->
            val key = key(CustomerCache.normalizePhone(phone)) ?: return@forEach
            if (prefs.getLong("$key.savedAt", 0L) >= requestedAt) return@forEach
            editor.putInt("$key.amount", amount.coerceAtLeast(0))
            editor.putLong("$key.savedAt", requestedAt)
        }
        editor.apply()
    }

    private fun key(normalizedPhone: String): String? {
        val digits = normalizedPhone.filter(Char::isDigit)
        return digits.takeIf { it.length >= 8 }?.let { "wallet_$it" }
    }
}
