package com.trackpense.app

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.poi.ss.usermodel.Cell
import org.apache.poi.ss.usermodel.CellType
import org.apache.poi.ss.usermodel.DataFormatter
import org.apache.poi.ss.usermodel.DateUtil
import org.apache.poi.ss.usermodel.Row
import org.apache.poi.ss.usermodel.Workbook
import org.apache.poi.ss.usermodel.WorkbookFactory
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.security.MessageDigest
import java.time.LocalDateTime
import java.util.UUID
import java.time.ZoneId

data class WorkbookSyncResult(
    val importedTransactions: Int,
    val importedAccounts: Int,
    val importedAssets: Int,
    val conflicts: Int,
    val message: String
)

/**
 * Two-way XLSX bridge. Room remains the app's working database.
 * IDs and snapshots are stored in extra columns so normal user-facing columns stay intact.
 */
object WorkbookSync {
    // Android does not provide the StAX implementation expected by Apache POI.
    // Register the Aalto implementation bundled with poi-android before POI
    // initializes ZipMarshaller / OPC package marshalling classes.
    init {
        System.setProperty(
            "org.apache.poi.javax.xml.stream.XMLInputFactory",
            "com.fasterxml.aalto.stax.InputFactoryImpl"
        )
        System.setProperty(
            "org.apache.poi.javax.xml.stream.XMLOutputFactory",
            "com.fasterxml.aalto.stax.OutputFactoryImpl"
        )
        System.setProperty(
            "org.apache.poi.javax.xml.stream.XMLEventFactory",
            "com.fasterxml.aalto.stax.EventFactoryImpl"
        )
    }

    private const val FILE_NAME = "TrackPense Finance Tracker.xlsx"
    private val formatter = DataFormatter()

    suspend fun sync(context: Context, treeUri: Uri, dao: TrackPenseDao, isFile: Boolean = false): Result<WorkbookSyncResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val folder = if (isFile) null else DocumentFile.fromTreeUri(context, treeUri)
                if (!isFile) {
                    requireNotNull(folder) { "The selected folder is no longer available. Select it again in Settings." }
                    require(folder.isDirectory) { "The selected location is not a folder." }
                }
                var file = if (isFile) DocumentFile.fromSingleUri(context, treeUri) else folder!!.findFile(FILE_NAME)
                if (isFile) require(file != null && file!!.exists()) { "The selected workbook could not be found." }
                val isNewWorkbook = file == null
                val workbook = if (isNewWorkbook) {
                    XSSFWorkbook().also { createTemplate(it) }
                } else {
                    val input = context.contentResolver.openInputStream(file!!.uri)
                        ?: error("Could not read the Excel workbook. Check file access.")
                    input.use { WorkbookFactory.create(it) }
                }

                workbook.use { book ->
                    ensureSheets(book)
                    val profileSheet = book.getSheet("Profile") ?: book.createSheet("Profile")
                    val profileRow = profileSheet.getRow(0) ?: profileSheet.createRow(0)
                    val storedName = profileRow.getCell(1)?.toString()?.trim().orEmpty()
                    val profilePrefs = context.getSharedPreferences("trackpense", Context.MODE_PRIVATE)
                    val localName = profilePrefs.getString("profile_name", "")?.trim().orEmpty()
                    if (storedName.isNotBlank()) {
                        profilePrefs.edit().putString("profile_name", storedName).apply()
                    } else if (localName.isNotBlank()) {
                        profileRow.createCell(0).setCellValue("User Name")
                        profileRow.createCell(1).setCellValue(localName)
                    }
                    val transactionSheet = book.getSheet("Transactions")
                    val accountSheet = book.getSheet("Accounts")
                    val transferSheet = book.getSheet("Transfers")
                    migrateAndRemoveDuplicateAccountSheet(book)
                    var importedTransactions = 0
                    var importedAccounts = 0
                    var importedAssets = 0
                    var conflicts = 0
                    val conflictIds = mutableSetOf<String>()

                    // A newly created workbook is an export destination, never an import source.
                    // Skipping import/conflict detection here prevents template metadata or mirrored
                    // account tabs from being mistaken for concurrent edits to local records.
                    if (!isNewWorkbook) {
                    val deletedAccountIds = dao.deletedAccountIds().toSet()
                    for (index in accountSheet.lastRowNum downTo 3) {
                        val row = accountSheet.getRow(index) ?: continue
                        if (row.string(7) in deletedAccountIds) {
                            accountSheet.removeRow(row)
                            if (index < accountSheet.lastRowNum) accountSheet.shiftRows(index + 1, accountSheet.lastRowNum, -1)
                        }
                    }
                    // Keep deleted IDs as tombstones so old workbook rows cannot resurrect them.
                    val deletedIds = dao.deletedTransactionIds().toSet()
                    fun removeDeletedRows(sheet: org.apache.poi.ss.usermodel.Sheet, idColumn: Int) {
                        for (index in sheet.lastRowNum downTo 3) {
                            val row = sheet.getRow(index) ?: continue
                            if (row.string(idColumn) in deletedIds) {
                                sheet.removeRow(row)
                                if (index < sheet.lastRowNum) sheet.shiftRows(index + 1, sheet.lastRowNum, -1)
                            }
                        }
                    }
                    removeDeletedRows(transactionSheet, 14)
                    removeDeletedRows(transferSheet, 7)
                    removeDeletedRows(book.getSheet("Investments"), 11)

                    val localTransactions = dao.allTransactions().associateBy { it.transactionId }.toMutableMap()
                    val localAccounts = dao.allAccounts().associateBy { it.accountId }.toMutableMap()
                    // Accounts is the canonical import source. Bank Account Master is a mirrored export/report tab;
                    // importing both copies can count the same account as multiple conflicts.
                    listOf(accountSheet).forEach { sourceSheet ->
                        for (rowIndex in 3..sourceSheet.lastRowNum) {
                            val row = sourceSheet.getRow(rowIndex) ?: continue
                            val name = row.string(0)
                            if (name.isBlank()) continue
                            val id = row.string(7).ifBlank { localAccounts.values.firstOrNull { it.accountName.equals(name, true) }?.accountId ?: UUID.randomUUID().toString() }
                            if (id in deletedAccountIds) { sourceSheet.removeRow(row); continue }
                            val stamp = row.string(8)
                            val snapshot = row.string(9)
                            val currentHash = hash(listOf(name, row.string(1), row.string(2), row.string(3), row.string(4), row.string(5), row.string(6)))
                            if (row.string(7).isBlank()) { row.text(7, id); row.text(8, LocalDateTime.now().toString()); row.text(9, currentHash) }
                            val old = localAccounts[id]
                            val changedInWorkbook = snapshot.isNotBlank() && snapshot != currentHash
                            if (changedInWorkbook && old != null && old.updatedAt > stamp) {
                                conflicts++; conflictIds.add(id); continue
                            }
                            if (old == null || changedInWorkbook) {
                                val now = LocalDateTime.now().toString()
                                val item = AccountEntity(accountId = id, accountName = name, institution = row.string(1),
                                    accountType = row.string(2).ifBlank { "bank" }, currency = row.string(3).ifBlank { "INR" },
                                    openingBalance = row.number(4), isActive = true, createdAt = old?.createdAt ?: now,
                                    updatedAt = now, notes = row.string(6))
                                dao.insertAccount(item)
                                row.text(8, now); row.text(9, currentHash)
                                localAccounts[id] = item
                                importedAccounts++
                            }
                        }
                    }

                    // Transactions include every type. R stores type and S stores linked investment ID; O:Q remain sync metadata.
                    for (rowIndex in 3..transactionSheet.lastRowNum) {
                        val row = transactionSheet.getRow(rowIndex) ?: continue
                        val date = row.date(0)
                        val category = row.string(4)
                        val accountName = row.string(8)
                        val income = row.number(6)
                        val expense = row.number(7)
                        val typeFromColumns = row.string(17).ifBlank { if (income > 0.0) "income" else "expense" }
                        // T is the canonical amount for every transaction type; fall back to legacy columns.
                        val transactionAmount = row.number(19).takeIf { it > 0.0 } ?: when (typeFromColumns) {
                            "income" -> income
                            else -> expense
                        }
                        if (date.isBlank() || transactionAmount <= 0.0) continue
                        val id = row.string(14).ifBlank {
                            localTransactions.values.firstOrNull {
                                it.transactionDate == date && it.transactionType == typeFromColumns &&
                                    it.amount == transactionAmount &&
                                    it.accountName.equals(accountName, true) && it.category.equals(category, true)
                            }?.transactionId ?: UUID.randomUUID().toString()
                        }
                        val stamp = row.string(15)
                        val snapshot = row.string(16)
                        val values = transactionValues(row)
                        val currentHash = hash(values)
                        if (row.string(14).isBlank()) {
                            row.text(14, id); row.text(15, LocalDateTime.now().toString()); row.text(16, currentHash)
                        }
                        val old = localTransactions[id]
                        val changedInWorkbook = snapshot.isNotBlank() && snapshot != currentHash
                        if (changedInWorkbook && old != null && old.updatedAt > stamp) {
                            conflicts++
                            conflictIds.add(id)
                            continue
                        }
                        if (old == null || changedInWorkbook) {
                            val now = LocalDateTime.now().toString()
                            val item = TransactionEntity(
                                transactionId = id,
                                transactionDate = date,
                                transactionTime = "12:00:00",
                                createdAt = old?.createdAt ?: now,
                                updatedAt = now,
                                transactionType = typeFromColumns,
                                amount = transactionAmount,
                                accountId = localAccounts.values.firstOrNull { it.accountName == accountName }?.accountId ?: "default",
                                accountName = accountName.ifBlank { "Cash" },
                                category = category.ifBlank { "Other" },
                                subcategory = row.string(5),
                                merchantOrPayee = row.string(3),
                                paymentMethod = row.string(9),
                                description = row.string(3),
                                notes = row.string(12),
                                referenceNumber = row.string(13),
                                investmentId = row.string(18).ifBlank { null },
                                isRecurring = row.string(11).equals("yes", true) || row.string(11).equals("true", true),
                                source = "workbook",
                                synced = true
                            )
                            dao.insertTransaction(item)
                            row.text(15, now)
                            row.text(16, currentHash)
                            localTransactions[id] = item
                            importedTransactions++
                        }
                    }

                    // Transfers use their own tab and are represented in the app as transfer transactions.
                    for (rowIndex in 3..transferSheet.lastRowNum) {
                        val row = transferSheet.getRow(rowIndex) ?: continue
                        val date = row.date(0)
                        val from = row.string(1)
                        val to = row.string(2)
                        val amount = row.number(3)
                        if (date.isBlank() || amount <= 0.0) continue
                        val id = row.string(7).ifBlank {
                            localTransactions.values.firstOrNull {
                                it.transactionType == "transfer" && it.transactionDate == date &&
                                    it.accountName.equals(from, true) && it.amount == amount && it.notes.contains(to, true)
                            }?.transactionId ?: UUID.randomUUID().toString()
                        }
                        val stamp = row.string(8)
                        val snapshot = row.string(9)
                        val values = listOf(date, from, to, amount.toString(), row.string(4), row.string(5), row.string(6))
                        val changed = snapshot.isNotBlank() && snapshot != hash(values)
                        if (row.string(7).isBlank()) {
                            row.text(7, id); row.text(8, LocalDateTime.now().toString()); row.text(9, hash(values))
                        }
                        val old = localTransactions[id]
                        if (changed && old != null && old.updatedAt > stamp) {
                            conflicts++
                            conflictIds.add(id)
                            continue
                        }
                        if (old == null || changed) {
                            val now = LocalDateTime.now().toString()
                            val item = TransactionEntity(
                                transactionId = id, transactionDate = date, transactionTime = "12:00:00",
                                createdAt = old?.createdAt ?: now, updatedAt = now,
                                transactionType = "transfer", amount = amount,
                                accountId = localAccounts.values.firstOrNull { it.accountName == from }?.accountId ?: "default",
                                accountName = from, category = row.string(5).ifBlank { "Transfer" },
                                notes = "To: $to · " + row.string(6), referenceNumber = row.string(5),
                                source = "workbook", synced = true
                            )
                            dao.insertTransaction(item)
                            row.text(8, now)
                            row.text(9, hash(values))
                            localTransactions[id] = item
                            importedTransactions++
                        }
                    }

                    // Import investment contributions and redemptions from the Investments tab.
                    val investmentSheet = book.getSheet("Investments")
                    for (rowIndex in 3..investmentSheet.lastRowNum) {
                        val row = investmentSheet.getRow(rowIndex) ?: continue
                        val date = row.date(0)
                        val name = row.string(1)
                        val contribution = row.number(5)
                        val redemption = row.number(6)
                        if (date.isBlank() || (contribution <= 0.0 && redemption <= 0.0)) continue
                        val id = row.string(11).ifBlank {
                            localTransactions.values.firstOrNull {
                                it.transactionType == "investment" && it.transactionDate == date &&
                                    it.amount == (if (contribution > 0.0) contribution else redemption) &&
                                    it.category.equals(name, true)
                            }?.transactionId ?: UUID.randomUUID().toString()
                        }
                        val stamp = row.string(12)
                        val snapshot = row.string(13)
                        val values = listOf(row.string(0),row.string(1),row.string(2),row.string(3),row.string(4),
                            row.number(5).toString(),row.number(6).toString(),row.string(7),row.number(8).toString(),
                            row.string(9),row.string(10),row.string(14))
                        val currentHash = hash(values)
                        if (row.string(11).isBlank()) {
                            row.text(11,id); row.text(12,LocalDateTime.now().toString()); row.text(13,currentHash)
                        }
                        val old = localTransactions[id]
                        val changed = snapshot.isNotBlank() && snapshot != currentHash
                        if (changed && old != null && old.updatedAt > stamp) {
                            conflicts++
                            conflictIds.add(id)
                            continue
                        }
                        if (old == null || changed) {
                            val now = LocalDateTime.now().toString()
                            val item = TransactionEntity(
                                transactionId = id, transactionDate = date, transactionTime = "12:00:00",
                                createdAt = old?.createdAt ?: now, updatedAt = now,
                                transactionType = "investment",
                                amount = if (contribution > 0.0) contribution else redemption,
                                accountId = localAccounts.values.firstOrNull { it.accountName == row.string(4) }?.accountId ?: "default",
                                accountName = row.string(4).ifBlank { "Cash" },
                                category = name.ifBlank { "Investment" }, investmentId = row.string(14).ifBlank { old?.investmentId },
                                merchantOrPayee = name, notes = row.string(10),
                                source = "workbook", synced = true
                            )
                            dao.insertTransaction(item)
                            row.text(12,now); row.text(13,currentHash)
                            localTransactions[id] = item
                            importedTransactions++
                        }
                    }

                    // Import user-edited assets from the dedicated Assets tab.
                    val assetsSheetForRead = book.getSheet("Assets")
                    val localAssets = dao.allAssets().associateBy { it.assetId }.toMutableMap()
                    for (rowIndex in 3..assetsSheetForRead.lastRowNum) {
                        val row = assetsSheetForRead.getRow(rowIndex) ?: continue
                        val name = row.string(0)
                        if (name.isBlank()) continue
                        val id = row.string(8).ifBlank {
                            localAssets.values.firstOrNull {
                                it.name.equals(name, true) && it.category.equals(row.string(1), true) &&
                                    it.currentValue == row.number(4)
                            }?.assetId ?: UUID.randomUUID().toString()
                        }
                        val stamp = row.string(9)
                        val snapshot = row.string(10)
                        val values = listOf(row.string(0),row.string(1),row.string(2),row.number(3).toString(),
                            row.number(4).toString(),row.string(5),row.string(6),row.string(7))
                        val changed = snapshot.isNotBlank() && snapshot != hash(values)
                        if (row.string(8).isBlank()) {
                            row.text(8, id); row.text(9, LocalDateTime.now().toString()); row.text(10, hash(values))
                        }
                        val old = localAssets[id]
                        if (changed && old != null && old.updatedAt > stamp) {
                            conflicts++
                            conflictIds.add(id)
                            continue
                        }
                        if (old == null || changed) {
                            val now = LocalDateTime.now().toString()
                            val item = AssetEntity(
                                assetId = id, name = name, category = row.string(1),
                                purchaseDate = row.date(2), purchaseValue = row.number(3),
                                currentValue = row.number(4), ownership = row.string(5).ifBlank { "Self" },
                                location = row.string(6), notes = row.string(7),
                                createdAt = old?.createdAt ?: now, updatedAt = now
                            )
                            dao.insertAsset(item)
                            row.text(9, now)
                            row.text(10, hash(values))
                            localAssets[id] = item
                            importedAssets++
                        }
                    }

                    }

                    // Re-read after imports, then upsert all managed workbook tabs.
                    val accounts = dao.allAccounts()
                    val transactions = dao.allTransactions()
                    val investmentsMaster = dao.allInvestments()
                    val debtsMaster = dao.allDebts()
                    val assetsMaster = dao.allAssets()
                    val recurringMaster = dao.allRecurringTransactions()
                    val accountBalances = calculateAccountBalances(accounts, transactions)
                    writeAccounts(accountSheet, accounts, accountBalances, conflictIds)
                    writeTransactions(transactionSheet, transactions, conflictIds)
                    writeTransfers(transferSheet, transactions.filter { it.transactionType == "transfer" }, conflictIds)
                    writeInvestments(book.getSheet("Investments"), transactions.filter { it.transactionType == "investment" }, conflictIds)
                    ensureHeader(book.getSheet("Investments"), 2, listOf("Date","Investment / Fund","Type","Platform","Folio / Account","Contribution (₹)","Redemption (₹)","Units","Latest Value (₹)","Benchmark / Goal","Notes","TrackPense ID","Updated At","Snapshot","Investment ID"))
                    ensureHeader(book.getSheet("Debts"), 2, listOf("Debt Name","Direction","Person / Institution","Original Amount (₹)","Outstanding (₹)","Start Date","Due Date","Interest Rate %","Notes","TrackPense ID","Updated At","Snapshot","Debt Type"))
                    ensureHeader(book.getSheet("Investment Valuations"), 2, listOf("As On Date","Investment ID","Investment / Fund","Value (₹)","Recorded At"))
                    ensureHeader(book.getSheet("Debt History"), 2, listOf("As On Date","Debt ID","Debt Name","Direction","Outstanding (₹)","Recorded At"))
                    ensureHeader(book.getSheet("Monthly Tracking"), 2, listOf("Month","Income (₹)","Expenses (₹)","Investments (₹)","Net Savings (₹)"))
                    ensureHeader(book.getSheet("Yearly Tracking"), 2, listOf("Year","Income (₹)","Expenses (₹)","Investments (₹)","Net Savings (₹)"))
                    ensureHeader(book.getSheet("Yearly Report"), 2, listOf("Metric","Value"))
                    ensureHeader(book.getSheet("Category Analysis"), 2, listOf("Category","Expense Total (₹)"))
                    ensureHeader(book.getSheet("Net Worth"), 2, listOf("Asset","Category","Current Value (₹)","Notes"))
                    ensureHeader(book.getSheet("Recurring"), 2, listOf("Name","Category","Amount (₹)","Frequency","Next Date","Account","Notes"))
                    ensureHeader(book.getSheet("Dashboard"), 2, listOf("Metric","Value"))
                    writeMonthlyTracking(book.getSheet("Monthly Tracking"), transactions)
                    writeYearlyTracking(book.getSheet("Yearly Tracking"), transactions)
                    writeYearlyReport(book.getSheet("Yearly Report"), transactions)
                    writeCategoryAnalysis(book.getSheet("Category Analysis"), transactions)
                    writeNetWorth(book.getSheet("Net Worth"), accounts, accountBalances, assetsMaster, investmentsMaster, debtsMaster)
                    writeRecurring(book.getSheet("Recurring"), recurringMaster)
                    writeDashboard(book.getSheet("Dashboard"), transactions, accounts, accountBalances, assetsMaster, investmentsMaster, debtsMaster)
                    val profileDataRow = book.getSheet("Profile").getRow(0) ?: book.getSheet("Profile").createRow(0)
                    profileDataRow.createCell(0).setCellValue("User Name")
                    profileDataRow.createCell(1).setCellValue(context.getSharedPreferences("trackpense", Context.MODE_PRIVATE).getString("profile_name", "") ?: "")
                    // A separate Assets tab is added without changing the existing report tabs.
                    val assetsSheet = book.getSheet("Assets") ?: book.createSheet("Assets")
                    ensureHeader(assetsSheet, 2, listOf("Name","Category","Purchase Date","Purchase Value (₹)","Current Value (₹)","Ownership","Location","Notes","TrackPense ID","Updated At","Snapshot"))
                    writeAssets(assetsSheet, dao.allAssets(), conflictIds)
                    writeDebts(book.getSheet("Debts"), dao.allDebts())
                    writeInvestmentValuations(book.getSheet("Investment Valuations"), dao.allInvestmentValuations(), dao.allInvestments())
                    writeDebtValuations(book.getSheet("Debt History"), dao.allDebtValuations(), dao.allDebts())
                    applyWorkbookStyling(book)

                    if (file == null) {
                        file = folder!!.createFile("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", FILE_NAME)
                            ?: error("Could not create the Excel workbook in the selected folder.")
                    }
                    val output = context.contentResolver.openOutputStream(file!!.uri, "wt")
                        ?: error("Could not write the Excel workbook. Check folder permissions.")
                    output.use { book.write(it) }
                    val diagnosticPrefs = context.getSharedPreferences("trackpense_sync_diagnostics", Context.MODE_PRIVATE)
                    val conflictSummary = conflictIds.joinToString(",")
                    diagnosticPrefs.edit()
                        .putString("last_sync_at", LocalDateTime.now().toString())
                        .putString("last_sync_mode", if (isNewWorkbook) "initial_export" else "two_way_sync")
                        .putInt("last_conflict_count", conflicts)
                        .putString("last_conflict_ids", conflictSummary)
                        .putString("last_sync_message", if (isNewWorkbook) "New workbook initialized from local app data." else "Existing workbook synchronized.")
                        .putBoolean("workbook_initialized", true)
                        .apply()
                    WorkbookSyncResult(
                        importedTransactions, importedAccounts, importedAssets, conflicts,
                        (if (isNewWorkbook) "New workbook created and initialized from app data" else "Workbook updated") +
                            " · ${transactions.size} transactions · ${accounts.size} accounts · ${assetsMaster.size} assets exported" +
                            if (conflicts > 0) " · $conflicts conflicts need review (IDs: $conflictSummary)" else ""
                    )
                }
            }
        }

    private fun createTemplate(book: Workbook) {
        val names = listOf("Start Here","Dashboard","Accounts","Transactions","Transfers","Investments","Debts",
            "Monthly Tracking","Yearly Tracking","Yearly Report","Category Analysis","Net Worth","Recurring","Investment Valuations","Debt History")
        names.forEach { book.createSheet(it) }
        ensureHeader(book.getSheet("Start Here"), 0, listOf("TrackPense Finance Tracker","Choose this folder in TrackPense Settings to keep the workbook in sync."))
        ensureHeader(book.getSheet("Dashboard"), 2, listOf("Metric","Value"))
        ensureHeader(book.getSheet("Accounts"), 2, listOf("Account Name","Institution","Account Type","Currency","Opening Balance (₹)","Current Balance (calculated)","Notes","TrackPense ID","Updated At","Snapshot"))
        ensureHeader(book.getSheet("Transactions"), 2, listOf("Date","Month","Year","Description","Category","Subcategory","Income (₹)","Expense (₹)","Account","Payment Method","Need / Want","Recurring?","Notes","Reference","TrackPense ID","Updated At","Snapshot","Type","Investment ID","Amount (₹)"))
        ensureHeader(book.getSheet("Transfers"), 2, listOf("Date","From Account","To Account","Amount (₹)","Transfer Fee (₹)","Reference / Purpose","Notes","TrackPense ID","Updated At","Snapshot"))
        ensureHeader(book.getSheet("Investments"), 2, listOf("Date","Investment / Fund","Type","Platform","Folio / Account","Contribution (₹)","Redemption (₹)","Units","Latest Value (₹)","Benchmark / Goal","Notes","TrackPense ID","Updated At","Snapshot","Investment ID"))
        ensureHeader(book.getSheet("Debts"), 2, listOf("Debt Name","Direction","Person / Institution","Original Amount (₹)","Outstanding (₹)","Start Date","Due Date","Interest Rate %","Notes","TrackPense ID","Updated At","Snapshot","Debt Type"))
        ensureHeader(book.getSheet("Monthly Tracking"), 2, listOf("Month","Income (₹)","Expenses (₹)","Investments (₹)","Net Savings (₹)"))
        ensureHeader(book.getSheet("Yearly Tracking"), 2, listOf("Year","Income (₹)","Expenses (₹)","Investments (₹)","Net Savings (₹)"))
        ensureHeader(book.getSheet("Yearly Report"), 2, listOf("Metric","Value"))
        ensureHeader(book.getSheet("Category Analysis"), 2, listOf("Category","Expense Total (₹)"))
        ensureHeader(book.getSheet("Net Worth"), 2, listOf("Asset","Category","Current Value (₹)","Notes"))
        ensureHeader(book.getSheet("Recurring"), 2, listOf("Name","Category","Amount (₹)","Frequency","Next Date","Account","Notes"))
    }

    private fun ensureSheets(book: Workbook) {
        val names = listOf("Start Here","Dashboard","Accounts","Transactions","Transfers","Investments","Debts",
            "Monthly Tracking","Yearly Tracking","Yearly Report","Category Analysis","Net Worth","Recurring","Assets","Investment Valuations","Debt History")
        names.forEach { if (book.getSheet(it) == null) book.createSheet(it) }
        ensureHeader(book.getSheet("Accounts"), 2, listOf("Account Name","Institution","Account Type","Currency","Opening Balance (₹)","Current Balance (calculated)","Notes","TrackPense ID","Updated At","Snapshot"))
        ensureHeader(book.getSheet("Transactions"), 2, listOf("Date","Month","Year","Description","Category","Subcategory","Income (₹)","Expense (₹)","Account","Payment Method","Need / Want","Recurring?","Notes","Reference","TrackPense ID","Updated At","Snapshot","Type","Investment ID","Amount (₹)"))
        ensureHeader(book.getSheet("Transfers"), 2, listOf("Date","From Account","To Account","Amount (₹)","Transfer Fee (₹)","Reference / Purpose","Notes","TrackPense ID","Updated At","Snapshot"))
        ensureHeader(book.getSheet("Investments"), 2, listOf("Date","Investment / Fund","Type","Platform","Folio / Account","Contribution (₹)","Redemption (₹)","Units","Latest Value (₹)","Benchmark / Goal","Notes","TrackPense ID","Updated At","Snapshot","Investment ID"))
        ensureHeader(book.getSheet("Debts"), 2, listOf("Debt Name","Direction","Person / Institution","Original Amount (₹)","Outstanding (₹)","Start Date","Due Date","Interest Rate %","Notes","TrackPense ID","Updated At","Snapshot","Debt Type"))
        ensureHeader(book.getSheet("Assets"), 2, listOf("Name","Category","Purchase Date","Purchase Value (₹)","Current Value (₹)","Ownership","Location","Notes","TrackPense ID","Updated At","Snapshot"))
        ensureHeader(book.getSheet("Investment Valuations"), 2, listOf("As On Date","Investment ID","Investment / Fund","Value (₹)","Recorded At"))
        ensureHeader(book.getSheet("Debt History"), 2, listOf("As On Date","Debt ID","Debt Name","Direction","Outstanding (₹)","Recorded At"))
        book.getSheet("Accounts").setColumnHidden(7, true); book.getSheet("Accounts").setColumnHidden(8, true); book.getSheet("Accounts").setColumnHidden(9, true)
        listOf(14,15,16,18).forEach { book.getSheet("Transactions").setColumnHidden(it, true) }
        listOf(7,8,9).forEach { book.getSheet("Transfers").setColumnHidden(it, true) }
        listOf(11,12,13,14).forEach { book.getSheet("Investments").setColumnHidden(it, true) }
        listOf(8,9,10).forEach { book.getSheet("Assets").setColumnHidden(it, true) }
        listOf(9,10,11).forEach { book.getSheet("Debts").setColumnHidden(it, true) }
    }

    private fun migrateAndRemoveDuplicateAccountSheet(book: Workbook) {
        val legacy = book.getSheet("Bank Account Master") ?: return
        val accounts = book.getSheet("Accounts") ?: book.createSheet("Accounts")
        val knownIds = mutableSetOf<String>()
        val knownNames = mutableSetOf<String>()
        for (i in 3..accounts.lastRowNum) {
            val row = accounts.getRow(i) ?: continue
            row.string(7).takeIf { it.isNotBlank() }?.let { knownIds.add(it) }
            row.string(0).takeIf { it.isNotBlank() }?.let { knownNames.add(it.trim().lowercase()) }
        }
        for (i in 3..legacy.lastRowNum) {
            val source = legacy.getRow(i) ?: continue
            val name = source.string(0).trim()
            if (name.isBlank()) continue
            val id = source.string(7)
            if ((id.isNotBlank() && id in knownIds) || name.lowercase() in knownNames) continue
            val target = accounts.createRow(nextRow(accounts))
            for (column in 0..9) {
                val sourceCell = source.getCell(column) ?: continue
                val targetCell = target.createCell(column)
                when (sourceCell.cellTypeEnum) {
                    CellType.NUMERIC -> targetCell.setCellValue(sourceCell.numericCellValue)
                    CellType.BOOLEAN -> targetCell.setCellValue(sourceCell.booleanCellValue)
                    else -> targetCell.setCellValue(formatter.formatCellValue(sourceCell))
                }
            }
            if (id.isNotBlank()) knownIds.add(id)
            knownNames.add(name.lowercase())
        }
        val index = book.getSheetIndex(legacy)
        if (index >= 0) book.removeSheetAt(index)
    }

    private fun applyWorkbookStyling(book: Workbook) {
        val titleStyle = book.createCellStyle().apply {
            setFillForegroundColor(org.apache.poi.ss.usermodel.IndexedColors.DARK_BLUE.index)
            setFillPattern(org.apache.poi.ss.usermodel.FillPatternType.SOLID_FOREGROUND)
            setAlignment(org.apache.poi.ss.usermodel.HorizontalAlignment.LEFT)
            setVerticalAlignment(org.apache.poi.ss.usermodel.VerticalAlignment.CENTER)
            setFont(book.createFont().apply { setBold(true); setFontHeightInPoints(16); setColor(org.apache.poi.ss.usermodel.IndexedColors.WHITE.index) })
        }
        val subtitleStyle = book.createCellStyle().apply {
            setFillForegroundColor(org.apache.poi.ss.usermodel.IndexedColors.LIGHT_CORNFLOWER_BLUE.index)
            setFillPattern(org.apache.poi.ss.usermodel.FillPatternType.SOLID_FOREGROUND)
            setVerticalAlignment(org.apache.poi.ss.usermodel.VerticalAlignment.CENTER)
            setFont(book.createFont().apply { setItalic(true); setFontHeightInPoints(10); setColor(org.apache.poi.ss.usermodel.IndexedColors.GREY_80_PERCENT.index) })
        }
        val headerStyle = book.createCellStyle().apply {
            setFillForegroundColor(org.apache.poi.ss.usermodel.IndexedColors.TEAL.index)
            setFillPattern(org.apache.poi.ss.usermodel.FillPatternType.SOLID_FOREGROUND)
            setAlignment(org.apache.poi.ss.usermodel.HorizontalAlignment.CENTER)
            setVerticalAlignment(org.apache.poi.ss.usermodel.VerticalAlignment.CENTER)
            setWrapText(true)
            setFont(book.createFont().apply { setBold(true); setColor(org.apache.poi.ss.usermodel.IndexedColors.WHITE.index); setFontHeightInPoints(10) })
            setBorderBottom(org.apache.poi.ss.usermodel.BorderStyle.MEDIUM)
        }
        val bodyStyle = book.createCellStyle().apply {
            setVerticalAlignment(org.apache.poi.ss.usermodel.VerticalAlignment.CENTER)
            setBorderBottom(org.apache.poi.ss.usermodel.BorderStyle.HAIR)
            setFont(book.createFont().apply { setFontHeightInPoints(10) })
        }
        val alternateStyle = book.createCellStyle().apply {
            cloneStyleFrom(bodyStyle)
            setFillForegroundColor(org.apache.poi.ss.usermodel.IndexedColors.PALE_BLUE.index)
            setFillPattern(org.apache.poi.ss.usermodel.FillPatternType.SOLID_FOREGROUND)
        }
        val moneyStyle = book.createCellStyle().apply {
            cloneStyleFrom(bodyStyle)
            setDataFormat(book.createDataFormat().getFormat("₹#,##0.00;[Red]-₹#,##0.00"))
        }
        val moneyAlternateStyle = book.createCellStyle().apply {
            cloneStyleFrom(alternateStyle)
            setDataFormat(book.createDataFormat().getFormat("₹#,##0.00;[Red]-₹#,##0.00"))
        }
        val numberStyle = book.createCellStyle().apply {
            cloneStyleFrom(bodyStyle)
            setDataFormat(book.createDataFormat().getFormat("#,##0.00"))
        }
        val numberAlternateStyle = book.createCellStyle().apply {
            cloneStyleFrom(alternateStyle)
            setDataFormat(book.createDataFormat().getFormat("#,##0.00"))
        }
        val moneyWords = listOf("amount","balance","income","expense","contribution","redemption","value","savings","worth","outstanding","purchase","total","fee")
        for (sheetIndex in 0 until book.numberOfSheets) {
            val sheet = book.getSheetAt(sheetIndex)
            val lastColumn = (0..maxOf(0, sheet.lastRowNum)).mapNotNull { sheet.getRow(it)?.lastCellNum?.toInt() }.maxOrNull()?.minus(1) ?: 0
            val title = sheet.getRow(0) ?: sheet.createRow(0)
            if (title.string(0).isBlank()) title.text(0, sheet.sheetName)
            title.getCell(0).cellStyle = titleStyle
            title.heightInPoints = 30f
            val subtitle = sheet.getRow(1) ?: sheet.createRow(1)
            if (subtitle.string(0).isBlank()) subtitle.text(0, "TrackPense · Personal Finance")
            subtitle.getCell(0).cellStyle = subtitleStyle
            subtitle.heightInPoints = 20f
            val header = sheet.getRow(2) ?: sheet.createRow(2)
            for (column in 0..lastColumn) {
                val cell = header.getCell(column) ?: header.createCell(column)
                cell.cellStyle = headerStyle
            }
            header.heightInPoints = 32f
            for (rowIndex in 3..sheet.lastRowNum) {
                val row = sheet.getRow(rowIndex) ?: continue
                val alternate = rowIndex % 2 == 0
                for (column in 0..maxOf(0, row.lastCellNum.toInt() - 1)) {
                    val cell = row.getCell(column) ?: continue
                    val headerText = header.getCell(column)?.toString()?.lowercase().orEmpty()
                    val money = moneyWords.any { headerText.contains(it) } && cell.cellTypeEnum == CellType.NUMERIC
                    val numeric = cell.cellTypeEnum == CellType.NUMERIC
                    cell.cellStyle = when {
                        money && alternate -> moneyAlternateStyle
                        money -> moneyStyle
                        numeric && alternate -> numberAlternateStyle
                        numeric -> numberStyle
                        alternate -> alternateStyle
                        else -> bodyStyle
                    }
                }
                row.heightInPoints = 21f
            }
            if (sheet.lastRowNum >= 2 && lastColumn >= 0) {
                runCatching { sheet.setAutoFilter(org.apache.poi.ss.util.CellRangeAddress(2, maxOf(2, sheet.lastRowNum), 0, lastColumn)) }
            }
            sheet.createFreezePane(0, 3)
            for (column in 0..lastColumn) {
                if (sheet.isColumnHidden(column)) continue
                val width = (0..sheet.lastRowNum).mapNotNull { sheet.getRow(it)?.getCell(column)?.toString()?.length }.maxOrNull() ?: 12
                sheet.setColumnWidth(column, maxOf(12, minOf(34, width + 3)) * 256)
            }
        }
    }

    private fun ensureHeader(sheet: org.apache.poi.ss.usermodel.Sheet, rowIndex: Int, headers: List<String>) {
        val row = sheet.getRow(rowIndex) ?: sheet.createRow(rowIndex)
        headers.forEachIndexed { index, value ->
            if (row.getCell(index) == null || row.getCell(index).toString().isBlank()) row.createCell(index).setCellValue(value)
        }
    }

    private fun calculateAccountBalances(
        accounts: List<AccountEntity>,
        transactions: List<TransactionEntity>
    ): Map<String, Double> {
        val balances = accounts.associate { it.accountId to it.openingBalance }.toMutableMap()
        val accountIdsByName = accounts.associate { it.accountName.trim().lowercase() to it.accountId }
        transactions.forEach { transaction ->
            val sourceId = accountIdsByName[transaction.accountName.trim().lowercase()]
            when (transaction.transactionType.lowercase()) {
                "income" -> if (sourceId != null) balances[sourceId] = (balances[sourceId] ?: 0.0) + transaction.amount
                "expense", "investment" -> if (sourceId != null) balances[sourceId] = (balances[sourceId] ?: 0.0) - transaction.amount
                "transfer" -> {
                    if (sourceId != null) balances[sourceId] = (balances[sourceId] ?: 0.0) - transaction.amount
                    val targetName = Regex("To:\\s*(.*?)\\s*(?:·|$)", RegexOption.IGNORE_CASE)
                        .find(transaction.notes)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                    val targetId = accountIdsByName[targetName.lowercase()]
                    if (targetId != null) balances[targetId] = (balances[targetId] ?: 0.0) + transaction.amount
                }
            }
        }
        return balances
    }

    private fun writeAccounts(
        sheet: org.apache.poi.ss.usermodel.Sheet,
        items: List<AccountEntity>,
        balances: Map<String, Double>,
        conflicts: Set<String>
    ) {
        val header = sheet.getRow(2) ?: sheet.createRow(2)
        header.text(5, "Current Balance (calculated)")
        val byId = mutableMapOf<String, Row>()
        for (i in 3..sheet.lastRowNum) sheet.getRow(i)?.let { r -> r.string(7).takeIf { it.isNotBlank() }?.let { byId[it] = r } }
        items.filterNot { it.accountId in conflicts }.forEach { item ->
            val row = byId[item.accountId] ?: sheet.createRow(nextRow(sheet))
            row.text(0,item.accountName); row.text(1,item.institution); row.text(2,item.accountType); row.text(3,item.currency)
            row.num(4,item.openingBalance)
            row.num(5, balances[item.accountId] ?: item.openingBalance)
            row.text(6,item.notes)
            row.text(7,item.accountId); row.text(8,item.updatedAt)
            row.text(9,hash(listOf(item.accountName,item.institution,item.accountType,item.currency,item.openingBalance.toString(),row.string(5),item.notes)))
        }
    }

    private fun writeTransactions(sheet: org.apache.poi.ss.usermodel.Sheet, items: List<TransactionEntity>, conflicts: Set<String>) {
        val byId = mutableMapOf<String, Row>()
        for (i in 3..sheet.lastRowNum) sheet.getRow(i)?.let { r -> r.string(14).takeIf { it.isNotBlank() }?.let { byId[it] = r } }
        items.filterNot { it.transactionId in conflicts }.forEach { item ->
            val row = byId[item.transactionId] ?: sheet.createRow(nextRow(sheet))
            val income = if (item.transactionType == "income") item.amount else 0.0
            val expense = if (item.transactionType == "expense") item.amount else 0.0
            row.text(0,item.transactionDate); row.text(1,item.transactionDate.take(7)); row.text(2,item.transactionDate.take(4))
            row.text(3,item.description.ifBlank { item.merchantOrPayee.ifBlank { item.category } })
            row.text(4,item.category); row.text(5,item.subcategory); row.num(6,income); row.num(7,expense)
            row.text(8,item.accountName); row.text(9,item.paymentMethod); row.text(11,if(item.isRecurring) "Yes" else "No")
            row.text(12,item.notes); row.text(13,item.referenceNumber); row.text(14,item.transactionId); row.text(15,item.updatedAt)
            row.text(17,item.transactionType); row.text(18,item.investmentId.orEmpty())
            row.num(19,item.amount)
            row.text(16,hash(transactionValues(row)))
        }
    }

    private fun writeInvestments(sheet: org.apache.poi.ss.usermodel.Sheet, items: List<TransactionEntity>, conflicts: Set<String>) {
        val byId = mutableMapOf<String, Row>()
        for (i in 3..sheet.lastRowNum) sheet.getRow(i)?.let { r -> r.string(11).takeIf { it.isNotBlank() }?.let { byId[it] = r } }
        items.filterNot { it.transactionId in conflicts }.forEach { item ->
            val row = byId[item.transactionId] ?: sheet.createRow(nextRow(sheet))
            row.text(0,item.transactionDate); row.text(1,item.category); row.text(2,"Contribution")
            row.text(4,item.accountName); row.num(5,item.amount); row.num(6,0.0); row.num(7,0.0); row.num(8,0.0)
            row.text(10,item.notes); row.text(11,item.transactionId); row.text(12,item.updatedAt)
            row.text(14,item.investmentId.orEmpty())
            row.text(13,hash(listOf(row.string(0),row.string(1),row.string(2),row.string(3),row.string(4),
                row.number(5).toString(),row.number(6).toString(),row.string(7),row.number(8).toString(),row.string(9),row.string(10),row.string(14))))
        }
    }

    private fun writeTransfers(sheet: org.apache.poi.ss.usermodel.Sheet, items: List<TransactionEntity>, conflicts: Set<String>) {
        val byId = mutableMapOf<String, Row>()
        for (i in 3..sheet.lastRowNum) sheet.getRow(i)?.let { r -> r.string(7).takeIf { it.isNotBlank() }?.let { byId[it] = r } }
        items.filterNot { it.transactionId in conflicts }.forEach { item ->
            val row = byId[item.transactionId] ?: sheet.createRow(nextRow(sheet))
            val target = Regex("To:\\s*(.*?)\\s*(?:·|$)").find(item.notes)?.groupValues?.getOrNull(1).orEmpty()
            row.text(0,item.transactionDate); row.text(1,item.accountName); row.text(2,target); row.num(3,item.amount)
            row.text(5,item.category); row.text(6,item.notes.substringAfter(" · ", item.notes)); row.text(7,item.transactionId); row.text(8,item.updatedAt)
            row.text(9,hash(listOf(item.transactionDate,item.accountName,target,item.amount.toString(),"",item.category,row.string(6))))
        }
    }

    private fun writeMonthlyTracking(sheet: org.apache.poi.ss.usermodel.Sheet, items: List<TransactionEntity>) {
        val rows = items.filter { it.transactionType != "transfer" }
            .groupBy { it.transactionDate.take(7) }.toSortedMap().map { (month, entries) ->
                val income = entries.filter { it.transactionType == "income" }.sumOf { it.amount }
                val expenses = entries.filter { it.transactionType == "expense" }.sumOf { it.amount }
                val investments = entries.filter { it.transactionType == "investment" }.sumOf { it.amount }
                listOf(month, income, expenses, investments, income - expenses - investments)
            }
        writeTableRows(sheet, rows)
    }

    private fun writeYearlyTracking(sheet: org.apache.poi.ss.usermodel.Sheet, items: List<TransactionEntity>) {
        val rows = items.filter { it.transactionType != "transfer" }
            .groupBy { it.transactionDate.take(4) }.toSortedMap().map { (year, entries) ->
                val income = entries.filter { it.transactionType == "income" }.sumOf { it.amount }
                val expenses = entries.filter { it.transactionType == "expense" }.sumOf { it.amount }
                val investments = entries.filter { it.transactionType == "investment" }.sumOf { it.amount }
                listOf(year, income, expenses, investments, income - expenses - investments)
            }
        writeTableRows(sheet, rows)
    }

    private fun writeYearlyReport(sheet: org.apache.poi.ss.usermodel.Sheet, items: List<TransactionEntity>) {
        val rows = items.filter { it.transactionType != "transfer" }
            .groupBy { it.transactionDate.take(4) }.toSortedMap().flatMap { (year, entries) ->
                val income = entries.filter { it.transactionType == "income" }.sumOf { it.amount }
                val expenses = entries.filter { it.transactionType == "expense" }.sumOf { it.amount }
                val investments = entries.filter { it.transactionType == "investment" }.sumOf { it.amount }
                listOf(
                    listOf("$year Income", income),
                    listOf("$year Expenses", expenses),
                    listOf("$year Investments", investments),
                    listOf("$year Net Savings", income - expenses - investments)
                )
            }
        writeTableRows(sheet, rows)
    }

    private fun writeCategoryAnalysis(sheet: org.apache.poi.ss.usermodel.Sheet, items: List<TransactionEntity>) {
        val rows = items.filter { it.transactionType == "expense" }
            .groupBy { it.category.ifBlank { "Other" } }.map { (category, entries) ->
                category to entries.sumOf { it.amount }
            }.sortedByDescending { it.second }.map { listOf(it.first, it.second) }
        writeTableRows(sheet, rows)
    }

    private fun writeNetWorth(
        sheet: org.apache.poi.ss.usermodel.Sheet,
        accounts: List<AccountEntity>,
        accountBalances: Map<String, Double>,
        assets: List<AssetEntity>,
        investments: List<InvestmentEntity>,
        debts: List<DebtEntity>
    ) {
        val rows = mutableListOf<List<Any>>()
        accounts.forEach { rows.add(listOf(it.accountName, "Account", accountBalances[it.accountId] ?: it.openingBalance, it.institution)) }
        assets.forEach { rows.add(listOf(it.name, it.category, it.currentValue, it.notes)) }
        investments.forEach { rows.add(listOf(it.name, "Investment · ${it.category}", it.currentValue, it.platform)) }
        debts.forEach { rows.add(listOf(it.title, "Debt · ${it.direction}", -it.outstandingAmount, it.personOrInstitution)) }
        writeTableRows(sheet, rows)
    }

    private fun writeRecurring(sheet: org.apache.poi.ss.usermodel.Sheet, items: List<RecurringTransactionEntity>) {
        val rows = items.map { item ->
            listOf(
                item.notes.ifBlank { item.category }, item.category, item.amount,
                "Monthly · day ${item.recurrenceDay}", item.nextDueDate, item.accountName,
                "${item.transactionType} · ${if (item.isActive) "Active" else "Paused"}"
            )
        }
        writeTableRows(sheet, rows)
    }

    private fun writeDashboard(
        sheet: org.apache.poi.ss.usermodel.Sheet,
        transactions: List<TransactionEntity>,
        accounts: List<AccountEntity>,
        accountBalances: Map<String, Double>,
        assets: List<AssetEntity>,
        investments: List<InvestmentEntity>,
        debts: List<DebtEntity>
    ) {
        val income = transactions.filter { it.transactionType == "income" }.sumOf { it.amount }
        val expenses = transactions.filter { it.transactionType == "expense" }.sumOf { it.amount }
        val investmentFlows = transactions.filter { it.transactionType == "investment" }.sumOf { it.amount }
        val transfers = transactions.filter { it.transactionType == "transfer" }.sumOf { it.amount }
        val netWorth = accounts.sumOf { accountBalances[it.accountId] ?: it.openingBalance } +
            assets.sumOf { it.currentValue } + investments.sumOf { it.currentValue } - debts.sumOf { it.outstandingAmount }
        writeTableRows(sheet, listOf(
            listOf("Total Income", income),
            listOf("Total Expenses", expenses),
            listOf("Investment Contributions", investmentFlows),
            listOf("Transfers", transfers),
            listOf("Net Savings", income - expenses - investmentFlows),
            listOf("Accounts", accounts.size.toDouble()),
            listOf("Net Worth (tracked)", netWorth)
        ))
    }

    private fun writeTableRows(sheet: org.apache.poi.ss.usermodel.Sheet, rows: List<List<Any>>) {
        val oldLast = sheet.lastRowNum
        rows.forEachIndexed { offset, values ->
            val rowIndex = 3 + offset
            val row = sheet.getRow(rowIndex) ?: sheet.createRow(rowIndex)
            values.forEachIndexed { column, value ->
                val cell = row.getCell(column) ?: row.createCell(column)
                when (value) {
                    is Number -> cell.setCellValue(value.toDouble())
                    else -> cell.setCellValue(value.toString())
                }
            }
        }
        for (index in (3 + rows.size)..oldLast) {
            val row = sheet.getRow(index) ?: continue
            row.forEach { it.setCellValue("") }
        }
    }

    private fun writeDebts(sheet: org.apache.poi.ss.usermodel.Sheet, items: List<DebtEntity>) {
        val byId = mutableMapOf<String, Row>()
        for (i in 3..sheet.lastRowNum) sheet.getRow(i)?.let { row -> row.string(9).takeIf { it.isNotBlank() }?.let { byId[it] = row } }
        items.forEach { item ->
            val row = byId[item.debtId] ?: sheet.createRow(nextRow(sheet))
            row.text(0,item.title); row.text(1,item.direction); row.text(2,item.personOrInstitution)
            row.num(3,item.originalAmount); row.num(4,item.outstandingAmount); row.text(5,item.startDate)
            row.text(6,item.dueDate); row.num(7,item.interestRate); row.text(8,item.notes)
            row.text(9,item.debtId); row.text(10,item.updatedAt)
            row.text(11,hash(listOf(item.title,item.direction,item.personOrInstitution,item.originalAmount.toString(),item.outstandingAmount.toString(),item.startDate,item.dueDate,item.interestRate.toString(),item.notes,item.debtType)))
            row.text(12,item.debtType)
        }
    }

    private fun writeInvestmentValuations(sheet: org.apache.poi.ss.usermodel.Sheet, items: List<InvestmentValuationEntity>, holdings: List<InvestmentEntity>) {
        val names = holdings.associate { it.investmentId to it.name }
        val existing = mutableMapOf<String, Row>()
        for (i in 3..sheet.lastRowNum) sheet.getRow(i)?.let { existing[it.string(1) + "|" + it.string(0)] = it }
        items.sortedBy { it.asOnDate }.forEach { item ->
            val key = item.investmentId + "|" + item.asOnDate
            val row = existing[key] ?: sheet.createRow(nextRow(sheet)).also { existing[key] = it }
            row.text(0, item.asOnDate); row.text(1, item.investmentId); row.text(2, names[item.investmentId].orEmpty()); row.num(3, item.value); row.text(4, item.createdAt)
        }
    }

    private fun writeDebtValuations(sheet: org.apache.poi.ss.usermodel.Sheet, items: List<DebtValuationEntity>, debts: List<DebtEntity>) {
        val details = debts.associateBy { it.debtId }
        val existing = mutableMapOf<String, Row>()
        for (i in 3..sheet.lastRowNum) sheet.getRow(i)?.let { existing[it.string(1) + "|" + it.string(0)] = it }
        items.sortedBy { it.asOnDate }.forEach { item ->
            val key = item.debtId + "|" + item.asOnDate
            val row = existing[key] ?: sheet.createRow(nextRow(sheet)).also { existing[key] = it }
            row.text(0, item.asOnDate); row.text(1, item.debtId); row.text(2, details[item.debtId]?.title.orEmpty()); row.text(3, details[item.debtId]?.direction.orEmpty()); row.num(4, item.outstandingAmount); row.text(5, item.createdAt)
        }
    }

    private fun writeAssets(sheet: org.apache.poi.ss.usermodel.Sheet, items: List<AssetEntity>, conflicts: Set<String>) {
        val byId = mutableMapOf<String, Row>()
        for (i in 3..sheet.lastRowNum) sheet.getRow(i)?.let { r -> r.string(8).takeIf { it.isNotBlank() }?.let { byId[it] = r } }
        items.filterNot { it.assetId in conflicts }.forEach { item ->
            val row = byId[item.assetId] ?: sheet.createRow(nextRow(sheet))
            row.text(0,item.name); row.text(1,item.category); row.text(2,item.purchaseDate); row.num(3,item.purchaseValue)
            row.num(4,item.currentValue); row.text(5,item.ownership); row.text(6,item.location); row.text(7,item.notes)
            row.text(8,item.assetId); row.text(9,item.updatedAt)
            row.text(10,hash(listOf(item.name,item.category,item.purchaseDate,item.purchaseValue.toString(),item.currentValue.toString(),item.ownership,item.location,item.notes)))
        }
    }

    private fun transactionValues(row: Row): List<String> {
        val legacyValues = listOf(
            row.string(0), row.string(3), row.string(4), row.string(5), row.number(6).toString(),
            row.number(7).toString(), row.string(8), row.string(9), row.string(10), row.string(11),
            row.string(12), row.string(13), row.string(17), row.string(18)
        )
        // Preserve the previous snapshot format for existing workbooks until their rows
        // have been rewritten with the canonical Amount column.
        return if (row.string(19).isBlank()) legacyValues else legacyValues + row.number(19).toString()
    }

    private fun nextRow(sheet: org.apache.poi.ss.usermodel.Sheet): Int = maxOf(3, sheet.lastRowNum + 1)
    private fun Row.string(index: Int): String = getCell(index)?.let { formatter.formatCellValue(it).trim() }.orEmpty()
    private fun Row.date(index: Int): String {
        val cell = getCell(index) ?: return ""
        return if (cell.cellTypeEnum == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            cell.dateCellValue.toInstant().atZone(ZoneId.systemDefault()).toLocalDate().toString()
        } else formatter.formatCellValue(cell).trim()
    }
    private fun Row.number(index: Int): Double = getCell(index)?.let { c ->
        when (c.cellTypeEnum) {
            CellType.NUMERIC -> c.numericCellValue
            CellType.FORMULA -> runCatching { c.numericCellValue }.getOrDefault(0.0)
            else -> formatter.formatCellValue(c).replace(",", "").toDoubleOrNull() ?: 0.0
        }
    } ?: 0.0
    private fun Row.text(index: Int, value: String) { cell(index).setCellValue(value) }
    private fun Row.num(index: Int, value: Double) { cell(index).setCellValue(value) }
    private fun Row.cell(index: Int): Cell = getCell(index) ?: createCell(index)
    private fun hash(values: List<String>): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(values.joinToString("|").toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
