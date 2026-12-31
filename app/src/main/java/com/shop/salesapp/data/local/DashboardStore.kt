package com.shop.salesapp.data.local

import android.content.Context
import com.shop.salesapp.data.remote.HomeDashboard
import com.shop.salesapp.data.remote.SalesPeriod
import com.shop.salesapp.data.remote.StockAudit
import com.shop.salesapp.data.remote.StockAuditItem
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.Locale

internal object DashboardStore {
    private const val PREF_NAME = "dashboard_cache"
    private fun key(account: String) = "dashboard_" + account.trim().lowercase(Locale.ROOT)

    fun load(context: Context, account: String): HomeDashboard? {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val jsonStr = prefs.getString(key(account), null) ?: return null
        return try {
            parseDashboard(JSONObject(jsonStr))
        } catch (_: Exception) {
            null
        }
    }

    fun save(context: Context, account: String, dashboard: HomeDashboard) {
        try {
            val json = serializeDashboard(dashboard).toString()
            context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit().putString(key(account), json).apply()
        } catch (_: Exception) {}
    }

    private fun serializeDashboard(dashboard: HomeDashboard): JSONObject {
        val salesObj = JSONObject()
        dashboard.sales.forEach { (period, amount) -> salesObj.put(period.name, amount) }

        val startsObj = JSONObject()
        dashboard.periodStarts.forEach { (period, date) -> startsObj.put(period.name, date.toString()) }

        val dailyObj = JSONObject()
        dashboard.dailySales.forEach { (date, amount) -> dailyObj.put(date.toString(), amount) }

        val stockObj = JSONObject().apply {
            put("costValue", dashboard.stock.costValue)
            put("inStockSkus", dashboard.stock.inStockSkus)
            put("estimatedSkus", dashboard.stock.estimatedSkus)
            put("unvaluedSkus", dashboard.stock.unvaluedSkus)
            dashboard.stock.items?.let { items ->
                val itemsArr = JSONArray()
                items.forEach { item ->
                    itemsArr.put(JSONObject().apply {
                        put("sku", item.sku)
                        put("name", item.name)
                        put("quantity", item.quantity ?: JSONObject.NULL)
                        put("unit", item.unit)
                        put("costValue", item.costValue ?: JSONObject.NULL)
                        put("estimated", item.estimated)
                    })
                }
                put("items", itemsArr)
            }
        }

        return JSONObject().apply {
            put("sales", salesObj)
            put("periodStarts", startsObj)
            put("dailySales", dailyObj)
            put("stock", stockObj)
            put("today", dashboard.today?.toString() ?: "")
        }
    }

    private fun parseDashboard(response: JSONObject): HomeDashboard {
        val sales = response.getJSONObject("sales")
        val stock = response.getJSONObject("stock")
        val starts = response.optJSONObject("periodStarts") ?: JSONObject()
        val daily = response.optJSONObject("dailySales") ?: JSONObject()
        return HomeDashboard(
            sales = SalesPeriod.entries.associateWith { sales.optDouble(it.name, 0.0) },
            today = response.optString("today").takeIf { it.isNotBlank() }?.let(LocalDate::parse),
            periodStarts = SalesPeriod.entries.mapNotNull { period ->
                starts.optString(period.name).takeIf { it.isNotBlank() }
                    ?.let { period to LocalDate.parse(it) }
            }.toMap(),
            dailySales = daily.keys().asSequence().associate { date ->
                LocalDate.parse(date) to daily.getDouble(date)
            },
            stock = StockAudit(
                costValue = stock.optDouble("costValue", 0.0),
                inStockSkus = stock.optInt("inStockSkus", 0),
                estimatedSkus = stock.optInt("estimatedSkus", 0),
                unvaluedSkus = stock.optInt("unvaluedSkus", 0),
                items = stock.optJSONArray("items")?.let { items ->
                    List(items.length()) { index ->
                        val item = items.getJSONObject(index)
                        StockAuditItem(
                            sku = item.getString("sku"),
                            name = item.optString("name", ""),
                            quantity = if (item.isNull("quantity")) null else item.getDouble("quantity"),
                            unit = item.optString("unit", ""),
                            costValue = if (item.isNull("costValue")) null else item.getDouble("costValue"),
                            estimated = item.optBoolean("estimated", false)
                        )
                    }
                }
            )
        )
    }
}
