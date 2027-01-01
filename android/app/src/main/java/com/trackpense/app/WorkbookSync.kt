package com.trackpense.app

import java.time.LocalDateTime
import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.poi.ss.usermodel.BorderStyle
import org.apache.poi.ss.usermodel.Cell
import org.apache.poi.ss.usermodel.CellStyle
import org.apache.poi.ss.usermodel.CellType
import org.apache.poi.ss.usermodel.DataFormatter
import org.apache.poi.ss.usermodel.DateUtil
import org.apache.poi.ss.usermodel.FillPatternType
import org.apache.poi.ss.usermodel.HorizontalAlignment
import org.apache.poi.ss.usermodel.IndexedColors
import org.apache.poi.ss.usermodel.Row
import org.apache.poi.ss.usermodel.Sheet
import org.apache.poi.ss.usermodel.VerticalAlignment
import org.apache.poi.ss.usermodel.Workbook
import org.apache.poi.ss.usermodel.WorkbookFactory
import org.apache.poi.ss.util.CellRangeAddress
import org.apache.poi.xssf.usermodel.XSSFWorkbook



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
                // A previous interrupted sync may have left the selected document at 0 bytes.
                // Treat that as an empty destination and rebuild from Room, not as an XLSX input.
                val isEmptyExistingWorkbook = file != null && file!!.length() == 0L
                val isRecoveryExport = isNewWorkbook || isEmptyExistingWorkbook
                val workbook = if (isRecoveryExport) {
                    XSSFWorkbook().also { createTemplate(it) }
                } else {
                    val input = context.contentResolver.openInputStream(file!!.uri)
                        ?: error("Could not read the Excel workbook. Check file access.")
                    input.use { WorkbookFactory.create(it) }
                }

                val defaultCurrency = context.getSharedPreferences("trackpense", Context.MODE_PRIVATE)
                    .getString("default_currency", "INR") ?: "INR"
                workbook.use { book ->
                    ensureSheets(book)
                    prepareStartHereAndDashboard(book, defaultCurrency)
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
                    val deletedInvestmentIds = dao.deletedInvestmentIds().toSet()
                    fun removeDeletedInvestmentRows(sheet: Sheet, idColumn: Int) {
                        for (index in sheet.lastRowNum downTo 3) {
                            val row = sheet.getRow(index) ?: continue
                            if (row.string(idColumn) in deletedInvestmentIds) {
                                sheet.removeRow(row)
                                if (index < sheet.lastRowNum) sheet.shiftRows(index + 1, sheet.lastRowNum, -1)
                            }
                        }
                    }
                    removeDeletedInvestmentRows(book.getSheet("Investment Portfolio"), 7)
                    removeDeletedInvestmentRows(book.getSheet("Investment Valuations"), 1)
                    fun removeDeletedRows(sheet: Sheet, idColumn: Int) {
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
                            // Older app versions hashed openingBalance from the raw Double while
                            // import hashes the formatted Excel cell. Accept that legacy snapshot
                            // once so existing workbooks don't keep reporting false conflicts.
                            val legacyHash = hash(listOf(name, row.string(1), row.string(2), row.string(3),
                                localAccounts[id]?.openingBalance?.toString() ?: row.string(4), row.string(5), row.string(6)))
                            if (row.string(7).isBlank()) { row.text(7, id); row.text(8, LocalDateTime.now().toString()); row.text(9, currentHash) }
                            val old = localAccounts[id]
                            val changedInWorkbook = snapshot.isNotBlank() && snapshot != currentHash && snapshot != legacyHash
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
                                transactionTime = WorkbookSyncValues.normalizeTime(row.string(24), "12:00") + ":00",
                                recurrenceRule = row.string(25),
                                createdAt = old?.createdAt ?: now,
                                updatedAt = now,
                                transactionType = typeFromColumns,
                                amount = transactionAmount,
                                currency = row.string(20).ifBlank { "INR" },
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
                                transactionId = id, transactionDate = date, transactionTime = old?.transactionTime ?: "12:00:00",
                                createdAt = old?.createdAt ?: now, updatedAt = now,
                                transactionType = "transfer", amount = amount, currency = row.string(10).ifBlank { "INR" },
                                accountId = localAccounts.values.firstOrNull { it.accountName == from }?.accountId ?: "default",
                                accountName = from, category = row.string(5).ifBlank { "Transfer" },
                                notes = "To: $to · " + row.string(6), referenceNumber = row.string(5),
                                isRecurring = old?.isRecurring ?: false, recurrenceRule = old?.recurrenceRule.orEmpty(),
                                source = "workbook", synced = true
                            )
                            dao.insertTransaction(item)
                            row.text(8, now)
                            row.text(9, hash(values))
                            localTransactions[id] = item
                            importedTransactions++
                        }
                    }

                    // Import portfolio holdings first so transaction rows can resolve their Investment IDs.
                    val portfolioSheetForRead = book.getSheet("Investment Portfolio")
                    val localInvestments = dao.allInvestments().associateBy { it.investmentId }.toMutableMap()
                    for (rowIndex in 3..portfolioSheetForRead.lastRowNum) {
                        val row = portfolioSheetForRead.getRow(rowIndex) ?: continue
                        val name = row.string(0)
                        if (name.isBlank()) continue
                        val currency = row.string(6).ifBlank { "INR" }
                        val id = row.string(7).ifBlank {
                            localInvestments.values.firstOrNull {
                                it.name.equals(name, true) && it.category.equals(row.string(1), true) &&
                                    it.platform.equals(row.string(2), true) && it.currency.equals(currency, true)
                            }?.investmentId ?: UUID.randomUUID().toString()
                        }
                        val stamp = row.string(8)
                        val values = listOf(name, row.string(1), row.string(2), row.string(3),
                            row.number(4).toString(), row.number(5).toString(), currency)
                        val currentHash = hash(values)
                        val snapshot = row.string(9)
                        if (row.string(7).isBlank()) {
                            row.text(7, id); row.text(8, LocalDateTime.now().toString()); row.text(9, currentHash)
                        }
                        val old = localInvestments[id]
                        val changed = snapshot.isNotBlank() && snapshot != currentHash
                        if (changed && old != null && old.updatedAt > stamp) {
                            conflicts++; conflictIds.add(id); continue
                        }
                        if (old == null || changed) {
                            val now = LocalDateTime.now().toString()
                            val item = InvestmentEntity(
                                investmentId = id, name = name, category = row.string(1).ifBlank { "Other" },
                                platform = row.string(2), purchaseDate = row.date(3),
                                initialInvestedAmount = row.number(4), currentValue = row.number(5),
                                currency = currency, notes = old?.notes.orEmpty(),
                                createdAt = old?.createdAt ?: now, updatedAt = now
                            )
                            dao.insertInvestment(item)
                            localInvestments[id] = item
                            row.text(8, now); row.text(9, currentHash)
                        }
                    }

                    // Import investment valuation history after holdings so every valuation has a valid holding.
                    val localValuations = dao.allInvestmentValuations().associateBy { it.valuationId }.toMutableMap()
                    val valuationSheetForRead = book.getSheet("Investment Valuations")
                    for (rowIndex in 3..valuationSheetForRead.lastRowNum) {
                        val row = valuationSheetForRead.getRow(rowIndex) ?: continue
                        val date = row.date(0)
                        val name = row.string(2)
                        val value = row.number(3)
                        if (date.isBlank() || value <= 0.0) continue
                        val investmentId = row.string(1).ifBlank {
                            localInvestments.values.firstOrNull { it.name.equals(name, true) }?.investmentId.orEmpty()
                        }
                        if (investmentId.isBlank() || investmentId !in localInvestments) continue
                        val id = UUID.nameUUIDFromBytes("$investmentId|$date".toByteArray(Charsets.UTF_8)).toString()
                        if (id !in localValuations) {
                            val now = row.string(4).ifBlank { LocalDateTime.now().toString() }
                            val item = InvestmentValuationEntity(
                                valuationId = id, investmentId = investmentId, asOnDate = date, value = value,
                                currency = row.string(5).ifBlank { localInvestments[investmentId]?.currency ?: "INR" },
                                createdAt = now
                            )
                            dao.insertInvestmentValuation(item)
                            localValuations[id] = item
                        }
                    }

                    // Import debt records and their valuation history.
                    val localDebts = dao.allDebts().associateBy { it.debtId }.toMutableMap()
                    val debtSheetForRead = book.getSheet("Debts")
                    for (rowIndex in 3..debtSheetForRead.lastRowNum) {
                        val row = debtSheetForRead.getRow(rowIndex) ?: continue
                        val title = row.string(0)
                        if (title.isBlank()) continue
                        val id = row.string(9).ifBlank {
                            localDebts.values.firstOrNull {
                                it.title.equals(title, true) && it.direction.equals(row.string(1), true) &&
                                    it.personOrInstitution.equals(row.string(2), true)
                            }?.debtId ?: UUID.randomUUID().toString()
                        }
                        val stamp = row.string(10)
                        val debtType = row.string(12).ifBlank { "Other" }
                        val currency = row.string(13).ifBlank { "INR" }
                        val values = listOf(title, row.string(1), row.string(2), row.number(3).toString(),
                            row.number(4).toString(), row.string(5), row.string(6), row.number(7).toString(),
                            row.string(8), debtType, currency)
                        val currentHash = hash(values)
                        val snapshot = row.string(11)
                        if (row.string(9).isBlank()) {
                            row.text(9, id); row.text(10, LocalDateTime.now().toString()); row.text(11, currentHash)
                        }
                        val old = localDebts[id]
                        val changed = snapshot.isNotBlank() && snapshot != currentHash
                        if (changed && old != null && old.updatedAt > stamp) {
                            conflicts++; conflictIds.add(id); continue
                        }
                        if (old == null || changed) {
                            val now = LocalDateTime.now().toString()
                            val item = DebtEntity(
                                debtId = id, title = title, direction = row.string(1).ifBlank { "Owed" },
                                personOrInstitution = row.string(2), originalAmount = row.number(3),
                                outstandingAmount = row.number(4), startDate = row.date(5), dueDate = row.date(6),
                                interestRate = row.number(7), notes = row.string(8), debtType = debtType,
                                currency = currency, createdAt = old?.createdAt ?: now, updatedAt = now
                            )
                            dao.insertDebt(item); localDebts[id] = item
                            row.text(10, now); row.text(11, currentHash)
                        }
                    }
                    val localDebtValuations = dao.allDebtValuations().associateBy { it.valuationId }.toMutableMap()
                    val debtHistorySheet = book.getSheet("Debt History")
                    for (rowIndex in 3..debtHistorySheet.lastRowNum) {
                        val row = debtHistorySheet.getRow(rowIndex) ?: continue
                        val date = row.date(0)
                        val debtId = row.string(1)
                        val amount = row.number(4)
                        if (date.isBlank() || debtId !in localDebts || amount < 0.0) continue
                        val id = UUID.nameUUIDFromBytes("$debtId|$date".toByteArray(Charsets.UTF_8)).toString()
                        if (id !in localDebtValuations) {
                            val item = DebtValuationEntity(
                                valuationId = id, debtId = debtId, asOnDate = date,
                                outstandingAmount = amount,
                                createdAt = row.string(5).ifBlank { LocalDateTime.now().toString() }
                            )
                            dao.insertDebtValuation(item); localDebtValuations[id] = item
                        }
                    }

                    // Import recurring schedules. Columns H:M are sync metadata and investment linkage.
                    val recurringSheetForRead = book.getSheet("Recurring")
                    val recurringHeader = recurringSheetForRead.getRow(2)
                    val legacyRecurringLayout = recurringHeader?.string(4)?.contains("Next Date", true) == true
                    val deletedRecurringIds = dao.deletedRecurringIds().toSet()
                    for (index in recurringSheetForRead.lastRowNum downTo 3) {
                        val row = recurringSheetForRead.getRow(index) ?: continue
                        if (row.string(10) in deletedRecurringIds) {
                            recurringSheetForRead.removeRow(row)
                            if (index < recurringSheetForRead.lastRowNum) recurringSheetForRead.shiftRows(index + 1, recurringSheetForRead.lastRowNum, -1)
                        }
                    }
                    val localRecurring = dao.allRecurringTransactions().associateBy { it.recurringId }.toMutableMap()
                    for (rowIndex in 3..recurringSheetForRead.lastRowNum) {
                        val row = recurringSheetForRead.getRow(rowIndex) ?: continue
                        val name = row.string(0)
                        val category = row.string(1)
                        val amount = row.number(2)
                        val frequency = row.string(if (legacyRecurringLayout) 3 else 4)
                        val frequencyType = when {
                            frequency.contains("weekly", true) -> "weekly"
                            frequency.contains("yearly", true) || frequency.contains("annual", true) -> "yearly"
                            else -> "monthly"
                        }
                        val recurrenceTime = WorkbookSyncValues.normalizeTime(if (legacyRecurringLayout) "" else row.string(15), "09:00")
                        val nextDate = row.date(if (legacyRecurringLayout) 4 else 5)
                        val accountName = row.string(if (legacyRecurringLayout) 5 else 6).ifBlank { "Cash" }
                        if ((name.isBlank() && category.isBlank()) || amount <= 0.0 || nextDate.isBlank()) continue
                        val status = if (legacyRecurringLayout) listOf("expense", "Active") else row.string(7).split("·")
                        val type = status.firstOrNull()?.trim()?.lowercase().orEmpty().ifBlank { "expense" }
                        val active = status.getOrNull(1)?.trim()?.equals("Paused", true) != true
                        val dayFromFrequency = Regex("(?:day\\s*)(\\d{1,2})", RegexOption.IGNORE_CASE)
                            .find(frequency)?.groupValues?.getOrNull(1)?.toIntOrNull()
                        val day = (dayFromFrequency ?: runCatching { LocalDate.parse(nextDate).dayOfMonth }.getOrDefault(1)).coerceIn(1, 31)
                        val id = if (legacyRecurringLayout) {
                            localRecurring.values.firstOrNull {
                                it.category.equals(category, true) && it.amount == amount &&
                                    it.accountName.equals(accountName, true) && it.nextDueDate == nextDate
                            }?.recurringId ?: UUID.randomUUID().toString()
                        } else row.string(10).ifBlank {
                            localRecurring.values.firstOrNull {
                                it.category.equals(category, true) && it.amount == amount &&
                                    it.accountName.equals(accountName, true) && it.nextDueDate == nextDate
                            }?.recurringId ?: UUID.randomUUID().toString()
                        }
                        val currency = if (legacyRecurringLayout) "INR" else row.string(3).ifBlank { "INR" }
                        val investmentId = if (legacyRecurringLayout) null else row.string(8).ifBlank { null }
                        val investmentName = if (legacyRecurringLayout) "" else row.string(9)
                        val stamp = if (legacyRecurringLayout) "" else row.string(11)
                        val startDate = if (legacyRecurringLayout) nextDate else row.date(13).ifBlank { nextDate }
                        val targetAccount = if (legacyRecurringLayout) "" else row.string(14)
                        val endDate = if (legacyRecurringLayout) null else row.date(16).ifBlank { null }
                        val recurringNotes = if (legacyRecurringLayout) row.string(6).ifBlank { name } else name
                        val snapshotValues = listOf(type, amount.toString(), currency,
                            accountName, category, recurringNotes, startDate, nextDate, frequencyType, day.toString(),
                            active.toString(), targetAccount, investmentId.orEmpty(), investmentName, recurrenceTime)
                        val legacySnapshotValues = listOf(type, amount.toString(), currency,
                            accountName, category, recurringNotes, startDate, nextDate, day.toString(),
                            active.toString(), targetAccount, investmentId.orEmpty(), investmentName)
                        val currentHash = hash(if (endDate == null) snapshotValues else snapshotValues + endDate)
                        val snapshot = if (legacyRecurringLayout) "" else row.string(12)
                        if (legacyRecurringLayout || row.string(10).isBlank()) {
                            row.text(10, id); row.text(11, LocalDateTime.now().toString()); row.text(12, currentHash)
                        }
                        val old = localRecurring[id]
                        val changed = snapshot.isNotBlank() && snapshot != currentHash && snapshot != hash(legacySnapshotValues)
                        if (changed && old != null && old.updatedAt > stamp) {
                            conflicts++; conflictIds.add(id); continue
                        }
                        if (old == null || changed) {
                            val now = LocalDateTime.now().toString()
                            val item = RecurringTransactionEntity(
                                recurringId = id, transactionType = type, amount = amount,
                                currency = currency,
                                accountId = localAccounts.values.firstOrNull { it.accountName.equals(accountName, true) }?.accountId ?: "default",
                                accountName = accountName, category = category.ifBlank { "Other" },
                                notes = recurringNotes, startDate = startDate, nextDueDate = nextDate, recurrenceDay = day,
                                recurrenceFrequency = frequencyType, recurrenceTime = recurrenceTime, endDate = endDate,
                                targetAccount = targetAccount, investmentId = investmentId, investmentName = investmentName,
                                isActive = active, createdAt = old?.createdAt ?: now, updatedAt = now
                            )
                            dao.insertRecurringTransaction(item); localRecurring[id] = item
                            row.text(11, now); row.text(12, currentHash)
                        }
                    }

                    // Older workbooks store holdings as "Holding" rows in Investments rather than
                    // in the separate Investment Portfolio tab. Import those rows as real holdings.
                    val investmentSheet = book.getSheet("Investments")
                    for (rowIndex in 3..investmentSheet.lastRowNum) {
                        val row = investmentSheet.getRow(rowIndex) ?: continue
                        if (!row.string(2).equals("Holding", true) && !row.string(11).startsWith("HOLDING:")) continue
                        val name = row.string(1)
                        if (name.isBlank()) continue
                        val currency = row.string(15).ifBlank { "INR" }
                        val id = row.string(14).ifBlank {
                            row.string(11).removePrefix("HOLDING:").takeIf { row.string(11).startsWith("HOLDING:") }
                                ?: localInvestments.values.firstOrNull {
                                    it.name.equals(name, true) && it.category.equals(row.string(2), true) &&
                                        it.platform.equals(row.string(3), true) && it.currency.equals(currency, true)
                                }?.investmentId ?: UUID.randomUUID().toString()
                        }
                        val stamp = row.string(12)
                        val values = listOf(row.string(0), name, row.string(2), row.string(3),
                            row.number(5).toString(), row.number(8).toString(), currency)
                        val currentHash = hash(values)
                        val snapshot = row.string(13)
                        if (row.string(14).isBlank()) row.text(14, id)
                        val old = localInvestments[id]
                        val changed = snapshot.isNotBlank() && snapshot != currentHash
                        if (changed && old != null && old.updatedAt > stamp) {
                            conflicts++; conflictIds.add(id); continue
                        }
                        if (old == null || changed) {
                            val now = LocalDateTime.now().toString()
                            val item = InvestmentEntity(
                                investmentId = id, name = name, category = old?.category ?: "Other",
                                platform = row.string(3), purchaseDate = row.date(0),
                                initialInvestedAmount = row.number(5), currentValue = row.number(8),
                                currency = currency, notes = row.string(10),
                                createdAt = old?.createdAt ?: now, updatedAt = now
                            )
                            dao.insertInvestment(item); localInvestments[id] = item
                            row.text(12, now); row.text(13, currentHash)
                        }
                    }

                    // Import investment contributions and redemptions from the Investments tab.
                    for (rowIndex in 3..investmentSheet.lastRowNum) {
                        val row = investmentSheet.getRow(rowIndex) ?: continue
                        val date = row.date(0)
                        val name = row.string(1)
                        // Holding rows are portfolio snapshots, not contribution transactions.
                        // Their initial invested amount is shown in column F for reporting only.
                        if (row.string(2).equals("Holding", true) || row.string(11).startsWith("HOLDING:")) continue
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
                                transactionId = id, transactionDate = date, transactionTime = old?.transactionTime ?: "12:00:00",
                                createdAt = old?.createdAt ?: now, updatedAt = now,
                                transactionType = "investment",
                                amount = if (contribution > 0.0) contribution else redemption,
                                currency = row.string(15).ifBlank { "INR" },
                                accountId = localAccounts.values.firstOrNull { it.accountName == row.string(4) }?.accountId ?: "default",
                                accountName = row.string(4).ifBlank { "Cash" },
                                category = name.ifBlank { "Investment" }, investmentId = row.string(14).ifBlank { old?.investmentId },
                                merchantOrPayee = name, notes = row.string(10),
                                isRecurring = old?.isRecurring ?: false, recurrenceRule = old?.recurrenceRule.orEmpty(),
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
                                location = row.string(6), notes = row.string(7), currency = row.string(11).ifBlank { "INR" },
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
                    val investmentValuationsMaster = dao.allInvestmentValuations()
                    val debtsMaster = dao.allDebts()
                    val assetsMaster = dao.allAssets()
                    val recurringMaster = dao.allRecurringTransactions()
                    val accountBalances = calculateAccountBalances(context, accounts, transactions)
                    writeAccounts(accountSheet, accounts, accountBalances, conflictIds)
                    writeTransactions(context, transactionSheet, transactions, conflictIds, defaultCurrency)
                    writeTransfers(transferSheet, transactions.filter { it.transactionType == "transfer" }, conflictIds)
                    writeInvestments(context, book.getSheet("Investments"), transactions.filter { it.transactionType == "investment" }, investmentsMaster, investmentValuationsMaster, transactions, defaultCurrency, conflictIds)
                    ensureHeader(book.getSheet("Investments"), 2, listOf("Date","Investment / Fund","Type","Platform","Folio / Account","Contribution (Original)","Redemption (Original)","Units","Latest Value (Original)","Benchmark / Goal","Notes","TrackPense ID","Updated At","Snapshot","Investment ID","Currency","Converted Contribution ($defaultCurrency)","Invested (Default Currency)","Current Value (Default Currency)","Reporting Currency"))
                    val portfolioSheet = book.getSheet("Investment Portfolio") ?: book.createSheet("Investment Portfolio")
                    ensureHeader(portfolioSheet, 2, listOf("Investment / Fund","Type","Platform","Purchase Date","Initial Invested (Original)","Current Value (Original)","Currency","TrackPense ID","Updated At","Snapshot","Invested (Default Currency)","Current Value (Default Currency)","Reporting Currency"))
                    writeInvestmentPortfolio(context, portfolioSheet, investmentsMaster, investmentValuationsMaster, transactions, defaultCurrency)
                    ensureHeader(book.getSheet("Debts"), 2, listOf("Debt Name","Direction","Person / Institution","Original Amount (Original)","Outstanding (Original)","Start Date","Due Date","Interest Rate %","Notes","TrackPense ID","Updated At","Snapshot","Debt Type","Currency"))
                    ensureHeader(book.getSheet("Investment Valuations"), 2, listOf("As On Date","Investment ID","Investment / Fund","Value (Original)","Recorded At","Currency","Value (Default Currency)","Reporting Currency"))
                    ensureHeader(book.getSheet("Debt History"), 2, listOf("As On Date","Debt ID","Debt Name","Direction","Outstanding (Original)","Recorded At","Currency"))
                    ensureHeader(book.getSheet("Monthly Tracking"), 2, listOf("Month","Income ($defaultCurrency)","Expenses ($defaultCurrency)","Investments ($defaultCurrency)","Net Savings ($defaultCurrency)"))
                    ensureHeader(book.getSheet("Yearly Tracking"), 2, listOf("Year","Income ($defaultCurrency)","Expenses ($defaultCurrency)","Investments ($defaultCurrency)","Net Savings ($defaultCurrency)"))
                    ensureHeader(book.getSheet("Yearly Report"), 2, listOf("Metric","Value"))
                    ensureHeader(book.getSheet("Category Analysis"), 2, listOf("Category","Annual Spend (Default Currency)","Share of Expenses","Monthly Average (Default Currency)","Notes / Budget (Default Currency)"))
                    ensureHeader(book.getSheet("Net Worth"), 2, listOf("Asset","Category","Current Value (Original)","Currency","Notes","Current Value ($defaultCurrency)","Reporting Currency"))
                    ensureHeader(book.getSheet("Recurring"), 2, listOf("Name","Category","Amount (Original)","Currency","Frequency","Next Date","Account","Notes"))
                    ensureHeader(book.getSheet("Dashboard"), 2, listOf("Metric","Value"))
                    val categoryHeader = book.getSheet("Category Analysis").getRow(2) ?: book.getSheet("Category Analysis").createRow(2)
                    listOf("Category","Annual Spend ($defaultCurrency)","Share of Expenses","Monthly Average ($defaultCurrency)","Notes / Budget ($defaultCurrency)").forEachIndexed { index, label -> categoryHeader.getCell(index)?.setCellValue(label) ?: categoryHeader.createCell(index).setCellValue(label) }
                    val txHeader = transactionSheet.getRow(2) ?: transactionSheet.createRow(2)
                    listOf("Date","Month","Year","Description","Category","Subcategory","Income (Original)","Expense (Original)","Account","Payment Method","Need / Want","Recurring?","Notes","Reference","TrackPense ID","Updated At","Snapshot","Type","Investment ID","Amount (Original)","Currency","Converted Income ($defaultCurrency)","Converted Expense ($defaultCurrency)","Reporting Currency","Transaction Time (HH:mm)","Recurring Schedule ID").forEachIndexed { index, label -> txHeader.getCell(index)?.setCellValue(label) ?: txHeader.createCell(index).setCellValue(label) }
                    val transfersHeader = transferSheet.getRow(2) ?: transferSheet.createRow(2)
                    listOf("Date","From Account","To Account","Amount (Original)","Transfer Fee (Original)","Reference / Purpose","Notes","TrackPense ID","Updated At","Snapshot","Currency").forEachIndexed { index, label -> transfersHeader.getCell(index)?.setCellValue(label) ?: transfersHeader.createCell(index).setCellValue(label) }
                    val investmentsHeader = book.getSheet("Investments").getRow(2) ?: book.getSheet("Investments").createRow(2)
                    investmentsHeader.getCell(5)?.setCellValue("Contribution (Original)")
                    investmentsHeader.getCell(6)?.setCellValue("Redemption (Original)")
                    investmentsHeader.getCell(8)?.setCellValue("Latest Value (Original)")
                    investmentsHeader.getCell(15)?.setCellValue("Currency")
                    val accountsHeader = accountSheet.getRow(2) ?: accountSheet.createRow(2)
                    accountsHeader.getCell(4)?.setCellValue("Opening Balance (Original)")
                    accountsHeader.getCell(5)?.setCellValue("Current Balance (Original)")
                    val assetsHeader = book.getSheet("Assets").getRow(2) ?: book.getSheet("Assets").createRow(2)
                    assetsHeader.getCell(3)?.setCellValue("Purchase Value (Original)")
                    assetsHeader.getCell(4)?.setCellValue("Current Value (Original)")
                    assetsHeader.getCell(11)?.setCellValue("Currency")
                    listOf("Month","Income ($defaultCurrency)","Expenses ($defaultCurrency)","Investments ($defaultCurrency)","Net Savings ($defaultCurrency)").forEachIndexed { index, label -> book.getSheet("Monthly Tracking").getRow(2)?.getCell(index)?.setCellValue(label) }
                    listOf("Year","Income ($defaultCurrency)","Expenses ($defaultCurrency)","Investments ($defaultCurrency)","Net Savings ($defaultCurrency)").forEachIndexed { index, label -> book.getSheet("Yearly Tracking").getRow(2)?.getCell(index)?.setCellValue(label) }
                    writeMonthlyTracking(context, book.getSheet("Monthly Tracking"), transactions, defaultCurrency)
                    writeYearlyTracking(context, book.getSheet("Yearly Tracking"), transactions, defaultCurrency)
                    ensureHeader(book.getSheet("Yearly Report"), 2, listOf("Annual Review","Value"))
                    writeYearlyReport(context, book.getSheet("Yearly Report"), transactions, defaultCurrency)
                    writeCategoryAnalysis(context, book.getSheet("Category Analysis"), transactions, defaultCurrency)
                    writeNetWorth(context, book.getSheet("Net Worth"), accounts, accountBalances, assetsMaster, investmentsMaster, investmentValuationsMaster, transactions, debtsMaster, defaultCurrency)
                    writeRecurring(book.getSheet("Recurring"), recurringMaster)
                    writeDashboard(context, book.getSheet("Dashboard"), transactions, accounts, accountBalances, assetsMaster, investmentsMaster, investmentValuationsMaster, debtsMaster, defaultCurrency)
                    val profileDataRow = book.getSheet("Profile").getRow(0) ?: book.getSheet("Profile").createRow(0)
                    profileDataRow.createCell(0).setCellValue("User Name")
                    profileDataRow.createCell(1).setCellValue(context.getSharedPreferences("trackpense", Context.MODE_PRIVATE).getString("profile_name", "") ?: "")
                    // A separate Assets tab is added without changing the existing report tabs.
                    val assetsSheet = book.getSheet("Assets") ?: book.createSheet("Assets")
                    ensureHeader(assetsSheet, 2, listOf("Name","Category","Purchase Date","Purchase Value (Original)","Current Value (Original)","Ownership","Location","Notes","TrackPense ID","Updated At","Snapshot","Currency"))
                    writeAssets(assetsSheet, dao.allAssets(), conflictIds)
                    writeDebts(book.getSheet("Debts"), dao.allDebts())
                    writeInvestmentValuations(context, book.getSheet("Investment Valuations"), investmentValuationsMaster, investmentsMaster, defaultCurrency)
                    writeDebtValuations(book.getSheet("Debt History"), dao.allDebtValuations(), dao.allDebts())
                    applyWorkbookStyling(book, defaultCurrency)

                    if (file == null) {
                        file = folder!!.createFile("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", FILE_NAME)
                            ?: error("Could not create the Excel workbook in the selected folder.")
                    }
                    // Stage and validate the XLSX before touching the user's workbook.
                    // Keep a byte-for-byte backup so a provider write failure can be rolled back.
                    val stagedFile = File.createTempFile("trackpense_sync_", ".xlsx", context.cacheDir)
                    val backupFile = if (!isRecoveryExport) File.createTempFile("trackpense_backup_", ".xlsx", context.cacheDir) else null
                    try {
                        FileOutputStream(stagedFile).use { stagedOutput ->
                            book.write(stagedOutput)
                            // This is a cache staging file, not the user's document.
                            // Some Android/OEM filesystems reject FileDescriptor.sync()
                            // for cache-backed descriptors even after a successful write.
                            stagedOutput.flush()
                        }
                        // A successful POI write is not enough: reopen the staged package to
                        // catch truncated or structurally invalid XLSX output before replacement.
                        // Use the stream-based POI path on Android. POI 3.17's File/ZipFile
                        // path wraps Android ZipFile entry streams in ThresholdInputStream;
                        // Android's ZipFile inflater then throws a ClassCastException.
                        FileInputStream(stagedFile).use { stagedInput ->
                            WorkbookFactory.create(stagedInput).use { validationWorkbook ->
                                require(validationWorkbook.numberOfSheets > 0) { "The generated workbook contains no sheets." }
                                require(validationWorkbook.getSheet("Transactions") != null) { "The generated workbook is missing its Transactions sheet." }
                            }
                        }
                        if (backupFile != null) {
                            val backupInput = context.contentResolver.openInputStream(file!!.uri)
                                ?: error("Could not create a safety backup of the existing workbook.")
                            backupInput.use { input ->
                                FileOutputStream(backupFile).use { output ->
                                    input.copyTo(output)
                                    output.flush()
                                }
                            }
                            require(backupFile.length() > 0L) { "The existing workbook backup is empty; sync was stopped." }
                        }
                        try {
                            val output = context.contentResolver.openOutputStream(file!!.uri, "wt")
                                ?: error("Could not write the Excel workbook. Check folder permissions.")
                            output.use { target -> FileInputStream(stagedFile).use { it.copyTo(target) } }
                        } catch (writeError: Throwable) {
                            if (backupFile != null && backupFile.exists() && backupFile.length() > 0L) {
                                runCatching {
                                    val restore = context.contentResolver.openOutputStream(file!!.uri, "wt")
                                        ?: error("Could not reopen the workbook to restore its backup.")
                                    restore.use { target -> FileInputStream(backupFile).use { it.copyTo(target) } }
                                }.onFailure { restoreError ->
                                    writeError.addSuppressed(restoreError)
                                }
                            }
                            throw writeError
                        }
                        // Verify the bytes that actually reached the selected document.
                        val verifyInput = context.contentResolver.openInputStream(file!!.uri)
                            ?: error("Could not verify the saved workbook.")
                        verifyInput.use { WorkbookFactory.create(it).use { saved ->
                            require(saved.numberOfSheets > 0 && saved.getSheet("Transactions") != null) {
                                "The saved workbook failed validation."
                            }
                        } }
                    } finally {
                        stagedFile.delete()
                        backupFile?.delete()
                    }
                    val diagnosticPrefs = context.getSharedPreferences("trackpense_sync_diagnostics", Context.MODE_PRIVATE)
                    val conflictSummary = conflictIds.joinToString(",")
                    diagnosticPrefs.edit()
                        .putString("last_sync_at", LocalDateTime.now().toString())
                        .putString("last_sync_mode", if (isRecoveryExport) "initial_export_or_recovery" else "two_way_sync")
                        .putInt("last_conflict_count", conflicts)
                        .putString("last_conflict_ids", conflictSummary)
                        .putString("last_sync_message", when { isNewWorkbook -> "New workbook initialized from local app data."; isEmptyExistingWorkbook -> "Empty workbook rebuilt from local app data."; else -> "Existing workbook synchronized." })
                        .putBoolean("workbook_initialized", true)
                        .apply()
                    WorkbookSyncResult(
                        importedTransactions, importedAccounts, importedAssets, conflicts,
                        (when { isNewWorkbook -> "New workbook created and initialized from app data"; isEmptyExistingWorkbook -> "Empty workbook recovered from local app data"; else -> "Workbook updated" }) +
                            " · ${transactions.size} transactions · ${accounts.size} accounts · ${assetsMaster.size} assets exported" +
                            if (conflicts > 0) " · $conflicts conflicts need review (IDs: $conflictSummary)" else ""
                    )
                }
            }
        }

    private fun createTemplate(book: Workbook) {
        val names = listOf("Start Here","Dashboard","Accounts","Transactions","Transfers","Investments","Debts",
            "Monthly Tracking","Yearly Tracking","Yearly Report","Category Analysis","Net Worth","Recurring","Investment Portfolio","Investment Valuations","Debt History")
        names.forEach { book.createSheet(it) }
        ensureHeader(book.getSheet("Start Here"), 0, listOf("TrackPense Finance Tracker","Choose this folder in TrackPense Settings to keep the workbook in sync."))
        ensureHeader(book.getSheet("Dashboard"), 2, listOf("Metric","Value"))
        ensureHeader(book.getSheet("Accounts"), 2, listOf("Account Name","Institution","Account Type","Currency","Opening Balance (₹)","Current Balance (calculated)","Notes","TrackPense ID","Updated At","Snapshot"))
        ensureHeader(book.getSheet("Transactions"), 2, listOf("Date","Month","Year","Description","Category","Subcategory","Income (₹)","Expense (₹)","Account","Payment Method","Need / Want","Recurring?","Notes","Reference","TrackPense ID","Updated At","Snapshot","Type","Investment ID","Amount (Original)","Currency"))
        ensureHeader(book.getSheet("Transfers"), 2, listOf("Date","From Account","To Account","Amount (₹)","Transfer Fee (₹)","Reference / Purpose","Notes","TrackPense ID","Updated At","Snapshot"))
        ensureHeader(book.getSheet("Investments"), 2, listOf("Date","Investment / Fund","Type","Platform","Folio / Account","Contribution (₹)","Redemption (₹)","Units","Latest Value (₹)","Benchmark / Goal","Notes","TrackPense ID","Updated At","Snapshot","Investment ID"))
        ensureHeader(book.getSheet("Debts"), 2, listOf("Debt Name","Direction","Person / Institution","Original Amount (₹)","Outstanding (₹)","Start Date","Due Date","Interest Rate %","Notes","TrackPense ID","Updated At","Snapshot","Debt Type","Currency"))
        ensureHeader(book.getSheet("Monthly Tracking"), 2, listOf("Month","Income (₹)","Expenses (₹)","Investments (₹)","Net Savings (₹)"))
        ensureHeader(book.getSheet("Yearly Tracking"), 2, listOf("Year","Income (₹)","Expenses (₹)","Investments (₹)","Net Savings (₹)"))
        ensureHeader(book.getSheet("Yearly Report"), 2, listOf("Metric","Value"))
        ensureHeader(book.getSheet("Category Analysis"), 2, listOf("Category","Expense Total (₹)"))
        ensureHeader(book.getSheet("Net Worth"), 2, listOf("Asset","Category","Current Value (₹)","Notes"))
        ensureHeader(book.getSheet("Recurring"), 2, listOf("Name","Category","Amount (₹)","Currency","Frequency","Next Date","Account","Status / Type","Investment ID","Investment Name","TrackPense ID","Updated At","Snapshot","Start Date","Target Account","Recurrence Time (HH:mm)","End Date"))
    }

    private fun ensureSheets(book: Workbook) {
        val names = listOf("Start Here","Dashboard","Accounts","Transactions","Transfers","Investments","Debts",
            "Monthly Tracking","Yearly Tracking","Yearly Report","Category Analysis","Net Worth","Recurring","Assets","Investment Portfolio","Investment Valuations","Debt History")
        names.forEach { if (book.getSheet(it) == null) book.createSheet(it) }
        ensureHeader(book.getSheet("Accounts"), 2, listOf("Account Name","Institution","Account Type","Currency","Opening Balance (₹)","Current Balance (calculated)","Notes","TrackPense ID","Updated At","Snapshot"))
        ensureHeader(book.getSheet("Transactions"), 2, listOf("Date","Month","Year","Description","Category","Subcategory","Income (₹)","Expense (₹)","Account","Payment Method","Need / Want","Recurring?","Notes","Reference","TrackPense ID","Updated At","Snapshot","Type","Investment ID","Amount (Original)","Currency"))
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

    private fun prepareStartHereAndDashboard(book: Workbook, defaultCurrency: String) {
        val start = book.getSheet("Start Here") ?: book.createSheet("Start Here")
        while (start.lastRowNum >= 0) start.removeRow(start.getRow(start.lastRowNum) ?: break)
        start.mergedRegions.toList().forEach { start.removeMergedRegion(start.mergedRegions.indexOf(it)) }
        val dark = IndexedColors.DARK_GREEN.index
        val cream = IndexedColors.LIGHT_YELLOW.index
        val white = IndexedColors.WHITE.index
        val green = IndexedColors.DARK_TEAL.index
        val moneyFormat = "\"$defaultCurrency\" #,##0.00;[Red]-\"$defaultCurrency\" #,##0.00"
        val titleStyle = book.createCellStyle().apply {
            setFillForegroundColor(dark); setFillPattern(FillPatternType.SOLID_FOREGROUND)
            setVerticalAlignment(VerticalAlignment.CENTER)
            setFont(book.createFont().apply { setBold(true); setFontHeightInPoints(18); setColor(white); fontName = "Aptos Display" })
        }
        val subtitleStyle = book.createCellStyle().apply {
            setWrapText(true); setVerticalAlignment(VerticalAlignment.CENTER)
            setFont(book.createFont().apply { setFontHeightInPoints(10); setColor(IndexedColors.GREY_80_PERCENT.index) })
        }
        val sectionStyle = book.createCellStyle().apply {
            setFillForegroundColor(cream); setFillPattern(FillPatternType.SOLID_FOREGROUND)
            setFont(book.createFont().apply { setBold(true); setFontHeightInPoints(13); setColor(dark) })
        }
        val stepStyle = book.createCellStyle().apply {
            setFont(book.createFont().apply { setBold(true); setColor(green) })
            setVerticalAlignment(VerticalAlignment.CENTER)
        }
        val bodyStyle = book.createCellStyle().apply {
            setWrapText(true); setVerticalAlignment(VerticalAlignment.CENTER)
            setFont(book.createFont().apply { setFontHeightInPoints(10) })
            setBorderBottom(BorderStyle.HAIR)
        }
        fun put(rowIndex: Int, col: Int, value: String, style: CellStyle) {
            val row = start.getRow(rowIndex) ?: start.createRow(rowIndex)
            row.createCell(col).apply { setCellValue(value); cellStyle = style }
        }
        start.setColumnWidth(0, 28 * 256); start.setColumnWidth(1, 30 * 256)
        for (c in 2..5) start.setColumnWidth(c, 20 * 256)
        put(0,0,"TRACKPENSE | PERSONAL FINANCE WORKBOOK",titleStyle)
        start.addMergedRegion(CellRangeAddress(0,0,0,5)); start.getRow(0).heightInPoints = 32f
        put(1,0,"One workbook for monthly control, annual review, investments, transfers and net worth. Keep this file in your own Google Drive.",subtitleStyle)
        start.addMergedRegion(CellRangeAddress(1,1,0,5)); start.getRow(1).heightInPoints = 30f
        put(3,0,"HOW TO USE THIS WORKBOOK",sectionStyle); start.addMergedRegion(CellRangeAddress(3,3,0,5))
        val steps = listOf(
            "1. Set your year" to "Enter the reporting year on Dashboard. Monthly and yearly reports use this year.",
            "2. Add accounts" to "In Accounts, enter each bank, wallet, cash or credit-card account and its opening balance.",
            "3. Record activity" to "Use Transactions for income and expenses. Use Transfers for money moved between your own accounts.",
            "4. Record investments" to "Use Investments for SIPs, lump sums, redemptions and current values. Investments are not everyday expenses.",
            "5. Review monthly" to "Monthly Tracking gives income, expenses, savings and category spend for each month.",
            "6. Review annually" to "Yearly Tracking and Yearly Report summarise the selected year. Change Dashboard reporting year to review another year.",
            "7. Keep one workbook" to "Continue adding rows in the master data tabs each year. Do not create a new workbook annually."
        )
        steps.forEachIndexed { i, pair ->
            val r = 4 + i
            put(r,0,pair.first,stepStyle); put(r,1,pair.second,bodyStyle)
            start.addMergedRegion(CellRangeAddress(r,r,1,5))
            start.getRow(r).heightInPoints = 30f
        }
        put(13,0,"IMPORTANT NOTES",sectionStyle); start.addMergedRegion(CellRangeAddress(13,13,0,5))
        val notes = listOf(
            "• Transfers between your own accounts belong only in Transfers. They are not income or expenses.",
            "• Enter expenses and income as positive numbers in their respective columns.",
            "• Investments are tracked separately from everyday spending.",
            "• Template contains no personal financial data. Replace sample values with your own."
        )
        notes.forEachIndexed { i, note ->
            val r = 14 + i
            put(r,0,note,bodyStyle); start.addMergedRegion(CellRangeAddress(r,r,0,5))
            start.getRow(r).heightInPoints = 25f
        }
        start.setDefaultRowHeightInPoints(22f)

        val dash = book.getSheet("Dashboard") ?: book.createSheet("Dashboard")
        val oldYear = dash.getRow(3)?.getCell(1)?.let { runCatching { it.numericCellValue.toInt() }.getOrNull() }
            ?: LocalDate.now().year
        while (dash.lastRowNum >= 0) dash.removeRow(dash.getRow(dash.lastRowNum) ?: break)
        dash.mergedRegions.toList().forEach { dash.removeMergedRegion(dash.mergedRegions.indexOf(it)) }
        for ((col,width) in listOf(28,18,28,18,30,18,22,16).withIndex()) dash.setColumnWidth(col,width*256)
        fun cell(r:Int,c:Int,value:String,style:CellStyle?=null) {
            val x=(dash.getRow(r)?:dash.createRow(r)).createCell(c); x.setCellValue(value); if(style!=null)x.cellStyle=style
        }
        val dashTitle = book.createCellStyle().apply {
            cloneStyleFrom(titleStyle); setFont(book.createFont().apply { setBold(true); setFontHeightInPoints(18); setColor(white); fontName="Aptos Display" })
        }
        val dashSubtitle = book.createCellStyle().apply { cloneStyleFrom(subtitleStyle) }
        cell(0,0,"TRACKPENSE | DASHBOARD",dashTitle); dash.addMergedRegion(CellRangeAddress(0,0,0,7)); dash.getRow(0).heightInPoints=32f
        cell(1,0,"Your financial snapshot. Enter the year to review in B4.",dashSubtitle); dash.addMergedRegion(CellRangeAddress(1,1,0,7)); dash.getRow(1).heightInPoints=24f
        cell(3,0,"Reporting year")
        val yearStyle=book.createCellStyle().apply { setFillForegroundColor(cream); setFillPattern(FillPatternType.SOLID_FOREGROUND); setFont(book.createFont().apply { setBold(true); setColor(dark) }) }
        cell(3,1,oldYear.toString(),yearStyle)
        val labelStyle=book.createCellStyle().apply {
            setFillForegroundColor(green); setFillPattern(FillPatternType.SOLID_FOREGROUND)
            setAlignment(HorizontalAlignment.CENTER); setVerticalAlignment(VerticalAlignment.CENTER)
            setFont(book.createFont().apply { setBold(true); setColor(white); setFontHeightInPoints(10) })
        }
        val valueStyle=book.createCellStyle().apply {
            setFillForegroundColor(IndexedColors.LIGHT_TURQUOISE.index); setFillPattern(FillPatternType.SOLID_FOREGROUND)
            setAlignment(HorizontalAlignment.CENTER); setVerticalAlignment(VerticalAlignment.CENTER)
            setFont(book.createFont().apply { setBold(true); setColor(dark); setFontHeightInPoints(16) })
            setDataFormat(book.createDataFormat().getFormat(moneyFormat))
        }
        val percentStyle=book.createCellStyle().apply { cloneStyleFrom(valueStyle); setDataFormat(book.createDataFormat().getFormat("0.0%")) }
        val cards=listOf(
            Triple(5,0,"TOTAL INCOME · $defaultCurrency"),Triple(5,2,"TOTAL EXPENSES · $defaultCurrency"),Triple(5,4,"NET SAVINGS · $defaultCurrency"),Triple(5,6,"SAVINGS RATE"),
            Triple(9,0,"INVESTMENT CONTRIBUTIONS · $defaultCurrency"),Triple(9,2,"CURRENT INVESTMENT VALUE · $defaultCurrency"),Triple(9,4,"NET WORTH · $defaultCurrency")
        )
        cards.forEach { (r,c,label) ->
            cell(r,c,label,labelStyle); dash.addMergedRegion(CellRangeAddress(r,r,c,c+1))
            cell(r+1,c,"0",if(label=="SAVINGS RATE") percentStyle else valueStyle)
            dash.addMergedRegion(CellRangeAddress(r+1,r+1,c,c+1))
            dash.getRow(r).heightInPoints=25f; dash.getRow(r+1).heightInPoints=34f
        }
        cell(13,0,"QUICK CHECK",sectionStyle); dash.addMergedRegion(CellRangeAddress(13,13,0,7))
        listOf("Transactions count","Transfers count","Accounts listed","Uncategorised expenses").forEachIndexed { i,label ->
            cell(14+i,0,label); cell(14+i,1,"0")
        }
        dash.setDefaultRowHeightInPoints(22f)
    }

    private fun applyWorkbookStyling(book: Workbook, defaultCurrency: String) {
        val currencySymbol = runCatching { java.util.Currency.getInstance(defaultCurrency).symbol }.getOrDefault(defaultCurrency)
        val moneyFormat = "#,##0.00;[Red]-#,##0.00"
        val titleStyle = book.createCellStyle().apply {
            setFillForegroundColor(IndexedColors.DARK_BLUE.index)
            setFillPattern(FillPatternType.SOLID_FOREGROUND)
            setAlignment(HorizontalAlignment.LEFT)
            setVerticalAlignment(VerticalAlignment.CENTER)
            setFont(book.createFont().apply { setBold(true); setFontHeightInPoints(16); setColor(IndexedColors.WHITE.index) })
        }
        val subtitleStyle = book.createCellStyle().apply {
            setFillForegroundColor(IndexedColors.LIGHT_CORNFLOWER_BLUE.index)
            setFillPattern(FillPatternType.SOLID_FOREGROUND)
            setVerticalAlignment(VerticalAlignment.CENTER)
            setFont(book.createFont().apply { setItalic(true); setFontHeightInPoints(10); setColor(IndexedColors.GREY_80_PERCENT.index) })
        }
        val headerStyle = book.createCellStyle().apply {
            setFillForegroundColor(IndexedColors.TEAL.index)
            setFillPattern(FillPatternType.SOLID_FOREGROUND)
            setAlignment(HorizontalAlignment.CENTER)
            setVerticalAlignment(VerticalAlignment.CENTER)
            setWrapText(true)
            setFont(book.createFont().apply { setBold(true); setColor(IndexedColors.WHITE.index); setFontHeightInPoints(10) })
            setBorderBottom(BorderStyle.MEDIUM)
        }
        val bodyStyle = book.createCellStyle().apply {
            setVerticalAlignment(VerticalAlignment.CENTER)
            setBorderBottom(BorderStyle.HAIR)
            setFont(book.createFont().apply { setFontHeightInPoints(10) })
        }
        val alternateStyle = book.createCellStyle().apply {
            cloneStyleFrom(bodyStyle)
            setFillForegroundColor(IndexedColors.PALE_BLUE.index)
            setFillPattern(FillPatternType.SOLID_FOREGROUND)
        }
        val moneyStyle = book.createCellStyle().apply {
            cloneStyleFrom(bodyStyle)
            setDataFormat(book.createDataFormat().getFormat("#,##0.00;[Red]-#,##0.00"))
        }
        val moneyAlternateStyle = book.createCellStyle().apply {
            cloneStyleFrom(alternateStyle)
            setDataFormat(book.createDataFormat().getFormat(moneyFormat))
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
            if (sheet.sheetName == "Start Here" || sheet.sheetName == "Dashboard") continue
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
                runCatching { sheet.setAutoFilter(CellRangeAddress(2, maxOf(2, sheet.lastRowNum), 0, lastColumn)) }
            }
            sheet.createFreezePane(0, 3)
            for (column in 0..lastColumn) {
                if (sheet.isColumnHidden(column)) continue
                val width = (0..sheet.lastRowNum).mapNotNull { sheet.getRow(it)?.getCell(column)?.toString()?.length }.maxOrNull() ?: 12
                sheet.setColumnWidth(column, maxOf(12, minOf(34, width + 3)) * 256)
            }
        }
    }

    private fun ensureHeader(sheet: Sheet, rowIndex: Int, headers: List<String>) {
        val row = sheet.getRow(rowIndex) ?: sheet.createRow(rowIndex)
        headers.forEachIndexed { index, value ->
            if (row.getCell(index) == null || row.getCell(index).toString().isBlank()) row.createCell(index).setCellValue(value)
        }
    }

    private suspend fun calculateAccountBalances(context: Context, accounts: List<AccountEntity>, transactions: List<TransactionEntity>): Map<String, Double> {
        val balances = accounts.associate { it.accountId to it.openingBalance }.toMutableMap()
        val accountByName = accounts.associateBy { it.accountName.trim().lowercase() }
        transactions.forEach { transaction ->
            val source = accountByName[transaction.accountName.trim().lowercase()]
            val sourceAmount = source?.let { convertAmount(context, transaction.amount, transaction.currency, it.currency, transaction.transactionDate) }
            when (transaction.transactionType.lowercase()) {
                "income" -> if (source != null && sourceAmount != null) balances[source.accountId] = (balances[source.accountId] ?: 0.0) + sourceAmount
                "expense", "investment" -> if (source != null && sourceAmount != null) balances[source.accountId] = (balances[source.accountId] ?: 0.0) - sourceAmount
                "transfer" -> {
                    if (source != null && sourceAmount != null) balances[source.accountId] = (balances[source.accountId] ?: 0.0) - sourceAmount
                    val targetName = Regex("To:\\s*(.*?)\\s*(?:·|$)", RegexOption.IGNORE_CASE).find(transaction.notes)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                    val target = accountByName[targetName.lowercase()]
                    val targetAmount = target?.let { convertAmount(context, transaction.amount, transaction.currency, it.currency, transaction.transactionDate) }
                    if (target != null && targetAmount != null) balances[target.accountId] = (balances[target.accountId] ?: 0.0) + targetAmount
                }
            }
        }
        return balances
    }

    private fun writeAccounts(
        sheet: Sheet,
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
            // Use the same displayed cell values as account import conflict detection.
            // Raw Double strings differ from DataFormatter output, falsely flagging unchanged rows.
            row.text(9,hash(listOf(row.string(0),row.string(1),row.string(2),row.string(3),row.string(4),row.string(5),row.string(6))))
        }
    }

    private suspend fun writeTransactions(context: Context, sheet: Sheet, items: List<TransactionEntity>, conflicts: Set<String>, defaultCurrency: String) {
        val byId = mutableMapOf<String, Row>()
        for (i in 3..sheet.lastRowNum) sheet.getRow(i)?.let { r -> r.string(14).takeIf { it.isNotBlank() }?.let { byId[it] = r } }
        items.filterNot { it.transactionId in conflicts }.forEach { item ->
            val row = byId[item.transactionId] ?: sheet.createRow(nextRow(sheet))
            val income = if (item.transactionType == "income") item.amount else 0.0
            val expense = if (item.transactionType == "expense") item.amount else 0.0
            val converted = convertAmount(context, item.amount, item.currency, defaultCurrency, item.transactionDate)
            row.text(0,item.transactionDate); row.text(1,item.transactionDate.take(7)); row.text(2,item.transactionDate.take(4))
            row.text(3,item.description.ifBlank { item.merchantOrPayee.ifBlank { item.category } })
            row.text(4,item.category); row.text(5,item.subcategory); row.num(6,income); row.num(7,expense)
            row.text(8,item.accountName); row.text(9,item.paymentMethod); row.text(11,if(item.isRecurring) "Yes" else "No")
            row.text(12,item.notes); row.text(13,item.referenceNumber); row.text(14,item.transactionId); row.text(15,item.updatedAt)
            row.text(17,item.transactionType); row.text(18,item.investmentId.orEmpty())
            row.num(19,item.amount); row.text(20,item.currency)
            if (item.transactionType == "income") {
                if (converted == null) row.text(21, "Rate unavailable") else row.num(21, converted)
                row.text(22, "")
            } else if (item.transactionType == "expense") {
                row.text(21, "")
                if (converted == null) row.text(22, "Rate unavailable") else row.num(22, converted)
            } else {
                row.text(21, ""); row.text(22, "")
            }
            row.text(23, defaultCurrency)
            row.text(24, item.transactionTime.take(5)); row.text(25, item.recurrenceRule)
            row.text(16,hash(transactionValues(row)))
        }
    }

    private suspend fun calculatedInvestmentAmounts(
        context: Context,
        holding: InvestmentEntity,
        holdings: List<InvestmentEntity>,
        valuations: List<InvestmentValuationEntity>,
        transactions: List<TransactionEntity>
    ): Pair<Double?, Double?> {
        // Only explicitly linked contributions belong to a holding. Category/name
        // fallbacks can mistake the original purchase transaction for an additional
        // contribution and double-count the holding's initial invested amount.
        val entries = transactions.filter { item ->
            InvestmentContributionMath.isLinkedContribution(
                holding.investmentId, item.investmentId, item.transactionType
            )
        }
        val convertedEntries = mutableMapOf<String, Double>()
        for (entry in entries) {
            val amount = convertAmount(context, entry.amount, entry.currency, holding.currency, entry.transactionDate)
                ?: return null to null
            convertedEntries[entry.transactionId] = amount
        }
        val latest = valuations.filter { it.investmentId == holding.investmentId }
            .maxWithOrNull(compareBy<InvestmentValuationEntity> { it.asOnDate }.thenBy { it.createdAt })
        val invested = holding.initialInvestedAmount + entries.sumOf { convertedEntries[it.transactionId] ?: 0.0 }
        val current = if (latest != null) {
            // Older app versions wrote INR as the default valuation currency even for
            // foreign-currency holdings. In that case the holding currency is authoritative.
            val valuationCurrency = if (latest.currency == "INR" && holding.currency != "INR") holding.currency else latest.currency
            val baseValue = convertAmount(context, latest.value, valuationCurrency, holding.currency, latest.asOnDate)
                ?: return null to null
            val addedAfter = entries.filter { entry ->
                entry.transactionDate > latest.asOnDate ||
                    (entry.transactionDate == latest.asOnDate && entry.createdAt > latest.createdAt)
            }.sumOf { convertedEntries[it.transactionId] ?: 0.0 }
            baseValue + addedAfter
        } else if (holding.currentValue > 0.0) {
            holding.currentValue + entries.sumOf { convertedEntries[it.transactionId] ?: 0.0 }
        } else invested
        return invested to current
    }

    private suspend fun convertAmount(context: Context, amount: Double, from: String, to: String, date: String): Double? {
        if (from == to) return amount
        return runCatching { amount * CurrencyRates.fetch(context, date, from, to) }
            .getOrNull()?.takeIf { it.isFinite() }
    }

    private suspend fun convertedTotal(context: Context, items: List<TransactionEntity>, defaultCurrency: String): Double? {
        var total = 0.0
        for (item in items) {
            val converted = convertAmount(context, item.amount, item.currency, defaultCurrency, item.transactionDate) ?: return null
            total += converted
        }
        return total
    }

    private fun reportValue(value: Double?): Any = value ?: "Rate unavailable"

    private suspend fun writeInvestments(context: Context, sheet: Sheet, items: List<TransactionEntity>, holdings: List<InvestmentEntity>, valuations: List<InvestmentValuationEntity>, transactions: List<TransactionEntity>, defaultCurrency: String, conflicts: Set<String>) {
        val byId = mutableMapOf<String, Row>()
        for (i in 3..sheet.lastRowNum) sheet.getRow(i)?.let { r -> r.string(11).takeIf { it.isNotBlank() }?.let { byId[it] = r } }
        items.filterNot { it.transactionId in conflicts }.forEach { item ->
            val row = byId[item.transactionId] ?: sheet.createRow(nextRow(sheet))
            row.text(0,item.transactionDate); row.text(1,item.category); row.text(2,"Contribution")
            row.text(4,item.accountName); row.num(5,item.amount); row.num(6,0.0); row.num(7,0.0); row.num(8,0.0)
            row.text(10,item.notes); row.text(11,item.transactionId); row.text(12,item.updatedAt)
            row.text(14,item.investmentId.orEmpty()); row.text(15,item.currency)
            val convertedContribution = convertAmount(context, item.amount, item.currency, defaultCurrency, item.transactionDate)
            if (convertedContribution != null) row.num(16, convertedContribution) else row.text(16, "Rate unavailable")
            row.text(17, ""); row.text(18, ""); row.text(19, defaultCurrency)
            row.text(13,hash(listOf(row.string(0),row.string(1),row.string(2),row.string(3),row.string(4),
                row.number(5).toString(),row.number(6).toString(),row.string(7),row.number(8).toString(),row.string(9),row.string(10),row.string(14))))
        }
        val latestByHolding = valuations.groupBy { it.investmentId }.mapValues { (_, values) ->
            values.maxWithOrNull(compareBy<InvestmentValuationEntity> { it.asOnDate }.thenBy { it.createdAt })
        }
        holdings.forEach { holding ->
            val rowId = "HOLDING:${holding.investmentId}"
            val row = byId[rowId] ?: sheet.createRow(nextRow(sheet))
            val valuation = latestByHolding[holding.investmentId]
            val valuationCurrency = valuation?.let {
                if (it.currency == "INR" && holding.currency != "INR") holding.currency else it.currency
            } ?: holding.currency
            row.text(0, holding.purchaseDate.ifBlank { holding.createdAt.take(10) })
            row.text(1, holding.name)
            row.text(2, "Holding")
            row.text(3, holding.platform)
            row.num(5, holding.initialInvestedAmount)
            row.num(6, 0.0)
            row.num(8, valuation?.value ?: holding.currentValue)
            row.text(10, holding.notes)
            row.text(11, rowId)
            row.text(12, holding.updatedAt)
            row.text(13, hash(listOf(row.string(0), row.string(1), row.string(2), row.string(3), row.number(5).toString(), row.number(8).toString(), holding.currency)))
            row.text(14, holding.investmentId)
            row.text(15, valuationCurrency)
            val (invested, current) = calculatedInvestmentAmounts(context, holding, holdings, valuations, transactions)
            val investedDefault = invested?.let { convertAmount(context, it, holding.currency, defaultCurrency, LocalDate.now().toString()) }
            val currentDefault = current?.let { convertAmount(context, it, holding.currency, defaultCurrency, LocalDate.now().toString()) }
            row.text(16, "")
            if (investedDefault != null) row.num(17, investedDefault) else row.text(17, "Rate unavailable")
            if (currentDefault != null) row.num(18, currentDefault) else row.text(18, "Rate unavailable")
            row.text(19, defaultCurrency)
        }
    }

    private fun writeTransfers(sheet: Sheet, items: List<TransactionEntity>, conflicts: Set<String>) {
        val byId = mutableMapOf<String, Row>()
        for (i in 3..sheet.lastRowNum) sheet.getRow(i)?.let { r -> r.string(7).takeIf { it.isNotBlank() }?.let { byId[it] = r } }
        items.filterNot { it.transactionId in conflicts }.forEach { item ->
            val row = byId[item.transactionId] ?: sheet.createRow(nextRow(sheet))
            val target = Regex("To:\\s*(.*?)\\s*(?:·|$)").find(item.notes)?.groupValues?.getOrNull(1).orEmpty()
            row.text(0,item.transactionDate); row.text(1,item.accountName); row.text(2,target); row.num(3,item.amount); row.text(10,item.currency)
            row.text(5,item.category); row.text(6,item.notes.substringAfter(" · ", item.notes)); row.text(7,item.transactionId); row.text(8,item.updatedAt)
            row.text(9,hash(listOf(item.transactionDate,item.accountName,target,item.amount.toString(),"",item.category,row.string(6))))
        }
    }

    private suspend fun writeMonthlyTracking(context: Context, sheet: Sheet, items: List<TransactionEntity>, defaultCurrency: String) {
        val rows = items.filter { it.transactionType != "transfer" }.groupBy { it.transactionDate.take(7) }.toSortedMap().map { (month, entries) ->
            val income = convertedTotal(context, entries.filter { it.transactionType == "income" }, defaultCurrency)
            val expenses = convertedTotal(context, entries.filter { it.transactionType == "expense" }, defaultCurrency)
            val investments = convertedTotal(context, entries.filter { it.transactionType == "investment" }, defaultCurrency)
            val net = if (income != null && expenses != null && investments != null) income - expenses - investments else null
            val label = runCatching { YearMonth.parse(month).format(DateTimeFormatter.ofPattern("MMMM-yy", Locale.ENGLISH)).uppercase(Locale.ENGLISH) }.getOrDefault(month)
            listOf(label, reportValue(income), reportValue(expenses), reportValue(investments), reportValue(net))
        }
        writeTableRows(sheet, rows)
    }

    private suspend fun writeYearlyTracking(context: Context, sheet: Sheet, items: List<TransactionEntity>, defaultCurrency: String) {
        val rows = items.filter { it.transactionType != "transfer" }.groupBy { it.transactionDate.take(4) }.toSortedMap().map { (year, entries) ->
            val income = convertedTotal(context, entries.filter { it.transactionType == "income" }, defaultCurrency)
            val expenses = convertedTotal(context, entries.filter { it.transactionType == "expense" }, defaultCurrency)
            val investments = convertedTotal(context, entries.filter { it.transactionType == "investment" }, defaultCurrency)
            val net = if (income != null && expenses != null && investments != null) income - expenses - investments else null
            listOf(year, reportValue(income), reportValue(expenses), reportValue(investments), reportValue(net))
        }
        writeTableRows(sheet, rows)
    }

    private suspend fun writeYearlyReport(context: Context, sheet: Sheet, items: List<TransactionEntity>, defaultCurrency: String) {
        val selectedYear = sheet.workbook.getSheet("Dashboard")?.getRow(3)?.getCell(1)?.let { runCatching { it.numericCellValue.toInt() }.getOrNull() } ?: LocalDate.now().year
        val yearItems = items.filter { it.transactionDate.take(4).toIntOrNull() == selectedYear }
        val income = convertedTotal(context, yearItems.filter { it.transactionType == "income" }, defaultCurrency)
        val expenses = convertedTotal(context, yearItems.filter { it.transactionType == "expense" }, defaultCurrency)
        val investments = convertedTotal(context, yearItems.filter { it.transactionType == "investment" }, defaultCurrency)
        val transfers = convertedTotal(context, yearItems.filter { it.transactionType == "transfer" }, defaultCurrency)
        val net = if (income != null && expenses != null && investments != null) income - expenses - investments else null
        val rows = listOf(
            listOf("Selected year", selectedYear.toDouble()),
            listOf("Total Income ($defaultCurrency)", reportValue(income)),
            listOf("Total Expenses ($defaultCurrency)", reportValue(expenses)),
            listOf("Net Savings ($defaultCurrency)", reportValue(net)),
            listOf("Savings Rate", if (income != null && expenses != null && investments != null && income > 0) (net ?: 0.0) / income else "Rate unavailable"),
            listOf("Investment Contributions ($defaultCurrency)", reportValue(investments)),
            listOf("Total Transfers ($defaultCurrency)", reportValue(transfers)),
            listOf("Transaction Count", yearItems.size.toDouble()),
            listOf("ANNUAL REVIEW PROMPTS", ""),
            listOf("What were the three largest expense categories?", ""),
            listOf("Did your savings rate improve versus last year?", ""),
            listOf("Did recurring expenses increase?", ""),
            listOf("Were investment contributions consistent?", ""),
            listOf("What financial goals should carry into next year?", "")
        )
        writeTableRows(sheet, rows)
    }

    private suspend fun writeCategoryAnalysis(context: Context, sheet: Sheet, items: List<TransactionEntity>, defaultCurrency: String) {
        val selectedYear = sheet.workbook.getSheet("Dashboard")?.getRow(3)?.getCell(1)?.let { runCatching { it.numericCellValue.toInt() }.getOrNull() } ?: LocalDate.now().year
        val yearExpenses = items.filter { it.transactionType == "expense" && it.transactionDate.take(4).toIntOrNull() == selectedYear }
        val totals = yearExpenses.groupBy { it.category.ifBlank { "Other" } }.mapValues { (_, entries) -> convertedTotal(context, entries, defaultCurrency) }
        val totalExpenses = if (totals.values.all { it != null }) totals.values.filterNotNull().sum() else null
        val oldNotes = mutableMapOf<String, String>()
        for (i in 3..sheet.lastRowNum) sheet.getRow(i)?.let { row -> val category = row.string(0); if (category.isNotBlank()) oldNotes[category] = row.string(4) }
        val rows = totals.map { (category, total) ->
            val share = if (total != null && totalExpenses != null && totalExpenses > 0) total / totalExpenses else null
            listOf(category, reportValue(total), share ?: "Rate unavailable", total?.div(12.0) ?: "Rate unavailable", oldNotes[category].orEmpty())
        }.sortedByDescending { (it[1] as? Double) ?: -1.0 }
        writeTableRows(sheet, rows)
    }

    private suspend fun writeNetWorth(context: Context, sheet: Sheet, accounts: List<AccountEntity>, accountBalances: Map<String, Double>, assets: List<AssetEntity>, investments: List<InvestmentEntity>, investmentValuations: List<InvestmentValuationEntity>, transactions: List<TransactionEntity>, debts: List<DebtEntity>, defaultCurrency: String) {
        val rows = mutableListOf<List<Any>>()
        val today = LocalDate.now().toString()
        accounts.forEach { item ->
            val original = accountBalances[item.accountId] ?: item.openingBalance
            val converted = convertAmount(context, original, item.currency, defaultCurrency, today)
            rows.add(listOf(item.accountName, "Account", original, item.currency, item.institution, reportValue(converted), defaultCurrency))
        }
        assets.forEach { item ->
            val converted = convertAmount(context, item.currentValue, item.currency, defaultCurrency, today)
            rows.add(listOf(item.name, item.category, item.currentValue, item.currency, item.notes, reportValue(converted), defaultCurrency))
        }
        investments.forEach { item ->
            val (_, current) = calculatedInvestmentAmounts(context, item, investments, investmentValuations, transactions)
            val original = current ?: item.currentValue
            val converted = convertAmount(context, original, item.currency, defaultCurrency, today)
            rows.add(listOf(item.name, "Investment · ${item.category}", original, item.currency, item.platform, reportValue(converted), defaultCurrency))
        }
        debts.forEach { item ->
            val converted = convertAmount(context, item.outstandingAmount, item.currency, defaultCurrency, today)
            rows.add(listOf(item.title, "Debt · ${item.direction}", -item.outstandingAmount, item.currency, item.personOrInstitution, converted?.let { -it } ?: "Rate unavailable", defaultCurrency))
        }
        writeTableRows(sheet, rows)
    }

    private fun writeRecurring(sheet: Sheet, items: List<RecurringTransactionEntity>) {
        ensureHeader(sheet, 2, listOf("Name","Category","Amount (Original)","Currency","Frequency","Next Date","Account","Status / Type","Investment ID","Investment Name","TrackPense ID","Updated At","Snapshot","Start Date","Target Account","Recurrence Time (HH:mm)"))
        val byId = mutableMapOf<String, Row>()
        for (i in 3..sheet.lastRowNum) sheet.getRow(i)?.let { row ->
            row.string(10).takeIf { it.isNotBlank() }?.let { byId[it] = row }
        }
        items.forEach { item ->
            val row = byId[item.recurringId] ?: sheet.createRow(nextRow(sheet))
            row.text(0, item.notes.ifBlank { item.category }); row.text(1, item.category)
            row.num(2, item.amount); row.text(3, item.currency)
            row.text(4, when (item.recurrenceFrequency.lowercase()) {
                "weekly" -> "Weekly"
                "yearly" -> "Yearly"
                else -> "Monthly · day ${item.recurrenceDay}"
            }); row.text(5, item.nextDueDate)
            row.text(6, item.accountName)
            row.text(7, "${item.transactionType} · ${if (item.isActive) "Active" else "Paused"}")
            row.text(8, item.investmentId.orEmpty()); row.text(9, item.investmentName)
            row.text(10, item.recurringId); row.text(11, item.updatedAt)
            row.text(13, item.startDate); row.text(14, item.targetAccount); row.text(15, item.recurrenceTime); row.text(16, item.endDate.orEmpty())
            row.text(12, hash(listOf(item.transactionType, item.amount.toString(), item.currency,
                item.accountName, item.category, row.string(0), item.startDate, item.nextDueDate,
                item.recurrenceFrequency, item.recurrenceDay.toString(), item.isActive.toString(), item.targetAccount,
                item.investmentId.orEmpty(), item.investmentName, item.recurrenceTime) + listOfNotNull(item.endDate)))
        }
    }

    private suspend fun writeDashboard(context: Context, sheet: Sheet, transactions: List<TransactionEntity>, accounts: List<AccountEntity>, accountBalances: Map<String, Double>, assets: List<AssetEntity>, investments: List<InvestmentEntity>, investmentValuations: List<InvestmentValuationEntity>, debts: List<DebtEntity>, defaultCurrency: String) {
        val income = convertedTotal(context, transactions.filter { it.transactionType == "income" }, defaultCurrency)
        val expenses = convertedTotal(context, transactions.filter { it.transactionType == "expense" }, defaultCurrency)
        val investmentFlows = convertedTotal(context, transactions.filter { it.transactionType == "investment" }, defaultCurrency)
        val today = LocalDate.now().toString()
        val accountValues = accounts.map { convertAmount(context, accountBalances[it.accountId] ?: it.openingBalance, it.currency, defaultCurrency, today) }
        val assetValues = assets.map { convertAmount(context, it.currentValue, it.currency, defaultCurrency, today) }
        val investmentValues = investments.map { item ->
            val (_, current) = calculatedInvestmentAmounts(context, item, investments, investmentValuations, transactions)
            current?.let { convertAmount(context, it, item.currency, defaultCurrency, today) }
        }
        val debtValues = debts.map { convertAmount(context, it.outstandingAmount, it.currency, defaultCurrency, today) }
        val investmentValue = if (investmentValues.all { it != null }) investmentValues.filterNotNull().sum() else null
        val netWorth = if (accountValues.all { it != null } && assetValues.all { it != null } && investmentValue != null && debtValues.all { it != null })
            accountValues.filterNotNull().sum() + assetValues.filterNotNull().sum() + investmentValue - debtValues.filterNotNull().sum() else null
        val netSavings = if (income != null && expenses != null && investmentFlows != null) income - expenses - investmentFlows else null
        fun setValue(row: Int, col: Int, value: Any?) {
            val cell = (sheet.getRow(row) ?: sheet.createRow(row)).getCell(col) ?: sheet.getRow(row)!!.createCell(col)
            when (value) { is Number -> cell.setCellValue(value.toDouble()); else -> cell.setCellValue(value?.toString() ?: "Rate unavailable") }
        }
        setValue(6,0,income ?: "Rate unavailable")
        setValue(6,2,expenses ?: "Rate unavailable")
        setValue(6,4,netSavings ?: "Rate unavailable")
        setValue(6,6,if (income != null && netSavings != null && income > 0) netSavings / income else "Rate unavailable")
        setValue(10,0,investmentFlows ?: "Rate unavailable")
        setValue(10,2,investmentValue ?: "Rate unavailable")
        setValue(10,4,netWorth ?: "Rate unavailable")
        listOf(transactions.size.toDouble(), transactions.count { it.transactionType == "transfer" }.toDouble(), accounts.size.toDouble(), transactions.count { it.transactionType == "expense" && it.category.isBlank() }.toDouble())
            .forEachIndexed { index, value -> setValue(14 + index, 1, value) }
        (sheet.getRow(0) ?: sheet.createRow(0)).getCell(0)?.setCellValue("TRACKPENSE DASHBOARD · $defaultCurrency")
    }

    private fun writeTableRows(sheet: Sheet, rows: List<List<Any>>) {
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

    private fun writeDebts(sheet: Sheet, items: List<DebtEntity>) {
        val byId = mutableMapOf<String, Row>()
        for (i in 3..sheet.lastRowNum) sheet.getRow(i)?.let { row -> row.string(9).takeIf { it.isNotBlank() }?.let { byId[it] = row } }
        items.forEach { item ->
            val row = byId[item.debtId] ?: sheet.createRow(nextRow(sheet))
            row.text(0,item.title); row.text(1,item.direction); row.text(2,item.personOrInstitution)
            row.num(3,item.originalAmount); row.num(4,item.outstandingAmount); row.text(5,item.startDate)
            row.text(6,item.dueDate); row.num(7,item.interestRate); row.text(8,item.notes)
            row.text(9,item.debtId); row.text(10,item.updatedAt); row.text(12,item.debtType); row.text(13,item.currency)
            row.text(11,hash(listOf(item.title,item.direction,item.personOrInstitution,item.originalAmount.toString(),item.outstandingAmount.toString(),item.startDate,item.dueDate,item.interestRate.toString(),item.notes,item.debtType,item.currency)))
        }
    }

    private suspend fun writeInvestmentPortfolio(
        context: Context,
        sheet: Sheet,
        items: List<InvestmentEntity>,
        valuations: List<InvestmentValuationEntity>,
        transactions: List<TransactionEntity>,
        defaultCurrency: String
    ) {
        val existing = mutableMapOf<String, Row>()
        for (i in 3..sheet.lastRowNum) sheet.getRow(i)?.let { row -> row.string(7).takeIf { it.isNotBlank() }?.let { existing[it] = row } }
        val today = LocalDate.now().toString()
        items.forEach { item ->
            val row = existing[item.investmentId] ?: sheet.createRow(nextRow(sheet))
            val (invested, current) = calculatedInvestmentAmounts(context, item, items, valuations, transactions)
            val investedDefault = invested?.let { convertAmount(context, it, item.currency, defaultCurrency, today) }
            val currentDefault = current?.let { convertAmount(context, it, item.currency, defaultCurrency, today) }
            row.text(0, item.name); row.text(1, item.category); row.text(2, item.platform); row.text(3, item.purchaseDate)
            row.num(4, invested ?: item.initialInvestedAmount); row.num(5, current ?: item.currentValue); row.text(6, item.currency)
            row.text(7, item.investmentId); row.text(8, item.updatedAt)
            row.text(9, hash(listOf(item.name, item.category, item.platform, item.purchaseDate, (invested ?: item.initialInvestedAmount).toString(), (current ?: item.currentValue).toString(), item.currency)))
            if (investedDefault != null) row.num(10, investedDefault) else row.text(10, "Rate unavailable")
            if (currentDefault != null) row.num(11, currentDefault) else row.text(11, "Rate unavailable")
            row.text(12, defaultCurrency)
        }
    }

    private suspend fun writeInvestmentValuations(
        context: Context,
        sheet: Sheet,
        items: List<InvestmentValuationEntity>,
        holdings: List<InvestmentEntity>,
        defaultCurrency: String
    ) {
        val names = holdings.associate { it.investmentId to it.name }
        val currencies = holdings.associate { it.investmentId to it.currency }
        val existing = mutableMapOf<String, Row>()
        for (i in 3..sheet.lastRowNum) sheet.getRow(i)?.let { existing[it.string(1) + "|" + it.string(0)] = it }
        items.sortedBy { it.asOnDate }.forEach { item ->
            val key = item.investmentId + "|" + item.asOnDate
            val row = existing[key] ?: sheet.createRow(nextRow(sheet)).also { existing[key] = it }
            val sourceCurrency = if (item.currency == "INR" && currencies[item.investmentId].orEmpty() != "INR") currencies[item.investmentId] ?: item.currency else item.currency
            val converted = convertAmount(context, item.value, sourceCurrency, defaultCurrency, item.asOnDate)
            row.text(0, item.asOnDate); row.text(1, item.investmentId); row.text(2, names[item.investmentId].orEmpty())
            row.num(3, item.value); row.text(4, item.createdAt); row.text(5, sourceCurrency)
            if (converted != null) row.num(6, converted) else row.text(6, "Rate unavailable")
            row.text(7, defaultCurrency)
        }
    }

    private fun writeDebtValuations(sheet: Sheet, items: List<DebtValuationEntity>, debts: List<DebtEntity>) {
        val details = debts.associateBy { it.debtId }
        val existing = mutableMapOf<String, Row>()
        for (i in 3..sheet.lastRowNum) sheet.getRow(i)?.let { existing[it.string(1) + "|" + it.string(0)] = it }
        items.sortedBy { it.asOnDate }.forEach { item ->
            val key = item.debtId + "|" + item.asOnDate
            val row = existing[key] ?: sheet.createRow(nextRow(sheet)).also { existing[key] = it }
            row.text(0, item.asOnDate); row.text(1, item.debtId); row.text(2, details[item.debtId]?.title.orEmpty()); row.text(3, details[item.debtId]?.direction.orEmpty()); row.num(4, item.outstandingAmount); row.text(5, item.createdAt); row.text(6, details[item.debtId]?.currency ?: "INR")
        }
    }

    private fun writeAssets(sheet: Sheet, items: List<AssetEntity>, conflicts: Set<String>) {
        val byId = mutableMapOf<String, Row>()
        for (i in 3..sheet.lastRowNum) sheet.getRow(i)?.let { r -> r.string(8).takeIf { it.isNotBlank() }?.let { byId[it] = r } }
        items.filterNot { it.assetId in conflicts }.forEach { item ->
            val row = byId[item.assetId] ?: sheet.createRow(nextRow(sheet))
            row.text(0,item.name); row.text(1,item.category); row.text(2,item.purchaseDate); row.num(3,item.purchaseValue)
            row.num(4,item.currentValue); row.text(5,item.ownership); row.text(6,item.location); row.text(7,item.notes)
            row.text(8,item.assetId); row.text(9,item.updatedAt); row.text(11,item.currency)
            row.text(10,hash(listOf(item.name,item.category,item.purchaseDate,item.purchaseValue.toString(),item.currentValue.toString(),item.ownership,item.location,item.notes,item.currency)))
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
        return when {
            row.string(20).isNotBlank() -> legacyValues + row.number(19).toString() + row.string(20) + if (row.string(24).isNotBlank() || row.string(25).isNotBlank()) listOf(row.string(24), row.string(25)) else emptyList()
            row.string(19).isNotBlank() -> legacyValues + row.number(19).toString() + if (row.string(24).isNotBlank() || row.string(25).isNotBlank()) listOf(row.string(24), row.string(25)) else emptyList()
            row.string(24).isNotBlank() || row.string(25).isNotBlank() -> legacyValues + listOf(row.string(24), row.string(25))
            else -> legacyValues
        }
    }

    private fun nextRow(sheet: Sheet): Int = maxOf(3, sheet.lastRowNum + 1)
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
