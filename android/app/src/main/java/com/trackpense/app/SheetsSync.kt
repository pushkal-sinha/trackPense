package com.trackpense.app

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object SheetsSync {
    fun sync(accounts: List<AccountEntity>, transactions: List<TransactionEntity>): Result<String> {
        if (!SyncConfig.ENDPOINT_URL.startsWith("https://") ||
            SyncConfig.ENDPOINT_URL.contains("PASTE_")) {
            return Result.failure(IllegalStateException("Add your Apps Script URL in SyncConfig.kt first."))
        }
        if (SyncConfig.SHARED_SECRET.contains("PASTE_") || SyncConfig.SHARED_SECRET.length < 32) {
            return Result.failure(IllegalStateException("Add your 32+ character sync secret in SyncConfig.kt first."))
        }

        return runCatching {
            val payload = JSONObject().apply {
                put("action", "sync")
                put("secret", SyncConfig.SHARED_SECRET)
                put("clientVersion", "0.1.0")
                put("accounts", JSONArray().apply {
                    accounts.forEach { a -> put(JSONObject().apply {
                        put("account_id", a.accountId)
                        put("account_name", a.accountName)
                        put("institution", a.institution)
                        put("account_type", a.accountType)
                        put("account_nickname", a.accountNickname)
                        put("currency", a.currency)
                        put("opening_balance", a.openingBalance)
                        put("current_balance", a.openingBalance)
                        put("is_active", a.isActive)
                        put("created_at", a.createdAt)
                        put("updated_at", a.updatedAt)
                        put("notes", a.notes)
                    }) }
                })
                put("transactions", JSONArray().apply {
                    transactions.forEach { t -> put(JSONObject().apply {
                        put("transaction_id", t.transactionId)
                        put("transaction_date", t.transactionDate)
                        put("transaction_time", t.transactionTime)
                        put("created_at", t.createdAt)
                        put("updated_at", t.updatedAt)
                        put("transaction_type", t.transactionType)
                        put("amount", t.amount)
                        put("currency", t.currency)
                        put("account_id", t.accountId)
                        put("account_name", t.accountName)
                        put("category", t.category)
                        put("subcategory", t.subcategory)
                        put("merchant_or_payee", t.merchantOrPayee)
                        put("payment_method", t.paymentMethod)
                        put("reference_number", t.referenceNumber)
                        put("description", t.description)
                        put("notes", t.notes)
                        put("tags", t.tags)
                        put("is_recurring", t.isRecurring)
                        put("recurrence_rule", t.recurrenceRule)
                        put("source", t.source)
                        put("sync_version", t.syncVersion)
                    }) }
                })
                put("transfers", JSONArray())
                put("investments", JSONArray())
            }

            val responseText = postToAppsScript(payload.toString())
            val result = try {
                JSONObject(responseText)
            } catch (e: Exception) {
                throw IllegalStateException(
                    "Apps Script returned an unexpected response. Check that the Web App deployment is active. Response: ${responseText.take(300)}",
                    e
                )
            }
            if (!result.optBoolean("ok")) {
                throw IllegalStateException(result.optString("error").ifBlank { "Apps Script rejected the sync." })
            }
            "Synced ${result.optInt("received")} records."
        }.recoverCatching { error ->
            throw IllegalStateException(
                error.message?.takeIf { it.isNotBlank() }
                    ?: "Connection failed (${error.javaClass.simpleName}). Check internet access and the Apps Script deployment.",
                error
            )
        }
    }

    /**
     * Apps Script ContentService commonly responds to POST with a redirect
     * to a temporary script.googleusercontent.com URL containing the JSON.
     * Follow that redirect as GET and preserve useful HTTP error details.
     */
    private fun postToAppsScript(body: String): String {
        var currentUrl = URL(SyncConfig.ENDPOINT_URL)
        var method = "POST"
        var redirects = 0

        while (true) {
            val connection = (currentUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 20000
                readTimeout = 30000
                instanceFollowRedirects = false
                useCaches = false
                setRequestProperty("Accept", "application/json")
                if (method == "POST") {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
            }

            try {
                if (method == "POST") {
                    connection.outputStream.use {
                        it.write(body.toByteArray(Charsets.UTF_8))
                    }
                }

                val status = connection.responseCode
                if (status in 300..399) {
                    val location = connection.getHeaderField("Location")
                    if (location.isNullOrBlank()) {
                        throw IllegalStateException("Apps Script returned HTTP $status without a redirect location.")
                    }
                    if (++redirects > 5) {
                        throw IllegalStateException("Apps Script redirected too many times.")
                    }
                    val nextUrl = URL(currentUrl, location)
                    if (nextUrl.protocol != "https") {
                        throw IllegalStateException("Apps Script returned an insecure redirect; sync was stopped.")
                    }
                    currentUrl = nextUrl
                    method = "GET"
                    continue
                }

                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val response = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (status !in 200..299) {
                    throw IllegalStateException(
                        "Apps Script HTTP $status${if (response.isNotBlank()) ": ${response.take(300)}" else " (empty response)"}"
                    )
                }
                if (response.isBlank()) {
                    throw IllegalStateException("Apps Script returned an empty response (HTTP $status).")
                }
                return response
            } finally {
                connection.disconnect()
            }
        }
    }
}
