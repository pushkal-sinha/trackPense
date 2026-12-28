package com.trackpense.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurrencyConverterScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var from by remember { mutableStateOf("USD") }
    var to by remember { mutableStateOf("INR") }
    var amount by remember { mutableStateOf("1") }
    var result by remember { mutableStateOf<Double?>(null) }
    var rate by remember { mutableStateOf<Double?>(null) }
    var status by remember { mutableStateOf("Choose two currencies and convert.") }
    var loading by remember { mutableStateOf(false) }
    var fromExpanded by remember { mutableStateOf(false) }
    var toExpanded by remember { mutableStateOf(false) }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Conversion rates", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Check the latest exchange rate between any two supported currencies.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text("Amount") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(), singleLine = true)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    ExposedDropdownMenuBox(expanded = fromExpanded, onExpandedChange = { fromExpanded = it }, modifier = Modifier.weight(1f)) {
                        OutlinedTextField(value = from, onValueChange = {}, readOnly = true, label = { Text("From") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(fromExpanded) }, modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(), singleLine = true)
                        ExposedDropdownMenu(
                            modifier = Modifier.exposedDropdownSize(matchTextFieldWidth = true).heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                            expanded = fromExpanded,
                            onDismissRequest = { fromExpanded = false },
                            shape = RoundedCornerShape(18.dp),
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 5.dp,
                            shadowElevation = 8.dp
                        ) {
                            CurrencyRates.supported.forEach { item -> DropdownMenuItem(text = { Text(item.code + " · " + item.name) }, colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.onSurface), onClick = { from = item.code; fromExpanded = false; result = null }) }
                        }
                    }
                    IconButton(onClick = { val old = from; from = to; to = old; result = null; rate = null }) { Icon(Icons.Default.SwapHoriz, contentDescription = "Swap currencies") }
                    ExposedDropdownMenuBox(expanded = toExpanded, onExpandedChange = { toExpanded = it }, modifier = Modifier.weight(1f)) {
                        OutlinedTextField(value = to, onValueChange = {}, readOnly = true, label = { Text("To") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(toExpanded) }, modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(), singleLine = true)
                        ExposedDropdownMenu(
                            modifier = Modifier.exposedDropdownSize(matchTextFieldWidth = true).heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                            expanded = toExpanded,
                            onDismissRequest = { toExpanded = false },
                            shape = RoundedCornerShape(18.dp),
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 5.dp,
                            shadowElevation = 8.dp
                        ) {
                            CurrencyRates.supported.forEach { item -> DropdownMenuItem(text = { Text(item.code + " · " + item.name) }, onClick = { to = item.code; toExpanded = false; result = null }) }
                        }
                    }
                }
                Button(onClick = {
                    val value = amount.toDoubleOrNull()
                    if (value == null || value < 0.0) status = "Enter a valid amount."
                    else scope.launch {
                        loading = true
                        result = null
                        rate = null
                        status = "Fetching latest rate…"
                        runCatching {
                            CurrencyRates.refreshLatest(context, from)
                            val rateDate = CurrencyRates.lastUpdated(context)
                            val exchangeRate = CurrencyRates.fetch(context, rateDate, from, to)
                            Pair(exchangeRate, rateDate)
                        }.onSuccess { (exchangeRate, rateDate) ->
                            rate = exchangeRate
                            result = value * exchangeRate
                            status = "Rate date: " + rateDate
                        }.onFailure { error ->
                            status = error.message ?: "Exchange rate unavailable. Try again later."
                        }
                        loading = false
                    }
                }, enabled = !loading && amount.toDoubleOrNull() != null, modifier = Modifier.fillMaxWidth()) {
                    if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Icon(Icons.Default.Calculate, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (loading) "Fetching…" else "Convert")
                }
                if (result != null && rate != null) {
                    HorizontalDivider()
                    Text(java.text.DecimalFormat("#,##0.00####").format(result) + " " + to, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text("1 " + from + " = " + java.text.DecimalFormat("0.########").format(rate) + " " + to)
                }
                Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
