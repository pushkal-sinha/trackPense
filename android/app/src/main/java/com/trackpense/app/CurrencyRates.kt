package com.trackpense.app

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

object CurrencyRates {
    data class Currency(val code: String, val name: String, val symbol: String)

    val supported = listOf(
        Currency("INR","Indian Rupee","₹"), Currency("USD","US Dollar","$"),
        Currency("EUR","Euro","€"), Currency("GBP","British Pound","£"),
        Currency("JPY","Japanese Yen","¥"), Currency("AED","UAE Dirham","د.إ"),
        Currency("CAD","Canadian Dollar","C$"), Currency("AUD","Australian Dollar","A$"),
        Currency("SGD","Singapore Dollar","S$"), Currency("CHF","Swiss Franc","Fr"),
        Currency("CNY","Chinese Yuan","¥"), Currency("HKD","Hong Kong Dollar","HK$"),
        Currency("NZD","New Zealand Dollar","NZ$"), Currency("SAR","Saudi Riyal","﷼"),
        Currency("QAR","Qatari Riyal","ر.ق"), Currency("KWD","Kuwaiti Dinar","د.ك"),
        Currency("BHD","Bahraini Dinar","د.ب"), Currency("OMR","Omani Rial","ر.ع."),
        Currency("MYR","Malaysian Ringgit","RM"), Currency("THB","Thai Baht","฿"),
        Currency("IDR","Indonesian Rupiah","Rp"), Currency("PHP","Philippine Peso","₱"),
        Currency("KRW","South Korean Won","₩"), Currency("ZAR","South African Rand","R"),
        Currency("BRL","Brazilian Real","R$"), Currency("MXN","Mexican Peso","$"),
        Currency("TRY","Turkish Lira","₺"), Currency("SEK","Swedish Krona","kr"),
        Currency("NOK","Norwegian Krone","kr"), Currency("DKK","Danish Krone","kr"),
        Currency("PLN","Polish Zloty","zł"), Currency("CZK","Czech Koruna","Kč"),
        Currency("HUF","Hungarian Forint","Ft"), Currency("ILS","Israeli Shekel","₪"),
        Currency("EGP","Egyptian Pound","£"), Currency("LKR","Sri Lankan Rupee","Rs"),
        Currency("BDT","Bangladeshi Taka","৳"), Currency("PKR","Pakistani Rupee","₨"),
        Currency("NPR","Nepalese Rupee","रु"), Currency("RUB","Russian Ruble","₽"),
        Currency("UAH","Ukrainian Hryvnia","₴")
    )

    private fun prefs(context: Context) = context.getSharedPreferences("trackpense_currency_rates", Context.MODE_PRIVATE)
    private fun key(date: String, from: String, to: String) = "rate:$date:$from:$to"

    fun cached(context: Context, date: String, from: String, to: String): Double? {
        if (from == to) return 1.0
        val p = prefs(context)
        return p.getString(key(date, from, to), null)?.toDoubleOrNull()?.takeIf { it > 0.0 }
            ?: if (p.contains(key(date, from, to))) p.getFloat(key(date, from, to), 0f).toDouble().takeIf { it > 0.0 } else null
    }

    private fun downloadRates(date: String, base: String): JSONObject {
        val code = base.lowercase()
        val urls = listOf(
            "https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@$date/v1/currencies/$code.json",
            "https://$date.currency-api.pages.dev/v1/currencies/$code.json"
        )
        var lastError: Exception? = null
        for (address in urls) {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(address).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000; readTimeout = 15000; requestMethod = "GET"
                    setRequestProperty("Accept", "application/json"); setRequestProperty("User-Agent", "TrackPense/1.0")
                }
                val response = connection.responseCode
                if (response !in 200..299) throw java.io.IOException("Rate provider returned HTTP $response")
                return JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            } catch (error: Exception) { lastError = error } finally { connection?.disconnect() }
        }
        throw java.io.IOException("Unable to download $base exchange rates for $date.", lastError)
    }

    suspend fun fetch(context: Context, date: String, from: String, to: String): Double =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            require(from in supported.map { it.code } && to in supported.map { it.code }) { "Unsupported currency." }
            if (from == to) return@withContext 1.0
            cached(context, date, from, to)?.let { return@withContext it }
            val requestedDate = runCatching { LocalDate.parse(date).toString() }.getOrDefault(LocalDate.now().toString())
            val json = downloadRates(requestedDate, from)
            val value = json.getJSONObject(from.lowercase()).getDouble(to.lowercase())
            require(value > 0.0 && value.isFinite()) { "Invalid exchange rate returned." }
            prefs(context).edit().putString(key(date, from, to), value.toString()).putString(key(date, to, from), (1.0 / value).toString()).apply()
            value
        }

    suspend fun refreshLatest(context: Context, base: String): String =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            require(base in supported.map { it.code }) { "Unsupported base currency: $base" }
            val json = downloadRates("latest", base)
            val rates = json.getJSONObject(base.lowercase())
            val date = json.optString("date", LocalDate.now().toString())
            val editor = prefs(context).edit().putString("latest_rate_date", date).putString("latest_rate_base", base)
            supported.forEach { item ->
                if (item.code == base) editor.putString(key(date, base, base), "1.0")
                else if (rates.has(item.code.lowercase())) {
                    val value = rates.getDouble(item.code.lowercase())
                    if (value > 0.0 && value.isFinite()) {
                        editor.putString(key(date, base, item.code), value.toString())
                        editor.putString(key(date, item.code, base), (1.0 / value).toString())
                    }
                }
            }
            editor.putLong("last_refresh", System.currentTimeMillis()).apply()
            "Rates updated: $date"
        }

    fun lastUpdated(context: Context): String = prefs(context).getString("latest_rate_date", "Not fetched yet") ?: "Not fetched yet"
    fun shouldRefresh(context: Context): Boolean = System.currentTimeMillis() - prefs(context).getLong("last_refresh", 0L) >= 24L * 60 * 60 * 1000
}
