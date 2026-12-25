package com.trackpense.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Wallet
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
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

private val Forest = Color(0xFF245B45)
private val ForestDark = Color(0xFF173F31)
private val Sage = Color(0xFFE5EEE7)
private val Canvas = Color(0xFFF6F7F2)
private val Ink = Color(0xFF202923)
private val Muted = Color(0xFF778078)
private val Coral = Color(0xFFB96550)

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
            val colors = lightColorScheme(
                primary = Forest,
                onPrimary = Color.White,
                secondary = Color(0xFF789783),
                background = Canvas,
                surface = Color.White,
                onSurface = Ink
            )
            MaterialTheme(colorScheme = colors, typography = Typography()) {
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
    var category by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("expense") }
    var note by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    val totalExpense = transactions.filter { it.transactionType == "expense" }.sumOf { it.amount }
    val totalIncome = transactions.filter { it.transactionType == "income" }.sumOf { it.amount }
    val net = totalIncome - totalExpense
    val money = NumberFormat.getCurrencyInstance(Locale("en", "IN")).apply {
        currency = java.util.Currency.getInstance("INR")
        maximumFractionDigits = 0
    }

    Scaffold(
        containerColor = Canvas,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("TrackPense", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = ForestDark)
                        Text("Your money, in balance.", style = MaterialTheme.typography.labelSmall, color = Muted)
                    }
                },
                actions = {
                    IconButton(
                        enabled = !busy,
                        onClick = {
                            busy = true
                            scope.launch {
                                val accounts = dao.allAccounts()
                                val pending = dao.pendingTransactions()
                                val result = SheetsSync.sync(accounts, pending)
                                message = result.getOrElse { "Sync error: ${it.message}" }
                                if (result.isSuccess && pending.isNotEmpty()) dao.markSynced(pending.map { it.transactionId })
                                busy = false
                            }
                        }
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Sync now", tint = Forest)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Canvas)
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(26.dp),
                        colors = CardDefaults.cardColors(containerColor = ForestDark),
                        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(22.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier.size(38.dp).background(Color.White.copy(alpha = 0.13f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Wallet, contentDescription = null, tint = Color.White)
                                }
                                Spacer(Modifier.width(10.dp))
                                Text("TOTAL CASH FLOW", color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(Modifier.height(18.dp))
                            Text(money.format(net), color = Color.White, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(5.dp))
                            Text("Income minus expenses · All recorded transactions", color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(18.dp))
                            HorizontalDivider(color = Color.White.copy(alpha = 0.18f))
                            Spacer(Modifier.height(12.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${transactions.size} transactions recorded", color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.labelMedium)
                                Spacer(Modifier.weight(1f))
                                Text("2026", color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SummaryCard(
                            modifier = Modifier.weight(1f),
                            label = "Income",
                            amount = money.format(totalIncome),
                            icon = { Icon(Icons.Default.ArrowDownward, null, tint = Forest) },
                            tint = Sage
                        )
                        SummaryCard(
                            modifier = Modifier.weight(1f),
                            label = "Expenses",
                            amount = money.format(totalExpense),
                            icon = { Icon(Icons.Default.ArrowUpward, null, tint = Coral) },
                            tint = Color(0xFFF5E9E4)
                        )
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeading("Add a transaction", "Record money in or out")
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                            Row(Modifier.fillMaxWidth().background(Canvas, RoundedCornerShape(14.dp)).padding(4.dp)) {
                                TransactionTypeButton("Expense", type == "expense", Modifier.weight(1f)) { type = "expense" }
                                TransactionTypeButton("Income", type == "income", Modifier.weight(1f)) { type = "income" }
                            }
                            OutlinedTextField(
                                value = amount,
                                onValueChange = { amount = it },
                                label = { Text("Amount") },
                                prefix = { Text("₹ ") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = category,
                                onValueChange = { category = it },
                                label = { Text("Category (e.g. Food, Salary)") },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = note,
                                onValueChange = { note = it },
                                label = { Text("Note (optional)") },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                singleLine = true
                            )
                            Button(
                                onClick = {
                                    val value = amount.toDoubleOrNull()
                                    if (value == null || value <= 0) {
                                        message = "Enter a valid amount."
                                        return@Button
                                    }
                                    scope.launch {
                                        val now = LocalDateTime.now()
                                        val iso = now.toString()
                                        dao.insertTransaction(TransactionEntity(
                                            transactionDate = now.toLocalDate().toString(),
                                            transactionTime = now.toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm:ss")),
                                            createdAt = iso,
                                            updatedAt = iso,
                                            transactionType = type,
                                            amount = value,
                                            category = category.ifBlank { "Other" },
                                            notes = note
                                        ))
                                        amount = ""
                                        category = ""
                                        note = ""
                                        message = "Saved. Sync queued."
                                        onTransactionSaved()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().height(52.dp),
                                shape = RoundedCornerShape(15.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Save transaction", fontWeight = FontWeight.SemiBold)
                            }
                            if (message.isNotBlank()) {
                                Text(message, style = MaterialTheme.typography.bodySmall, color = Muted)
                            }
                        }
                    }
                }
            }

            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionHeading("Recent activity", "Your latest transactions")
                    Spacer(Modifier.weight(1f))
                    Text("${transactions.size}", color = Forest, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
            }
            if (transactions.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White)
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(26.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(Modifier.size(48.dp).background(Sage, CircleShape), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Wallet, null, tint = Forest)
                            }
                            Text("Nothing here yet", fontWeight = FontWeight.SemiBold, color = Ink)
                            Text("Your transactions will appear here after you add one.", color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            } else {
                items(transactions.take(30), key = { it.transactionId }) { t ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.size(42.dp).background(if (t.transactionType == "expense") Color(0xFFF5E9E4) else Sage, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    if (t.transactionType == "expense") Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                                    contentDescription = null,
                                    tint = if (t.transactionType == "expense") Coral else Forest
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(t.category, fontWeight = FontWeight.SemiBold, color = Ink)
                                Text("${t.transactionDate} · ${t.notes.ifBlank { t.transactionType.replaceFirstChar { c -> c.uppercase() } }}", color = Muted, style = MaterialTheme.typography.bodySmall)
                            }
                            Text(
                                (if (t.transactionType == "expense") "−" else "+") + money.format(t.amount),
                                fontWeight = FontWeight.Bold,
                                color = if (t.transactionType == "expense") Coral else Forest
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(
    modifier: Modifier = Modifier,
    label: String,
    amount: String,
    icon: @Composable () -> Unit,
    tint: Color
) {
    Card(modifier = modifier, shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(34.dp).background(tint, CircleShape), contentAlignment = Alignment.Center) { icon() }
            Text(label, color = Muted, style = MaterialTheme.typography.labelMedium)
            Text(amount, color = Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SectionHeading(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Ink)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Muted)
    }
}

@Composable
private fun TransactionTypeButton(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    TextButton(
        onClick = onClick,
        modifier = modifier,
        colors = ButtonDefaults.textButtonColors(
            containerColor = if (selected) Forest else Color.Transparent,
            contentColor = if (selected) Color.White else Muted
        ),
        shape = RoundedCornerShape(11.dp)
    ) {
        Text(label, fontWeight = FontWeight.SemiBold)
    }
}
