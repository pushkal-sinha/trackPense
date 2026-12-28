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
        return if (p.contains(key(date, from, to))) p.getFloat(key(date, from, to), 0f).toDouble().takeIf { it > 0 } else null
    }

    suspend fun fetch(context: Context, date: String, from: String, to: String): Double =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            require(from in supported.map { it.code } && to in supported.map { it.code }) { "Unsupported currency." }
            if (from == to) return@withContext 1.0
            cached(context, date, from, to)?.let { return@withContext it }
            val parsedDate = runCatching { LocalDate.parse(date) }.getOrDefault(LocalDate.now())
            val url = URL("https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@$parsedDate/v1/currencies/${from.lowercase()}.json")
            val connection = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 12000
                readTimeout = 12000
                requestMethod = "GET"
            }
            try {
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                val rate = JSONObject(body).getJSONObject(from.lowercase()).getDouble(to.lowercase())
                require(rate > 0.0 && rate.isFinite()) { "Invalid exchange rate returned." }
                prefs(context).edit().putFloat(key(date, from, to), rate.toFloat()).apply()
                rate
            } finally { connection.disconnect() }
        }

    suspend fun refreshLatest(context: Context, base: String): String =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val symbols = supported.map { it.code }.filter { it != base }.joinToString(",")
            val url = URL("https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@latest/v1/currencies/${base.lowercase()}.json")
            val connection = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 12000
                readTimeout = 12000
            }
            try {
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                val date = json.getString("date")
                val rates = json.getJSONObject("rates")
                val editor = prefs(context).edit().putString("latest_rate_date", date).putString("latest_rate_base", base)
                val now = LocalDate.now().toString()
                for (currency in supported) {
                    if (currency.code == base) editor.putFloat(key(now, base, base), 1f)
                    else if (rates.has(currency.code.lowercase())) editor.putFloat(key(now, base, currency.code), rates.getDouble(currency.code.lowercase()).toFloat())
                }
                editor.putLong("last_refresh", System.currentTimeMillis()).apply()
                "Rates updated: $date"
            } finally { connection.disconnect() }
        }

    fun lastUpdated(context: Context): String =
        prefs(context).getString("latest_rate_date", "Not fetched yet") ?: "Not fetched yet"

    fun shouldRefresh(context: Context): Boolean =
        System.currentTimeMillis() - prefs(context).getLong("last_refresh", 0L) >= 24L * 60 * 60 * 1000
}
