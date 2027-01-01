package com.trackpense.app

import androidx.compose.foundation.BorderStroke
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.*
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.*
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.lifecycleScope
import java.text.NumberFormat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.Month
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Currency
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext





@Volatile private var activeDefaultCurrency: String = "INR"

private fun accentColor(name: String): Color = when (name) {
    "Green" -> Color(0xFF245B45)
    "Blue" -> Color(0xFF3978D4)
    "Purple" -> Color(0xFF8860C9)
    "Amber" -> Color(0xFFC18425)
    "Rose" -> Color(0xFFC45B78)
    else -> Color(0xFF3978D4)
}

private val Green @Composable get() = MaterialTheme.colorScheme.primary
private val GreenDeep = Color(0xFF173F31)
private val Sage @Composable get() = MaterialTheme.colorScheme.secondaryContainer
private val Cream @Composable get() = MaterialTheme.colorScheme.background
private val Ink @Composable get() = MaterialTheme.colorScheme.onSurface
private val Muted @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
private val IncomeGreen = Color(0xFF2E9B62)
private val Red = Color(0xFFD65353)
private val Gold = Color(0xFFD6A329)
private val TransferBlue = Color(0xFF3986D7)

private fun blendCardColor(base: Color, accent: Color): Color = Color(
    red = base.red * 0.92f + accent.red * 0.08f,
    green = base.green * 0.92f + accent.green * 0.08f,
    blue = base.blue * 0.92f + accent.blue * 0.08f,
    alpha = 1f
)

@Composable
private fun cardSurfaceColor(): Color = blendCardColor(
    MaterialTheme.colorScheme.surface,
    MaterialTheme.colorScheme.primary
)

@Composable
private fun transactionTypeColor(type: String): Color = when (type.trim().lowercase(Locale.ROOT)) {
    "income" -> IncomeGreen
    "expense" -> Red
    "investment" -> Gold
    "transfer" -> TransferBlue
    else -> Muted
}

private enum class AppTab(val label: String) {
    HOME("Home"), INSIGHTS("Analytics"), ACTIVITY("Transactions"), RECURRING("Recurring"), ACCOUNTS("Accounts"), ASSETS("Assets"), INVESTMENTS("Investments"), DEBTS("Debts"), CURRENCY_RATES("Conversion rates"), SETTINGS("Settings")
}

private fun categoryIcon(category: String) = when (category.trim().lowercase(Locale.ROOT)) {
    "food & dining" -> Icons.Default.Restaurant
    "groceries" -> Icons.Default.ShoppingBasket
    "shopping" -> Icons.Default.ShoppingBag
    "housing & rent", "home loan" -> Icons.Default.Home
    "utilities" -> Icons.Default.ElectricBolt
    "transport", "auto loan", "vehicle loan" -> Icons.Default.DirectionsCar
    "fuel" -> Icons.Default.LocalGasStation
    "healthcare" -> Icons.Default.MedicalServices
    "education", "education loan" -> Icons.Default.School
    "entertainment" -> Icons.Default.Movie
    "travel" -> Icons.Default.Flight
    "personal care" -> Icons.Default.Spa
    "insurance" -> Icons.Default.Shield
    "emi & loan", "debt repayment", "ppf", "epf", "nps" -> Icons.Default.AccountBalance
    "family" -> Icons.Default.People
    "gifts & donations", "gift" -> Icons.Default.CardGiftcard
    "taxes", "fees & charges" -> Icons.Default.Receipt
    "salary", "business income", "freelance", "rental income", "bonus" -> Icons.Default.Payments
    "interest", "dividend", "mutual fund" -> Icons.Default.TrendingUp
    "stocks", "etf" -> Icons.Default.ShowChart
    "fixed deposit" -> Icons.Default.Savings
    "bonds" -> Icons.Default.Description
    "gold" -> Icons.Default.Diamond
    "crypto" -> Icons.Default.ShowChart
    "personal loan" -> Icons.Default.Person
    "business loan" -> Icons.Default.Business
    "credit card" -> Icons.Default.CreditCard
    "loan against property" -> Icons.Default.Home
    "money lent" -> Icons.Default.People
    "other" -> Icons.Default.Category
    else -> Icons.Default.ReceiptLong
}
private fun tabIcon(item: AppTab) = when (item) {
    AppTab.HOME -> Icons.Default.Home
    AppTab.ACTIVITY -> Icons.Default.ReceiptLong
    AppTab.RECURRING -> Icons.Default.Repeat
    AppTab.ACCOUNTS -> Icons.Default.AccountBalanceWallet
    AppTab.ASSETS -> Icons.Default.Inventory2
    AppTab.INVESTMENTS -> Icons.Default.TrendingUp
    AppTab.DEBTS -> Icons.Default.CreditCard
    AppTab.INSIGHTS -> Icons.Default.BarChart
    AppTab.CURRENCY_RATES -> Icons.Default.SwapHoriz
    AppTab.SETTINGS -> Icons.Default.Settings
}

class MainActivity : ComponentActivity() {
    private var workbookFolderUri: Uri? = null
    private var workbookFileUri: Uri? = null
    private var workbookStatus by mutableStateOf("Choose a folder to create your Excel workbook.")
    private var workbookSyncing = false
    private var workbookSyncRequestedAgain = false
    @Volatile private var resetInProgress = false
    private val dao by lazy { TrackPenseDatabase.get(this).dao() }
    private lateinit var credentialLauncher: ActivityResultLauncher<Intent>
    private var appLockEnabled by mutableStateOf(false)
    private var profileName by mutableStateOf("")
    private var appUnlocked by mutableStateOf(true)
    private var lockPromptLaunched = false
    private var foregroundOpenCount by mutableIntStateOf(0)

    private fun requestDeviceUnlock() {
        val manager = getSystemService(KEYGUARD_SERVICE) as KeyguardManager
        val prompt = manager.createConfirmDeviceCredentialIntent("Unlock TrackPense", "Verify your device to access financial data")
        if (prompt != null && !lockPromptLaunched) { lockPromptLaunched = true; credentialLauncher.launch(prompt) }
    }

    private fun queueWorkbookSync() {
        if (resetInProgress) return
        if (appLockEnabled && !appUnlocked) {
            workbookStatus = "Unlock TrackPense to start workbook sync."
            return
        }
        val folder = workbookFolderUri
        val selectedFile = workbookFileUri
        if (folder == null && selectedFile == null) {
            workbookStatus = "Choose or connect an Excel workbook in Settings."
            return
        }
        if (workbookSyncing) {
            workbookSyncRequestedAgain = true
            return
        }
        lifecycleScope.launch {
            workbookSyncing = true
            try {
                do {
                    workbookSyncRequestedAgain = false
                    if (resetInProgress) break
                    val activeFolder = workbookFolderUri
                    val activeFile = workbookFileUri
                    if (activeFolder == null && activeFile == null) break
                    workbookStatus = "Importing and syncing Excel workbook…"
                    val result = if (activeFile != null) WorkbookSync.sync(this@MainActivity, activeFile, dao, isFile = true)
                        else WorkbookSync.sync(this@MainActivity, activeFolder!!, dao)
                    workbookStatus = result.fold(
                        onSuccess = { it.message },
                        onFailure = { error -> describeWorkbookSyncFailure(error) }
                    )
                    if (result.isSuccess) profileName = getSharedPreferences("trackpense", MODE_PRIVATE).getString("profile_name", "") ?: ""
                    if (result.isSuccess && dao.allAccounts().isEmpty()) {
                        val now = LocalDateTime.now().toString()
                        dao.insertAccount(AccountEntity(createdAt = now, updatedAt = now))
                    }
                } while (workbookSyncRequestedAgain)
            } finally {
                workbookSyncing = false
            }
        }
    }

    override fun onPause() {
        if (appLockEnabled) appUnlocked = false
        super.onPause()
    }

    private fun describeWorkbookSyncFailure(error: Throwable): String {
        Log.e("TrackPense", "Workbook sync failed", error)
        val details = mutableListOf<String>()
        val seen = mutableSetOf<Throwable>()
        var cause: Throwable? = error
        while (cause != null && seen.add(cause) && details.size < 5) {
            val message = cause.message?.takeIf { it.isNotBlank() } ?: "No additional details"
            details += "${cause.javaClass.simpleName}: $message"
            cause = cause.cause
        }
        return "Workbook sync failed: ${details.joinToString(" → ")}"
    }

    override fun onResume() {
        super.onResume()
        foregroundOpenCount++
        if (appLockEnabled && !appUnlocked) {
            requestDeviceUnlock()
            return
        }
        if (workbookFolderUri != null || workbookFileUri != null) queueWorkbookSync()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val preferences = getSharedPreferences("trackpense", MODE_PRIVATE)
        appLockEnabled = preferences.getBoolean("app_lock_enabled", false)
        profileName = preferences.getString("profile_name", "") ?: ""
        appUnlocked = !appLockEnabled
        credentialLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            lockPromptLaunched = false
            appUnlocked = result.resultCode == RESULT_OK
            if (appUnlocked && (workbookFolderUri != null || workbookFileUri != null)) {
                queueWorkbookSync()
            }
        }
        workbookFolderUri = getSharedPreferences("trackpense", MODE_PRIVATE)
            .getString("workbook_folder_uri", null)?.let(Uri::parse)
        workbookFileUri = preferences.getString("workbook_file_uri", null)?.let(Uri::parse)
        if (workbookFolderUri != null || workbookFileUri != null) {
            workbookStatus = "Workbook connected. Checking for updates…"
        }
        val existingWorkbookPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                runCatching { contentResolver.takePersistableUriPermission(uri, flags) }
                workbookFileUri = uri
                workbookFolderUri = null
                preferences.edit().remove("workbook_folder_uri").putString("workbook_file_uri", uri.toString()).apply()
                preferences.edit().putBoolean("skip_setup_for_existing_workbook", true).apply()
                workbookStatus = "Existing workbook selected. Importing your data…"
                queueWorkbookSync()
            }
        }
        val folderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                runCatching { contentResolver.takePersistableUriPermission(uri, flags) }
                workbookFolderUri = uri
                workbookFileUri = null
                getSharedPreferences("trackpense", MODE_PRIVATE).edit()
                    .putBoolean("skip_setup_for_existing_workbook", false)
                    .remove("workbook_file_uri").putString("workbook_folder_uri", uri.toString()).apply()
                workbookStatus = "Folder selected. Preparing workbook…"
                queueWorkbookSync()
            }
        }
         setContent {
            var themeMode by remember { mutableStateOf(preferences.getString("theme_mode", "System") ?: "System") }
            var defaultCurrency by remember { mutableStateOf(preferences.getString("default_currency", "INR") ?: "INR") }
            activeDefaultCurrency = defaultCurrency
            var rateStatus by remember { mutableStateOf("Last updated: ${CurrencyRates.lastUpdated(this@MainActivity)}") }
            // Refresh on every foreground entry, including after unlocking or returning from background.
            LaunchedEffect(foregroundOpenCount, defaultCurrency, appUnlocked) {
                if (foregroundOpenCount > 0 && appUnlocked) {
                    rateStatus = "Fetching latest rates…"
                    runCatching { CurrencyRates.refreshLatest(this@MainActivity, defaultCurrency) }
                        .onSuccess { rateStatus = "Last updated: ${CurrencyRates.lastUpdated(this@MainActivity)}" }
                        .onFailure { rateStatus = "Rate update unavailable. Check your internet connection." }
                }
            }
            val onDefaultCurrencyChange: (String) -> Unit = { code ->
                if (code != defaultCurrency) {
                    defaultCurrency = code
                    preferences.edit().putString("default_currency", code).apply()
                    workbookStatus = "Default currency changed. Updating workbook…"
                    queueWorkbookSync()
                }
            }
            val onFetchRates: () -> Unit = {
                lifecycleScope.launch {
                    rateStatus = "Fetching latest rates…"
                    runCatching { CurrencyRates.refreshLatest(this@MainActivity, defaultCurrency) }
                        .onSuccess { rateStatus = "Last updated: ${CurrencyRates.lastUpdated(this@MainActivity)}" }
                        .onFailure { rateStatus = "Could not fetch rates. Check your internet connection." }
                }
            }
            var accentName by remember { mutableStateOf(preferences.getString("accent_color", "Blue") ?: "Blue") }
            val accent = accentColor(accentName)
            val dark = when (themeMode) {
                "Dark" -> true
                "Light" -> false
                else -> isSystemInDarkTheme()
            }
            val colors = if (dark) darkColorScheme(
                primary = accent, onPrimary = Color.Black,
                secondary = accent.copy(alpha = .82f), onSecondary = Color.Black,
                primaryContainer = accent.copy(alpha = .24f), onPrimaryContainer = Color(0xFFF5F5F5),
                secondaryContainer = Color(0xFF202020), onSecondaryContainer = Color(0xFFE8E8E8),
                background = Color.Black, onBackground = Color(0xFFF2F2F2),
                surface = Color(0xFF090909), onSurface = Color(0xFFF2F2F2),
                surfaceVariant = Color(0xFF191919), onSurfaceVariant = Color(0xFFBDBDBD),
                outline = Color(0xFF505050), error = Color(0xFFFF8A80)
            ) else lightColorScheme(
                primary = accent, onPrimary = Color.White,
                secondary = accent.copy(alpha = .78f), onSecondary = Color.White,
                primaryContainer = accent.copy(alpha = .18f), onPrimaryContainer = Color(0xFF202923),
                secondaryContainer = accent.copy(alpha = .14f), onSecondaryContainer = Color(0xFF202923),
                background = Color(0xFFF6F7F2), onBackground = Color(0xFF202923),
                surface = Color.White, onSurface = Color(0xFF202923),
                surfaceVariant = Color(0xFFEBF0EA), onSurfaceVariant = Color(0xFF59665D),
                outline = Color(0xFF7C897F), error = Color(0xFFB3261E)
            )
            MaterialTheme(colorScheme = colors) {
                SideEffect {
                    window.statusBarColor = AndroidColor.parseColor(if (dark) "#000000" else "#F6F7F2")
                    val flags = window.decorView.systemUiVisibility
                    window.decorView.systemUiVisibility = if (dark) {
                        flags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
                    } else {
                        flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                    }
                }
                if (appLockEnabled && !appUnlocked) {
                    LockScreen(onUnlock = { requestDeviceUnlock() })
                } else {
                    TrackPenseApp(dao, themeMode, { themeMode = it; preferences.edit().putString("theme_mode", it).apply() }, accentName, { accentName = it; preferences.edit().putString("accent_color", it).apply() }, { queueWorkbookSync() }, workbookStatus, profileName, { name -> profileName = name; preferences.edit().putString("profile_name", name).apply() }, { folderPicker.launch(workbookFolderUri) }, { existingWorkbookPicker.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/vnd.ms-excel")) }, appLockEnabled, { onResetComplete ->
                        resetInProgress = true
                        lifecycleScope.launch {
                            // Wait for any sync already in progress before clearing the database or workbook.
                            while (workbookSyncing) delay(50)
                            workbookSyncRequestedAgain = false
                            var workbookDeleted = true
                            runCatching {
                                val folderUri = workbookFolderUri
                                val fileUri = workbookFileUri
                                if (fileUri != null) {
                                    val file = DocumentFile.fromSingleUri(this@MainActivity, fileUri)
                                    workbookDeleted = file?.delete() == true
                                } else if (folderUri != null) {
                                    val folder = DocumentFile.fromTreeUri(this@MainActivity, folderUri)
                                    val workbook = folder?.findFile("TrackPense Finance Tracker.xlsx")
                                    if (workbook != null) workbookDeleted = workbook.delete()
                                }
                            }.onFailure { workbookDeleted = false }
                            withContext(Dispatchers.IO) {
                                TrackPenseDatabase.get(this@MainActivity).clearAllTables()
                            }
                            runCatching {
                                workbookFolderUri?.let { contentResolver.releasePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
                                workbookFileUri?.let { contentResolver.releasePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
                            }
                            workbookFolderUri = null
                            workbookFileUri = null
                            preferences.edit().clear().commit()
                            profileName = ""
                            appLockEnabled = false
                            appUnlocked = true
                            workbookStatus = "Choose a folder to create your Excel workbook."
                            themeMode = "System"
                            resetInProgress = false
                            val resetMessage = if (workbookDeleted) "App data and connected workbook reset." else "App data reset, but the workbook could not be deleted. Delete it from your files before reconnecting."
                            Toast.makeText(this@MainActivity, resetMessage, Toast.LENGTH_LONG).show()
                            // Restart the app so the next launch starts from a clean setup state.
                            val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
                            if (launchIntent != null) {
                                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                                startActivity(launchIntent)
                                finish()
                            } else {
                                onResetComplete()
                            }
                        }
                    }) { enabled ->
                        val keyguard = getSystemService(KEYGUARD_SERVICE) as KeyguardManager
                        if (enabled && !keyguard.isDeviceSecure) Toast.makeText(this@MainActivity, "Set a screen lock on your device first.", Toast.LENGTH_LONG).show()
                        else {
                            appLockEnabled = enabled; appUnlocked = !enabled
                            preferences.edit().putBoolean("app_lock_enabled", enabled).apply()
                            if (enabled) requestDeviceUnlock()
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterialApi::class)
@Composable
private fun TrackPenseApp(
    dao: TrackPenseDao,
    themeMode: String,
    onThemeChange: (String) -> Unit,
    accentName: String,
    onAccentChange: (String) -> Unit,
    onDataChanged: () -> Unit,
    workbookStatus: String,
    profileName: String,
    onProfileNameChange: (String) -> Unit,
    onChooseFolder: () -> Unit,
    onChooseExistingWorkbook: () -> Unit,
    appLockEnabled: Boolean,
    onResetAppData: (() -> Unit) -> Unit,
    onAppLockChange: (Boolean) -> Unit
) {
    val darkTheme = themeMode == "Dark" || (themeMode == "System" && isSystemInDarkTheme())
    val menuTextColor = if (darkTheme) MaterialTheme.colorScheme.onSurface else Color.Black
    var tab by remember { mutableStateOf(AppTab.HOME) }
    var activityAccount by remember { mutableStateOf<String?>(null) }
    var showNavigationMenu by remember { mutableStateOf(false) }
    BackHandler(enabled = tab != AppTab.HOME || showNavigationMenu) {
        if (showNavigationMenu) showNavigationMenu = false else tab = AppTab.HOME
    }
    var tabletSidebarExpanded by remember { mutableStateOf(true) }
    var showEntry by remember { mutableStateOf(false) }
    var showAccount by remember { mutableStateOf(false) }
    var showAsset by remember { mutableStateOf(false) }
    var showInvestment by remember { mutableStateOf(false) }
    var showDebt by remember { mutableStateOf(false) }
    var showWorkbookSetup by remember { mutableStateOf(false) }
    var showSetupWizard by remember { mutableStateOf(false) }
    var resetSetupInProgress by remember { mutableStateOf(false) }
    var recurringCatchUpReady by remember { mutableStateOf(false) }
    var recurringCatchUpProgress by remember { mutableStateOf(0) }
    var recurringCatchUpTotal by remember { mutableIntStateOf(0) }
    var recurringCatchUpMessage by remember { mutableStateOf("Checking your scheduled transactions…") }
    val scope = rememberCoroutineScope()
    val transactions by dao.observeTransactions().collectAsState(initial = emptyList())
    val recurringTransactions by dao.observeRecurringTransactions().collectAsState(initial = emptyList())
    LaunchedEffect(Unit) {
        try {
            val today = LocalDate.now()
            val schedules = dao.allRecurringTransactions().filter { it.isActive }
            val counts = schedules.map { schedule ->
                var due = LocalDate.parse(schedule.nextDueDate)
                var count = 0
                while (!due.isAfter(today) && (schedule.endDate == null || !due.isAfter(LocalDate.parse(schedule.endDate))) ) { count++; due = nextOccurrence(due, schedule.recurrenceFrequency, schedule.recurrenceDay, LocalDate.parse(schedule.startDate).monthValue) }
                schedule to count
            }
            schedules.filter { it.endDate != null && LocalDate.parse(it.nextDueDate).isAfter(LocalDate.parse(it.endDate)) }.forEach { dao.insertRecurringTransaction(it.copy(isActive = false)) }
            recurringCatchUpTotal = counts.sumOf { it.second }
            if (recurringCatchUpTotal > 0) {
                recurringCatchUpMessage = "Adding missed recurring transactions"
                counts.forEach { pair ->
                    var due = LocalDate.parse(pair.first.nextDueDate)
                    var current = pair.first
                    repeat(pair.second) {
                        val stamp = LocalDateTime.now().toString()
                        val transactionNotes = if (current.transactionType == "transfer") transferNotes(current.targetAccount, current.notes) else current.notes
                        val linkedInvestmentId = if (current.transactionType == "investment") ensureInvestmentHolding(dao, current.investmentId, current.category, current.currency, due.toString(), stamp, current.investmentName) else null
                        dao.insertTransaction(TransactionEntity(
                            transactionId = current.recurringId + "_" + due.toString(),
                            transactionDate = due.toString(), transactionTime = current.recurrenceTime + ":00",
                            createdAt = stamp, updatedAt = stamp, transactionType = current.transactionType,
                            amount = current.amount, currency = current.currency,
                            accountId = current.accountId, accountName = current.accountName,
                            category = current.category, merchantOrPayee = current.category, investmentId = linkedInvestmentId,
                            notes = transactionNotes, isRecurring = true, recurrenceRule = current.recurringId
                        ))
                        val next = nextOccurrence(due, current.recurrenceFrequency, current.recurrenceDay, LocalDate.parse(current.startDate).monthValue)
                        current = current.copy(nextDueDate = next.toString(), isActive = current.endDate?.let { !next.isAfter(LocalDate.parse(it)) } ?: true, updatedAt = stamp)
                        dao.insertRecurringTransaction(current)
                        due = next
                        recurringCatchUpProgress++
                    }
                }
                onDataChanged()
            }
        } catch (error: Exception) {
            recurringCatchUpMessage = "A scheduled update could not be completed. It will be checked again next time."
            Log.e("TrackPense", "Recurring transaction catch-up failed", error)
        } finally {
            recurringCatchUpReady = true
        }
    }
    val assets by dao.observeAssets().collectAsState(initial = emptyList())
    val investmentHoldings by dao.observeInvestments().collectAsState(initial = emptyList())
    val debts by dao.observeDebts().collectAsState(initial = emptyList())
    val investmentValuations by dao.observeInvestmentValuations().collectAsState(initial = emptyList())
    val debtValuations by dao.observeDebtValuations().collectAsState(initial = emptyList())
    val accounts by dao.observeAccounts().collectAsState(initial = emptyList())
    val setupPreferences = LocalContext.current.getSharedPreferences("trackpense", android.content.Context.MODE_PRIVATE)
    LaunchedEffect(workbookStatus, profileName) {
        val importingExistingWorkbook = setupPreferences.getBoolean("skip_setup_for_existing_workbook", false)
        if (importingExistingWorkbook) {
            val existingWorkbookImported = workbookStatus.startsWith("Workbook updated") ||
                workbookStatus.startsWith("Empty workbook recovered")
            if (existingWorkbookImported) {
                // The importer has already restored Profile, accounts and the other sheets.
                // Keep the marker when the workbook has no profile name, so a blank name
                // cannot accidentally reopen the fresh-install wizard on the next recomposition.
                showSetupWizard = false
                if (profileName.isNotBlank()) {
                    setupPreferences.edit().putBoolean("skip_setup_for_existing_workbook", false).apply()
                }
            }
        } else if (profileName.isBlank()) {
            showSetupWizard = true
        }
    }

    val currencyContext = LocalContext.current
    var defaultCurrency by remember {
        mutableStateOf(
            currencyContext.getSharedPreferences("trackpense", android.content.Context.MODE_PRIVATE)
                .getString("default_currency", "INR") ?: "INR"
        )
    }
    var rateStatus by remember { mutableStateOf("Last updated: ${CurrencyRates.lastUpdated(currencyContext)}") }
    val onDefaultCurrencyChange: (String) -> Unit = { code ->
        defaultCurrency = code
        currencyContext.getSharedPreferences("trackpense", android.content.Context.MODE_PRIVATE)
            .edit().putString("default_currency", code).apply()
        activeDefaultCurrency = code
    }
    val onFetchRates: () -> Unit = {
        scope.launch {
            rateStatus = "Fetching latest rates…"
            runCatching { CurrencyRates.refreshLatest(currencyContext, defaultCurrency) }
                .onSuccess { rateStatus = "Last updated: ${CurrencyRates.lastUpdated(currencyContext)}" }
                .onFailure { rateStatus = "Could not fetch rates. Check your internet connection." }
        }
    }
    var convertedAmounts by remember { mutableStateOf<Map<String, Double>>(emptyMap()) }
    var unavailableCurrencyCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(transactions, defaultCurrency) {
        val values = mutableMapOf<String, Double>()
        var unavailable = 0
        transactions.forEach { transaction ->
            val converted = if (transaction.currency == defaultCurrency) transaction.amount else runCatching {
                transaction.amount * CurrencyRates.fetch(currencyContext, transaction.transactionDate, transaction.currency, defaultCurrency)
            }.getOrNull()
            if (converted == null) unavailable++ else values[transaction.transactionId] = converted
        }
        convertedAmounts = values
        unavailableCurrencyCount = unavailable
    }
    fun totalFor(type: String) = transactions.filter { it.transactionType == type }.sumOf { convertedAmounts[it.transactionId] ?: 0.0 }
    val income = totalFor("income")
    val expenses = totalFor("expense")
    val investments = totalFor("investment")
    val externalTransfers = transactions.filter { it.transactionType == "transfer" && it.notes.contains("· External ·") }.sumOf { convertedAmounts[it.transactionId] ?: 0.0 }
    val net = income - expenses - investments - externalTransfers
    val tabletLayout = LocalConfiguration.current.screenWidthDp >= 700
    var isRefreshing by remember { mutableStateOf(false) }
    val pullRefreshState = rememberPullRefreshState(
        refreshing = isRefreshing,
        onRefresh = {
            if (!isRefreshing) {
                isRefreshing = true
                onDataChanged()
                scope.launch {
                    delay(750)
                    if (!workbookStatus.startsWith("Importing and syncing")) isRefreshing = false
                }
            }
        }
    )
    LaunchedEffect(workbookStatus) {
        if (isRefreshing && !workbookStatus.startsWith("Importing and syncing")) {
            isRefreshing = false
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (!tabletLayout) {
                NavigationBar(
                    containerColor = cardSurfaceColor(),
                    tonalElevation = 4.dp,
                    windowInsets = WindowInsets.navigationBars
                ) {
                    val navigationColors = NavigationBarItemDefaults.colors(
                        selectedIconColor = menuTextColor,
                        selectedTextColor = menuTextColor,
                        unselectedIconColor = menuTextColor,
                        unselectedTextColor = menuTextColor,
                        indicatorColor = if (darkTheme) MaterialTheme.colorScheme.secondaryContainer else Color(0xFFE8E8E8)
                    )
                    NavigationBarItem(selected = tab == AppTab.HOME, onClick = { tab = AppTab.HOME }, icon = { Icon(Icons.Default.Home, contentDescription = "Home") }, label = { Text("Home") }, colors = navigationColors)
                    NavigationBarItem(selected = tab == AppTab.INSIGHTS, onClick = { tab = AppTab.INSIGHTS }, icon = { Icon(Icons.Default.BarChart, contentDescription = "Analytics") }, label = { Text("Analytics") }, colors = navigationColors)
                    NavigationBarItem(
                        selected = false,
                        onClick = { showEntry = true },
                        icon = {
                            Box(
                                Modifier.size(40.dp).background(Green, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Add transaction", tint = Color.White)
                            }
                        },
                        label = { Text("Add") },
                        colors = navigationColors
                    )
                    NavigationBarItem(selected = tab == AppTab.ACTIVITY, onClick = { tab = AppTab.ACTIVITY }, icon = { Icon(Icons.Default.ReceiptLong, contentDescription = "Transactions") }, label = { Text("Transactions", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelMedium.copy(letterSpacing = (-0.45).sp)) }, colors = navigationColors)
                    NavigationBarItem(selected = tab !in listOf(AppTab.HOME, AppTab.INSIGHTS, AppTab.ACTIVITY), onClick = { showNavigationMenu = true }, icon = { Icon(Icons.Default.Menu, contentDescription = "More sections") }, label = { Text("More") }, colors = navigationColors)
                }
            }
        },
        floatingActionButton = {
            if (tabletLayout && tab != AppTab.SETTINGS && tab != AppTab.ASSETS && tab != AppTab.INVESTMENTS && tab != AppTab.DEBTS && tab != AppTab.RECURRING) {
                FloatingActionButton(onClick = { showEntry = true }, containerColor = Green, contentColor = Color.White) {
                    Icon(Icons.Default.Add, contentDescription = "Add transaction")
                }
            }
        }
    ) { padding ->
        Row(Modifier.fillMaxSize().padding(padding)) {
            if (tabletLayout) {
                Column(
                    Modifier.width(if (tabletSidebarExpanded) 252.dp else 76.dp).fillMaxHeight()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = if (tabletSidebarExpanded) 14.dp else 8.dp, vertical = 20.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = if (tabletSidebarExpanded) Alignment.Start else Alignment.CenterHorizontally
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = if (tabletSidebarExpanded) Arrangement.Start else Arrangement.Center
                    ) {
                        Box(
                            Modifier.size(42.dp).background(Sage, RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.AccountBalanceWallet, null, tint = Green)
                        }
                        if (tabletSidebarExpanded) {
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(if (profileName.isBlank()) "TrackPense" else profileName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                Text("Your workspace", color = Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                        }
                    }
                    IconButton(
                        onClick = { tabletSidebarExpanded = !tabletSidebarExpanded },
                        modifier = Modifier.align(if (tabletSidebarExpanded) Alignment.End else Alignment.CenterHorizontally)
                    ) {
                        Icon(
                            if (tabletSidebarExpanded) Icons.Default.MenuOpen else Icons.Default.Menu,
                            contentDescription = if (tabletSidebarExpanded) "Collapse sidebar" else "Expand sidebar",
                            tint = Muted
                        )
                    }
                    if (tabletSidebarExpanded) {
                        Text(
                            "SECTIONS",
                            modifier = Modifier.padding(start = 12.dp, bottom = 4.dp),
                            color = Muted,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    AppTab.values().forEach { item ->
                        val selected = tab == item
                        Surface(
                            onClick = { tab = item },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                            shape = RoundedCornerShape(15.dp),
                            color = if (selected) Sage else Color.Transparent
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = if (tabletSidebarExpanded) 13.dp else 0.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = if (tabletSidebarExpanded) Arrangement.Start else Arrangement.Center
                            ) {
                                Icon(
                                    tabIcon(item),
                                    contentDescription = item.label,
                                    tint = menuTextColor,
                                    modifier = Modifier.size(21.dp)
                                )
                                if (tabletSidebarExpanded) {
                                    Spacer(Modifier.width(13.dp))
                                    Text(
                                        item.label,
                                        modifier = Modifier.weight(1f),
                                        color = menuTextColor,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1
                                    )
                                    if (selected) {
                                        Box(Modifier.size(6.dp).background(Green, CircleShape))
                                    }
                                }
                            }
                        }
                    }
                }
                Box(
                    Modifier.weight(1f).fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(Modifier.widthIn(max = 1200.dp).fillMaxSize().pullRefresh(pullRefreshState)) {
                        when (tab) {
                            AppTab.HOME -> HomeScreen(Modifier, income, expenses, investments, net, transactions, accounts, investmentHoldings, profileName,
                                onAdd = { showEntry = true }, syncMessage = workbookStatus,
                                onSync = { if (workbookStatus.startsWith("Choose a folder")) showWorkbookSetup = true else onDataChanged() }, syncing = false,
                                onDeleteTransaction = { t -> scope.launch { dao.recordDeletedTransaction(DeletedTransactionEntity(t.transactionId, LocalDateTime.now().toString())); dao.deleteTransaction(t.transactionId); onDataChanged() } },
                                onUpdateTransaction = { updated -> scope.launch {
                                    val stamp = LocalDateTime.now().toString()
                                    val linkedId = if (updated.transactionType == "investment") ensureInvestmentHolding(dao, updated.investmentId, updated.category, updated.currency, updated.transactionDate, stamp, updated.merchantOrPayee) else null
                                    dao.insertTransaction(updated.copy(investmentId = linkedId, updatedAt = stamp, synced = false)); onDataChanged()
                                } })
                            AppTab.ACTIVITY -> ActivityScreen(Modifier, transactions, accounts, investmentHoldings, initialAccount = activityAccount, onDelete = { t -> scope.launch { dao.recordDeletedTransaction(DeletedTransactionEntity(t.transactionId, LocalDateTime.now().toString())); dao.deleteTransaction(t.transactionId); onDataChanged() } }, onUpdate = { updated -> scope.launch {
                                val stamp = LocalDateTime.now().toString()
                                val linkedId = if (updated.transactionType == "investment") ensureInvestmentHolding(dao, updated.investmentId, updated.category, updated.currency, updated.transactionDate, stamp, updated.merchantOrPayee) else null
                                dao.insertTransaction(updated.copy(investmentId = linkedId, updatedAt = stamp, synced = false)); onDataChanged()
                            } })
                            AppTab.RECURRING -> RecurringScreen(Modifier, recurringTransactions, accounts, investmentHoldings, onSave = { item -> scope.launch {
                                val stamp = LocalDateTime.now().toString()
                                val linkedId = if (item.transactionType == "investment") ensureInvestmentHolding(dao, item.investmentId, item.category, item.currency, item.startDate, stamp, item.investmentName) else null
                                dao.insertRecurringTransaction(item.copy(investmentId = linkedId)); onDataChanged()
                            } }, onToggle = { item -> scope.launch { run {
                                val activating = !item.isActive
                                val resumeDate = nextOccurrenceOnOrAfter(LocalDate.now(), item.recurrenceFrequency, LocalDate.parse(item.startDate), item.recurrenceDay)
                                dao.insertRecurringTransaction(item.copy(
                                    isActive = activating && (item.endDate == null || !resumeDate.isAfter(LocalDate.parse(item.endDate))),
                                    nextDueDate = if (activating) resumeDate.toString() else item.nextDueDate,
                                    updatedAt = LocalDateTime.now().toString()
                                ))
                            } } }, onDelete = { item, deleteExisting -> scope.launch {
                                if (deleteExisting) {
                                    val related = dao.transactionsForRecurrence(item.recurringId)
                                    val stamp = LocalDateTime.now().toString()
                                    related.forEach { tx ->
                                        dao.recordDeletedTransaction(DeletedTransactionEntity(tx.transactionId, stamp))
                                        dao.deleteTransaction(tx.transactionId)
                                    }
                                }
                                dao.recordDeletedRecurring(DeletedRecurringEntity(item.recurringId, LocalDateTime.now().toString()))
                                dao.deleteRecurringTransaction(item.recurringId)
                                onDataChanged()
                            } })
                            AppTab.ACCOUNTS -> AccountsScreen(Modifier, accounts, transactions, onAccountClick = { account -> activityAccount = account.accountName; tab = AppTab.ACTIVITY }, onAdd = { showAccount = true }, onDelete = { a -> scope.launch { val stamp = LocalDateTime.now().toString(); dao.recordDeletedAccount(DeletedAccountEntity(a.accountId, stamp)); val linked = dao.transactionsForAccount(a.accountId, "%To: ${a.accountName}%"); linked.forEach { item -> dao.recordDeletedTransaction(DeletedTransactionEntity(item.transactionId, stamp)); dao.deleteTransaction(item.transactionId) }; dao.deleteAccount(a.accountId); onDataChanged() } })
                            AppTab.ASSETS -> AssetsScreen(Modifier, assets, { showAsset = true }) { asset -> scope.launch { dao.deleteAsset(asset.assetId); onDataChanged() } }
                            AppTab.INVESTMENTS -> InvestmentsScreen(Modifier, investmentHoldings, investmentValuations, transactions, { showInvestment = true }, { holding -> scope.launch {
                                val stamp = LocalDateTime.now().toString()
                                val categoryIsUnique = investmentHoldings.count { it.category.equals(holding.category, true) } == 1
                                val linked = transactions.filter { t -> t.transactionType == "investment" && (
                                    t.investmentId == holding.investmentId ||
                                    (t.investmentId == null && (t.category.equals(holding.name, true) ||
                                        (categoryIsUnique && t.category.equals(holding.category, true))))
                                ) }
                                linked.forEach { t ->
                                    dao.recordDeletedTransaction(DeletedTransactionEntity(t.transactionId, stamp))
                                    dao.deleteTransaction(t.transactionId)
                                }
                                dao.recordDeletedInvestment(DeletedInvestmentEntity(holding.investmentId, stamp))
                                dao.deleteInvestmentValuations(holding.investmentId)
                                dao.deleteInvestment(holding.investmentId)
                                onDataChanged()
                            } }) { holding, value, date -> scope.launch {
                                val stamp = LocalDateTime.now().toString()
                                val newValuation = InvestmentValuationEntity(investmentId = holding.investmentId, asOnDate = date, value = value, currency = holding.currency, createdAt = stamp)
                                val latest = (investmentValuations.filter { it.investmentId == holding.investmentId } + newValuation)
                                    .maxWithOrNull(compareBy<InvestmentValuationEntity> { it.asOnDate }.thenBy { it.createdAt })!!
                                dao.updateInvestmentValue(holding.investmentId, latest.value, stamp)
                                dao.insertInvestmentValuation(newValuation); onDataChanged()
                            } }
                            AppTab.DEBTS -> DebtsScreen(Modifier, debts, debtValuations, onAdd = { showDebt = true }, onDelete = { debt -> scope.launch { dao.deleteDebt(debt.debtId); onDataChanged() } }, onUpdate = { debt, amount, date -> scope.launch {
                                val stamp = LocalDateTime.now().toString(); val latest = (debtValuations.filter { it.debtId == debt.debtId } + DebtValuationEntity(debtId = debt.debtId, asOnDate = date, outstandingAmount = amount, createdAt = stamp)).maxByOrNull { it.asOnDate }!!
                                dao.updateDebtBalance(debt.debtId, latest.outstandingAmount, latest.outstandingAmount <= 0.0, stamp)
                                dao.insertDebtValuation(DebtValuationEntity(debtId = debt.debtId, asOnDate = date, outstandingAmount = amount, createdAt = stamp)); onDataChanged()
                            } }) { debt, payment ->
                                scope.launch {
                                    val remaining = (debt.outstandingAmount - payment).coerceAtLeast(0.0)
                                    val stamp = LocalDateTime.now().toString()
                                    val paymentDate = LocalDate.now().toString()
                                    val latest = (debtValuations.filter { it.debtId == debt.debtId } + DebtValuationEntity(debtId = debt.debtId, asOnDate = paymentDate, outstandingAmount = remaining, createdAt = stamp)).maxByOrNull { it.asOnDate }!!
                                    dao.updateDebtBalance(debt.debtId, latest.outstandingAmount, latest.outstandingAmount <= 0.0, stamp)
                                    dao.insertDebtValuation(DebtValuationEntity(debtId = debt.debtId, asOnDate = paymentDate, outstandingAmount = remaining, createdAt = stamp))
                                    dao.insertTransaction(TransactionEntity(transactionDate = LocalDate.now().toString(), transactionTime = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")), createdAt = stamp, updatedAt = stamp, transactionType = if (debt.direction == "I owe") "expense" else "income", amount = payment, category = if (debt.direction == "I owe") "Debt repayment" else "Debt received", merchantOrPayee = debt.personOrInstitution.ifBlank { debt.title }, notes = "Debt: " + debt.title))
                                    onDataChanged()
                                }
                            }
                            AppTab.INSIGHTS -> InsightsScreen(Modifier, transactions, investmentValuations, debtValuations, investmentHoldings)
                             AppTab.CURRENCY_RATES -> CurrencyConverterScreen(Modifier)
                            AppTab.SETTINGS -> SettingsScreen(Modifier, themeMode, onThemeChange, accentName, onAccentChange, workbookStatus, onChooseFolder, { if (workbookStatus.startsWith("Choose a folder")) showWorkbookSetup = true else onDataChanged() }, appLockEnabled, onAppLockChange, profileName, defaultCurrency, onDefaultCurrencyChange, rateStatus, onFetchRates, onResetAppData = {
                                resetSetupInProgress = true
                                onResetAppData {
                                    resetSetupInProgress = true
                                    showWorkbookSetup = false
                                    showSetupWizard = true
                                }
                            })
                        }
                        PullRefreshIndicator(
                            refreshing = isRefreshing,
                            state = pullRefreshState,
                            modifier = Modifier.align(Alignment.TopCenter)
                        )
                    }
                }
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.widthIn(max = 1200.dp).fillMaxSize().pullRefresh(pullRefreshState)) {
                        when (tab) {
                            AppTab.HOME -> HomeScreen(Modifier, income, expenses, investments, net, transactions, accounts, investmentHoldings, profileName,
                                onAdd = { showEntry = true }, syncMessage = workbookStatus,
                                onSync = { if (workbookStatus.startsWith("Choose a folder")) showWorkbookSetup = true else onDataChanged() }, syncing = false,
                                onDeleteTransaction = { t -> scope.launch { dao.recordDeletedTransaction(DeletedTransactionEntity(t.transactionId, LocalDateTime.now().toString())); dao.deleteTransaction(t.transactionId); onDataChanged() } },
                                onUpdateTransaction = { updated -> scope.launch {
                                    val stamp = LocalDateTime.now().toString()
                                    val linkedId = if (updated.transactionType == "investment") ensureInvestmentHolding(dao, updated.investmentId, updated.category, updated.currency, updated.transactionDate, stamp, updated.merchantOrPayee) else null
                                    dao.insertTransaction(updated.copy(investmentId = linkedId, updatedAt = stamp, synced = false)); onDataChanged()
                                } })
                            AppTab.ACTIVITY -> ActivityScreen(Modifier, transactions, accounts, investmentHoldings, initialAccount = activityAccount, onDelete = { t -> scope.launch { dao.recordDeletedTransaction(DeletedTransactionEntity(t.transactionId, LocalDateTime.now().toString())); dao.deleteTransaction(t.transactionId); onDataChanged() } }, onUpdate = { updated -> scope.launch {
                                val stamp = LocalDateTime.now().toString()
                                val linkedId = if (updated.transactionType == "investment") ensureInvestmentHolding(dao, updated.investmentId, updated.category, updated.currency, updated.transactionDate, stamp, updated.merchantOrPayee) else null
                                dao.insertTransaction(updated.copy(investmentId = linkedId, updatedAt = stamp, synced = false)); onDataChanged()
                            } })
                            AppTab.RECURRING -> RecurringScreen(Modifier, recurringTransactions, accounts, investmentHoldings, onSave = { item -> scope.launch {
                                val stamp = LocalDateTime.now().toString()
                                val linkedId = if (item.transactionType == "investment") ensureInvestmentHolding(dao, item.investmentId, item.category, item.currency, item.startDate, stamp, item.investmentName) else null
                                dao.insertRecurringTransaction(item.copy(investmentId = linkedId)); onDataChanged()
                            } }, onToggle = { item -> scope.launch { run {
                                val activating = !item.isActive
                                val resumeDate = nextOccurrenceOnOrAfter(LocalDate.now(), item.recurrenceFrequency, LocalDate.parse(item.startDate), item.recurrenceDay)
                                dao.insertRecurringTransaction(item.copy(
                                    isActive = activating && (item.endDate == null || !resumeDate.isAfter(LocalDate.parse(item.endDate))),
                                    nextDueDate = if (activating) resumeDate.toString() else item.nextDueDate,
                                    updatedAt = LocalDateTime.now().toString()
                                ))
                            } } }, onDelete = { item, deleteExisting -> scope.launch { val stamp = LocalDateTime.now().toString(); if (deleteExisting) { dao.transactionsForRecurrence(item.recurringId).forEach { tx -> dao.recordDeletedTransaction(DeletedTransactionEntity(tx.transactionId, stamp)); dao.deleteTransaction(tx.transactionId) } }; dao.recordDeletedRecurring(DeletedRecurringEntity(item.recurringId, stamp)); dao.deleteRecurringTransaction(item.recurringId); onDataChanged() } })
                            AppTab.ACCOUNTS -> AccountsScreen(Modifier, accounts, transactions, onAccountClick = { account -> activityAccount = account.accountName; tab = AppTab.ACTIVITY }, onAdd = { showAccount = true }, onDelete = { a -> scope.launch { val stamp = LocalDateTime.now().toString(); dao.recordDeletedAccount(DeletedAccountEntity(a.accountId, stamp)); val linked = dao.transactionsForAccount(a.accountId, "%To: ${a.accountName}%"); linked.forEach { item -> dao.recordDeletedTransaction(DeletedTransactionEntity(item.transactionId, stamp)); dao.deleteTransaction(item.transactionId) }; dao.deleteAccount(a.accountId); onDataChanged() } })
                            AppTab.ASSETS -> AssetsScreen(Modifier, assets, { showAsset = true }) { asset -> scope.launch { dao.deleteAsset(asset.assetId); onDataChanged() } }
                            AppTab.INVESTMENTS -> InvestmentsScreen(Modifier, investmentHoldings, investmentValuations, transactions, { showInvestment = true }, { holding -> scope.launch {
                                val stamp = LocalDateTime.now().toString()
                                val categoryIsUnique = investmentHoldings.count { it.category.equals(holding.category, true) } == 1
                                val linked = transactions.filter { t -> t.transactionType == "investment" && (
                                    t.investmentId == holding.investmentId ||
                                    (t.investmentId == null && (t.category.equals(holding.name, true) ||
                                        (categoryIsUnique && t.category.equals(holding.category, true))))
                                ) }
                                linked.forEach { t ->
                                    dao.recordDeletedTransaction(DeletedTransactionEntity(t.transactionId, stamp))
                                    dao.deleteTransaction(t.transactionId)
                                }
                                dao.deleteInvestmentValuations(holding.investmentId)
                                dao.deleteInvestment(holding.investmentId)
                                onDataChanged()
                            } }) { holding, value, date -> scope.launch {
                                val stamp = LocalDateTime.now().toString()
                                val newValuation = InvestmentValuationEntity(investmentId = holding.investmentId, asOnDate = date, value = value, currency = holding.currency, createdAt = stamp)
                                val latest = (investmentValuations.filter { it.investmentId == holding.investmentId } + newValuation)
                                    .maxWithOrNull(compareBy<InvestmentValuationEntity> { it.asOnDate }.thenBy { it.createdAt })!!
                                dao.updateInvestmentValue(holding.investmentId, latest.value, stamp)
                                dao.insertInvestmentValuation(newValuation); onDataChanged()
                            } }
                            AppTab.DEBTS -> DebtsScreen(Modifier, debts, debtValuations, onAdd = { showDebt = true }, onDelete = { debt -> scope.launch { dao.deleteDebt(debt.debtId); onDataChanged() } }, onUpdate = { debt, amount, date -> scope.launch {
                                val stamp = LocalDateTime.now().toString(); dao.updateDebtBalance(debt.debtId, amount, amount <= 0.0, stamp)
                                dao.insertDebtValuation(DebtValuationEntity(debtId = debt.debtId, asOnDate = date, outstandingAmount = amount, createdAt = stamp)); onDataChanged()
                            } }) { debt, payment ->
                                scope.launch {
                                    val remaining = (debt.outstandingAmount - payment).coerceAtLeast(0.0)
                                    val stamp = LocalDateTime.now().toString()
                                    dao.updateDebtBalance(debt.debtId, remaining, remaining <= 0.0, stamp)
                                    dao.insertDebtValuation(DebtValuationEntity(debtId = debt.debtId, asOnDate = LocalDate.now().toString(), outstandingAmount = remaining, createdAt = stamp))
                                    dao.insertTransaction(TransactionEntity(transactionDate = LocalDate.now().toString(), transactionTime = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")), createdAt = stamp, updatedAt = stamp, transactionType = if (debt.direction == "I owe") "expense" else "income", amount = payment, category = if (debt.direction == "I owe") "Debt repayment" else "Debt received", merchantOrPayee = debt.personOrInstitution.ifBlank { debt.title }, notes = "Debt: " + debt.title))
                                    onDataChanged()
                                }
                            }
                            AppTab.INSIGHTS -> InsightsScreen(Modifier, transactions, investmentValuations, debtValuations, investmentHoldings)
                             AppTab.CURRENCY_RATES -> CurrencyConverterScreen(Modifier)
                            AppTab.SETTINGS -> SettingsScreen(Modifier, themeMode, onThemeChange, accentName, onAccentChange, workbookStatus, onChooseFolder, onDataChanged, appLockEnabled, onAppLockChange, profileName, defaultCurrency, onDefaultCurrencyChange, rateStatus, onFetchRates, onResetAppData = {
                                resetSetupInProgress = true
                                onResetAppData {
                                    resetSetupInProgress = true
                                    showWorkbookSetup = false
                                    showSetupWizard = true
                                }
                            })
                        }
                        PullRefreshIndicator(
                            refreshing = isRefreshing,
                            state = pullRefreshState,
                            modifier = Modifier.align(Alignment.TopCenter)
                        )
                    }
                }
            }
        }
    }

    if (!recurringCatchUpReady) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
            Card(Modifier.fillMaxWidth().padding(horizontal = 32.dp), shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = cardSurfaceColor())) {
                Column(Modifier.fillMaxWidth().padding(26.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(15.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(48.dp), strokeWidth = 4.dp)
                    Text("Updating your finances", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        if (recurringCatchUpTotal > 0) "Adding missed recurring transactions so your balances and reports stay up to date."
                        else recurringCatchUpMessage,
                        color = Muted, style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                    if (recurringCatchUpTotal > 0) {
                        Text(recurringCatchUpProgress.toString() + " of " + recurringCatchUpTotal + " transactions", color = Green, style = MaterialTheme.typography.labelMedium)
                        LinearProgressIndicator(
                            progress = recurringCatchUpProgress.toFloat() / recurringCatchUpTotal,
                            modifier = Modifier.fillMaxWidth(), color = Green
                        )
                    }
                }
            }
        }
    }

    if (showNavigationMenu && !tabletLayout) {
        AlertDialog(
            onDismissRequest = { showNavigationMenu = false },
            shape = RoundedCornerShape(28.dp),
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Your workspace", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("Choose a section", style = MaterialTheme.typography.bodySmall, color = menuTextColor)
                }
            },
            text = {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 440.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    AppTab.values().forEach { item ->
                        val selected = tab == item
                        Surface(
                            onClick = { tab = item; showNavigationMenu = false },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
                            shape = RoundedCornerShape(16.dp),
                            color = if (selected) Sage else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .38f)
                        ) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(40.dp).background(if (selected) Green.copy(alpha = .12f) else MaterialTheme.colorScheme.surface, CircleShape), contentAlignment = Alignment.Center) {
                                    Icon(tabIcon(item), contentDescription = null, tint = menuTextColor)
                                }
                                Spacer(Modifier.width(13.dp))
                                Text(item.label, modifier = Modifier.weight(1f), color = menuTextColor, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
                                if (selected) Icon(Icons.Default.CheckCircle, contentDescription = "Selected", tint = menuTextColor)
                                else Icon(Icons.Default.ChevronRight, contentDescription = null, tint = menuTextColor)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            containerColor = cardSurfaceColor()
        )
    }

    if (showSetupWizard) {
        SetupWizard(
            initialName = profileName,
            dao = dao,
            initialDefaultCurrency = defaultCurrency,
            onDefaultCurrencyChange = onDefaultCurrencyChange,
            workbookStatus = workbookStatus,
            onChooseFolder = onChooseFolder,
            onChooseExistingWorkbook = onChooseExistingWorkbook,
            onNameSaved = onProfileNameChange,
            onProfileSaved = {},
            onAppLockChange = onAppLockChange,
            onComplete = {
                showSetupWizard = false
                resetSetupInProgress = false
                onDataChanged()
            }
        )
    }

    if (showWorkbookSetup) {
        AlertDialog(
            onDismissRequest = { showWorkbookSetup = false },
            title = { Text("Set up your Excel workbook") },
            text = { Text("Create a fresh workbook, or connect an existing TrackPense workbook to restore your accounts and financial history when changing phones.") },
            confirmButton = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            showWorkbookSetup = false
                            onChooseFolder()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            contentColor = if (isSystemInDarkTheme()) Color.White else MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text("Create a new workbook", color = if (isSystemInDarkTheme()) Color.White else MaterialTheme.colorScheme.onPrimary)
                        }
                    }
                    OutlinedButton(
                        onClick = { showWorkbookSetup = false; onChooseExistingWorkbook() },
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f))
                    ) {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(
                                "Use an existing workbook",
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    TextButton(
                        onClick = { showWorkbookSetup = false },
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text("Later", textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        )
    }

    if (showEntry) {
        TransactionDialog(accounts = accounts, holdings = investmentHoldings, onDismiss = { showEntry = false }, onSave = { type, amount, category, account, target, note, date, currency, investmentId, holdingName, time ->
            scope.launch {
                val stamp = LocalDateTime.now().toString()
                val linkedInvestmentId = if (type == "investment") ensureInvestmentHolding(dao, investmentId, category, currency, date, stamp, holdingName) else null
                dao.insertTransaction(
                    TransactionEntity(
                        transactionDate = date,
                        transactionTime = LocalTime.parse(time).format(DateTimeFormatter.ofPattern("HH:mm:ss")),
                        createdAt = stamp, updatedAt = stamp, transactionType = type,
                        amount = amount, currency = currency, accountName = account, category = category, investmentId = linkedInvestmentId,
                        merchantOrPayee = if (type == "investment") holdingName else category, notes = if (type == "transfer") transferNotes(target, note) else note
                    )
                )
                showEntry = false
                onDataChanged()
            }
        })
    }

    if (showInvestment) {
        AddInvestmentDialog(onDismiss = { showInvestment = false }) { name, category, purchaseDate, initial, current, currency ->
            scope.launch {
                val stamp = LocalDateTime.now().toString()
                val holding = InvestmentEntity(name = name, category = category, purchaseDate = purchaseDate, initialInvestedAmount = initial, currentValue = current, currency = currency, createdAt = stamp, updatedAt = stamp)
                dao.insertInvestment(holding)
                dao.insertInvestmentValuation(InvestmentValuationEntity(investmentId = holding.investmentId, asOnDate = purchaseDate, value = current, currency = currency, createdAt = stamp))
                showInvestment = false
                onDataChanged()
            }
        }
    }
    if (showDebt) {
        AddDebtDialog(onDismiss = { showDebt = false }) { title, direction, debtType, person, amount, start, due, rate, notes, currency ->
            scope.launch {
                val stamp = LocalDateTime.now().toString()
                val debt = DebtEntity(title = title, direction = direction, debtType = debtType, personOrInstitution = person, originalAmount = amount, outstandingAmount = amount, currency = currency, startDate = start, dueDate = due, interestRate = rate, notes = notes, createdAt = stamp, updatedAt = stamp)
                dao.insertDebt(debt)
                dao.insertDebtValuation(DebtValuationEntity(debtId = debt.debtId, asOnDate = start, outstandingAmount = amount, createdAt = stamp))
                showDebt = false
                onDataChanged()
            }
        }
    }
    if (showAsset) {
        AssetDialog(onDismiss = { showAsset = false }) { name, category, purchaseDate, purchaseValue, currentValue, ownership, location, notes, currency ->
            scope.launch {
                val stamp = LocalDateTime.now().toString()
                dao.insertAsset(AssetEntity(name = name, category = category, purchaseDate = purchaseDate, purchaseValue = purchaseValue, currentValue = currentValue, ownership = ownership, location = location, notes = notes, currency = currency, createdAt = stamp, updatedAt = stamp))
                showAsset = false
                onDataChanged()
            }
        }
    }
    if (showAccount) {
        AccountDialog(onDismiss = { showAccount = false }) { name, bank, opening ->
            scope.launch {
                val stamp = LocalDateTime.now().toString()
                dao.insertAccount(AccountEntity(
                    accountId = UUID.randomUUID().toString(),
                    accountName = name, institution = bank, accountType = "bank",
                    openingBalance = opening, createdAt = stamp, updatedAt = stamp
                ))
                showAccount = false
                onDataChanged()
            }
        }
    }
}

private const val CREATE_NEW_INVESTMENT_ID = "__CREATE_NEW_INVESTMENT__"

private suspend fun ensureInvestmentHolding(
    dao: TrackPenseDao,
    preferredInvestmentId: String?,
    investmentType: String,
    currency: String,
    purchaseDate: String,
    stamp: String,
    holdingName: String = ""
): String {
    val existing = dao.allInvestments()
    val explicitlySelected = preferredInvestmentId?.takeIf { it != CREATE_NEW_INVESTMENT_ID }
        ?.let { id -> existing.firstOrNull { it.investmentId == id } }
    val reusable = if (preferredInvestmentId == CREATE_NEW_INVESTMENT_ID) null else explicitlySelected ?: existing.firstOrNull {
        !it.isArchived && it.category.equals(investmentType, ignoreCase = true) && it.currency == currency
    }
    val holding = reusable ?: InvestmentEntity(
        name = holdingName.trim().ifBlank { investmentType },
        category = investmentType,
        purchaseDate = purchaseDate,
        initialInvestedAmount = 0.0,
        currentValue = 0.0,
        currency = currency,
        createdAt = stamp,
        updatedAt = stamp
    ).also { dao.insertInvestment(it) }
    return holding.investmentId
}

private fun nextOccurrenceOnOrAfter(today: LocalDate, recurrenceDay: Int): LocalDate {
    val month = YearMonth.from(today)
    val candidate = month.atDay(recurrenceDay.coerceIn(1, month.lengthOfMonth()))
    if (!candidate.isBefore(today)) return candidate
    val nextMonth = month.plusMonths(1)
    return nextMonth.atDay(recurrenceDay.coerceIn(1, nextMonth.lengthOfMonth()))
}

private fun nextMonthlyOccurrence(current: LocalDate, recurrenceDay: Int): LocalDate =
    RecurrenceScheduleMath.nextMonthlyOccurrence(current, recurrenceDay)
private fun nextOccurrence(current: LocalDate, frequency: String, recurrenceDay: Int, recurrenceMonth: Int = current.monthValue): LocalDate =
    RecurrenceScheduleMath.nextOccurrence(current, frequency, recurrenceDay, recurrenceMonth)
private fun nextOccurrenceOnOrAfter(today: LocalDate, frequency: String, startDate: LocalDate, recurrenceDay: Int): LocalDate =
    RecurrenceScheduleMath.nextOccurrenceOnOrAfter(today, frequency, startDate, recurrenceDay)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecurringScreen(
    modifier: Modifier,
    schedules: List<RecurringTransactionEntity>,
    accounts: List<AccountEntity>,
    holdings: List<InvestmentEntity>,
    onSave: (RecurringTransactionEntity) -> Unit,
    onToggle: (RecurringTransactionEntity) -> Unit,
    onDelete: (RecurringTransactionEntity, Boolean) -> Unit
) {
    var editing by remember { mutableStateOf<RecurringTransactionEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<RecurringTransactionEntity?>(null) }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 22.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
        item {
            PageHeader("Recurring transactions", "Automate monthly expenses, income, investments and transfers") {
                IconButton(onClick = { editing = null; showEditor = true }) { Icon(Icons.Default.AddCircle, "Add recurring transaction", tint = Green) }
            }
        }
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Autorenew, null, tint = Green)
                    Spacer(Modifier.width(11.dp))
                    Text("Missed dates are filled in the next time you open TrackPense. Changes apply to future entries; past transactions stay unchanged.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
        }
        if (schedules.isEmpty()) item { EmptyState("No recurring transactions", "Set up a monthly SIP, salary, rent, EMI or any other repeating transaction.") }
        items(schedules, key = { it.recurringId }) { item ->
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = cardSurfaceColor()), elevation = CardDefaults.cardElevation(2.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = .22f))) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(42.dp).background(Sage, CircleShape), contentAlignment = Alignment.Center) { Icon(categoryIcon(item.category), null, tint = Green) }
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(item.category, fontWeight = FontWeight.SemiBold)
                            Text(item.transactionType.replaceFirstChar { it.uppercase() } + " · " + item.accountName, color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(item.currency + " " + moneyFormat(item.currency).format(item.amount), fontWeight = FontWeight.Bold)
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        val nextLabel = runCatching { LocalDate.parse(item.nextDueDate).format(DateTimeFormatter.ofPattern("dd MMM yyyy")) }.getOrDefault(item.nextDueDate)
                        Text("Next: " + nextLabel + " · " + item.recurrenceTime, modifier = Modifier.weight(1f), color = Muted, style = MaterialTheme.typography.bodySmall)
                        Text(if (item.endDate != null && LocalDate.parse(item.endDate).isBefore(LocalDate.now())) "Ended" else if (item.isActive) "Active" else "Paused", color = if (item.isActive) Green else Muted, style = MaterialTheme.typography.labelMedium)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        TextButton(onClick = { editing = item; showEditor = true }) { Icon(Icons.Default.Edit, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Edit") }
                        TextButton(onClick = { onToggle(item) }) { Icon(if (item.isActive) Icons.Default.Pause else Icons.Default.PlayArrow, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text(if (item.isActive) "Pause" else "Resume") }
                        TextButton(onClick = { deleteTarget = item }, colors = ButtonDefaults.textButtonColors(contentColor = Red)) { Icon(Icons.Default.DeleteOutline, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Delete") }
                    }
                }
            }
        }
    }
    if (showEditor) {
        RecurringTransactionDialog(accounts, holdings, editing, onDismiss = { showEditor = false }) { updated ->
            onSave(updated)
            showEditor = false
        }
    }
    deleteTarget?.let { item ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete recurring transaction?") },
            text = { Text("Choose whether to remove transactions already generated by this schedule.") },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = { onDelete(item, true); deleteTarget = null }, colors = ButtonDefaults.textButtonColors(contentColor = Red)) { Text("Delete all related transactions") }
                    TextButton(onClick = { onDelete(item, false); deleteTarget = null }) { Text("Preserve existing transactions") }
                }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } }
        )
    }
}

private fun transactionCategories(type: String): List<String> = when (type) {
    "income" -> listOf("Salary", "Business Income", "Freelance", "Interest", "Dividend", "Rental Income", "Bonus", "Gift", "Refund", "Other")
    "investment" -> listOf("Mutual Fund", "Stocks", "ETF", "Fixed Deposit", "PPF", "EPF", "NPS", "Bonds", "Gold", "Crypto", "Other")
    "transfer" -> listOf("Account Transfer", "Other")
    else -> listOf("Food & Dining", "Groceries", "Shopping", "Housing & Rent", "Utilities", "Transport", "Fuel", "Healthcare", "Education", "Entertainment", "Travel", "Personal Care", "Insurance", "EMI & Loan", "Family", "Gifts & Donations", "Taxes", "Fees & Charges", "Other")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecurringTransactionDialog(
    accounts: List<AccountEntity>,
    holdings: List<InvestmentEntity>,
    initial: RecurringTransactionEntity?,
    onDismiss: () -> Unit,
    onSave: (RecurringTransactionEntity) -> Unit
) {
    var type by remember(initial?.recurringId) { mutableStateOf(initial?.transactionType ?: "expense") }
    var amount by remember(initial?.recurringId) { mutableStateOf(initial?.amount?.toString() ?: "") }
    var currency by remember(initial?.recurringId) { mutableStateOf(initial?.currency ?: accounts.firstOrNull { it.accountName == (initial?.accountName ?: accounts.firstOrNull()?.accountName) }?.currency ?: "INR") }
    var currencyExpanded by remember { mutableStateOf(false) }
    var category by remember(initial?.recurringId) { mutableStateOf(initial?.category ?: transactionCategories(initial?.transactionType ?: "expense").first()) }
    var categoryExpanded by remember { mutableStateOf(false) }
    var selectedInvestmentId by remember(initial?.recurringId) { mutableStateOf(initial?.investmentId ?: CREATE_NEW_INVESTMENT_ID) }
    var investmentName by remember(initial?.recurringId) { mutableStateOf(initial?.investmentName.orEmpty()) }
    var holdingExpanded by remember { mutableStateOf(false) }
    val categories = transactionCategories(type)
    val selectedHolding = holdings.firstOrNull { it.investmentId == selectedInvestmentId }
    val creatingNewHolding = type == "investment" && selectedInvestmentId == CREATE_NEW_INVESTMENT_ID
    LaunchedEffect(type) {
        if (category !in categories) category = categories.first()
        if (type != "investment") selectedInvestmentId = CREATE_NEW_INVESTMENT_ID
        else if (selectedInvestmentId.isBlank()) selectedInvestmentId = CREATE_NEW_INVESTMENT_ID
    }
    var account by remember(initial?.recurringId) { mutableStateOf(initial?.accountName ?: accounts.firstOrNull()?.accountName.orEmpty()) }
    var target by remember(initial?.recurringId) { mutableStateOf(initial?.targetAccount ?: accounts.firstOrNull { it.accountName != account }?.accountName.orEmpty()) }
    var externalTransfer by remember(initial?.recurringId) { mutableStateOf(initial?.targetAccount?.startsWith("External:") == true) }
    var dateTime by remember(initial?.recurringId) {
        mutableStateOf(
            LocalDateTime.of(
                runCatching { LocalDate.parse(initial?.startDate) }.getOrDefault(LocalDate.now()),
                runCatching { LocalTime.parse(initial?.recurrenceTime ?: "09:00") }.getOrDefault(LocalTime.of(9, 0))
            ).toString()
        )
    }
    var frequency by remember(initial?.recurringId) { mutableStateOf(initial?.recurrenceFrequency ?: "monthly") }
    var endDate by remember(initial?.recurringId) { mutableStateOf(initial?.endDate) }
    var showEndPicker by remember { mutableStateOf(false) }
    var frequencyExpanded by remember { mutableStateOf(false) }
    var note by remember(initial?.recurringId) { mutableStateOf(initial?.notes ?: "") }
    var typeExpanded by remember { mutableStateOf(false) }
    var accountExpanded by remember { mutableStateOf(false) }
    var targetExpanded by remember { mutableStateOf(false) }
    var showDateTimePicker by remember { mutableStateOf(false) }
    val validDate = runCatching { val start = LocalDateTime.parse(dateTime).toLocalDate(); endDate == null || !LocalDate.parse(endDate).isBefore(start) }.getOrDefault(false)
    if (showEndPicker) {
        CombinedDateTimePickerDialog(initialValue = (endDate ?: dateTime.take(10)) + "T09:00:00", onDismiss = { showEndPicker = false }, onConfirm = { endDate = it.take(10); showEndPicker = false })
    }
    if (showDateTimePicker) {
        CombinedDateTimePickerDialog(
            initialValue = dateTime,
            onDismiss = { showDateTimePicker = false },
            onConfirm = { dateTime = it; showDateTimePicker = false }
        )
    }
    val validAmount = amount.toDoubleOrNull()?.let { it > 0.0 } == true
    val validAccount = accounts.any { it.accountName == account } && (type != "transfer" || (target.isNotBlank() && (externalTransfer || target != account)))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New recurring transaction" else "Edit recurring transaction") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 540.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ExposedDropdownMenuBox(expanded = typeExpanded, onExpandedChange = { typeExpanded = it }) {
                    OutlinedTextField(type.replaceFirstChar { it.uppercase() }, {}, readOnly = true, label = { Text("Transaction type") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(typeExpanded) }, modifier = Modifier.menuAnchor().fillMaxWidth(), shape = RoundedCornerShape(14.dp))
                    ExposedDropdownMenu(
                            modifier = Modifier.exposedDropdownSize(matchTextFieldWidth = true).heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                            expanded = typeExpanded,
                            onDismissRequest = { typeExpanded = false },
                            shape = RoundedCornerShape(18.dp),
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 5.dp,
                            shadowElevation = 8.dp
                        ) {
                        listOf("expense", "income", "investment", "transfer").forEach { value ->
                            DropdownMenuItem(text = { Text(value.replaceFirstChar { it.uppercase() }) }, colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.onSurface), onClick = { type = value; typeExpanded = false })
                        }
                    }
                }
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    ExposedDropdownMenuBox(expanded = currencyExpanded, onExpandedChange = { currencyExpanded = it }) {
                        OutlinedTextField(currency, {}, readOnly = true, label = { Text("Currency") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(currencyExpanded) }, modifier = Modifier.menuAnchor().fillMaxWidth(), shape = RoundedCornerShape(14.dp), singleLine = true)
                        ExposedDropdownMenu(
                            modifier = Modifier.exposedDropdownSize(matchTextFieldWidth = true).heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                            expanded = currencyExpanded,
                            onDismissRequest = { currencyExpanded = false },
                            shape = RoundedCornerShape(18.dp),
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 5.dp,
                            shadowElevation = 8.dp
                        ) {
                            CurrencyRates.supported.forEach { item -> DropdownMenuItem(text = { Text(item.code + " · " + item.name) }, onClick = { currency = item.code; currencyExpanded = false }) }
                        }
                    }
                    OutlinedTextField(
                        value = amount, onValueChange = { amount = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Amount") }, placeholder = { Text("0") },
                        leadingIcon = { Text(CurrencyRates.supported.firstOrNull { it.code == currency }?.symbol ?: currency, fontWeight = FontWeight.SemiBold) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true,
                        textStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, fontSize = when { amount.length > 13 -> 18.sp; amount.length > 10 -> 21.sp; amount.length > 7 -> 24.sp; else -> 28.sp }),
                        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = if (MaterialTheme.colorScheme.background == Color.Black) MaterialTheme.colorScheme.surfaceVariant else Color(0xFFF5F7FB),
                            unfocusedContainerColor = if (MaterialTheme.colorScheme.background == Color.Black) MaterialTheme.colorScheme.surfaceVariant else Color(0xFFF5F7FB)
                        )
                    )
                }
                if (type == "investment") {
                    ExposedDropdownMenuBox(expanded = holdingExpanded, onExpandedChange = { holdingExpanded = it }) {
                        OutlinedTextField(selectedHolding?.name ?: if (creatingNewHolding) "Create new holding" else "Choose holding", {}, readOnly = true,
                            label = { Text("Investment holding") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(holdingExpanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth(), shape = RoundedCornerShape(14.dp))
                        ExposedDropdownMenu(expanded = holdingExpanded, onDismissRequest = { holdingExpanded = false },
                            modifier = Modifier.exposedDropdownSize(matchTextFieldWidth = true).heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                            shape = RoundedCornerShape(18.dp), containerColor = MaterialTheme.colorScheme.surface) {
                            DropdownMenuItem(text = { Text("+ Create new holding") }, onClick = { selectedInvestmentId = CREATE_NEW_INVESTMENT_ID; holdingExpanded = false })
                            holdings.filterNot { it.isArchived }.forEach { holding ->
                                DropdownMenuItem(text = { Column { Text(holding.name); Text(holding.category + " · " + holding.currency, color = Muted, style = MaterialTheme.typography.bodySmall) } },
                                    onClick = { selectedInvestmentId = holding.investmentId; category = holding.category; currency = holding.currency; investmentName = holding.name; holdingExpanded = false })
                            }
                        }
                    }
                    if (creatingNewHolding) {
                        ExposedDropdownMenuBox(expanded = categoryExpanded, onExpandedChange = { categoryExpanded = it }) {
                            OutlinedTextField(category, {}, readOnly = true, label = { Text("Investment type") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(categoryExpanded) }, modifier = Modifier.menuAnchor().fillMaxWidth(), shape = RoundedCornerShape(14.dp))
                            ExposedDropdownMenu(expanded = categoryExpanded, onDismissRequest = { categoryExpanded = false },
                                modifier = Modifier.exposedDropdownSize(matchTextFieldWidth = true).heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                                shape = RoundedCornerShape(18.dp), containerColor = MaterialTheme.colorScheme.surface) {
                                categories.forEach { value -> DropdownMenuItem(text = { Row(verticalAlignment = Alignment.CenterVertically) { Icon(categoryIcon(value), null, tint = Green, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(10.dp)); Text(value) } }, onClick = { category = value; categoryExpanded = false }) }
                            }
                        }
                        OutlinedTextField(investmentName, { investmentName = it }, label = { Text("New holding name") },
                            placeholder = { Text("e.g. Monthly Nifty SIP") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), singleLine = true)
                    }
                } else {
                    ExposedDropdownMenuBox(expanded = categoryExpanded, onExpandedChange = { categoryExpanded = it }) {
                        OutlinedTextField(category, {}, readOnly = true, label = { Text("Category") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(categoryExpanded) }, modifier = Modifier.menuAnchor().fillMaxWidth(), shape = RoundedCornerShape(14.dp))
                        ExposedDropdownMenu(expanded = categoryExpanded, onDismissRequest = { categoryExpanded = false },
                            modifier = Modifier.exposedDropdownSize(matchTextFieldWidth = true).heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                            shape = RoundedCornerShape(18.dp), containerColor = MaterialTheme.colorScheme.surface) {
                            categories.forEach { value -> DropdownMenuItem(text = { Row(verticalAlignment = Alignment.CenterVertically) { Icon(categoryIcon(value), null, tint = Green, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(10.dp)); Text(value) } }, onClick = { category = value; categoryExpanded = false }) }
                        }
                    }
                }
                ExposedDropdownMenuBox(expanded = accountExpanded, onExpandedChange = { accountExpanded = it }) {
                    OutlinedTextField(account, {}, readOnly = true, label = { Text(if (type == "transfer") "From account" else "Account") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(accountExpanded) }, modifier = Modifier.menuAnchor().fillMaxWidth(), shape = RoundedCornerShape(14.dp))
                    ExposedDropdownMenu(
                            modifier = Modifier.exposedDropdownSize(matchTextFieldWidth = true).heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                            expanded = accountExpanded,
                            onDismissRequest = { accountExpanded = false },
                            shape = RoundedCornerShape(18.dp),
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 5.dp,
                            shadowElevation = 8.dp
                        ) {
                        accounts.forEach { a -> DropdownMenuItem(text = { Text(a.accountName) }, colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.onSurface), onClick = { account = a.accountName; currency = a.currency; accountExpanded = false }) }
                    }
                }
                if (type == "transfer") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(false to "My account", true to "Someone else").forEach { (external, label) ->
                            FilterChip(selected = externalTransfer == external, onClick = {
                                externalTransfer = external
                                target = if (external) "" else accounts.firstOrNull { it.accountName != account }?.accountName.orEmpty()
                            }, label = { Text(label) })
                        }
                    }
                    if (externalTransfer) {
                        OutlinedTextField(target.removePrefix("External: "), { target = it },
                            label = { Text("Recipient name") }, placeholder = { Text("e.g. Dad") },
                            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), singleLine = true)
                        Text("External transfers reduce your remaining money but are not counted as expenses.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    } else {
                    ExposedDropdownMenuBox(expanded = targetExpanded, onExpandedChange = { targetExpanded = it }) {
                        OutlinedTextField(target, {}, readOnly = true, label = { Text("To account") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(targetExpanded) }, modifier = Modifier.menuAnchor().fillMaxWidth(), shape = RoundedCornerShape(14.dp))
                        ExposedDropdownMenu(
                            modifier = Modifier.exposedDropdownSize(matchTextFieldWidth = true).heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                            expanded = targetExpanded,
                            onDismissRequest = { targetExpanded = false },
                            shape = RoundedCornerShape(18.dp),
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 5.dp,
                            shadowElevation = 8.dp
                        ) {
                            accounts.filter { it.accountName != account }.forEach { a -> DropdownMenuItem(text = { Text(a.accountName) }, colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.onSurface), onClick = { target = a.accountName; targetExpanded = false }) }
                        }
                    }
                    }
                }
                ExposedDropdownMenuBox(expanded = frequencyExpanded, onExpandedChange = { frequencyExpanded = it }) {
                    OutlinedTextField(frequency.replaceFirstChar { it.uppercase() }, {}, readOnly = true,
                        label = { Text("Repeat") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(frequencyExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth(), shape = RoundedCornerShape(14.dp))
                    ExposedDropdownMenu(expanded = frequencyExpanded, onDismissRequest = { frequencyExpanded = false },
                        modifier = Modifier.exposedDropdownSize(matchTextFieldWidth = true),
                        shape = RoundedCornerShape(14.dp), containerColor = MaterialTheme.colorScheme.surface) {
                        listOf("weekly", "monthly", "yearly").forEach { value ->
                            DropdownMenuItem(text = { Text(value.replaceFirstChar { it.uppercase() }) }, onClick = { frequency = value; frequencyExpanded = false })
                        }
                    }
                }
                OutlinedTextField(
                    value = runCatching { LocalDateTime.parse(dateTime).format(DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a")) }.getOrDefault(dateTime),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("First transaction date & time") },
                    trailingIcon = { IconButton(onClick = { showDateTimePicker = true }) { Icon(Icons.Default.Event, "Choose date and time", tint = Green) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    isError = !validDate
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(endDate ?: "No end date", {}, readOnly = true, label = { Text("End date (optional)") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp), trailingIcon = { IconButton(onClick = { showEndPicker = true }) { Icon(Icons.Default.Event, "Choose end date", tint = Green) } })
                    if (endDate != null) TextButton(onClick = { endDate = null }) { Text("Clear") }
                }
                if (!validDate) Text("End date must be on or after the first transaction date.", color = Red, style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(note, { note = it }, label = { Text("Note (optional)") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), maxLines = 2)
                Text(when (frequency) {
                    "weekly" -> "Repeats every week on this weekday."
                    "yearly" -> "Repeats once a year on this date."
                    else -> "Repeats monthly on this day. Shorter months use their final day."
                } + if (initial != null) " Edits affect future occurrences only." else "", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(
                enabled = validAmount && category.isNotBlank() && validDate && validAccount && (!creatingNewHolding || investmentName.isNotBlank()),
                onClick = {
                    val stamp = LocalDateTime.now().toString()
                    val selectedDateTime = LocalDateTime.parse(dateTime)
                    val start = selectedDateTime.toLocalDate()
                    val old = initial
                    val dateChanged = old != null && start.toString() != old.startDate
                    val frequencyChanged = old != null && frequency != old.recurrenceFrequency
                    val nextDate = when {
                        old == null -> start
                        dateChanged || frequencyChanged -> nextOccurrenceOnOrAfter(LocalDate.now(), frequency, start, start.dayOfMonth)
                        else -> LocalDate.parse(old.nextDueDate)
                    }
                    onSave(RecurringTransactionEntity(
                        recurringId = old?.recurringId ?: UUID.randomUUID().toString(),
                        transactionType = type,
                        amount = amount.toDouble(),
                        currency = currency,
                        accountId = accounts.firstOrNull { it.accountName == account }?.accountId ?: "default",
                        accountName = account,
                        targetAccount = if (type == "transfer") if (externalTransfer) "External: " + target.removePrefix("External:").trim() else target else "",
                        category = category.trim(),
                        notes = note.trim(),
                        startDate = start.toString(),
                        nextDueDate = nextDate.toString(),
                        recurrenceDay = if (old == null || start.toString() != old.startDate) start.dayOfMonth else old.recurrenceDay,
                        recurrenceFrequency = frequency,
                        recurrenceTime = selectedDateTime.toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm")),
                        endDate = endDate,
                        investmentId = if (type == "investment") selectedInvestmentId else null,
                        investmentName = if (type == "investment") if (creatingNewHolding) investmentName.trim() else selectedHolding?.name.orEmpty() else "",
                        isActive = old?.isActive ?: true,
                        createdAt = old?.createdAt ?: stamp,
                        updatedAt = stamp
                    ))
                },
                shape = RoundedCornerShape(13.dp)
            ) { Text(if (initial == null) "Create schedule" else "Save changes") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        containerColor = cardSurfaceColor()
    )
}

@Composable
private fun PageHeader(title: String, subtitle: String, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        action?.invoke()
    }
}

@Composable
private fun HomeScreen(
    modifier: Modifier, income: Double, expenses: Double, investments: Double, net: Double,
    transactions: List<TransactionEntity>, accounts: List<AccountEntity>, holdings: List<InvestmentEntity>, profileName: String, onAdd: () -> Unit, syncMessage: String,
    onSync: () -> Unit, syncing: Boolean,
    onDeleteTransaction: (TransactionEntity) -> Unit,
    onUpdateTransaction: (TransactionEntity) -> Unit
) {
    var recentEditTarget by remember { mutableStateOf<TransactionEntity?>(null) }
    var recentDeleteTarget by remember { mutableStateOf<TransactionEntity?>(null) }
    var showCardSettings by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val preferences = remember { context.getSharedPreferences("trackpense", Context.MODE_PRIVATE) }
    var cardMode by remember { mutableStateOf(preferences.getString("home_card_mode", "expenses") ?: "expenses") }
    var selectedAccountId by remember { mutableStateOf(preferences.getString("home_card_account_id", "") ?: "") }
    var accountMenuExpanded by remember { mutableStateOf(false) }
    var expenseVisible by remember { mutableStateOf(preferences.getBoolean("home_card_value_visible", false)) }
    val defaultCurrency = activeDefaultCurrency
    val money = moneyFormat(defaultCurrency)
    val currentMonthKey = LocalDate.now().toString().take(7)
    val monthTransactions = transactions.filter { it.transactionDate.startsWith(currentMonthKey) }
    var convertedHomeTransactions by remember { mutableStateOf<Map<String, Double>>(emptyMap()) }
    var homeUnavailable by remember { mutableStateOf<Set<String>>(emptySet()) }
    var convertedAccountBalances by remember { mutableStateOf<Map<String, Double>>(emptyMap()) }
    var accountBalanceUnavailable by remember { mutableStateOf<Set<String>>(emptySet()) }
    var defaultCurrencyAccountBalances by remember { mutableStateOf<Map<String, Double>>(emptyMap()) }
    var defaultCurrencyBalanceUnavailable by remember { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(transactions, accounts, defaultCurrency) {
        val convertedTx = mutableMapOf<String, Double>()
        val unavailableTx = mutableSetOf<String>()
        transactions.forEach { tx ->
            val converted = if (tx.currency == defaultCurrency) tx.amount else runCatching {
                tx.amount * CurrencyRates.fetch(context, tx.transactionDate, tx.currency, defaultCurrency)
            }.getOrNull()?.takeIf { it.isFinite() }
            if (converted == null) unavailableTx += tx.transactionId else convertedTx[tx.transactionId] = converted
        }
        convertedHomeTransactions = convertedTx
        homeUnavailable = unavailableTx
        val balances = mutableMapOf<String, Double>()
        val unavailableAccounts = mutableSetOf<String>()
        accounts.forEach { account ->
            var balance = account.openingBalance
            transactions.filter { it.accountName == account.accountName || (it.transactionType == "transfer" && transferDestination(it.notes) == account.accountName) }.forEach { tx ->
                val sign = when {
                    tx.transactionType == "income" && tx.accountName == account.accountName -> 1.0
                    tx.transactionType == "expense" || tx.transactionType == "investment" || (tx.transactionType == "transfer" && tx.accountName == account.accountName) -> -1.0
                    tx.transactionType == "transfer" && transferDestination(tx.notes) == account.accountName -> 1.0
                    else -> 0.0
                }
                if (sign != 0.0) {
                    val amount = if (tx.currency == account.currency) tx.amount else runCatching {
                        tx.amount * CurrencyRates.fetch(context, tx.transactionDate, tx.currency, account.currency)
                    }.getOrNull()?.takeIf { it.isFinite() }
                    if (amount == null) unavailableAccounts += account.accountId else balance += amount * sign
                }
            }
            balances[account.accountId] = balance
        }
        convertedAccountBalances = balances
        accountBalanceUnavailable = unavailableAccounts
        val defaultBalances = mutableMapOf<String, Double>()
        val unavailableDefaultBalances = unavailableAccounts.toMutableSet()
        accounts.forEach { account ->
            if (account.accountId !in unavailableAccounts) {
                val balance = balances[account.accountId] ?: 0.0
                val converted = if (account.currency == defaultCurrency) balance else runCatching {
                    balance * CurrencyRates.fetch(context, LocalDate.now().toString(), account.currency, defaultCurrency)
                }.getOrNull()?.takeIf { it.isFinite() }
                if (converted == null) unavailableDefaultBalances += account.accountId
                else defaultBalances[account.accountId] = converted
            }
        }
        defaultCurrencyAccountBalances = defaultBalances
        defaultCurrencyBalanceUnavailable = unavailableDefaultBalances
    }
    val currentMonthExpenses = if (monthTransactions.any { it.transactionType == "expense" && it.transactionId in homeUnavailable }) null else monthTransactions.filter { it.transactionType == "expense" }.sumOf { convertedHomeTransactions[it.transactionId] ?: 0.0 }
    val currentMonthIncome = if (monthTransactions.any { it.transactionType == "income" && it.transactionId in homeUnavailable }) null else monthTransactions.filter { it.transactionType == "income" }.sumOf { convertedHomeTransactions[it.transactionId] ?: 0.0 }
    val currentMonthLabel = LocalDate.now().format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()))
    val selectedAccount = accounts.firstOrNull { it.accountId == selectedAccountId }
    val combinedBalance = if (accounts.any { it.accountId in defaultCurrencyBalanceUnavailable }) null else accounts.sumOf { defaultCurrencyAccountBalances[it.accountId] ?: 0.0 }
    val selectedBalance = selectedAccount?.let { account ->
        if (account.accountId in defaultCurrencyBalanceUnavailable) null else defaultCurrencyAccountBalances[account.accountId]
    } ?: combinedBalance
    fun displayAmount(value: Double?): String {
        if (value == null) return "Rate unavailable"
        val symbol = when (defaultCurrency.uppercase()) {
            "INR" -> "₹"; "USD" -> "$"; "EUR" -> "€"; "GBP" -> "£"
            "JPY", "CNY" -> "¥"; "KRW" -> "₩"; "RUB" -> "₽"; "TRY" -> "₺"
            "THB" -> "฿"; "VND" -> "₫"; "PHP" -> "₱"; "ILS" -> "₪"
            "NGN" -> "₦"; "BDT" -> "৳"; "UAH" -> "₴"; "PLN" -> "zł"
            "AED" -> "د.إ"; "SAR" -> "﷼"
            else -> runCatching { Currency.getInstance(defaultCurrency).getSymbol(Locale.US) }
                .getOrDefault(defaultCurrency).let { if (it == defaultCurrency) "$defaultCurrency " else it }
        }
        val number = NumberFormat.getNumberInstance(Locale.getDefault()).apply {
            maximumFractionDigits = if (defaultCurrency in setOf("JPY", "KRW", "IDR", "VND")) 0 else 2
            minimumFractionDigits = if (defaultCurrency in setOf("JPY", "KRW", "IDR", "VND")) 0 else 2
        }.format(value)
        return "$symbol$number"
    }
    val cardTitle = when (cardMode) {
        "combined" -> "COMBINED ACCOUNT BALANCE"
        "account" -> "${(selectedAccount?.accountName ?: "Selected account").uppercase()} BALANCE"
        "income_expenses" -> "INCOME & EXPENSES"
        else -> "THIS MONTH'S EXPENSES"
    }
    val cardValue = when (cardMode) {
        "combined" -> displayAmount(combinedBalance)
        "account" -> displayAmount(selectedBalance)
        "income_expenses" -> displayAmount(currentMonthIncome) + " / " + displayAmount(currentMonthExpenses)
        else -> displayAmount(currentMonthExpenses)
    }
    val cardSubtitle = when (cardMode) {
        "combined" -> "Across all your accounts"
        "account" -> selectedAccount?.accountName ?: "Choose an account in card settings"
        "income_expenses" -> "Income / Expenses · $currentMonthLabel"
        else -> currentMonthLabel
    }
    val homeMonthlyTrend = transactions
        .filter { it.transactionType == "income" || it.transactionType == "expense" }
        .groupBy { it.transactionDate.take(7) }
        .toSortedMap()
        .toList()
        .takeLast(6)
        .map { (month, entries) ->
            val monthIncome = entries.filter { it.transactionType == "income" }.sumOf { convertedHomeTransactions[it.transactionId] ?: 0.0 }
            val monthExpense = entries.filter { it.transactionType == "expense" }.sumOf { convertedHomeTransactions[it.transactionId] ?: 0.0 }
            Triple(runCatching { YearMonth.parse(month).format(DateTimeFormatter.ofPattern("MMM", Locale.getDefault())) }.getOrDefault(month), monthIncome, monthExpense)
        }
    val homeCategorySpend = monthTransactions.filter { it.transactionType == "expense" }
        .groupBy { it.category.ifBlank { "Uncategorised" } }
        .mapValues { (_, entries) -> entries.sumOf { convertedHomeTransactions[it.transactionId] ?: 0.0 } }
        .filterValues { it > 0.0 }
        .toList()
        .sortedByDescending { it.second }
        .take(5)
    val homeCategoryTotal = homeCategorySpend.sumOf { it.second }
    LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item {
                val hour = LocalTime.now().hour
                val greeting = when (hour) {
                    in 5..11 -> "Good morning"
                    in 12..16 -> "Good afternoon"
                    in 17..20 -> "Good evening"
                    else -> "Good night"
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                        MaterialTheme.colorScheme.primary,
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)
                                    )
                                ),
                                shape = CircleShape
                            )
                            .padding(2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surface, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_launcher_foreground),
                                contentDescription = "TrackPense",
                                modifier = Modifier.size(38.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(if (profileName.isBlank()) greeting else "$greeting, $profileName", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text("Here is your financial overview", style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                    IconButton(onClick = onSync, enabled = !syncing) {
                        if (syncing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Default.CloudSync, contentDescription = "Sync", tint = Green)
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)) {
                    Column(Modifier.fillMaxWidth().padding(22.dp), verticalArrangement = Arrangement.spacedBy(15.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(40.dp).background(Color.White.copy(alpha = .12f), RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
                                Icon(
                                    when (cardMode) {
                                        "combined", "account" -> Icons.Default.AccountBalanceWallet
                                        "income_expenses" -> Icons.Default.SwapVert
                                        else -> Icons.Default.ReceiptLong
                                    }, null, tint = Color.White
                                )
                            }
                            Spacer(Modifier.width(11.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(cardTitle, color = Color.White.copy(alpha = .76f), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                Text(cardSubtitle, color = Color.White.copy(alpha = .58f), style = MaterialTheme.typography.labelSmall)
                            }
                            IconButton(onClick = { showCardSettings = true }) {
                                Icon(Icons.Default.Tune, contentDescription = "Customise home card", tint = Color.White.copy(alpha = .9f))
                            }
                            IconButton(onClick = {
                                expenseVisible = !expenseVisible
                                preferences.edit().putBoolean("home_card_value_visible", expenseVisible).apply()
                            }) {
                                Icon(if (expenseVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = if (expenseVisible) "Hide amount" else "Show amount",
                                    tint = Color.White.copy(alpha = .88f))
                            }
                        }
                        Text(
                            if (!expenseVisible) "${displayAmount(0.0).takeWhile { !it.isDigit() }}••••••"
                            else if (cardMode == "income_expenses") "Income  ${displayAmount(currentMonthIncome)}\nExpenses  ${displayAmount(currentMonthExpenses)}"
                            else cardValue,
                            color = Color.White, style = if (cardMode == "income_expenses") MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Tune, null, tint = Color.White.copy(alpha = .65f), modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Tap the settings icon to customise this card", color = Color.White.copy(alpha = .72f), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(
                        "Expenses · This month",
                        if (expenseVisible) displayAmount(currentMonthExpenses) else "${displayAmount(0.0).takeWhile { !it.isDigit() }}••••••",
                        Icons.Default.ReceiptLong, Red, Modifier.weight(1f)
                    )
                    MetricCard(
                        "Transactions",
                        if (expenseVisible) transactions.size.toString() else "••••",
                        Icons.Default.ReceiptLong, Green, Modifier.weight(1f)
                    )
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Recent activity", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("Your latest transactions", color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = onAdd) { Text("Add new") }
                }
            }
            if (transactions.isEmpty()) {
                item { EmptyState("No transactions yet", "Tap the + button to record your first transaction.") }
            } else {
                items(transactions.take(5), key = { it.transactionId }) { transaction -> SwipeTransactionRow(transaction, onDelete = { recentDeleteTarget = transaction }, onEdit = { recentEditTarget = transaction }) }
            }
            if (syncMessage.isNotBlank()) item { Text(syncMessage, color = Muted, style = MaterialTheme.typography.bodySmall) }
        }
    if (showCardSettings) {
        AlertDialog(
            onDismissRequest = { showCardSettings = false },
            title = { Text("Customise home card") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("What would you like to display?", color = Muted, style = MaterialTheme.typography.bodySmall)
                    listOf(
                        "income_expenses" to "Total income and expenses",
                        "combined" to "Combined account balance",
                        "account" to "Balance of one account"
                    ).forEach { (value, label) ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = cardMode == value, onClick = { cardMode = value })
                            Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (cardMode == "account") {
                        Box {
                            OutlinedButton(onClick = { accountMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                                Text(selectedAccount?.accountName ?: "Choose account", modifier = Modifier.weight(1f))
                                Icon(Icons.Default.ArrowDropDown, null)
                            }
                            DropdownMenu(expanded = accountMenuExpanded, onDismissRequest = { accountMenuExpanded = false }) {
                                accounts.forEach { account ->
                                    DropdownMenuItem(text = { Text(account.accountName) }, colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.onSurface), onClick = {
                                        selectedAccountId = account.accountId
                                        accountMenuExpanded = false
                                    })
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    preferences.edit().putString("home_card_mode", cardMode)
                        .putString("home_card_account_id", selectedAccountId).apply()
                    showCardSettings = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showCardSettings = false }) { Text("Cancel") } }
        )
    }
    recentEditTarget?.let { transaction ->
        TransactionDialog(accounts = accounts, holdings = holdings, onDismiss = { recentEditTarget = null }, initial = transaction, onSave = { type, amount, category, account, target, note, date, currency, investmentId, holdingName, time ->
            onUpdateTransaction(transaction.copy(
                transactionDate = date, transactionTime = LocalTime.parse(time).format(DateTimeFormatter.ofPattern("HH:mm:ss")), transactionType = type, amount = amount, currency = currency, category = category,
                merchantOrPayee = if (type == "investment") holdingName else category, investmentId = investmentId,
                accountId = accounts.firstOrNull { it.accountName == account }?.accountId ?: transaction.accountId,
                accountName = account,
                notes = if (type == "transfer") transferNotes(target, note) else note
            ))
            recentEditTarget = null
        })
    }
    recentDeleteTarget?.let { transaction ->
        AlertDialog(
            onDismissRequest = { recentDeleteTarget = null },
            title = { Text("Delete transaction?") },
            text = { Text("This permanently removes the transaction from your records. This cannot be undone.") },
            confirmButton = { TextButton(onClick = { onDeleteTransaction(transaction); recentDeleteTarget = null }) { Text("Delete", color = Red) } },
            dismissButton = { TextButton(onClick = { recentDeleteTarget = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun AdaptiveCardText(
    text: String,
    modifier: Modifier = Modifier,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = MaterialTheme.colorScheme.onSurface,
    fontWeight: FontWeight? = null,
    minFontSize: androidx.compose.ui.unit.TextUnit = 10.sp
) {
    BoxWithConstraints(modifier = modifier) {
        val baseSize = style.fontSize.takeIf { it.isSp }?.value ?: 16f
        val estimatedSize = if (text.isBlank()) baseSize else maxWidth.value / (text.length * 0.56f)
        val fittedSize = estimatedSize.coerceIn(minFontSize.value, baseSize).sp
        Text(
            text = text,
            style = style.copy(fontSize = fittedSize),
            color = color,
            fontWeight = fontWeight,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun MetricCard(title: String, value: String, icon: ImageVector, tint: Color, modifier: Modifier = Modifier) {
    Card(
        modifier,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = cardSurfaceColor()),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = .22f))
    ) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Box(
                    Modifier.size(38.dp).background(tint.copy(alpha = .13f), RoundedCornerShape(13.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
                }
                AdaptiveCardText(title, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Medium)
            }
            AdaptiveCardText(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun ActivityScreen(modifier: Modifier, transactions: List<TransactionEntity>, accounts: List<AccountEntity>, holdings: List<InvestmentEntity>, initialAccount: String? = null, onDelete: (TransactionEntity) -> Unit, onUpdate: (TransactionEntity) -> Unit) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("All") }
    var accountFilter by remember(initialAccount) { mutableStateOf(initialAccount ?: "All") }
    var categoryFilter by remember { mutableStateOf("All") }
    var period by remember { mutableStateOf("All time") }
    var minAmount by remember { mutableStateOf("") }
    var maxAmount by remember { mutableStateOf("") }
    var showFilters by remember { mutableStateOf(false) }
    var draftFilter by remember { mutableStateOf("All") }
    var draftAccountFilter by remember { mutableStateOf("All") }
    var draftCategoryFilter by remember { mutableStateOf("All") }
    var draftPeriod by remember { mutableStateOf("All time") }
    var draftMinAmount by remember { mutableStateOf("") }
    var draftMaxAmount by remember { mutableStateOf("") }
    var accountMenu by remember { mutableStateOf(false) }
    var categoryMenu by remember { mutableStateOf(false) }
    var periodMenu by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<TransactionEntity?>(null) }
    var editingTarget by remember { mutableStateOf<TransactionEntity?>(null) }
    val today = LocalDate.now()
    val categories = transactions.map { it.category }.filter { it.isNotBlank() }.distinct().sorted()
    val filtered = transactions.filter { t ->
        val date = runCatching { LocalDate.parse(t.transactionDate) }.getOrNull()
        val matchesPeriod = when (period) {
            "This month" -> date != null && YearMonth.from(date) == YearMonth.from(today)
            "Last month" -> date != null && YearMonth.from(date) == YearMonth.from(today).minusMonths(1)
            "This year" -> date?.year == today.year
            else -> true
        }
        val matchesAccount = accountFilter == "All" || t.accountName == accountFilter ||
            (t.transactionType == "transfer" && transferDestination(t.notes) == accountFilter)
        (filter == "All" || t.transactionType.equals(filter, true)) &&
            matchesAccount && (categoryFilter == "All" || t.category == categoryFilter) && matchesPeriod &&
            (minAmount.toDoubleOrNull()?.let { t.amount >= it } ?: true) &&
            (maxAmount.toDoubleOrNull()?.let { t.amount <= it } ?: true) &&
            (t.category.contains(query, true) || t.notes.contains(query, true) ||
                t.accountName.contains(query, true) || t.merchantOrPayee.contains(query, true) ||
                t.transactionType.contains(query, true) || t.amount.toString().contains(query, true))
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
            .padding(top = 18.dp)
    ) {
        PageHeader("Transactions", "Your complete money timeline")
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search transactions") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                Box {
                    IconButton(onClick = {
                        draftFilter = filter; draftAccountFilter = accountFilter
                        draftCategoryFilter = categoryFilter; draftPeriod = period
                        draftMinAmount = minAmount; draftMaxAmount = maxAmount
                        showFilters = true
                    }) { Icon(Icons.Default.FilterList, contentDescription = "Open filters", tint = Green) }

                }
            },
            shape = RoundedCornerShape(15.dp),
            singleLine = true
        )
        Spacer(Modifier.height(12.dp))
        Spacer(Modifier.height(8.dp))
        Text(filtered.size.toString() + " transactions", color = Muted, style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(8.dp))

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                EmptyState(
                    "No matching transactions",
                    "Try another search or add a transaction."
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(9.dp),
                contentPadding = PaddingValues(top = 2.dp, bottom = 16.dp)
            ) {
                items(filtered, key = { it.transactionId }) { transaction ->
                    SwipeTransactionRow(transaction, onDelete = { deleteTarget = transaction }, onEdit = { editingTarget = transaction })
                }
            }
        }
    }
    if (showFilters) {
        AlertDialog(
            onDismissRequest = { showFilters = false },
            title = { Text("Filter transactions") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Type", color = Muted, style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        items(listOf("All", "expense", "income", "investment", "transfer")) { value ->
                            FilterChip(selected = draftFilter.equals(value, true), onClick = { draftFilter = value },
                                label = { Text(value.replaceFirstChar { it.uppercase() }) })
                        }
                    }
                    Box {
                        OutlinedButton(onClick = { accountMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Account: $draftAccountFilter", modifier = Modifier.weight(1f), maxLines = 1)
                            Icon(Icons.Default.ArrowDropDown, null)
                        }
                        DropdownMenu(expanded = accountMenu, onDismissRequest = { accountMenu = false }) {
                            (listOf("All") + accounts.map { it.accountName }.distinct()).forEach { value ->
                                DropdownMenuItem(text = { Text(value) }, colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.onSurface), onClick = { draftAccountFilter = value; accountMenu = false })
                            }
                        }
                    }
                    Box {
                        OutlinedButton(onClick = { categoryMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Category: $draftCategoryFilter", modifier = Modifier.weight(1f), maxLines = 1)
                            Icon(Icons.Default.ArrowDropDown, null)
                        }
                        DropdownMenu(expanded = categoryMenu, onDismissRequest = { categoryMenu = false }) {
                            (listOf("All") + categories).forEach { value ->
                                DropdownMenuItem(text = { Text(value) }, colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.onSurface), onClick = { draftCategoryFilter = value; categoryMenu = false })
                            }
                        }
                    }
                    Box {
                        OutlinedButton(onClick = { periodMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Period: $draftPeriod", modifier = Modifier.weight(1f))
                            Icon(Icons.Default.ArrowDropDown, null)
                        }
                        DropdownMenu(expanded = periodMenu, onDismissRequest = { periodMenu = false }) {
                            listOf("All time", "This month", "Last month", "This year").forEach { value ->
                                DropdownMenuItem(text = { Text(value) }, colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.onSurface), onClick = { draftPeriod = value; periodMenu = false })
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(draftMinAmount, { draftMinAmount = it }, label = { Text("Min ₹") },
                            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f))
                        OutlinedTextField(draftMaxAmount, { draftMaxAmount = it }, label = { Text("Max ₹") },
                            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f))
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    filter = draftFilter; accountFilter = draftAccountFilter; categoryFilter = draftCategoryFilter
                    period = draftPeriod; minAmount = draftMinAmount; maxAmount = draftMaxAmount
                    showFilters = false
                }) { Text("Apply filter") }
            },
            dismissButton = {
                TextButton(onClick = {
                    filter = "All"; accountFilter = "All"; categoryFilter = "All"
                    period = "All time"; minAmount = ""; maxAmount = ""
                    draftFilter = "All"; draftAccountFilter = "All"; draftCategoryFilter = "All"
                    draftPeriod = "All time"; draftMinAmount = ""; draftMaxAmount = ""
                    accountMenu = false; categoryMenu = false; periodMenu = false
                    showFilters = false
                }) { Text("Clear filter") }
            }
        )
    }

    editingTarget?.let { transaction ->
        TransactionDialog(accounts = accounts, holdings = holdings, onDismiss = { editingTarget = null }, initial = transaction, onSave = { type, amount, category, account, target, note, date, currency, investmentId, holdingName, time ->
            onUpdate(transaction.copy(transactionDate = date, transactionTime = LocalTime.parse(time).format(DateTimeFormatter.ofPattern("HH:mm:ss")), transactionType = type, amount = amount, currency = currency, category = category, merchantOrPayee = if (type == "investment") holdingName else category, investmentId = investmentId, accountId = accounts.firstOrNull { it.accountName == account }?.accountId ?: transaction.accountId, accountName = account, notes = if (type == "transfer") transferNotes(target, note) else note))
            editingTarget = null
        })
    }
    deleteTarget?.let { transaction ->
        AlertDialog(onDismissRequest = { deleteTarget = null }, title = { Text("Delete transaction?") },
            text = { Text("This permanently removes the transaction from your records. This cannot be undone.") },
            confirmButton = { TextButton(onClick = { onDelete(transaction); deleteTarget = null }) { Text("Delete", color = Red) } },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } })
    }
}

@Composable
private fun SwipeTransactionRow(transaction: TransactionEntity, onDelete: () -> Unit, onEdit: () -> Unit) {
    var dragOffset by remember(transaction.transactionId) { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val threshold = with(density) { 82.dp.toPx() }
    Box(
        Modifier.fillMaxWidth()
            .background(if (dragOffset < 0f) Red.copy(alpha = .13f) else Green.copy(alpha = .13f), RoundedCornerShape(17.dp))
            .pointerInput(transaction.transactionId) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, amount ->
                        change.consume()
                        dragOffset = (dragOffset + amount).coerceIn(-threshold * 1.5f, threshold * 1.5f)
                    },
                    onDragEnd = {
                        when {
                            dragOffset <= -threshold -> onDelete()
                            dragOffset >= threshold -> onEdit()
                        }
                        dragOffset = 0f
                    }
                )
            }
    ) {
        Row(
            Modifier.align(if (dragOffset < 0f) Alignment.CenterEnd else Alignment.CenterStart).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (dragOffset >= 0f) {
                Icon(Icons.Default.Edit, null, tint = Green)
                Spacer(Modifier.width(6.dp))
                Text("Update", color = Green, fontWeight = FontWeight.SemiBold)
            } else {
                Text("Delete", color = Red, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Default.DeleteOutline, null, tint = Red)
            }
        }
        Box(Modifier.offset { IntOffset(dragOffset.toInt(), 0) }) {
            TransactionRow(transaction)
        }
    }
}

@Composable
private fun TransactionRow(t: TransactionEntity) {
    val context = LocalContext.current
    val defaultCurrency = remember { context.getSharedPreferences("trackpense", android.content.Context.MODE_PRIVATE).getString("default_currency", "INR") ?: "INR" }
    var convertedAmount by remember(t.transactionId, defaultCurrency) { mutableStateOf<Double?>(null) }
    LaunchedEffect(t.transactionId, t.currency, t.transactionDate, defaultCurrency) {
        convertedAmount = if (t.currency == defaultCurrency) t.amount else runCatching {
            t.amount * CurrencyRates.fetch(context, t.transactionDate, t.currency, defaultCurrency)
        }.getOrNull()
    }
    val expense = t.transactionType == "expense"
    val sign = when (t.transactionType) { "income" -> "+"; "expense" -> "−"; else -> "" }
    val tint = transactionTypeColor(t.transactionType)
    val icon = when (t.transactionType) {
        "income", "expense", "investment" -> categoryIcon(t.category)
        else -> Icons.Default.SwapHoriz
    }
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(19.dp), colors = CardDefaults.cardColors(containerColor = cardSurfaceColor()), elevation = CardDefaults.cardElevation(2.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = .22f))) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).background(tint.copy(alpha = .12f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = tint)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(t.category, fontWeight = FontWeight.SemiBold)
                Text("${t.transactionDate} · ${t.transactionTime.take(5)} · ${t.accountName}", color = Muted, style = MaterialTheme.typography.bodySmall)
                if (t.notes.isNotBlank()) Text(t.notes, color = Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
            Column(horizontalAlignment = Alignment.End) {
                if (t.currency == defaultCurrency) {
                    Text(sign + moneyFormat(t.currency).format(t.amount), color = tint, fontWeight = FontWeight.Bold)
                } else {
                    Text(convertedAmount?.let { sign + moneyFormat(defaultCurrency).format(it) } ?: "Conversion unavailable", color = tint, fontWeight = FontWeight.Bold)
                    Text(moneyFormat(t.currency).format(t.amount), color = Muted, style = MaterialTheme.typography.labelSmall)
                }
                Text(t.transactionType.replaceFirstChar { c -> c.uppercase() }, color = Muted, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun AccountsScreen(modifier: Modifier, accounts: List<AccountEntity>, transactions: List<TransactionEntity>, onAccountClick: (AccountEntity) -> Unit, onAdd: () -> Unit, onDelete: (AccountEntity) -> Unit) {
    val money = moneyFormat()
    var deleteTarget by remember { mutableStateOf<AccountEntity?>(null) }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            PageHeader("Accounts", "Keep track of all your bank balances") {
                FilledTonalIconButton(onClick = onAdd) { Icon(Icons.Default.Add, contentDescription = "Add account") }
            }
        }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Text("TOTAL ACCOUNT BALANCE", color = Color.White.copy(alpha = .7f), style = MaterialTheme.typography.labelSmall)
                    val total = accounts.sumOf { account ->
                        account.openingBalance + transactions.sumOf { transaction ->
                            when {
                                transaction.accountName == account.accountName -> when (transaction.transactionType) {
                                    "income" -> transaction.amount
                                    "expense", "investment" -> -transaction.amount
                                    "transfer" -> -transaction.amount
                                    else -> 0.0
                                }
                                transaction.transactionType == "transfer" && transferDestination(transaction.notes) == account.accountName -> transaction.amount
                                else -> 0.0
                            }
                        }
                    }
                    Text(money.format(total), color = Color.White, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (accounts.isEmpty()) item { EmptyState("No accounts added", "Add your bank or cash accounts to see balances.") }
        items(accounts, key = { it.accountId }) { account ->
            val movement = transactions.sumOf { transaction ->
                when {
                    transaction.accountName == account.accountName -> when (transaction.transactionType) {
                        "income" -> transaction.amount
                        "expense", "investment" -> -transaction.amount
                        "transfer" -> -transaction.amount
                        else -> 0.0
                    }
                    transaction.transactionType == "transfer" && transferDestination(transaction.notes) == account.accountName -> transaction.amount
                    else -> 0.0
                }
            }
            Card(shape = RoundedCornerShape(19.dp), colors = CardDefaults.cardColors(containerColor = cardSurfaceColor()), elevation = CardDefaults.cardElevation(2.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = .22f))) {
                Row(Modifier.fillMaxWidth().clickable { onAccountClick(account) }.padding(17.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).background(Sage, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.AccountBalance, null, tint = Green)
                    }
                    Spacer(Modifier.width(13.dp))
                    Column(Modifier.weight(1f)) {
                        Text(account.accountName, fontWeight = FontWeight.SemiBold)
                        Text(account.institution.ifBlank { account.accountType.replaceFirstChar { c -> c.uppercase() } }, color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(money.format(account.openingBalance + movement), fontWeight = FontWeight.Bold)
                        TextButton(onClick = { deleteTarget = account }) { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = Red, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Delete", color = Red) }
                    }
                }
            }
        }
        item { Text("Deleting an account also removes its linked transactions and transfers.", color = Muted, style = MaterialTheme.typography.bodySmall) }
    }
    deleteTarget?.let { account ->
        AlertDialog(onDismissRequest = { deleteTarget = null }, title = { Text("Delete account?") },
            text = { Text("Permanently delete this account and its linked transactions and transfers? This cannot be undone.") },
            confirmButton = { TextButton(onClick = { onDelete(account); deleteTarget = null }) { Text("Delete", color = Red) } },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } })
    }
}

@Composable
private fun InvestmentsScreen(modifier: Modifier, holdings: List<InvestmentEntity>, valuations: List<InvestmentValuationEntity>, transactions: List<TransactionEntity>, onAdd: () -> Unit, onDelete: (InvestmentEntity) -> Unit, onUpdate: (InvestmentEntity, Double, String) -> Unit) {
    var selected by remember { mutableStateOf<InvestmentEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<InvestmentEntity?>(null) }
    val context = LocalContext.current
    val defaultCurrency = activeDefaultCurrency
    var displayed by remember { mutableStateOf<List<InvestmentEntity>>(emptyList()) }
    var convertedInvested by remember { mutableStateOf<Map<String, Double>>(emptyMap()) }
    var convertedCurrent by remember { mutableStateOf<Map<String, Double>>(emptyMap()) }
    var unavailable by remember { mutableStateOf<Set<String>>(emptySet()) }

    LaunchedEffect(holdings, valuations, transactions, defaultCurrency) {
        val rows = mutableListOf<InvestmentEntity>()
        val investedDefault = mutableMapOf<String, Double>()
        val currentDefault = mutableMapOf<String, Double>()
        val unavailableIds = mutableSetOf<String>()
        val today = LocalDate.now().toString()
        holdings.forEach { holding ->
            // Match contributions by their explicit holding ID only. Category/name
            // fallbacks can attach an initial purchase transaction and double-count it.
            val entries = transactions.filter { t ->
                InvestmentContributionMath.isLinkedContribution(
                    holding.investmentId, t.investmentId, t.transactionType
                )
            }
            val convertedEntries = mutableMapOf<String, Double>()
            entries.forEach { entry ->
                val amount = if (entry.currency == holding.currency) entry.amount else runCatching {
                    entry.amount * CurrencyRates.fetch(context, entry.transactionDate, entry.currency, holding.currency)
                }.getOrNull()?.takeIf { it.isFinite() }
                if (amount == null) unavailableIds += holding.investmentId
                else convertedEntries[entry.transactionId] = amount
            }
            val valuation = valuations.filter { it.investmentId == holding.investmentId }
                .maxWithOrNull(compareBy<InvestmentValuationEntity> { it.asOnDate }.thenBy { it.createdAt })
            val valuationCurrency = valuation?.let {
                if (it.currency == "INR" && holding.currency != "INR") holding.currency else it.currency
            } ?: holding.currency
            val valuationAmount = valuation?.let { item ->
                if (valuationCurrency == holding.currency) item.value else runCatching {
                    item.value * CurrencyRates.fetch(context, item.asOnDate, valuationCurrency, holding.currency)
                }.getOrNull()?.takeIf { it.isFinite() }
            }
            val totalInvested = holding.initialInvestedAmount + entries.sumOf { convertedEntries[it.transactionId] ?: 0.0 }
            val addedSinceValuation = entries.filter { entry ->
                valuation != null && (entry.transactionDate > valuation.asOnDate ||
                    (entry.transactionDate == valuation.asOnDate && entry.createdAt > valuation.createdAt))
            }.sumOf { convertedEntries[it.transactionId] ?: 0.0 }
            val currentValue = when {
                valuation != null && valuationAmount != null -> valuationAmount + addedSinceValuation
                valuation != null -> null
                holding.currentValue > 0.0 -> holding.currentValue + entries.sumOf { convertedEntries[it.transactionId] ?: 0.0 }
                else -> totalInvested
            }
            if (entries.any { it.transactionId !in convertedEntries }) unavailableIds += holding.investmentId
            if (currentValue == null) unavailableIds += holding.investmentId
            rows += holding.copy(initialInvestedAmount = totalInvested, currentValue = currentValue ?: holding.currentValue)
            val investedInDefault = if (holding.currency == defaultCurrency) totalInvested else runCatching {
                totalInvested * CurrencyRates.fetch(context, today, holding.currency, defaultCurrency)
            }.getOrNull()?.takeIf { it.isFinite() }
            val currentInDefault = currentValue?.let { value ->
                if (holding.currency == defaultCurrency) value else runCatching {
                    value * CurrencyRates.fetch(context, today, holding.currency, defaultCurrency)
                }.getOrNull()?.takeIf { it.isFinite() }
            }
            if (investedInDefault == null || currentInDefault == null) unavailableIds += holding.investmentId
            else {
                investedDefault[holding.investmentId] = investedInDefault
                currentDefault[holding.investmentId] = currentInDefault
            }
        }
        displayed = rows
        convertedInvested = investedDefault
        convertedCurrent = currentDefault
        unavailable = unavailableIds
    }

    val totalsAvailable = displayed.none { it.investmentId in unavailable }
    val totalInvestedDefault = if (totalsAvailable) displayed.sumOf { convertedInvested[it.investmentId] ?: 0.0 } else null
    val totalCurrentDefault = if (totalsAvailable) displayed.sumOf { convertedCurrent[it.investmentId] ?: 0.0 } else null
    val totalProfitLoss = if (totalInvestedDefault != null && totalCurrentDefault != null) totalCurrentDefault - totalInvestedDefault else null
    fun reportingAmount(value: Double?): String = value?.let { formatCurrencyAmount(it, defaultCurrency) } ?: "Rate unavailable"

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { PageHeader("Investments", "Portfolio totals converted to $defaultCurrency") { FilledTonalIconButton(onClick = onAdd) { Icon(Icons.Default.Add, contentDescription = "Add investment") } } }
        item { MetricCard("Current portfolio value", reportingAmount(totalCurrentDefault), Icons.Default.TrendingUp, Green, Modifier.fillMaxWidth()) }
        item { MetricCard("Total invested", reportingAmount(totalInvestedDefault), Icons.Default.AccountBalance, Gold, Modifier.fillMaxWidth()) }
        item { MetricCard("Profit / loss", reportingAmount(totalProfitLoss), Icons.Default.ShowChart, if ((totalProfitLoss ?: 0.0) >= 0.0) Green else Red, Modifier.fillMaxWidth()) }
        if (holdings.isEmpty()) item { EmptyState("No investments yet", "Add each holding and enter the amount already invested before starting TrackPense.") }
        items(displayed, key = { it.investmentId }) { holding ->
            val rateMissing = holding.investmentId in unavailable
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(19.dp), colors = CardDefaults.cardColors(containerColor = cardSurfaceColor()), elevation = CardDefaults.cardElevation(2.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = .22f))) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(40.dp).background(Sage, RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) { Icon(categoryIcon(holding.category), null, tint = Green) }
                        Spacer(Modifier.width(10.dp))
                        Column { Text(holding.name, fontWeight = FontWeight.SemiBold); Text(holding.category, color = Muted, style = MaterialTheme.typography.bodySmall) }
                    }
                    Text("Invested: " + formatCurrencyAmount(holding.initialInvestedAmount, holding.currency))
                    Text("Current: " + formatCurrencyAmount(holding.currentValue, holding.currency))
                    if (holding.currency != defaultCurrency) {
                        Text("Converted invested: " + if (rateMissing) "Rate unavailable" else reportingAmount(convertedInvested[holding.investmentId]))
                        Text("Converted current: " + if (rateMissing) "Rate unavailable" else reportingAmount(convertedCurrent[holding.investmentId]))
                    }
                    Text("As on: " + (valuations.filter { it.investmentId == holding.investmentId }.maxByOrNull { it.asOnDate }?.asOnDate ?: holding.updatedAt.take(10)), color = Muted, style = MaterialTheme.typography.bodySmall)
                    val profit = convertedCurrent[holding.investmentId]?.minus(convertedInvested[holding.investmentId] ?: 0.0)
                    Text("P/L in $defaultCurrency: " + reportingAmount(if (rateMissing) null else profit), color = if ((profit ?: 0.0) >= 0.0) Green else Red)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { selected = holding }) { Text("Update current value") }
                        IconButton(onClick = { deleteTarget = holding }) { Icon(Icons.Default.DeleteOutline, contentDescription = "Delete investment", tint = Red) }
                    }
                }
            }
        }
    }

    selected?.let { item -> UpdateHoldingValueDialog(item, { selected = null }) { value, date -> onUpdate(item, value, date); selected = null } }
    deleteTarget?.let { holding ->
        AlertDialog(onDismissRequest = { deleteTarget = null }, title = { Text("Delete investment?") },
            text = { Text("Permanently remove this investment, its valuation history, and all linked contribution transactions?") },
            confirmButton = { TextButton(onClick = { onDelete(holding); deleteTarget = null }) { Text("Delete", color = Red) } },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } })
    }
}

private fun formatCurrencyAmount(amount: Double, currencyCode: String): String {
    val currency = runCatching { Currency.getInstance(currencyCode) }.getOrNull()
    val formatted = runCatching { NumberFormat.getCurrencyInstance().apply { if (currency != null) this.currency = currency }.format(amount) }.getOrDefault("$currencyCode ${"%.2f".format(amount)}")
    return formatted
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CurrencyField(currency: String, onCurrencyChange: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(value = currency, onValueChange = {}, readOnly = true, label = { Text("Currency") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier.menuAnchor().fillMaxWidth())
        ExposedDropdownMenu(
                            modifier = Modifier.exposedDropdownSize(matchTextFieldWidth = true).heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                            expanded = expanded,
                            onDismissRequest = { expanded = false },
                            shape = RoundedCornerShape(18.dp),
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 5.dp,
                            shadowElevation = 8.dp
                        ) {
            CurrencyRates.supported.forEach { code ->
                DropdownMenuItem(text = { Text("${code.code} - ${code.name}") }, onClick = { onCurrencyChange(code.code); expanded = false })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddInvestmentDialog(onDismiss: () -> Unit, onSave: (String, String, String, Double, Double, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Mutual Fund") }
    var purchaseDate by remember { mutableStateOf(LocalDate.now().toString()) }
    var initial by remember { mutableStateOf("0") }
    var current by remember { mutableStateOf("0") }
    var currency by remember { mutableStateOf("INR") }
    var expanded by remember { mutableStateOf(false) }
    val investmentTypes = listOf("Mutual Fund", "Stocks", "ETF", "Fixed Deposit", "PPF", "EPF", "NPS", "Bonds", "Gold", "Crypto", "Other")
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Add investment") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Investment / fund name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                OutlinedTextField(category, {}, readOnly = true, label = { Text("Investment type") }, leadingIcon = { Icon(categoryIcon(category), null) }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) }, modifier = Modifier.menuAnchor().fillMaxWidth())
                ExposedDropdownMenu(
                            modifier = Modifier.exposedDropdownSize(matchTextFieldWidth = true).heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                            expanded = expanded,
                            onDismissRequest = { expanded = false },
                            shape = RoundedCornerShape(18.dp),
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 5.dp,
                            shadowElevation = 8.dp
                        ) { investmentTypes.forEach { item -> DropdownMenuItem(text = { Row(verticalAlignment = Alignment.CenterVertically) { Icon(categoryIcon(item), null, tint = Green); Spacer(Modifier.width(10.dp)); Text(item) } }, colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.onSurface), onClick = { category = item; expanded = false }) } }
            }
            OutlinedTextField(purchaseDate, { purchaseDate = it }, label = { Text("Investment date (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            CurrencyField(currency, { currency = it })
            OutlinedTextField(initial, { initial = it }, label = { Text("Already invested ($currency)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(current, { current = it }, label = { Text("Current value ($currency)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
        }
    }, confirmButton = { Button(onClick = { val a = initial.toDoubleOrNull(); val b = current.toDoubleOrNull(); if (name.isNotBlank() && category.isNotBlank() && a != null && b != null && a >= 0 && b >= 0 && runCatching { LocalDate.parse(purchaseDate) }.isSuccess) onSave(name.trim(), category.trim(), purchaseDate, a, b, currency) }) { Text("Save") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
@Composable
private fun UpdateHoldingValueDialog(holding: InvestmentEntity, onDismiss: () -> Unit, onSave: (Double, String) -> Unit) {
    var value by remember(holding.investmentId) { mutableStateOf(holding.currentValue.toString()) }
    var date by remember(holding.investmentId) { mutableStateOf(LocalDate.now().toString()) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Update current value · ${holding.currency}") }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { OutlinedTextField(value, { value = it }, label = { Text(holding.name + " current value (${holding.currency})") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true); OutlinedTextField(date, { date = it }, label = { Text("As on date (YYYY-MM-DD)") }, singleLine = true) } }, confirmButton = { Button(onClick = { val amount = value.toDoubleOrNull(); if (amount != null && amount >= 0 && runCatching { LocalDate.parse(date) }.isSuccess) onSave(amount, date) }) { Text("Save") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
@Composable
private fun DebtsScreen(modifier: Modifier, debts: List<DebtEntity>, valuations: List<DebtValuationEntity>, onAdd: () -> Unit, onDelete: (DebtEntity) -> Unit, onUpdate: (DebtEntity, Double, String) -> Unit, onRepay: (DebtEntity, Double) -> Unit) {
    var selected by remember { mutableStateOf<DebtEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<DebtEntity?>(null) }
    var updateTarget by remember { mutableStateOf<DebtEntity?>(null) }
    val owe = debts.filter { it.direction == "I owe" }.sumOf { it.outstandingAmount }
    val owed = debts.filter { it.direction == "Owed to me" }.sumOf { it.outstandingAmount }
    val money = moneyFormat()
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
        item { PageHeader("Debts", "Track money you owe and money owed to you") { FilledTonalIconButton(onClick = onAdd) { Icon(Icons.Default.Add, contentDescription = "Add debt") } } }
        item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { MetricCard("You owe", money.format(owe), Icons.Default.ArrowUpward, Red, Modifier.weight(1f)); MetricCard("Owed to you", money.format(owed), Icons.Default.ArrowDownward, Green, Modifier.weight(1f)) } }
        item { MetricCard("Net position", money.format(owed - owe), Icons.Default.AccountBalance, if (owed >= owe) Green else Red, Modifier.fillMaxWidth()) }
        if (debts.isEmpty()) item { EmptyState("No debts recorded", "Add a loan, borrowed amount, money lent to someone, or an amount due to you.") }
        items(debts, key = { it.debtId }) { debt ->
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(19.dp), colors = CardDefaults.cardColors(containerColor = cardSurfaceColor()), elevation = CardDefaults.cardElevation(2.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = .22f))) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(42.dp).background(Sage, CircleShape), contentAlignment = Alignment.Center) { Icon(categoryIcon(debt.debtType), null, tint = Green) }
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Text(debt.title, fontWeight = FontWeight.SemiBold)
                            Text(debt.debtType + " · " + debt.direction + if (debt.personOrInstitution.isNotBlank()) " · " + debt.personOrInstitution else "", color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(money.format(debt.outstandingAmount), fontWeight = FontWeight.Bold)
                    }
                    Text("Original: " + money.format(debt.originalAmount) + if (debt.dueDate.isNotBlank()) " · Due " + debt.dueDate else "", color = Muted, style = MaterialTheme.typography.bodySmall)
                    Text("As on: " + (valuations.filter { it.debtId == debt.debtId }.maxByOrNull { it.asOnDate }?.asOnDate ?: debt.updatedAt.take(10)), color = Muted, style = MaterialTheme.typography.bodySmall)
                    if (debt.interestRate > 0) Text("Interest: " + debt.interestRate + "%", color = Muted, style = MaterialTheme.typography.bodySmall)
                    if (debt.notes.isNotBlank()) Text(debt.notes, color = Muted, style = MaterialTheme.typography.bodySmall)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { selected = debt }) { Text(if (debt.direction == "I owe") "Record repayment" else "Record received") }
                        TextButton(onClick = { updateTarget = debt }) { Text("Update balance") }
                        IconButton(onClick = { deleteTarget = debt }) { Icon(Icons.Default.DeleteOutline, contentDescription = "Delete debt", tint = Red) }
                    }
                }
            }
        }
    }
    updateTarget?.let { debt -> DebtBalanceDialog(debt, onDismiss = { updateTarget = null }) { amount, date -> onUpdate(debt, amount, date); updateTarget = null } }
    selected?.let { debt -> DebtPaymentDialog(debt, onDismiss = { selected = null }) { amount -> onRepay(debt, amount); selected = null } }
    deleteTarget?.let { debt ->
        AlertDialog(onDismissRequest = { deleteTarget = null }, title = { Text("Delete debt?") },
            text = { Text("Remove this debt? Any repayment transactions already recorded will remain in transaction history.") },
            confirmButton = { TextButton(onClick = { onDelete(debt); deleteTarget = null }) { Text("Delete", color = Red) } },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddDebtDialog(onDismiss: () -> Unit, onSave: (String, String, String, String, Double, String, String, Double, String, String) -> Unit) {
    var title by remember { mutableStateOf("") }; var direction by remember { mutableStateOf("I owe") }; var debtType by remember { mutableStateOf("Home Loan") }; var person by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }; var start by remember { mutableStateOf(LocalDate.now().toString()) }; var due by remember { mutableStateOf("") }
    var rate by remember { mutableStateOf("0") }; var notes by remember { mutableStateOf("") }; var currency by remember { mutableStateOf("INR") }; var typeExpanded by remember { mutableStateOf(false) }
    val debtTypes = listOf("Home Loan", "Auto Loan", "Vehicle Loan", "Personal Loan", "Education Loan", "Business Loan", "Loan Against Property", "Credit Card", "Money Lent", "Money Borrowed", "Other")
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Add debt") }, text = {
        Column(Modifier.heightIn(max = 540.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { listOf("I owe", "Owed to me").forEach { value -> FilterChip(selected = direction == value, onClick = { direction = value }, label = { Text(value) }) } }
            ExposedDropdownMenuBox(expanded = typeExpanded, onExpandedChange = { typeExpanded = it }) {
                OutlinedTextField(debtType, {}, readOnly = true, label = { Text("Debt type") }, leadingIcon = { Icon(categoryIcon(debtType), null) }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(typeExpanded) }, modifier = Modifier.menuAnchor().fillMaxWidth())
                ExposedDropdownMenu(
                            modifier = Modifier.exposedDropdownSize(matchTextFieldWidth = true).heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                            expanded = typeExpanded,
                            onDismissRequest = { typeExpanded = false },
                            shape = RoundedCornerShape(18.dp),
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 5.dp,
                            shadowElevation = 8.dp
                        ) {
                    debtTypes.forEach { item -> DropdownMenuItem(text = { Row(verticalAlignment = Alignment.CenterVertically) { Icon(categoryIcon(item), null, tint = Green); Spacer(Modifier.width(10.dp)); Text(item) } }, colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.onSurface), onClick = { debtType = item; typeExpanded = false }) }
                }
            }
            OutlinedTextField(title, { title = it }, label = { Text("Loan / debt name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(person, { person = it }, label = { Text("Person / bank / institution") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            CurrencyField(currency, { currency = it })
            OutlinedTextField(amount, { amount = it }, label = { Text("Original amount ($currency)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(start, { start = it }, label = { Text("Start date (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(due, { due = it }, label = { Text("Due date (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(rate, { rate = it }, label = { Text("Annual interest rate %") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(notes, { notes = it }, label = { Text("Notes (optional)") }, modifier = Modifier.fillMaxWidth())
        }
    }, confirmButton = { Button(onClick = { val value = amount.toDoubleOrNull(); val interest = rate.toDoubleOrNull(); if (title.isNotBlank() && value != null && value > 0 && interest != null && interest >= 0 && runCatching { LocalDate.parse(start) }.isSuccess && (due.isBlank() || runCatching { LocalDate.parse(due) }.isSuccess)) onSave(title.trim(), direction, debtType, person.trim(), value, start, due, interest, notes.trim(), currency) }) { Text("Save debt") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
@Composable
private fun DebtBalanceDialog(debt: DebtEntity, onDismiss: () -> Unit, onSave: (Double, String) -> Unit) {
    var amount by remember(debt.debtId) { mutableStateOf(debt.outstandingAmount.toString()) }
    var date by remember(debt.debtId) { mutableStateOf(LocalDate.now().toString()) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Update outstanding balance") }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { OutlinedTextField(amount, { amount = it }, label = { Text("Outstanding amount (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true); OutlinedTextField(date, { date = it }, label = { Text("As on date (YYYY-MM-DD)") }, singleLine = true) } }, confirmButton = { Button(onClick = { val v = amount.toDoubleOrNull(); if (v != null && v >= 0 && runCatching { LocalDate.parse(date) }.isSuccess) onSave(v, date) }) { Text("Save") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun DebtPaymentDialog(debt: DebtEntity, onDismiss: () -> Unit, onSave: (Double) -> Unit) {
    var amount by remember(debt.debtId) { mutableStateOf(debt.outstandingAmount.toString()) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (debt.direction == "I owe") "Record repayment" else "Record amount received") }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Text("Outstanding: " + moneyFormat().format(debt.outstandingAmount)); OutlinedTextField(amount, { amount = it }, label = { Text("Amount (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true) } }, confirmButton = { Button(onClick = { amount.toDoubleOrNull()?.takeIf { it > 0 && it <= debt.outstandingAmount }?.let(onSave) }) { Text("Save") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
@Composable
private fun AssetsScreen(modifier: Modifier, assets: List<AssetEntity>, onAdd: () -> Unit, onDelete: (AssetEntity) -> Unit) {
 val total = assets.sumOf { it.currentValue }
 var deleteTarget by remember { mutableStateOf<AssetEntity?>(null) }
 LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
  item { PageHeader("Assets", "Track everything you own") { FilledTonalIconButton(onClick = onAdd) { Icon(Icons.Default.Add, contentDescription = "Add asset") } } }
  item { MetricCard("Total asset value", moneyFormat().format(total), Icons.Default.Inventory2, Green, Modifier.fillMaxWidth()) }
  if (assets.isEmpty()) item { EmptyState("No assets yet", "Add property, gold, vehicles, deposits or any custom asset.") }
  items(assets, key = { it.assetId }) { asset ->
   Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(19.dp), colors = CardDefaults.cardColors(containerColor = cardSurfaceColor()), elevation = CardDefaults.cardElevation(2.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = .22f))) {
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
     Row(verticalAlignment = Alignment.CenterVertically) {
      Row(verticalAlignment = Alignment.CenterVertically) {
       Box(Modifier.size(40.dp).background(Sage, CircleShape), contentAlignment = Alignment.Center) { Icon(categoryIcon(asset.category), null, tint = Green) }
       Spacer(Modifier.width(10.dp))
       Column(Modifier.weight(1f)) { Text(asset.name, fontWeight = FontWeight.SemiBold); Text(asset.category + " · " + asset.ownership, color = Muted, style = MaterialTheme.typography.bodySmall) }
       Text(moneyFormat().format(asset.currentValue), fontWeight = FontWeight.Bold)
      }
      Text(moneyFormat().format(asset.currentValue), fontWeight = FontWeight.Bold)
     }
     if (asset.purchaseValue > 0) Text("Purchase value: " + moneyFormat().format(asset.purchaseValue), color = Muted, style = MaterialTheme.typography.bodySmall)
     if (asset.location.isNotBlank()) Text("Location: " + asset.location, color = Muted, style = MaterialTheme.typography.bodySmall)
     if (asset.notes.isNotBlank()) Text(asset.notes, color = Muted, style = MaterialTheme.typography.bodySmall)
     Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { IconButton(onClick = { deleteTarget = asset }) { Icon(Icons.Default.DeleteOutline, contentDescription = "Delete asset", tint = Red) } }
    }
   }
  }
 }
 deleteTarget?.let { asset ->
  AlertDialog(onDismissRequest = { deleteTarget = null }, title = { Text("Delete asset?") },
   text = { Text("Permanently remove this asset and its value from your records?") },
   confirmButton = { TextButton(onClick = { onDelete(asset); deleteTarget = null }) { Text("Delete", color = Red) } },
   dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } })
 }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AssetDialog(onDismiss: () -> Unit, onSave: (String,String,String,Double,Double,String,String,String,String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Other / Custom") }
    var custom by remember { mutableStateOf("") }
    var purchaseDate by remember { mutableStateOf(LocalDate.now().toString()) }
    var purchase by remember { mutableStateOf("0") }
    var current by remember { mutableStateOf("0") }
    var currency by remember { mutableStateOf(activeDefaultCurrency) }
    var ownership by remember { mutableStateOf("Self") }
    var location by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }

    val choices = listOf(
        "Property & Land", "Gold & Jewellery", "Vehicle", "Fixed Deposit",
        "Cash", "Retirement Fund", "Stocks & Mutual Funds", "Collectibles", "Other / Custom"
    )
    val configuration = LocalConfiguration.current
    val dialogWidth = (configuration.screenWidthDp - 32).coerceAtLeast(280).coerceAtMost(720).dp
    val dialogMaxHeight = (configuration.screenHeightDp - 40).coerceAtLeast(280).dp
    val valid = name.isNotBlank() &&
        (category != "Other / Custom" || custom.isNotBlank()) &&
        purchase.toDoubleOrNull()?.let { it >= 0.0 && it.isFinite() } == true &&
        current.toDoubleOrNull()?.let { it >= 0.0 && it.isFinite() } == true &&
        runCatching { LocalDate.parse(purchaseDate) }.isSuccess

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = true
        )
    ) {
        Surface(
            modifier = Modifier.width(dialogWidth).heightIn(max = dialogMaxHeight),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "Add asset",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(
                    modifier = Modifier.weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Asset name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    ExposedDropdownMenuBox(
                        expanded = expanded,
                        onExpandedChange = { expanded = it },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = category,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Category") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false },
                            modifier = Modifier.exposedDropdownSize(matchTextFieldWidth = true)
                                .heightIn(max = 280.dp)
                                .verticalScroll(rememberScrollState()),
                            shape = RoundedCornerShape(18.dp),
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 5.dp,
                            shadowElevation = 8.dp
                        ) {
                            choices.forEach { choice ->
                                DropdownMenuItem(
                                    text = { Text(choice) },
                                    onClick = {
                                        category = choice
                                        expanded = false
                                    }
                                )
                            }
                        }
                    }

                    if (category == "Other / Custom") {
                        OutlinedTextField(
                            value = custom,
                            onValueChange = { custom = it },
                            label = { Text("Custom category") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    OutlinedTextField(
                        value = purchaseDate,
                        onValueChange = { purchaseDate = it },
                        label = { Text("Purchase date (YYYY-MM-DD)") },
                        supportingText = { Text("Enter the date in year-month-day format.") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    CurrencyField(currency, { currency = it })
                    OutlinedTextField(
                        value = purchase,
                        onValueChange = { purchase = it },
                        label = { Text("Purchase value ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = current,
                        onValueChange = { current = it },
                        label = { Text("Current estimated value ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = ownership,
                        onValueChange = { ownership = it },
                        label = { Text("Ownership") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = location,
                        onValueChange = { location = it },
                        label = { Text("Location (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes (optional)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = valid,
                        onClick = {
                            val purchaseValue = purchase.toDoubleOrNull() ?: return@Button
                            val currentValue = current.toDoubleOrNull() ?: return@Button
                            val finalCategory = if (category == "Other / Custom") custom.trim() else category
                            onSave(
                                name.trim(), finalCategory, purchaseDate, purchaseValue, currentValue,
                                ownership.ifBlank { "Self" }, location.trim(), notes.trim(), currency
                            )
                        }
                    ) {
                        Text("Save asset")
                    }
                }
            }
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InsightsScreen(modifier: Modifier, transactions: List<TransactionEntity>, investmentValuations: List<InvestmentValuationEntity>, debtValuations: List<DebtValuationEntity>, investmentHoldings: List<InvestmentEntity>) {
    val context = LocalContext.current
    val defaultCurrency = activeDefaultCurrency
    var convertedInvestmentValuations by remember { mutableStateOf<Map<String, Double>>(emptyMap()) }
    var unavailableInvestmentValuations by remember { mutableStateOf<Set<String>>(emptySet()) }
    var allTimePortfolioValue by remember { mutableStateOf<Double?>(0.0) }
    LaunchedEffect(investmentValuations, investmentHoldings, transactions, defaultCurrency) {
        val converted = mutableMapOf<String, Double>()
        val unavailable = mutableSetOf<String>()
        val currencies = investmentHoldings.associate { it.investmentId to it.currency }
        investmentValuations.forEach { valuation ->
            val sourceCurrency = if (valuation.currency == "INR" && currencies[valuation.investmentId].orEmpty() != "INR") currencies[valuation.investmentId] ?: valuation.currency else valuation.currency
            val value = if (sourceCurrency == defaultCurrency) valuation.value else runCatching {
                valuation.value * CurrencyRates.fetch(context, valuation.asOnDate, sourceCurrency, defaultCurrency)
            }.getOrNull()?.takeIf { it.isFinite() }
            if (value == null) unavailable += valuation.valuationId else converted[valuation.valuationId] = value
        }
        convertedInvestmentValuations = converted
        unavailableInvestmentValuations = unavailable
        val todayText = LocalDate.now().toString()
        val portfolioValues = investmentHoldings.map { holding ->
            val linked = transactions.filter { transaction ->
                InvestmentContributionMath.isLinkedContribution(holding.investmentId, transaction.investmentId, transaction.transactionType)
            }
            val convertedContributions = linked.associate { transaction ->
                transaction.transactionId to if (transaction.currency == holding.currency) transaction.amount else runCatching {
                    transaction.amount * CurrencyRates.fetch(context, transaction.transactionDate, transaction.currency, holding.currency)
                }.getOrNull()?.takeIf { it.isFinite() }
            }
            val latest = investmentValuations.filter { it.investmentId == holding.investmentId }
                .maxWithOrNull(compareBy<InvestmentValuationEntity> { it.asOnDate }.thenBy { it.createdAt })
            val valuationCurrency = if (latest != null && latest.currency == "INR" && holding.currency != "INR") holding.currency else latest?.currency ?: holding.currency
            val valuationAmount = latest?.let { item ->
                if (valuationCurrency == holding.currency) item.value else runCatching {
                    item.value * CurrencyRates.fetch(context, item.asOnDate, valuationCurrency, holding.currency)
                }.getOrNull()?.takeIf { it.isFinite() }
            }
            val currentInHoldingCurrency = when {
                linked.any { convertedContributions[it.transactionId] == null } -> null
                latest != null && valuationAmount == null -> null
                latest != null -> (valuationAmount ?: 0.0) + linked.filter { it.transactionDate > latest.asOnDate ||
                    (it.transactionDate == latest.asOnDate && it.createdAt > latest.createdAt) }
                    .sumOf { convertedContributions[it.transactionId] ?: 0.0 }
                else -> holding.currentValue + linked.sumOf { convertedContributions[it.transactionId] ?: 0.0 }
            }
            if (currentInHoldingCurrency == null) null
            else if (holding.currency == defaultCurrency) currentInHoldingCurrency
            else runCatching {
                currentInHoldingCurrency * CurrencyRates.fetch(context, todayText, holding.currency, defaultCurrency)
            }.getOrNull()?.takeIf { it.isFinite() }
        }
        allTimePortfolioValue = if (portfolioValues.all { it != null }) portfolioValues.filterNotNull().sum() else null
    }
    var convertedAmounts by remember { mutableStateOf<Map<String, Double>>(emptyMap()) }
    var unavailableIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(transactions, defaultCurrency) {
        val converted = mutableMapOf<String, Double>()
        val unavailable = mutableSetOf<String>()
        transactions.forEach { transaction ->
            val value = if (transaction.currency == defaultCurrency) transaction.amount else runCatching {
                transaction.amount * CurrencyRates.fetch(context, transaction.transactionDate, transaction.currency, defaultCurrency)
            }.getOrNull()?.takeIf { it.isFinite() }
            if (value == null) unavailable.add(transaction.transactionId) else converted[transaction.transactionId] = value
        }
        convertedAmounts = converted
        unavailableIds = unavailable
    }
    fun totalOf(items: List<TransactionEntity>): Double? =
        if (items.any { it.transactionId in unavailableIds }) null else items.sumOf { convertedAmounts[it.transactionId] ?: 0.0 }
    val money = remember(defaultCurrency) { moneyFormat(defaultCurrency) }
    val today = LocalDate.now()
    val recordedYears = transactions.mapNotNull { runCatching { LocalDate.parse(it.transactionDate.take(10)).year }.getOrNull() }.distinct().sortedDescending()
    val years = (recordedYears + today.year).distinct().sortedDescending()
    val months = (1..12).map { it to Month.of(it).getDisplayName(TextStyle.FULL, Locale.getDefault()) }
    var level by remember { mutableStateOf("Overall") }
    var selectedYear by remember { mutableIntStateOf(today.year) }
    var selectedMonth by remember { mutableIntStateOf(today.monthValue) }
    LaunchedEffect(recordedYears) {
        if (recordedYears.isNotEmpty() && selectedYear !in recordedYears) {
            selectedYear = recordedYears.first()
        }
    }
    var yearMenu by remember { mutableStateOf(false) }
    var monthMenu by remember { mutableStateOf(false) }

    val periodTransactions = transactions.filter { transaction ->
        val date = runCatching { LocalDate.parse(transaction.transactionDate.take(10)) }.getOrNull()
        when (level) {
            "Yearly" -> date?.year == selectedYear
            "Monthly" -> date?.year == selectedYear && date.monthValue == selectedMonth
            else -> true
        }
    }
    val periodIncomeItems = periodTransactions.filter { it.transactionType == "income" }
    val periodExpenseItems = periodTransactions.filter { it.transactionType == "expense" }
    val periodInvestmentItems = periodTransactions.filter { it.transactionType == "investment" }
    val periodIncome = totalOf(periodIncomeItems)
    val periodExpenses = totalOf(periodExpenseItems)
    val periodInvestmentContributions = totalOf(periodInvestmentItems)
    val periodInvestments = if (level == "Overall") allTimePortfolioValue else periodInvestmentContributions
    // Investments are allocations of savings, not day-to-day expenses.
    // Keep the savings calculation identical at Overall, Yearly and Monthly levels.
    val netSavings = if (periodIncome != null && periodExpenses != null) periodIncome - periodExpenses else null
    val savingsRate = if (periodIncome != null && periodExpenses != null && periodIncome > 0.0) netSavings!! / periodIncome * 100.0 else 0.0
    val allCategoryGroups = periodTransactions.filter { it.transactionType == "expense" }
        .groupBy { it.category.ifBlank { "Other" } }
        .mapValues { entry -> totalOf(entry.value) }
        .toList().sortedByDescending { it.second ?: -1.0 }
    val categoryTotal = allCategoryGroups.mapNotNull { it.second }.sum()
    val categoryGroups = allCategoryGroups.take(7).let { top ->
        val remainder = allCategoryGroups.drop(7)
        if (remainder.isEmpty()) top else top + ("Other categories" to remainder.mapNotNull { it.second }.takeIf { values -> values.size == remainder.size }?.sum())
    }
    val accountGroups = periodTransactions.filter { it.transactionType == "expense" }
        .groupBy { it.accountName.ifBlank { "Unassigned" } }
        .mapValues { entry -> totalOf(entry.value) }
        .toList().sortedByDescending { it.second ?: -1.0 }.take(5)
    // Expense entry currently records the funding account, not a separate payment-method field.
    // Use the selected account so this breakdown reflects real transaction data.
    val paymentMethodGroups = periodTransactions.filter { it.transactionType == "expense" }
        .groupBy { transaction ->
            transaction.accountName.trim().ifBlank { "Unassigned account" }
        }
        .mapValues { entry -> totalOf(entry.value) }
        .toList().sortedByDescending { it.second ?: -1.0 }
    val paymentMethodTotal = paymentMethodGroups.mapNotNull { it.second }.sum().coerceAtLeast(1.0)
    val weekdayGroups = java.time.DayOfWeek.values().map { day ->
        val items = periodTransactions.filter { item -> item.transactionType == "expense" &&
            runCatching { LocalDate.parse(item.transactionDate.take(10)).dayOfWeek == day }.getOrDefault(false) }
        day.getDisplayName(TextStyle.SHORT, Locale.getDefault()) to totalOf(items)
    }
    val largestExpenses = periodExpenseItems.sortedByDescending { convertedAmounts[it.transactionId] ?: -1.0 }.take(5)
    val trendBuckets: List<Triple<String, Double, Double>> = when (level) {
        "Yearly" -> (1..12).map { month ->
            val prefix = "%04d-%02d".format(selectedYear, month)
            val data = transactions.filter { it.transactionDate.startsWith(prefix) }
            Triple(Month.of(month).getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                data.filter { it.transactionType == "income" }.sumOf { convertedAmounts[it.transactionId] ?: 0.0 },
                data.filter { it.transactionType == "expense" }.sumOf { convertedAmounts[it.transactionId] ?: 0.0 })
        }
        "Monthly" -> (0..4).map { week ->
            val startDay = week * 7 + 1
            val endDay = minOf(startDay + 6, YearMonth.of(selectedYear, selectedMonth).lengthOfMonth())
            val data = periodTransactions.filter { item ->
                val day = runCatching { LocalDate.parse(item.transactionDate.take(10)).dayOfMonth }.getOrNull()
                day != null && day in startDay..endDay
            }
            Triple("Week ${week + 1}", data.filter { it.transactionType == "income" }.sumOf { convertedAmounts[it.transactionId] ?: 0.0 },
                data.filter { it.transactionType == "expense" }.sumOf { convertedAmounts[it.transactionId] ?: 0.0 })
        }
        else -> years.take(6).reversed().map { year ->
            val data = transactions.filter { it.transactionDate.startsWith(year.toString()) }
            Triple(year.toString(), data.filter { it.transactionType == "income" }.sumOf { convertedAmounts[it.transactionId] ?: 0.0 },
                data.filter { it.transactionType == "expense" }.sumOf { convertedAmounts[it.transactionId] ?: 0.0 })
        }
    }
    val maxTrend = trendBuckets.maxOfOrNull { maxOf(it.second, it.third, abs(it.second - it.third)) }?.coerceAtLeast(1.0) ?: 1.0
    val totalCategorySpend = categoryTotal.coerceAtLeast(1.0)
    val averageMonthlySpend = when (level) {
        "Monthly" -> periodExpenses ?: 0.0
        "Yearly" -> (periodExpenses ?: 0.0) / 12.0
        else -> {
            val count = years.size.coerceAtLeast(1)
            (periodExpenses ?: 0.0) / count
        }
    }
    val periodLabel = when (level) {
        "Yearly" -> selectedYear.toString()
        "Monthly" -> "${months[selectedMonth - 1].second} $selectedYear"
        else -> "All recorded time"
    }

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(15.dp)) {
        item { PageHeader("Analytics", "All transaction amounts in $defaultCurrency · converted using transaction-date rates") }
        if (unavailableIds.isNotEmpty()) item { Text("${unavailableIds.size} transaction(s) excluded where historical exchange rates are unavailable.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        item {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf("Overall", "Yearly", "Monthly").forEachIndexed { index, option ->
                    SegmentedButton(selected = level == option, onClick = { level = option }, shape = SegmentedButtonDefaults.itemShape(index, 3)) {
                        Text(option, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
        if (level != "Overall") {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        OutlinedButton(onClick = { yearMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Year: $selectedYear")
                            Icon(Icons.Default.ArrowDropDown, null)
                        }
                        DropdownMenu(expanded = yearMenu, onDismissRequest = { yearMenu = false }) {
                            years.forEach { year -> DropdownMenuItem(text = { Text(year.toString()) }, colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.onSurface), onClick = { selectedYear = year; yearMenu = false }) }
                        }
                    }
                    if (level == "Monthly") {
                        Box(Modifier.weight(1.25f)) {
                            OutlinedButton(onClick = { monthMenu = true }, modifier = Modifier.fillMaxWidth()) {
                                Text(months[selectedMonth - 1].second.take(3))
                                Icon(Icons.Default.ArrowDropDown, null)
                            }
                            DropdownMenu(expanded = monthMenu, onDismissRequest = { monthMenu = false }) {
                                months.forEach { (number, name) -> DropdownMenuItem(text = { Text(name) }, colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.onSurface), onClick = { selectedMonth = number; monthMenu = false }) }
                            }
                        }
                    }
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)) {
                Column(Modifier.fillMaxWidth().padding(19.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("NET SAVINGS", color = Color.White.copy(alpha = .7f), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Text(netSavings?.let { money.format(it) } ?: "Rate unavailable", color = Color.White, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text(periodLabel + " · Income minus expenses; investments shown separately", color = Color.White.copy(alpha = .72f), style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider(color = Color.White.copy(alpha = .2f))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            RadialProgressIndicator(savingsRate, Color.White)
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("SAVINGS RATE", color = Color.White.copy(alpha = .65f), style = MaterialTheme.typography.labelSmall)
                                Text(if (periodIncome != null && periodIncome > 0.0) String.format(Locale.getDefault(), "%.1f%%", savingsRate) else "—", color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("TRANSACTIONS", color = Color.White.copy(alpha = .65f), style = MaterialTheme.typography.labelSmall)
                            Text(periodTransactions.size.toString(), color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
        item {
            PageHeader("Your money, at a glance", "Income, expenses and spending patterns · $periodLabel")
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("Income", periodIncome?.let { money.format(it) } ?: "Rate unavailable", Icons.Default.ArrowDownward, Green, Modifier.weight(1f))
                MetricCard("Expenses", periodExpenses?.let { money.format(it) } ?: "Rate unavailable", Icons.Default.ArrowUpward, Red, Modifier.weight(1f))
            }
        }
        item { MetricCard(if (level == "Overall") "Total portfolio value" else "Investment contributions", periodInvestments?.let { money.format(it) } ?: "Rate unavailable", Icons.Default.TrendingUp, Gold, Modifier.fillMaxWidth()) }
        item {
            AnalyticsCard(title = "Income vs expenses", subtitle = when (level) {
                "Yearly" -> "Monthly breakdown · $selectedYear"
                "Monthly" -> "Weekly breakdown · $periodLabel"
                else -> "Yearly breakdown · recent years"
            }) {
                var chartType by remember { mutableStateOf("Bar") }
                var chartMenuExpanded by remember { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        TextButton(onClick = { chartMenuExpanded = true }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                            Text(chartType)
                            Icon(Icons.Default.ArrowDropDown, contentDescription = "Choose chart type")
                        }
                        DropdownMenu(expanded = chartMenuExpanded, onDismissRequest = { chartMenuExpanded = false }) {
                            listOf("Bar", "Line").forEach { option ->
                                DropdownMenuItem(text = { Text(option) }, onClick = { chartType = option; chartMenuExpanded = false })
                            }
                        }
                    }
                }
                if (chartType == "Line") IncomeExpenseLineChart(trendBuckets) else IncomeExpenseBarChart(trendBuckets)
                trendBuckets.lastOrNull()?.let { (label, bucketIncome, bucketExpense) ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(label, color = Muted, style = MaterialTheme.typography.labelSmall)
                        Text("Income ${money.format(bucketIncome)} · Expenses ${money.format(bucketExpense)} · Net ${money.format(bucketIncome - bucketExpense)}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    AnalyticsLegend(Green, "Income")
                    AnalyticsLegend(Red, "Expenses")
                    if (chartType == "Bar") AnalyticsLegend(Gold, "Net savings")
                }
            }
        }
        item {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val tabletWide = maxWidth >= 480.dp
                val categoryCard: @Composable () -> Unit = {
                    AnalyticsCard(title = "Top spending categories", subtitle = periodLabel, modifier = Modifier.fillMaxHeight()) {
                        if (categoryGroups.isEmpty()) Text("Category insights will appear after you record expenses.", color = Muted, style = MaterialTheme.typography.bodySmall)
                        else DonutBreakdownChart(
                            items = categoryGroups.map { it.first to (it.second ?: 0.0) },
                            total = totalCategorySpend,
                            money = money
                        )
                    }
                }
                val accountCard: @Composable () -> Unit = {
                    AnalyticsCard(title = "Account mix", subtitle = "Expenses by funding account · " + periodLabel, modifier = Modifier.fillMaxHeight()) {
                        if (paymentMethodGroups.isEmpty()) Text("Account insights will appear after you record expenses.", color = Muted, style = MaterialTheme.typography.bodySmall)
                        else DonutBreakdownChart(
                            items = paymentMethodGroups.map { it.first to (it.second ?: 0.0) },
                            total = paymentMethodTotal,
                            money = money
                        )
                    }
                }
                if (tabletWide) {
                    Row(
                        Modifier.fillMaxWidth().height(280.dp),
                        horizontalArrangement = Arrangement.spacedBy(15.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(Modifier.weight(1f).fillMaxHeight()) { categoryCard() }
                        Box(Modifier.weight(1f).fillMaxHeight()) { accountCard() }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(15.dp)) {
                        categoryCard()
                        accountCard()
                    }
                }
            }
        }
        item {
            AnalyticsCard(title = "Spending by day of week", subtitle = "Which days tend to cost more · " + periodLabel) {
                if (weekdayGroups.none { (it.second ?: 0.0) > 0.0 }) Text("Weekday patterns will appear after expenses are recorded.", color = Muted, style = MaterialTheme.typography.bodySmall)
                else SpendingDistributionBarChart(weekdayGroups.map { it.first to (it.second ?: 0.0) })
            }
        }
        item {
            AnalyticsCard(title = "Largest expenses", subtitle = "Your five highest individual expenses · " + periodLabel) {
                if (largestExpenses.isEmpty()) Text("No expenses recorded for this period.", color = Muted, style = MaterialTheme.typography.bodySmall)
                else largestExpenses.forEachIndexed { index, expense ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(30.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape), contentAlignment = Alignment.Center) {
                            Text((index + 1).toString(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(expense.merchantOrPayee.ifBlank { expense.category }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text(expense.category + " · " + expense.transactionDate.take(10), color = Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                        Text(convertedAmounts[expense.transactionId]?.let { money.format(it) } ?: "Rate unavailable", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        item {
            AnalyticsCard(title = "Spending by account", subtitle = periodLabel) {
                if (accountGroups.isEmpty()) Text("Account breakdown will appear after you record expenses.", color = Muted, style = MaterialTheme.typography.bodySmall)
                else ExpandableAnalyticsList("Spending by account", accountGroups.map { (account, amount) -> account to (amount?.let { money.format(it) } ?: "Rate unavailable") })
            }
        }
        item {
            AnalyticsCard(title = "Investment value history", subtitle = "Recorded portfolio valuations by date") {
                val dated = investmentValuations.groupBy { it.asOnDate }.toSortedMap()
                if (dated.isEmpty()) Text("Investment valuation history will appear after updates.", color = Muted, style = MaterialTheme.typography.bodySmall)
                val points = dated.mapNotNull { (date, entries) ->
                    val value = if (entries.any { it.valuationId in unavailableInvestmentValuations }) null
                        else entries.sumOf { convertedInvestmentValuations[it.valuationId] ?: 0.0 }
                    value?.let { date to it }
                }
                if (points.isNotEmpty()) InvestmentLineChart(points.takeLast(12).map { it.second })
                dated.toList().takeLast(4).forEach { (date, entries) ->
                    val value = if (entries.any { it.valuationId in unavailableInvestmentValuations }) null
                        else entries.sumOf { convertedInvestmentValuations[it.valuationId] ?: 0.0 }
                    InsightLine(date, value?.let { money.format(it) } ?: "Rate unavailable")
                }
            }
        }
        item {
            AnalyticsCard(title = "Debt balance history", subtitle = "Recorded outstanding balances by date") {
                val dated = debtValuations.groupBy { it.asOnDate }.toSortedMap()
                if (dated.isEmpty()) Text("Debt balance history will appear after updates.", color = Muted, style = MaterialTheme.typography.bodySmall)
                ExpandableAnalyticsList("Debt balance history", dated.map { (date, entries) -> date to money.format(entries.sumOf { it.outstandingAmount }) })
            }
        }
        item {
            AnalyticsCard(title = "Quick insights", subtitle = periodLabel) {
                InsightLine("Average monthly expenses", if (periodExpenses == null) "Rate unavailable" else money.format(averageMonthlySpend))
                InsightLine("Highest spending category", categoryGroups.firstOrNull()?.first ?: "Not enough data")
                InsightLine(if (level == "Overall") "Total portfolio value" else "Investment contributions", periodInvestments?.let { money.format(it) } ?: "Rate unavailable")
                InsightLine("Transfers", "Excluded from income and expenses")
            }
        }
        if (periodTransactions.isEmpty()) item { EmptyState("No data for this period", "Add transactions or choose another time range to see your analytics.") }
    }
}

private fun chartPalette(index: Int): Color {
    val colors = listOf(Color(0xFF3978D4), Color(0xFF2E9B62), Color(0xFFE09B35), Color(0xFF9A70D6), Color(0xFFD65D78), Color(0xFF39A6A6))
    return colors[index % colors.size]
}

@Composable
private fun DonutBreakdownChart(
    items: List<Pair<String, Double>>,
    total: Double = items.sumOf { it.second.coerceAtLeast(0.0) },
    money: NumberFormat = moneyFormat(),
    allowViewAll: Boolean = true
) {
    var showAll by remember(items) { mutableStateOf(false) }
    if (items.isEmpty() || total <= 0.0) return
    if (allowViewAll) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            DonutChartVisual(items, total, 104.dp)
            Column(Modifier.weight(1f).padding(start = 7.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items.take(3).forEachIndexed { index, (label, amount) -> DonutLegendRow(index, label, amount, total, money) }
                if (items.size > 3) TextButton(onClick = { showAll = true }, contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp)) { Text("View all " + items.size + " details") }
            }
        }
    } else {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            DonutChartVisual(items, total, 220.dp)
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items.forEachIndexed { index, (label, amount) -> DonutLegendRow(index, label, amount, total, money) }
            }
        }
    }
    if (showAll) Dialog(onDismissRequest = { showAll = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Card(Modifier.fillMaxWidth(.94f).fillMaxHeight(.88f), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = cardSurfaceColor())) {
            Column(Modifier.fillMaxSize().padding(18.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text("All breakdown details", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold); Text(items.size.toString() + " items · " + money.format(total), color = Muted, style = MaterialTheme.typography.bodySmall) }
                    IconButton(onClick = { showAll = false }) { Icon(Icons.Default.Close, contentDescription = "Close") }
                }
                Spacer(Modifier.height(12.dp))
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 10.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) { DonutBreakdownChart(items, total, money, allowViewAll = false) }
            }
        }
    }
}

@Composable
private fun DonutChartVisual(items: List<Pair<String, Double>>, total: Double, size: androidx.compose.ui.unit.Dp) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding((size.value * .08f).dp)) {
            val stroke = (size.value * .16f).dp.toPx()
            var start = -90f
            items.forEachIndexed { index, item ->
                val sweep = (item.second.coerceAtLeast(0.0) / total * 360.0).toFloat()
                drawArc(chartPalette(index), start, sweep, false, style = Stroke(stroke))
                start += sweep
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("TOTAL", color = Muted, style = MaterialTheme.typography.labelSmall)
            Text(items.size.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("items", color = Muted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun DonutLegendRow(index: Int, label: String, amount: Double, total: Double, money: NumberFormat) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).background(chartPalette(index), CircleShape)); Spacer(Modifier.width(7.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) { Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, maxLines = 1); Text(money.format(amount), style = MaterialTheme.typography.labelSmall, color = Muted, maxLines = 1) }
        Text(String.format(Locale.getDefault(), "%.0f%%", amount.coerceAtLeast(0.0) / total * 100.0), style = MaterialTheme.typography.labelSmall, color = Muted, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ExpandableAnalyticsList(title: String, rows: List<Pair<String, String>>) {
    var showAll by remember(rows) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        rows.take(3).forEach { (label, value) -> InsightLine(label, value) }
        if (rows.size > 3) TextButton(onClick = { showAll = true }, contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp)) { Text("View all " + rows.size + " details") }
    }
    if (showAll) Dialog(onDismissRequest = { showAll = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Card(Modifier.fillMaxWidth(.92f).fillMaxHeight(.82f), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = cardSurfaceColor())) {
            Column(Modifier.fillMaxSize().padding(18.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold); IconButton(onClick = { showAll = false }) { Icon(Icons.Default.Close, contentDescription = "Close") } }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) { rows.forEach { (label, value) -> InsightLine(label, value) } }
            }
        }
    }
}
@Composable
private fun RadialProgressIndicator(progress: Double, color: Color) {
    Box(Modifier.size(58.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val width = 5.dp.toPx()
            drawArc(color.copy(alpha = .22f), -90f, 360f, false, style = Stroke(width))
            drawArc(color, -90f, (progress.coerceIn(0.0, 100.0) * 3.6).toFloat(), false, style = Stroke(width))
        }
        Text(String.format(Locale.getDefault(), "%.0f", progress.coerceIn(0.0, 100.0)), color = color, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun IncomeExpenseBarChart(buckets: List<Triple<String, Double, Double>>) {
    if (buckets.isEmpty()) return
    val maxPositive = buckets.maxOf { maxOf(it.second, it.third) }.coerceAtLeast(1.0)
    val maxNegativeSavings = buckets.maxOf { (it.second - it.third).let { net -> if (net < 0.0) -net else 0.0 } }.coerceAtLeast(1.0)
    val gridColor = Muted.copy(alpha = .16f)
    val incomeColor = Green
    val expenseColor = Red
    val savingsColor = Gold
    val labelColor = Muted
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(Modifier.fillMaxWidth().height(176.dp)) {
            val left = 8.dp.toPx()
            val top = 8.dp.toPx()
            val bottom = size.height - 8.dp.toPx()
            val chartHeight = bottom - top
            val zeroY = top + chartHeight * .76f
            val positiveHeight = zeroY - top
            val negativeHeight = bottom - zeroY
            val slot = (size.width - left * 2) / buckets.size
            val barWidth = (slot * .22f).coerceAtMost(14.dp.toPx())
            repeat(4) { index ->
                val y = top + chartHeight * index / 3f
                drawLine(gridColor, androidx.compose.ui.geometry.Offset(left, y), androidx.compose.ui.geometry.Offset(size.width - left, y), 1.dp.toPx())
            }
            drawLine(labelColor.copy(alpha = .55f), androidx.compose.ui.geometry.Offset(left, zeroY), androidx.compose.ui.geometry.Offset(size.width - left, zeroY), 1.dp.toPx())
            buckets.forEachIndexed { index, bucket ->
                val center = left + slot * (index + .5f)
                val netSavings = bucket.second - bucket.third
                val incomeHeight = (bucket.second / maxPositive).toFloat() * positiveHeight
                val expenseHeight = (bucket.third / maxPositive).toFloat() * positiveHeight
                val netHeight = if (netSavings >= 0.0) {
                    (netSavings / maxPositive).toFloat() * positiveHeight
                } else {
                    (-netSavings / maxNegativeSavings).toFloat() * negativeHeight
                }
                val corner = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx())
                drawRoundRect(incomeColor, androidx.compose.ui.geometry.Offset(center - barWidth * 1.5f - 2.dp.toPx(), zeroY - incomeHeight), androidx.compose.ui.geometry.Size(barWidth, incomeHeight), corner)
                drawRoundRect(expenseColor, androidx.compose.ui.geometry.Offset(center - barWidth * .5f, zeroY - expenseHeight), androidx.compose.ui.geometry.Size(barWidth, expenseHeight), corner)
                if (netSavings >= 0.0) {
                    if (netHeight > 0f) drawRoundRect(savingsColor, androidx.compose.ui.geometry.Offset(center + barWidth * .5f + 2.dp.toPx(), zeroY - netHeight), androidx.compose.ui.geometry.Size(barWidth, netHeight), corner)
                } else if (netHeight > 0f) {
                    drawRoundRect(savingsColor, androidx.compose.ui.geometry.Offset(center + barWidth * .5f + 2.dp.toPx(), zeroY), androidx.compose.ui.geometry.Size(barWidth, netHeight), corner)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            buckets.forEach { bucket ->
                Text(bucket.first.take(4), modifier = Modifier.weight(1f), color = labelColor, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}

@Composable
private fun IncomeExpenseLineChart(buckets: List<Triple<String, Double, Double>>) {
    if (buckets.isEmpty()) return
    val maxValue = buckets.maxOf { maxOf(it.second, it.third) }.coerceAtLeast(1.0)
    val gridColor = Muted.copy(alpha = .16f)
    val incomeColor = Green
    val expenseColor = Red
    Canvas(Modifier.fillMaxWidth().height(176.dp)) {
        val padX = 12.dp.toPx()
        val padY = 10.dp.toPx()
        val width = (size.width - padX * 2).coerceAtLeast(1f)
        val height = (size.height - padY * 2).coerceAtLeast(1f)
        repeat(4) { index ->
            val y = padY + height * index / 3f
            drawLine(gridColor, androidx.compose.ui.geometry.Offset(padX, y), androidx.compose.ui.geometry.Offset(size.width - padX, y), 1.dp.toPx())
        }
        fun drawSeries(valueAt: (Triple<String, Double, Double>) -> Double, color: Color) {
            val path = Path()
            buckets.forEachIndexed { index, bucket ->
                val x = if (buckets.size == 1) padX + width / 2f else padX + width * index / (buckets.size - 1).toFloat()
                val y = padY + height * (1f - (valueAt(bucket) / maxValue).toFloat().coerceIn(0f, 1f))
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color, style = Stroke(3.dp.toPx()))
            buckets.forEachIndexed { index, bucket ->
                val x = if (buckets.size == 1) padX + width / 2f else padX + width * index / (buckets.size - 1).toFloat()
                val y = padY + height * (1f - (valueAt(bucket) / maxValue).toFloat().coerceIn(0f, 1f))
                drawCircle(color, 4.dp.toPx(), androidx.compose.ui.geometry.Offset(x, y))
            }
        }
        drawSeries({ it.second }, incomeColor)
        drawSeries({ it.third }, expenseColor)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        buckets.forEach { bucket ->
            Text(bucket.first.take(4), modifier = Modifier.weight(1f), color = Muted, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

@Composable
private fun SpendingDistributionBarChart(items: List<Pair<String, Double>>) {
    if (items.isEmpty()) return
    val maxValue = items.maxOfOrNull { it.second }?.coerceAtLeast(1.0) ?: 1.0
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items.forEachIndexed { index, item ->
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(item.first, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                    Text(String.format(Locale.getDefault(), "%.0f%%", item.second / items.sumOf { it.second }.coerceAtLeast(1.0) * 100.0), color = Muted, style = MaterialTheme.typography.labelSmall)
                }
                Box(Modifier.fillMaxWidth().height(9.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)) {
                    Box(Modifier.fillMaxWidth((item.second / maxValue).toFloat().coerceIn(0f, 1f)).fillMaxHeight().background(chartPalette(index), CircleShape))
                }
            }
        }
    }
}
@Composable
private fun InvestmentLineChart(values: List<Double>) {
    if (values.size < 2) return
    val minValue = values.minOrNull() ?: 0.0
    val maxValue = values.maxOrNull() ?: 1.0
    val range = (maxValue - minValue).coerceAtLeast(1.0)
    val gridColor = Muted.copy(alpha = .18f)
    val lineColor = Green
    Canvas(Modifier.fillMaxWidth().height(150.dp)) {
        val pad = 12.dp.toPx()
        val width = size.width - pad * 2
        val height = size.height - pad * 2
        repeat(3) { index ->
            val y = pad + height * index / 2f
            drawLine(gridColor, androidx.compose.ui.geometry.Offset(pad, y), androidx.compose.ui.geometry.Offset(size.width - pad, y), 1.dp.toPx())
        }
        val path = Path()
        values.forEachIndexed { index, value ->
            val x = pad + width * index / (values.size - 1).toFloat()
            val y = pad + height * (1f - ((value - minValue) / range).toFloat())
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            drawCircle(lineColor, 3.dp.toPx(), androidx.compose.ui.geometry.Offset(x, y))
        }
        drawPath(path, lineColor, style = Stroke(3.dp.toPx()))
    }
}

@Composable
private fun AnalyticsCard(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = cardSurfaceColor())) {
        Column(Modifier.fillMaxWidth().padding(17.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                AdaptiveCardText(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                AdaptiveCardText(subtitle, style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            content()
        }
    }
}

@Composable
private fun AnalyticsLegend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Text(label, color = Muted, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun InsightLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = Muted, style = MaterialTheme.typography.bodySmall)
        Text(value, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(modifier: Modifier, themeMode: String, onThemeChange: (String) -> Unit, accentName: String, onAccentChange: (String) -> Unit, syncMessage: String, onChooseFolder: () -> Unit, onSyncWorkbook: () -> Unit, appLockEnabled: Boolean, onAppLockChange: (Boolean) -> Unit, profileName: String, defaultCurrency: String, onDefaultCurrencyChange: (String) -> Unit, rateStatus: String, onFetchRates: () -> Unit, onResetAppData: () -> Unit) {
    var showResetConfirmation by remember { mutableStateOf(false) }
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            PageHeader("Settings", "Personalise and manage your finance tracker")
        }
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = cardSurfaceColor())) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Person, null, tint = Green)
                    Spacer(Modifier.width(12.dp))
                    Column { Text("Profile", fontWeight = FontWeight.SemiBold); Text(profileName.ifBlank { "Name not set" }, color = Muted, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
        item {
            Text("PREFERENCES", color = Muted, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = cardSurfaceColor())
            ) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(42.dp).background(Sage, CircleShape), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Palette, null, tint = Green)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Appearance", fontWeight = FontWeight.SemiBold)
                            Text("Choose how TrackPense looks", color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Text("Accent colour", style = MaterialTheme.typography.labelMedium, color = Muted)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        listOf("Green", "Blue", "Purple", "Amber", "Rose").forEach { name ->
                            val selected = accentName == name
                            Surface(onClick = { onAccentChange(name) }, shape = CircleShape, color = accentColor(name), modifier = Modifier.size(36.dp), border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface) else null) {
                                Box(contentAlignment = Alignment.Center) { if (selected) Icon(Icons.Default.Check, contentDescription = "Selected $name accent", tint = Color.White) }
                            }
                        }
                    }
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        listOf("System", "Light", "Dark").forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = themeMode == mode,
                                onClick = { onThemeChange(mode) },
                                shape = SegmentedButtonDefaults.itemShape(index, 3)
                            ) { Text(mode, maxLines = 1) }
                        }
                    }
                }
            }
        }
        item {
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = cardSurfaceColor())) {
                var currencyExpanded by remember { mutableStateOf(false) }
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Currency", fontWeight = FontWeight.SemiBold)
                    Text("Default currency used for your financial summaries and converted transaction values.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    ExposedDropdownMenuBox(expanded = currencyExpanded, onExpandedChange = { currencyExpanded = it }) {
                        OutlinedTextField(
                            value = CurrencyRates.supported.firstOrNull { it.code == defaultCurrency }?.let { "${it.code} · ${it.name}" } ?: defaultCurrency,
                            onValueChange = {}, readOnly = true, label = { Text("Default currency") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(currencyExpanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth(), shape = RoundedCornerShape(14.dp)
                        )
                        ExposedDropdownMenu(
                            modifier = Modifier.exposedDropdownSize(matchTextFieldWidth = true).heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                            expanded = currencyExpanded,
                            onDismissRequest = { currencyExpanded = false },
                            shape = RoundedCornerShape(18.dp),
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 5.dp,
                            shadowElevation = 8.dp
                        ) {
                            CurrencyRates.supported.forEach { item ->
                                DropdownMenuItem(text = { Text("${item.code} · ${item.name}") }, onClick = { onDefaultCurrencyChange(item.code); currencyExpanded = false })
                            }
                        }
                    }
                    Text(rateStatus, color = Muted, style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = onFetchRates, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                        Icon(Icons.Default.CurrencyExchange, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Fetch latest conversion rates")
                    }
                }
            }
        }
        item {
            Text("DATA & WORKBOOK", color = Muted, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = cardSurfaceColor())
            ) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(42.dp).background(Sage, CircleShape), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.TableChart, null, tint = Green)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Excel workbook", fontWeight = FontWeight.SemiBold)
                            Text("Your personal data file", color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(13.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .45f)
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                            Icon(Icons.Default.Info, null, tint = Muted, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                syncMessage.ifBlank { "Choose a folder to create your Excel workbook." },
                                color = Muted,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    Button(onClick = onChooseFolder, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                        Icon(Icons.Default.FolderOpen, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Choose workbook folder")
                    }
                    OutlinedButton(onClick = onSyncWorkbook, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                        Icon(Icons.Default.Sync, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Sync workbook now")
                    }
                }
            }
        }
        item {
            Text("SECURITY", color = Muted, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = cardSurfaceColor())
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 17.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(42.dp).background(Sage, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Security, null, tint = Green)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("App lock", fontWeight = FontWeight.SemiBold)
                        Text("Protect the app with your device security", color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = appLockEnabled, onCheckedChange = onAppLockChange)
                }
            }
        }
        item {
            Text("RESET", color = Red, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        }
        item {
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = cardSurfaceColor())) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Reset app data", fontWeight = FontWeight.SemiBold)
                    Text("Erase all accounts, transactions, investments, debts, assets, history and app preferences from this device, then start the setup wizard again.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    Text("The connected Excel workbook will also be deleted when the reset succeeds. If Android or the storage provider blocks deletion, the app will report that the workbook could not be deleted.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = { showResetConfirmation = true }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.outlinedButtonColors(contentColor = Red)) {
                        Icon(Icons.Default.RestartAlt, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Reset all app data")
                    }
                }
            }
        }
        item {
            Text("ABOUT", color = Muted, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = cardSurfaceColor())
            ) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(42.dp).background(Sage, CircleShape), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.AccountBalanceWallet, null, tint = Green)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(if (profileName.isBlank()) "TrackPense" else profileName, fontWeight = FontWeight.SemiBold)
                            Text("Your TrackPense profile", color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Spacer(Modifier.height(5.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .55f))
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Version", color = Muted, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.weight(1f))
                        Text("0.1.0", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Home screen widgets", color = Muted, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.weight(1f))
                        Text("Coming soon", color = Muted, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
    if (showResetConfirmation) {
        AlertDialog(
            onDismissRequest = { showResetConfirmation = false },
            title = { Text("Reset all app data?") },
            text = { Text("This permanently deletes all TrackPense data stored on this device and attempts to delete the connected Excel workbook file as well. If Android or the storage provider blocks deletion, the app will report that separately. You will need to complete the setup wizard again.") },
            confirmButton = {
                Button(onClick = {
                    showResetConfirmation = false
                    onResetAppData()
                }, colors = ButtonDefaults.buttonColors(containerColor = Red)) { Text("Reset everything") }
            },
            dismissButton = { TextButton(onClick = { showResetConfirmation = false }) { Text("Cancel") } },
            shape = RoundedCornerShape(24.dp)
        )
    }

}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CombinedDateTimePickerDialog(
    initialValue: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val initial = runCatching { LocalDateTime.parse(initialValue) }.getOrDefault(LocalDateTime.now())
    val dateState = rememberDatePickerState(initialSelectedDateMillis = initial.toLocalDate().toEpochDay() * 86_400_000L)
    val timeState = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute, is24Hour = false)
    var selectedTab by remember { mutableIntStateOf(0) }
    val configuration = LocalConfiguration.current
    val tabletLayout = configuration.screenWidthDp >= 700
    val wideTabletLayout = configuration.screenWidthDp >= 800
    val dialogWidth = if (tabletLayout) {
        (configuration.screenWidthDp - 64).coerceAtLeast(620).coerceAtMost(900).dp
    } else {
        (configuration.screenWidthDp - 24).coerceAtLeast(280).coerceAtMost(560).dp
    }
    val selectedDate = dateState.selectedDateMillis?.let {
        LocalDate.ofEpochDay(it / 86_400_000L)
    } ?: initial.toLocalDate()
    val dateLabel = selectedDate.format(DateTimeFormatter.ofPattern("EEE, dd MMM yyyy"))
    val timeLabel = LocalTime.of(timeState.hour, timeState.minute).format(DateTimeFormatter.ofPattern("hh:mm a"))
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.width(dialogWidth).heightIn(max = (configuration.screenHeightDp - if (tabletLayout) 64 else 48).coerceAtLeast(420).dp),
            shape = RoundedCornerShape(28.dp),
            color = cardSurfaceColor(),
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Date & time", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Ink)
                        Text("Choose when this entry happened", style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close date and time picker", tint = Muted)
                    }
                }
                if (!wideTabletLayout) Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        color = if (selectedTab == 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        onClick = { selectedTab = 0 }
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("DATE", style = MaterialTheme.typography.labelSmall, color = Muted)
                            Text(dateLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Ink)
                        }
                    }
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        color = if (selectedTab == 1) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        onClick = { selectedTab = 1 }
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("TIME", style = MaterialTheme.typography.labelSmall, color = Muted)
                            Text(timeLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Ink)
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                if (wideTabletLayout) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(Modifier.weight(1.35f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("DATE", style = MaterialTheme.typography.labelMedium, color = Muted, fontWeight = FontWeight.Bold)
                            DatePicker(
                                state = dateState,
                                showModeToggle = false,
                                title = null,
                                headline = null,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("TIME", style = MaterialTheme.typography.labelMedium, color = Muted, fontWeight = FontWeight.Bold)
                            TimePicker(
                                state = timeState,
                                modifier = Modifier.fillMaxWidth(),
                                layoutType = TimePickerLayoutType.Vertical
                            )
                        }
                    }
                } else if (selectedTab == 0) {
                    DatePicker(
                        state = dateState,
                        showModeToggle = false,
                        title = null,
                        headline = null,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Select time", style = MaterialTheme.typography.titleMedium, color = Ink)
                        TimePicker(
                            state = timeState,
                            modifier = Modifier.fillMaxWidth(),
                            layoutType = TimePickerLayoutType.Vertical
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Cancel", color = Muted) }
                    Button(
                        onClick = {
                            onConfirm(LocalDateTime.of(selectedDate, LocalTime.of(timeState.hour, timeState.minute)).toString())
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Green)
                    ) {
                        Text("Apply")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SetupWizard(
    initialName: String,
    dao: TrackPenseDao,
    initialDefaultCurrency: String,
    onDefaultCurrencyChange: (String) -> Unit,
    workbookStatus: String,
    onChooseFolder: () -> Unit,
    onChooseExistingWorkbook: () -> Unit,
    onNameSaved: (String) -> Unit,
    onProfileSaved: () -> Unit,
    onAppLockChange: (Boolean) -> Unit,
    onComplete: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var step by remember { mutableIntStateOf(if (workbookStatus.startsWith("Choose a folder")) 0 else 1) }
    var name by remember { mutableStateOf(initialName) }
    var defaultCurrency by remember { mutableStateOf(initialDefaultCurrency) }
    var accountName by remember { mutableStateOf("") }
    var bank by remember { mutableStateOf("") }
    var opening by remember { mutableStateOf("") }
    var investmentName by remember { mutableStateOf("") }
    var investmentCategory by remember { mutableStateOf("Mutual Fund") }
    var invested by remember { mutableStateOf("") }
    var current by remember { mutableStateOf("") }
    var investmentCurrency by remember { mutableStateOf("INR") }
    var debtName by remember { mutableStateOf("") }
    var debtType by remember { mutableStateOf("Home Loan") }
    var debtTypeExpanded by remember { mutableStateOf(false) }
    var debtDirection by remember { mutableStateOf("I owe") }
    var debtPerson by remember { mutableStateOf("") }
    var debtAmount by remember { mutableStateOf("") }
    var enableLock by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val existingWorkbookImportInProgress = workbookStatus.startsWith("Importing") ||
        workbookStatus.startsWith("Existing workbook selected. Importing")
    val titles = listOf("Connect a workbook", "Your profile", "Bank accounts", "Investments", "Debts", "Security")
    AlertDialog(
        onDismissRequest = {},
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Let's set up TrackPense")
                Text("Step ${step + 1} of 6 · ${titles[step]}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                LinearProgressIndicator(progress = { (step + 1) / 6f }, modifier = Modifier.fillMaxWidth(), color = Green)
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (step) {
                    0 -> {
                        Text("Start by choosing where your financial data will live.")
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Use an existing workbook", fontWeight = FontWeight.SemiBold)
                                Text("Connect your TrackPense Excel file. The app will restore your profile name, transactions, accounts, investments, assets, debts and recurring schedules. No additional setup steps are required.", color = Muted, style = MaterialTheme.typography.bodySmall)
                                OutlinedButton(onClick = onChooseExistingWorkbook, modifier = Modifier.fillMaxWidth()) {
                                    Icon(Icons.Default.FolderOpen, null); Spacer(Modifier.width(8.dp)); Text("Connect existing workbook")
                                }
                            }
                        }
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Create a new workbook", fontWeight = FontWeight.SemiBold)
                                Text("Choose a folder for a new Excel workbook, then continue through the profile and optional account, investment, debt and security steps.", color = Muted, style = MaterialTheme.typography.bodySmall)
                                Button(onClick = { onChooseFolder(); step = 1; message = "" }, modifier = Modifier.fillMaxWidth()) {
                                    Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Create new workbook")
                                }
                            }
                        }
                        if (workbookStatus.startsWith("Importing") || workbookStatus.startsWith("Workbook sync failed")) {
                            Text(workbookStatus, color = if (workbookStatus.startsWith("Workbook sync failed")) Red else Green, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    1 -> {
                        Text("What should we call you? This name will appear in the app and be saved in your workbook.")
                        OutlinedTextField(name, { name = it; message = "" }, label = { Text("Your name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Text("Choose your default currency. All dashboard totals and reports will use this currency.", color = Muted, style = MaterialTheme.typography.bodySmall)
                        CurrencyField(defaultCurrency, { defaultCurrency = it })
                        if (message.isNotBlank()) Text(message, color = Red, style = MaterialTheme.typography.bodySmall)
                    }
                    2 -> {
                        Text("Add your accounts and opening balances. You can add more later.")
                        OutlinedTextField(accountName, { accountName = it }, label = { Text("Account name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(bank, { bank = it }, label = { Text("Bank / institution (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(opening, { opening = it }, label = { Text("Opening balance (₹)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedButton(onClick = {
                            val amount = opening.toDoubleOrNull() ?: 0.0
                            if (accountName.isNotBlank()) scope.launch {
                                val stamp = LocalDateTime.now().toString()
                                dao.insertAccount(AccountEntity(accountId = UUID.randomUUID().toString(), accountName = accountName.trim(), institution = bank.trim(), accountType = "bank", openingBalance = amount, createdAt = stamp, updatedAt = stamp))
                                accountName = ""; bank = ""; opening = ""; message = "Account added."
                            } else message = "Enter an account name."
                        }, modifier = Modifier.fillMaxWidth()) { Text("Add account") }
                        if (message.isNotBlank()) Text(message, color = Green, style = MaterialTheme.typography.bodySmall)
                    }
                    3 -> {
                        Text("Add investments you already hold. You can skip this if you want to start later.")
                        OutlinedTextField(investmentName, { investmentName = it }, label = { Text("Investment / fund name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(investmentCategory, { investmentCategory = it }, label = { Text("Category") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        CurrencyField(investmentCurrency, { investmentCurrency = it })
                        OutlinedTextField(invested, { invested = it }, label = { Text("Amount invested ($investmentCurrency)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(current, { current = it }, label = { Text("Current value ($investmentCurrency)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedButton(onClick = {
                            val principal = invested.toDoubleOrNull()
                            val value = current.toDoubleOrNull() ?: principal
                            if (investmentName.isNotBlank() && principal != null && value != null) scope.launch {
                                val stamp = LocalDateTime.now().toString()
                                val holding = InvestmentEntity(name = investmentName.trim(), category = investmentCategory.ifBlank { "Other" }, initialInvestedAmount = principal, currentValue = value, currency = investmentCurrency, createdAt = stamp, updatedAt = stamp)
                                dao.insertInvestment(holding)
                                dao.insertInvestmentValuation(InvestmentValuationEntity(investmentId = holding.investmentId, asOnDate = LocalDate.now().toString(), value = value, currency = investmentCurrency, createdAt = stamp))
                                investmentName = ""; invested = ""; current = ""; message = "Investment added."
                            } else message = "Enter a name and valid invested/current values."
                        }, modifier = Modifier.fillMaxWidth()) { Text("Add investment") }
                        if (message.isNotBlank()) Text(message, color = Green, style = MaterialTheme.typography.bodySmall)
                    }
                    4 -> {
                        Text("Add loans or money owed to you.")
                        OutlinedTextField(debtName, { debtName = it }, label = { Text("Debt name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        ExposedDropdownMenuBox(expanded = debtTypeExpanded, onExpandedChange = { debtTypeExpanded = it }) {
                            OutlinedTextField(debtType, {}, readOnly = true, label = { Text("Debt type") }, leadingIcon = { Icon(categoryIcon(debtType), null) }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(debtTypeExpanded) }, modifier = Modifier.menuAnchor().fillMaxWidth())
                            ExposedDropdownMenu(
                            modifier = Modifier.exposedDropdownSize(matchTextFieldWidth = true).heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                            expanded = debtTypeExpanded,
                            onDismissRequest = { debtTypeExpanded = false },
                            shape = RoundedCornerShape(18.dp),
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 5.dp,
                            shadowElevation = 8.dp
                        ) {
                                listOf("Home Loan", "Auto Loan", "Vehicle Loan", "Personal Loan", "Education Loan", "Business Loan", "Credit Card", "Money Lent", "Other").forEach { item -> DropdownMenuItem(text = { Text(item, color = MaterialTheme.colorScheme.onSurface) }, colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.onSurface), onClick = { debtType = item; debtTypeExpanded = false }) }
                            }
                        }
                        Text("Direction", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = debtDirection == "I owe", onClick = { debtDirection = "I owe" }, label = { Text("I owe") })
                            FilterChip(selected = debtDirection == "Owed to me", onClick = { debtDirection = "Owed to me" }, label = { Text("Owed to me") })
                        }
                        OutlinedTextField(debtPerson, { debtPerson = it }, label = { Text("Person / institution (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(debtAmount, { debtAmount = it }, label = { Text("Outstanding amount (₹)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedButton(onClick = {
                            val amount = debtAmount.toDoubleOrNull()
                            if (debtName.isNotBlank() && amount != null && amount >= 0) scope.launch {
                                val stamp = LocalDateTime.now().toString()
                                val debt = DebtEntity(title = debtName.trim(), direction = debtDirection, debtType = debtType, personOrInstitution = debtPerson.trim(), originalAmount = amount, outstandingAmount = amount, startDate = LocalDate.now().toString(), createdAt = stamp, updatedAt = stamp)
                                dao.insertDebt(debt)
                                dao.insertDebtValuation(DebtValuationEntity(debtId = debt.debtId, asOnDate = LocalDate.now().toString(), outstandingAmount = amount, createdAt = stamp))
                                debtName = ""; debtPerson = ""; debtAmount = ""; message = "Debt added."
                            } else message = "Enter a debt name and valid amount."
                        }, modifier = Modifier.fillMaxWidth()) { Text("Add debt") }
                        if (message.isNotBlank()) Text(message, color = Green, style = MaterialTheme.typography.bodySmall)
                    }
                    5 -> {
                        Text("Optional: protect TrackPense with your phone's screen lock PIN, pattern or biometrics.")
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Enable app lock", fontWeight = FontWeight.SemiBold)
                                Text("Uses your Android device security", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                            }
                            Switch(checked = enableLock, onCheckedChange = { enableLock = it })
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (step > 1) TextButton(onClick = { step--; message = "" }) { Text("Back") }
                if (step != 0 || !existingWorkbookImportInProgress) {
                    Button(onClick = {
                        if (step == 0) {
                            message = "Choose an existing workbook or create a new one."
                        } else if (step == 1) {
                            if (name.isBlank()) message = "Your name is required."
                            else {
                                onNameSaved(name.trim())
                                onDefaultCurrencyChange(defaultCurrency)
                                onProfileSaved()
                                step++
                                message = ""
                            }
                        } else if (step < 5) { step++; message = "" }
                        else { onAppLockChange(enableLock); onComplete() }
                    }) { Text(if (step == 5) "Finish" else "Continue") }
                }
            }
        },
        dismissButton = {
            if (step in 2..4) TextButton(onClick = { step++; message = "" }) { Text("Skip") }
            else if (step == 5) TextButton(onClick = { enableLock = false; onAppLockChange(false); onComplete() }) { Text("Skip") }
        },
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface
    )
}

@Composable
private fun LockScreen(onUnlock: () -> Unit) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Icons.Default.Lock, null, tint = Green, modifier = Modifier.size(52.dp))
        Spacer(Modifier.height(16.dp))
        Text("TrackPense is locked", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Verify your device to view your financial information.", color = Muted)
        Spacer(Modifier.height(18.dp))
        Button(onClick = onUnlock) { Text("Unlock with device security") }
    }
}
@Composable
private fun SettingsRow(icon: ImageVector, title: String, subtitle: String, status: String) {
    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = cardSurfaceColor())) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = Green)
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(subtitle, color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            Text(status, color = Muted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun EmptyState(title: String, subtitle: String) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = cardSurfaceColor())) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.Inbox, null, tint = Green, modifier = Modifier.size(30.dp))
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Muted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TransactionDialog(
    accounts: List<AccountEntity>, holdings: List<InvestmentEntity> = emptyList(), onDismiss: () -> Unit,
    onSave: (String, Double, String, String, String, String, String, String, String?, String, String) -> Unit,
    initial: TransactionEntity? = null
) {
    var type by remember { mutableStateOf(initial?.transactionType ?: "expense") }
    var amount by remember { mutableStateOf(initial?.amount?.toString() ?: "") }
    var currency by remember { mutableStateOf(initial?.currency ?: accounts.firstOrNull { it.accountName == (initial?.accountName ?: accounts.firstOrNull()?.accountName) }?.currency ?: "INR") }
    var currencyExpanded by remember { mutableStateOf(false) }
    var category by remember { mutableStateOf(initial?.let { tx ->
        holdings.firstOrNull { it.investmentId == tx.investmentId }?.category
            ?: tx.category.takeIf { tx.transactionType != "investment" || it in transactionCategories("investment") }
            ?: transactionCategories("investment").first()
    } ?: "Food & Dining") }
    var customCategory by remember { mutableStateOf("") }
    var account by remember { mutableStateOf(initial?.accountName ?: accounts.firstOrNull()?.accountName ?: "Cash") }
    var externalTransfer by remember { mutableStateOf(initial?.notes?.contains("· External ·") == true) }
    var target by remember { mutableStateOf(initial?.takeIf { it.transactionType == "transfer" }?.notes?.substringAfter("To: ")?.substringBefore(" · ") ?: accounts.getOrNull(1)?.accountName ?: "") }
    var note by remember { mutableStateOf(initial?.takeIf { it.transactionType == "transfer" }?.notes?.substringAfter(" · ", "") ?: initial?.notes.orEmpty()) }
    var dateTime by remember {
        mutableStateOf(
            LocalDateTime.of(
                runCatching { LocalDate.parse(initial?.transactionDate) }.getOrDefault(LocalDate.now()),
                runCatching { LocalTime.parse(initial?.transactionTime?.take(5) ?: LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))) }.getOrDefault(LocalTime.now())
            ).toString()
        )
    }
    var categoryExpanded by remember { mutableStateOf(false) }
    var accountExpanded by remember { mutableStateOf(false) }
    var targetExpanded by remember { mutableStateOf(false) }
    var showDateTimePicker by remember { mutableStateOf(false) }
    var selectedInvestmentId by remember(initial?.transactionId, holdings) { mutableStateOf(initial?.investmentId ?: CREATE_NEW_INVESTMENT_ID) }
    var newHoldingName by remember(initial?.transactionId) { mutableStateOf(if (initial?.investmentId != null) initial.merchantOrPayee else "") }
    var holdingExpanded by remember { mutableStateOf(false) }

    val categories = transactionCategories(type)
    LaunchedEffect(type) {
        if (category !in categories) {
            category = categories.first()
            customCategory = ""
            if (type != "investment") selectedInvestmentId = CREATE_NEW_INVESTMENT_ID
        }
    }
    val selectedHolding = holdings.firstOrNull { it.investmentId == selectedInvestmentId }
    val creatingNewHolding = type == "investment" && selectedInvestmentId == CREATE_NEW_INVESTMENT_ID
    val resolvedCategory = if (type == "investment") category else if (category == "Other") customCategory.trim() else category
    val validAmount = amount.toDoubleOrNull()?.let { it > 0 } == true
    val validDate = runCatching { LocalDateTime.parse(dateTime) }.isSuccess
    val validAccount = account.isNotBlank() && (type != "transfer" || (target.isNotBlank() && (externalTransfer || target != account)))

    if (showDateTimePicker) {
        CombinedDateTimePickerDialog(
            initialValue = dateTime,
            onDismiss = { showDateTimePicker = false },
            onConfirm = { dateTime = it; showDateTimePicker = false }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (initial == null) "Add transaction" else "Update transaction", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(if (initial == null) "Record money moving in or out" else "Edit the transaction details", style = MaterialTheme.typography.bodySmall, color = Muted)
            }
        },
        text = {
            Column(Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    listOf(
                        listOf("expense", "income"),
                        listOf("transfer", "investment")
                    ).forEach { rowKinds ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowKinds.forEach { kind ->
                                val selected = type == kind
                                val label = when (kind) {
                                    "expense" -> "Expense"
                                    "income" -> "Income"
                                    "transfer" -> "Transfer"
                                    else -> "Investment"
                                }
                                val icon = when (kind) {
                                    "expense" -> Icons.Default.ArrowUpward
                                    "income" -> Icons.Default.ArrowDownward
                                    "transfer" -> Icons.Default.SwapHoriz
                                    else -> Icons.Default.TrendingUp
                                }
                                Surface(
                                    onClick = { type = kind },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) transactionTypeColor(kind).copy(alpha = .13f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .35f),
                                    border = BorderStroke(
                                        width = if (selected) 1.dp else 0.dp,
                                        color = if (selected) transactionTypeColor(kind).copy(alpha = .55f) else Color.Transparent
                                    )
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 11.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(icon, contentDescription = null, tint = if (selected) transactionTypeColor(kind) else Muted, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(7.dp))
                                        Text(label, color = if (selected) transactionTypeColor(kind) else MaterialTheme.colorScheme.onSurface, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
                if (type == "investment") {
                    Text(
                        "Investment contribution",
                        color = Green,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = if (MaterialTheme.colorScheme.background == Color.Black) Sage.copy(alpha = .72f) else Color(0xFFF5F7FB))
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("AMOUNT", color = Green, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        ExposedDropdownMenuBox(expanded = currencyExpanded, onExpandedChange = { currencyExpanded = it }) {
                            OutlinedTextField(
                                value = currency, onValueChange = {}, readOnly = true, label = { Text("Currency") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(currencyExpanded) },
                                modifier = Modifier.menuAnchor().fillMaxWidth(), shape = RoundedCornerShape(12.dp), singleLine = true
                            )
                            ExposedDropdownMenu(
                            modifier = Modifier.exposedDropdownSize(matchTextFieldWidth = true).heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                            expanded = currencyExpanded,
                            onDismissRequest = { currencyExpanded = false },
                            shape = RoundedCornerShape(18.dp),
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 5.dp,
                            shadowElevation = 8.dp
                        ) {
                                CurrencyRates.supported.forEach { item ->
                                    DropdownMenuItem(text = { Text("${item.code} · ${item.name}") }, onClick = { currency = item.code; currencyExpanded = false })
                                }
                            }
                        }
                        OutlinedTextField(
                            value = amount,
                            onValueChange = { amount = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            placeholder = { Text("0") },
                            leadingIcon = { Text(CurrencyRates.supported.firstOrNull { it.code == currency }?.symbol ?: currency, fontWeight = FontWeight.SemiBold) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            textStyle = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = when { amount.length > 13 -> 18.sp; amount.length > 10 -> 21.sp; amount.length > 7 -> 24.sp; else -> 30.sp }
                            ),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Green.copy(alpha = .65f), unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                focusedContainerColor = if (MaterialTheme.colorScheme.background == Color.Black) MaterialTheme.colorScheme.surfaceVariant else Color.White,
                                unfocusedContainerColor = if (MaterialTheme.colorScheme.background == Color.Black) MaterialTheme.colorScheme.surfaceVariant else Color.White
                            )
                        )
                    }
                }
                if (type == "investment") {
                    Text("Select an existing investment or create a new holding. Transactions are linked by investment ID.", color = Green, style = MaterialTheme.typography.labelMedium)
                    ExposedDropdownMenuBox(expanded = holdingExpanded, onExpandedChange = { holdingExpanded = it }) {
                        OutlinedTextField(selectedHolding?.name ?: if (creatingNewHolding) "Create new holding" else "Choose holding", {}, readOnly = true,
                            label = { Text("Investment holding") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(holdingExpanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth(), shape = RoundedCornerShape(15.dp), singleLine = true)
                        ExposedDropdownMenu(expanded = holdingExpanded, onDismissRequest = { holdingExpanded = false },
                            modifier = Modifier.exposedDropdownSize(matchTextFieldWidth = true).heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                            shape = RoundedCornerShape(18.dp), containerColor = MaterialTheme.colorScheme.surface) {
                            DropdownMenuItem(text = { Text("+ Create new holding") }, onClick = { selectedInvestmentId = CREATE_NEW_INVESTMENT_ID; newHoldingName = ""; holdingExpanded = false })
                            holdings.filterNot { it.isArchived }.forEach { holding ->
                                DropdownMenuItem(text = { Column { Text(holding.name); Text(holding.category + " · " + holding.currency, color = Muted, style = MaterialTheme.typography.bodySmall) } },
                                    onClick = { selectedInvestmentId = holding.investmentId; category = holding.category; currency = holding.currency; newHoldingName = holding.name; holdingExpanded = false })
                            }
                        }
                    }
                    if (creatingNewHolding) {
                        ExposedDropdownMenuBox(expanded = categoryExpanded, onExpandedChange = { categoryExpanded = it }) {
                            OutlinedTextField(category, {}, readOnly = true, label = { Text("Investment type") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(categoryExpanded) },
                                modifier = Modifier.menuAnchor().fillMaxWidth(), shape = RoundedCornerShape(15.dp), singleLine = true)
                            ExposedDropdownMenu(expanded = categoryExpanded, onDismissRequest = { categoryExpanded = false },
                                modifier = Modifier.exposedDropdownSize(matchTextFieldWidth = true).heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                                shape = RoundedCornerShape(18.dp), containerColor = MaterialTheme.colorScheme.surface) {
                                categories.forEach { item -> DropdownMenuItem(
                                    text = { Row(verticalAlignment = Alignment.CenterVertically) { Icon(categoryIcon(item), null, tint = Green); Spacer(Modifier.width(10.dp)); Text(item) } },
                                    onClick = { category = item; categoryExpanded = false }
                                ) }
                            }
                        }
                        OutlinedTextField(newHoldingName, { newHoldingName = it }, label = { Text("New holding name") },
                            placeholder = { Text("e.g. HDFC Nifty 50 Index Fund") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp), singleLine = true)
                    }
                } else {
                    ExposedDropdownMenuBox(expanded = categoryExpanded, onExpandedChange = { categoryExpanded = it }) {
                        OutlinedTextField(category, {}, readOnly = true, label = { Text("Category") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(categoryExpanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth(), shape = RoundedCornerShape(15.dp), singleLine = true)
                        ExposedDropdownMenu(
                            modifier = Modifier.exposedDropdownSize(matchTextFieldWidth = true).heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                            expanded = categoryExpanded,
                            onDismissRequest = { categoryExpanded = false },
                            shape = RoundedCornerShape(18.dp),
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 5.dp,
                            shadowElevation = 8.dp
                        ) {
                            categories.forEach { item -> DropdownMenuItem(text = { Row(verticalAlignment = Alignment.CenterVertically) { Icon(categoryIcon(item), null, tint = Green); Spacer(Modifier.width(10.dp)); Text(item) } }, colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.onSurface), onClick = { category = item; categoryExpanded = false }) }
                        }
                    }
                    if (category == "Other") OutlinedTextField(customCategory, { customCategory = it }, label = { Text("Custom category") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp), singleLine = true)
                }
                ExposedDropdownMenuBox(expanded = accountExpanded, onExpandedChange = { accountExpanded = it }) {
                    OutlinedTextField(account, {}, readOnly = true, label = { Text(if (type == "transfer") "From account" else "Account") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(accountExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth(), shape = RoundedCornerShape(15.dp), singleLine = true)
                    ExposedDropdownMenu(
                            modifier = Modifier.exposedDropdownSize(matchTextFieldWidth = true).heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                            expanded = accountExpanded,
                            onDismissRequest = { accountExpanded = false },
                            shape = RoundedCornerShape(18.dp),
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 5.dp,
                            shadowElevation = 8.dp
                        ) {
                        accounts.forEach { item -> DropdownMenuItem(text = { Text(item.accountName) }, colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.onSurface), onClick = { account = item.accountName; currency = item.currency; accountExpanded = false }) }
                    }
                }
                if (type == "transfer") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(false to "My account", true to "Someone else").forEach { (external, label) ->
                            FilterChip(selected = externalTransfer == external, onClick = { externalTransfer = external; target = if (external) target.takeIf { it.isNotBlank() && accounts.none { a -> a.accountName == it } } ?: "" else accounts.firstOrNull { it.accountName != account }?.accountName.orEmpty() }, label = { Text(label) })
                        }
                    }
                    if (externalTransfer) {
                        OutlinedTextField(target, { target = it }, label = { Text("Recipient name") }, placeholder = { Text("e.g. Dad") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp), singleLine = true)
                        Text("External transfers reduce your remaining money but are not counted as expenses.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    } else {
                        ExposedDropdownMenuBox(expanded = targetExpanded, onExpandedChange = { targetExpanded = it }) {
                            OutlinedTextField(target, {}, readOnly = true, label = { Text("To your account") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(targetExpanded) }, modifier = Modifier.menuAnchor().fillMaxWidth(), shape = RoundedCornerShape(15.dp), singleLine = true)
                            ExposedDropdownMenu(
                            modifier = Modifier.exposedDropdownSize(matchTextFieldWidth = true).heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                            expanded = targetExpanded,
                            onDismissRequest = { targetExpanded = false },
                            shape = RoundedCornerShape(18.dp),
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 5.dp,
                            shadowElevation = 8.dp
                        ) {
                                accounts.filter { it.accountName != account }.forEach { item -> DropdownMenuItem(text = { Text(item.accountName) }, colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.onSurface), onClick = { target = item.accountName; targetExpanded = false }) }
                            }
                        }
                        if (accounts.size < 2) Text("Add another account to transfer between your own accounts.", color = Red, style = MaterialTheme.typography.bodySmall)
                    }
                }
                OutlinedTextField(
                    value = runCatching { LocalDateTime.parse(dateTime).format(DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a")) }.getOrDefault(dateTime),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Transaction date & time") },
                    trailingIcon = {
                        IconButton(onClick = { showDateTimePicker = true }) {
                            Icon(Icons.Default.Event, contentDescription = "Choose date and time", tint = Green)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(15.dp),
                    singleLine = true,
                    isError = !validDate
                )
                OutlinedTextField(note, { note = it }, label = { Text("Note (optional)") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp), maxLines = 2)
            }
        },
        confirmButton = {
            Button(onClick = { if (validAmount && validDate && validAccount && resolvedCategory.isNotBlank() && (type != "investment" || selectedInvestmentId != null) && (!creatingNewHolding || newHoldingName.isNotBlank())) onSave(type, amount.toDouble(), resolvedCategory, account, if (type == "transfer" && externalTransfer) "External: $target" else target, note, LocalDateTime.parse(dateTime).toLocalDate().toString(), currency, if (type == "investment") selectedInvestmentId else null, if (type == "investment") (selectedHolding?.name ?: newHoldingName.trim()) else "", LocalDateTime.parse(dateTime).toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm"))) },
                enabled = validAmount && validDate && validAccount && resolvedCategory.isNotBlank() && (type != "investment" || selectedInvestmentId != null) && (!creatingNewHolding || newHoldingName.isNotBlank()), shape = RoundedCornerShape(14.dp)) {
                Text(if (initial == null) "Save transaction" else "Save changes")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        containerColor = cardSurfaceColor()
    )
}
@Composable
private fun AccountDialog(onDismiss: () -> Unit, onSave: (String, String, Double) -> Unit) {
    var name by remember { mutableStateOf("") }
    var bank by remember { mutableStateOf("") }
    var opening by remember { mutableStateOf("0") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add account") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Account name") }, singleLine = true)
                OutlinedTextField(bank, { bank = it }, label = { Text("Bank / institution") }, singleLine = true)
                OutlinedTextField(opening, { opening = it }, label = { Text("Opening balance (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
            }
        },
        confirmButton = {
            Button(onClick = { val value = opening.toDoubleOrNull(); if (name.isNotBlank() && value != null) onSave(name, bank, value) }) { Text("Add account") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private fun transferNotes(target: String, note: String): String = if (target.startsWith("External:")) "To: ${target.removePrefix("External:").trim()} · External · $note" else "To: $target · $note"

private fun transferDestination(notes: String): String =
    Regex("To:\\s*(.*?)\\s*(?:·|$)").find(notes)?.groupValues?.getOrNull(1)?.trim().orEmpty()

private fun moneyFormat(currencyCode: String = activeDefaultCurrency): NumberFormat = NumberFormat.getCurrencyInstance(Locale.getDefault()).apply {
    currency = runCatching { Currency.getInstance(currencyCode) }.getOrDefault(Currency.getInstance("INR"))
    maximumFractionDigits = if (currencyCode in setOf("JPY", "KRW", "IDR", "VND")) 0 else 2
}
