package com.trackpense.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.util.Log
import android.widget.RemoteViews
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch



class TrackPenseAddTransactionWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { id -> renderAsync(context, id) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == AppWidgetManager.ACTION_APPWIDGET_UPDATE) {
            val ids = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS) ?: intArrayOf()
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    ids.forEach { id ->
                        val accounts = TrackPenseDatabase.get(context).dao().allAccounts().ifEmpty {
                            listOf(AccountEntity(createdAt = LocalDateTime.now().toString(), updatedAt = LocalDateTime.now().toString()))
                        }
                        render(context, id, accounts, "")
                    }
                } finally {
                    pendingResult.finish()
                }
            }
            return
        }
        val action = intent.action
        if (action == null || action !in setOf(ACTION_DIGIT, ACTION_CATEGORY, ACTION_ACCOUNT, ACTION_SAVE)) {
            super.onReceive(context, intent)
            return
        }
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val key = "widget_$id"
            val type = "expense"
            var amount = prefs.getString("${key}_amount", "") ?: ""
            var categoryIndex = prefs.getInt("${key}_category", 0)
            var accountIndex = prefs.getInt("${key}_account", 0)
            var date = prefs.getString("${key}_date", LocalDate.now().toString()) ?: LocalDate.now().toString()
            var message = ""
            val dao = TrackPenseDatabase.get(context).dao()
            val accounts = dao.allAccounts().ifEmpty {
                listOf(AccountEntity(createdAt = LocalDateTime.now().toString(), updatedAt = LocalDateTime.now().toString()))
            }
            val categories = categoriesForExpense()
            when (action) {
                ACTION_DIGIT -> {
                    val digit = intent.getStringExtra(EXTRA_VALUE).orEmpty()
                    if (digit == "DEL") amount = amount.dropLast(1)
                    else if (digit == "CLR") amount = ""
                    else if (digit == "." && !amount.contains(".")) amount = if (amount.isEmpty()) "0." else amount + "."
                    else if (digit.all { it.isDigit() } && amount.length < 10) amount += digit
                }
                ACTION_CATEGORY -> categoryIndex = (categoryIndex + intent.getIntExtra(EXTRA_DELTA, 1) + categories.size) % categories.size
                ACTION_ACCOUNT -> accountIndex = (accountIndex + intent.getIntExtra(EXTRA_DELTA, 1) + accounts.size) % accounts.size
                ACTION_SAVE -> {
                    val value = amount.toDoubleOrNull()
                    val account = accounts[accountIndex.coerceIn(accounts.indices)]
                    if (value == null || value <= 0.0) message = "Enter a valid amount"
                    else {
                        val stamp = LocalDateTime.now().toString()
                        val selectedCategory = categories[categoryIndex.coerceIn(categories.indices)]
                        dao.insertTransaction(TransactionEntity(
                            transactionId = UUID.randomUUID().toString(),
                            transactionDate = runCatching { LocalDate.parse(date).toString() }.getOrDefault(LocalDate.now().toString()),
                            transactionTime = LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")),
                            createdAt = stamp, updatedAt = stamp,
                            transactionType = "expense", amount = value,
                            accountId = account.accountId, accountName = account.accountName,
                            category = selectedCategory, merchantOrPayee = selectedCategory,
                        ))
                        amount = ""
                        message = "Saved to TrackPense"
                    }
                }
            }
            prefs.edit()
                .putString("${key}_amount", amount)
                .putInt("${key}_category", categoryIndex)
                .putInt("${key}_account", accountIndex)
                .putString("${key}_date", date)
                .putString("${key}_message", message)
                .apply()
            render(context, id, accounts, message)
            } catch (error: Exception) {
                Log.e("TrackPenseWidget", "Widget action failed", error)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun renderAsync(context: Context, id: Int) {
        CoroutineScope(Dispatchers.IO).launch {
            val accounts = TrackPenseDatabase.get(context).dao().allAccounts().ifEmpty {
                listOf(AccountEntity(createdAt = LocalDateTime.now().toString(), updatedAt = LocalDateTime.now().toString()))
            }
            render(context, id, accounts, "")
        }
    }

    private fun render(context: Context, id: Int, accounts: List<AccountEntity>, transientMessage: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = "widget_$id"
        val amount = prefs.getString("${key}_amount", "") ?: ""
        val categories = categoriesForExpense()
        val categoryIndex = prefs.getInt("${key}_category", 0).coerceIn(categories.indices)
        val accountIndex = prefs.getInt("${key}_account", 0).coerceIn(accounts.indices)
        val account = accounts[accountIndex]
        val date = runCatching { LocalDate.parse(prefs.getString("${key}_date", LocalDate.now().toString())) }.getOrDefault(LocalDate.now())
        val views = RemoteViews(context.packageName, R.layout.widget_add_transaction)
        // Keep the home-screen widget in step with the accent selected in app Settings.
        val accentName = context.getSharedPreferences("trackpense", Context.MODE_PRIVATE)
            .getString("accent_color", "Green") ?: "Green"
        val accent = when (accentName) {
            "Blue" -> AndroidColor.rgb(0x39, 0x78, 0xD4)
            "Purple" -> AndroidColor.rgb(0x88, 0x60, 0xC9)
            "Amber" -> AndroidColor.rgb(0xC1, 0x84, 0x25)
            "Rose" -> AndroidColor.rgb(0xC4, 0x5B, 0x78)
            else -> AndroidColor.rgb(0x24, 0x5B, 0x45)
        }
        fun shade(color: Int, factor: Float): Int = AndroidColor.rgb(
            (AndroidColor.red(color) * factor).toInt().coerceIn(0, 255),
            (AndroidColor.green(color) * factor).toInt().coerceIn(0, 255),
            (AndroidColor.blue(color) * factor).toInt().coerceIn(0, 255)
        )
        val deepAccent = shade(accent, 0.48f)
        val softAccent = shade(accent, 0.30f)
        views.setInt(R.id.widget_root, "setBackgroundColor", shade(accent, 0.20f))
        listOf(
            R.id.widget_amount, R.id.widget_category_prev, R.id.widget_category_next,
            R.id.widget_account_prev, R.id.widget_account_next, R.id.widget_key_1, R.id.widget_key_2, R.id.widget_key_3,
            R.id.widget_key_4, R.id.widget_key_5, R.id.widget_key_6, R.id.widget_key_7,
            R.id.widget_key_8, R.id.widget_key_9, R.id.widget_key_clear, R.id.widget_key_0,
            R.id.widget_key_delete, R.id.widget_key_decimal
        ).forEach { views.setInt(it, "setBackgroundColor", deepAccent) }
        views.setInt(R.id.widget_save, "setBackgroundColor", accent)
        views.setTextColor(R.id.widget_save, AndroidColor.WHITE)
        views.setTextViewText(R.id.widget_amount, if (amount.isBlank()) "₹ 0" else "₹ $amount")
        views.setTextViewText(R.id.widget_category, categories[categoryIndex])
        views.setTextViewText(R.id.widget_account, account.accountName)
        views.setTextViewText(R.id.widget_status, transientMessage.ifBlank { prefs.getString("${key}_message", "").orEmpty() })
        val digitIds = listOf(
            R.id.widget_key_1 to "1", R.id.widget_key_2 to "2", R.id.widget_key_3 to "3",
            R.id.widget_key_4 to "4", R.id.widget_key_5 to "5", R.id.widget_key_6 to "6",
            R.id.widget_key_7 to "7", R.id.widget_key_8 to "8", R.id.widget_key_9 to "9",
            R.id.widget_key_clear to "CLR", R.id.widget_key_0 to "0", R.id.widget_key_delete to "DEL",
            R.id.widget_key_decimal to "."
        )
        digitIds.forEach { (viewId, digit) -> bind(views, context, id, viewId, ACTION_DIGIT, digit) }
        bindDelta(views, context, id, R.id.widget_category_prev, ACTION_CATEGORY, -1)
        bindDelta(views, context, id, R.id.widget_category_next, ACTION_CATEGORY, 1)
        bindDelta(views, context, id, R.id.widget_account_prev, ACTION_ACCOUNT, -1)
        bindDelta(views, context, id, R.id.widget_account_next, ACTION_ACCOUNT, 1)
        bind(views, context, id, R.id.widget_save, ACTION_SAVE, "")
        AppWidgetManager.getInstance(context).updateAppWidget(id, views)
    }

    private fun bind(views: RemoteViews, context: Context, id: Int, viewId: Int, action: String, value: String) {
        val intent = Intent(context, TrackPenseAddTransactionWidget::class.java).apply {
            this.action = action
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            putExtra(EXTRA_VALUE, value)
        }
        val pending = PendingIntent.getBroadcast(context, id * 100 + viewId, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        views.setOnClickPendingIntent(viewId, pending)
    }

    private fun bindDelta(views: RemoteViews, context: Context, id: Int, viewId: Int, action: String, delta: Int) {
        val intent = Intent(context, TrackPenseAddTransactionWidget::class.java).apply {
            this.action = action
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            putExtra(EXTRA_DELTA, delta)
        }
        val pending = PendingIntent.getBroadcast(context, id * 100 + viewId, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        views.setOnClickPendingIntent(viewId, pending)
    }

    private fun categoriesForExpense(): List<String> = listOf("Food & Dining", "Groceries", "Shopping", "Housing & Rent", "Utilities", "Transport", "Fuel", "Healthcare", "Education", "Entertainment", "Travel", "Personal Care", "Insurance", "EMI & Loan", "Family", "Gifts & Donations", "Taxes", "Fees & Charges", "Other")

    companion object {
        const val EXTRA_ADD_TRANSACTION = "com.trackpense.app.EXTRA_ADD_TRANSACTION"
        private const val PREFS = "trackpense_widget"
        private const val EXTRA_VALUE = "value"
        private const val EXTRA_DELTA = "delta"
        private const val ACTION_DIGIT = "com.trackpense.widget.DIGIT"
        private const val ACTION_CATEGORY = "com.trackpense.widget.CATEGORY"
        private const val ACTION_ACCOUNT = "com.trackpense.widget.ACCOUNT"
        private const val ACTION_SAVE = "com.trackpense.widget.SAVE"
    }
}
