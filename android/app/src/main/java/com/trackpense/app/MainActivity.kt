package com.trackpense.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : ComponentActivity() {
    private fun queueSheetsSync() {
        val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        val request = OneTimeWorkRequestBuilder<SyncWorker>().setConstraints(constraints).build()
        WorkManager.getInstance(applicationContext).enqueueUniqueWork(
            "trackpense-sheets-sync", ExistingWorkPolicy.REPLACE, request
        )
    }
    private val dao by lazy { TrackPenseDatabase.get(this).dao() }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            val now = LocalDateTime.now().toString()
            if (dao.allAccounts().isEmpty()) dao.insertAccount(
                AccountEntity(createdAt = now, updatedAt = now)
            )
        }
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(
                primary = androidx.compose.ui.graphics.Color(0xFF245B45),
                secondary = androidx.compose.ui.graphics.Color(0xFF8AA995),
                background = androidx.compose.ui.graphics.Color(0xFFF7F5EF)
            )) {
                TrackPenseScreen(dao, onTransactionSaved = { queueSheetsSync() })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackPenseScreen(dao: TrackPenseDao, onTransactionSaved: () -> Unit) {
    val scope = rememberCoroutineScope()
    val transactions by dao.observeTransactions().collectAsState(initial = emptyList())
    var amount by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Other") }
    var type by remember { mutableStateOf("expense") }
    var note by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val totalExpense = transactions.filter { it.transactionType == "expense" }.sumOf { it.amount }
    val totalIncome = transactions.filter { it.transactionType == "income" }.sumOf { it.amount }
    val money = NumberFormat.getCurrencyInstance(Locale("en", "IN")).apply { currency = java.util.Currency.getInstance("INR") }

    Scaffold(topBar = {
        TopAppBar(title = { Text("TrackPense") }, actions = {
            IconButton(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    val accounts = dao.allAccounts()
                    val pending = dao.pendingTransactions()
                    val result = SheetsSync.sync(accounts, pending)
                    message = result.getOrElse { "Sync error: ${it.message}" }
                    if (result.isSuccess && pending.isNotEmpty()) dao.markSynced(pending.map { it.transactionId })
                    busy = false
                }
            }) { Icon(Icons.Default.Sync, contentDescription = "Sync now") }
        })
    }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.fillMaxWidth().padding(18.dp)) {
                        Text("Your money, in balance.", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        Text("Income  ${money.format(totalIncome)}")
                        Text("Expenses  ${money.format(totalExpense)}")
                        Text("Net  ${money.format(totalIncome - totalExpense)}", style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
            item {
                Text("Add transaction", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text("Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = type == "expense", onClick = { type = "expense" }, label = { Text("Expense") })
                    FilterChip(selected = type == "income", onClick = { type = "income" }, label = { Text("Income") })
                }
                OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note (optional)") }, modifier = Modifier.fillMaxWidth())
                Button(onClick = {
                    val value = amount.toDoubleOrNull()
                    if (value == null || value <= 0) { message = "Enter a valid amount."; return@Button }
                    scope.launch {
                        val now = LocalDateTime.now()
                        val iso = now.toString()
                        dao.insertTransaction(TransactionEntity(
                            transactionDate = now.toLocalDate().toString(),
                            transactionTime = now.toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm:ss")),
                            createdAt = iso, updatedAt = iso, transactionType = type,
                            amount = value, category = category.ifBlank { "Other" }, notes = note
                        ))
                        amount = ""; note = ""; message = "Saved. Sync queued for Google Sheets."; onTransactionSaved()
                    }
                }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Add, contentDescription = null); Spacer(Modifier.width(8.dp)); Text("Save transaction")
                }
                if (message.isNotBlank()) Text(message, style = MaterialTheme.typography.bodySmall)
            }
            item { Text("Recent transactions", style = MaterialTheme.typography.titleLarge) }
            items(transactions.take(30), key = { it.transactionId }) { t ->
                ListItem(
                    headlineContent = { Text("${t.category} · ${t.transactionType}") },
                    supportingContent = { Text("${t.transactionDate}  ${t.notes}") },
                    trailingContent = { Text((if (t.transactionType == "expense") "−" else "+") + money.format(t.amount)) }
                )
                HorizontalDivider()
            }
        }
    }
}
