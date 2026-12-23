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
                        put("account_id", a.accountId); put("account_name", a.accountName)
                        put("institution", a.institution); put("account_type", a.accountType)
                        put("account_nickname", a.accountNickname); put("currency", a.currency)
                        put("opening_balance", a.openingBalance); put("current_balance", a.openingBalance)
                        put("is_active", a.isActive); put("created_at", a.createdAt)
                        put("updated_at", a.updatedAt); put("notes", a.notes)
                    }) }
                })
                put("transactions", JSONArray().apply {
                    transactions.forEach { t -> put(JSONObject().apply {
                        put("transaction_id", t.transactionId); put("transaction_date", t.transactionDate)
                        put("transaction_time", t.transactionTime); put("created_at", t.createdAt)
                        put("updated_at", t.updatedAt); put("transaction_type", t.transactionType)
                        put("amount", t.amount); put("currency", t.currency); put("account_id", t.accountId)
                        put("account_name", t.accountName); put("category", t.category)
                        put("subcategory", t.subcategory); put("merchant_or_payee", t.merchantOrPayee)
                        put("payment_method", t.paymentMethod); put("reference_number", t.referenceNumber)
                        put("description", t.description); put("notes", t.notes); put("tags", t.tags)
                        put("is_recurring", t.isRecurring); put("recurrence_rule", t.recurrenceRule)
                        put("source", t.source); put("sync_version", t.syncVersion)
                    }) }
                })
                put("transfers", JSONArray())
                put("investments", JSONArray())
            }
            val connection = URL(SyncConfig.ENDPOINT_URL).openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.connectTimeout = 20000
            connection.readTimeout = 30000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val response = (if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream)
                .bufferedReader().use { it.readText() }
            connection.disconnect()
            val result = JSONObject(response)
            if (!result.optBoolean("ok")) error(result.optString("error", "Sync failed"))
            "Synced ${result.optInt("received")} records."
        }
    }
}
