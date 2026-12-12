package com.osf.tahmin

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class MonthItem(val id: String, val label: String, val updated: String)

data class Values(val bedas: Double, val ayedas: Double, val toroslar: Double, val total: Double)

data class HourRow(
    val hour: String,
    val bedasT: Double, val bedasG: Double,
    val ayedasT: Double, val ayedasG: Double,
    val torosT: Double, val torosG: Double,
    val totalT: Double, val totalG: Double,
)

data class DayItem(
    val day: Int,
    val forecast: Values,
    val actual: Values?,
    val diff: Double?,
    val diffPct: Double?,
    val lot: Int,
    val hours: List<HourRow>,
)

data class CompanySummary(
    val name: String, val forecast: Double, val actual: Double, val diff: Double, val diffPct: Double?,
)

data class MonthData(
    val label: String,
    val updated: String,
    val forecastAllDays: Double,
    val lotAllDays: Int,
    val forecastDays: Int,
    val comparableDays: Int,
    val companies: List<CompanySummary>,
    val total: CompanySummary,
    val days: List<DayItem>,
)

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("osf", Context.MODE_PRIVATE)
    var url: String
        get() = prefs.getString("url", null)?.takeIf { it.isNotBlank() } ?: BuildConfig.SERVICE_URL
        set(v) = prefs.edit().putString("url", v.trim()).apply()
    var key: String
        get() = prefs.getString("key", null)?.takeIf { it.isNotBlank() } ?: BuildConfig.SERVICE_KEY
        set(v) = prefs.edit().putString("key", v.trim()).apply()
    val isConfigured: Boolean get() = url.startsWith("https://") || url.startsWith("http://10.0.2.2")
}

class Api(private val settings: Settings) {

    private fun get(params: Map<String, String>): JSONObject {
        val query = (params + ("key" to settings.key)).entries.joinToString("&") {
            "${it.key}=${URLEncoder.encode(it.value, "UTF-8")}"
        }
        val conn = URL("${settings.url}?$query").openConnection() as HttpURLConnection
        conn.connectTimeout = 20_000
        conn.readTimeout = 90_000
        conn.instanceFollowRedirects = true
        try {
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) throw Exception("Sunucu hatası ($code)")
            val json = try { JSONObject(body) } catch (e: Exception) {
                throw Exception("Servis beklenmeyen bir yanıt döndü. Adresi kontrol edin.")
            }
            if (!json.optBoolean("ok")) throw Exception(json.optString("error", "Bilinmeyen hata"))
            return json
        } finally {
            conn.disconnect()
        }
    }

    suspend fun months(): List<MonthItem> = withContext(Dispatchers.IO) {
        val arr = get(mapOf("action" to "months")).getJSONArray("data")
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            MonthItem(o.getString("id"), o.getString("label"), o.optString("updated"))
        }
    }

    suspend fun month(id: String, refresh: Boolean = false): MonthData = withContext(Dispatchers.IO) {
        val params = mutableMapOf("action" to "month", "id" to id)
        if (refresh) params["refresh"] = "1"
        parseMonth(get(params).getJSONObject("data"))
    }

    companion object {
        private fun JSONObject.dOrNull(name: String): Double? =
            if (isNull(name)) null else optDouble(name)

        private fun values(o: JSONObject) = Values(
            o.optDouble("bedas"), o.optDouble("ayedas"), o.optDouble("toroslar"), o.optDouble("total"),
        )

        private fun company(o: JSONObject, name: String = o.optString("name")) = CompanySummary(
            name, o.optDouble("forecast"), o.optDouble("actual"), o.optDouble("diff"), o.dOrNull("diffPct"),
        )

        fun parseMonth(d: JSONObject): MonthData {
            val s = d.getJSONObject("summary")
            val comps = s.getJSONArray("companies")
            val days = d.getJSONArray("days")
            return MonthData(
                label = d.optString("label"),
                updated = d.optString("updated"),
                forecastAllDays = s.optDouble("forecastAllDays"),
                lotAllDays = s.optInt("lotAllDays"),
                forecastDays = s.optInt("forecastDays"),
                comparableDays = s.optInt("comparableDays"),
                companies = (0 until comps.length()).map { company(comps.getJSONObject(it)) },
                total = company(s.getJSONObject("total"), "Toplam"),
                days = (0 until days.length()).map { i ->
                    val o = days.getJSONObject(i)
                    val hours: JSONArray = o.getJSONArray("hours")
                    DayItem(
                        day = o.getInt("day"),
                        forecast = values(o.getJSONObject("forecast")),
                        actual = o.optJSONObject("actual")?.let { values(it) },
                        diff = o.dOrNull("diff"),
                        diffPct = o.dOrNull("diffPct"),
                        lot = o.optInt("lot"),
                        hours = (0 until hours.length()).map { h ->
                            val r = hours.getJSONArray(h)
                            HourRow(
                                r.getString(0),
                                r.optDouble(1), r.optDouble(2), r.optDouble(3), r.optDouble(4),
                                r.optDouble(5), r.optDouble(6), r.optDouble(7), r.optDouble(8),
                            )
                        },
                    )
                },
            )
        }
    }
}
