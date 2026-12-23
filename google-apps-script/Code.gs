/**
 * TrackPense personal Google Sheets endpoint.
 *
 * Script Properties required:
 *   SPREADSHEET_ID
 *   TRACKPENSE_SECRET
 *
 * Deploy as a Web App. Execute as: Me.
 * If access must be set to "Anyone", the shared secret is an additional
 * authentication gate. Do not share the endpoint URL or secret.
 */

const SHEET_HEADERS = {
  "Accounts": [
    "account_id", "account_name", "institution", "account_type", "account_nickname",
    "currency", "opening_balance", "current_balance", "is_active",
    "created_at", "updated_at", "notes"
  ],
  "Transactions": [
    "transaction_id", "transaction_date", "transaction_time", "created_at", "updated_at",
    "transaction_type", "amount", "currency", "account_id", "account_name",
    "category", "subcategory", "merchant_or_payee", "payment_method",
    "reference_number", "description", "notes", "tags", "is_recurring",
    "recurrence_rule", "source", "sync_version"
  ],
  "Transfers": [
    "transfer_id", "transfer_date", "transfer_time", "created_at", "updated_at",
    "from_account_id", "from_account_name", "to_account_id", "to_account_name",
    "amount", "currency", "reference_number", "description", "notes", "sync_version"
  ],
  "Investments": [
    "investment_id", "investment_date", "investment_type", "provider_or_fund",
    "scheme_or_asset", "account_id", "account_name", "amount_invested", "units",
    "nav_or_price", "transaction_kind", "folio_or_reference", "goal",
    "notes", "created_at", "updated_at", "sync_version"
  ],
  "Categories": [
    "category_id", "category_name", "subcategory_name", "transaction_type",
    "icon", "colour", "is_default", "is_active", "created_at", "updated_at"
  ],
  "Monthly Summary": [
    "month", "currency", "opening_total_balance", "income_total", "expense_total",
    "net_cashflow", "investment_total", "transfer_in_total", "transfer_out_total",
    "closing_total_balance", "transaction_count", "updated_at"
  ],
  "Balance History": [
    "snapshot_id", "snapshot_date", "account_id", "account_name", "account_type",
    "opening_balance", "income_total", "expense_total", "transfer_in_total",
    "transfer_out_total", "investment_total", "closing_balance", "currency",
    "calculated_at"
  ],
  "Sync Log": [
    "sync_id", "sync_started_at", "sync_completed_at", "records_received",
    "records_created", "records_updated", "status", "message", "client_version"
  ]
};

function setupTrackPenseSheet() {
  const ss = getSpreadsheet_();
  Object.keys(SHEET_HEADERS).forEach(name => {
    let sh = ss.getSheetByName(name);
    if (!sh) sh = ss.insertSheet(name);
    const headers = SHEET_HEADERS[name];
    if (sh.getLastRow() === 0) {
      sh.getRange(1, 1, 1, headers.length).setValues([headers]);
      sh.setFrozenRows(1);
      sh.getRange(1, 1, 1, headers.length).setFontWeight("bold");
      sh.autoResizeColumns(1, headers.length);
    } else {
      const existing = sh.getRange(1, 1, 1, Math.max(sh.getLastColumn(), headers.length))
        .getValues()[0];
      headers.forEach((h, i) => {
        if (existing[i] !== h) throw new Error("Unexpected header in " + name + " column " + (i + 1));
      });
    }
  });
  seedCategories_(ss);
  return "TrackPense tabs are ready.";
}

function doGet() {
  return json_({ ok: true, service: "TrackPense Sheets endpoint", message: "Endpoint is available." });
}

function doPost(e) {
  const started = new Date();
  let received = 0, created = 0, updated = 0;
  try {
    const props = PropertiesService.getScriptProperties();
    const expected = props.getProperty("TRACKPENSE_SECRET");
    if (!expected) throw new Error("Server configuration missing.");
    const body = JSON.parse((e && e.postData && e.postData.contents) || "{}");
    if (!constantTimeEquals_(String(body.secret || ""), expected)) {
      return json_({ ok: false, error: "Unauthorized" });
    }
    if (body.action === "ping") return json_({ ok: true, message: "TrackPense connected." });
    if (body.action !== "sync") throw new Error("Unsupported action.");

    const ss = getSpreadsheet_();
    ensureSheets_(ss);
    const lock = LockService.getScriptLock();
    lock.waitLock(20000);
    try {
      const collections = [
        ["Accounts", body.accounts || [], "account_id"],
        ["Transactions", body.transactions || [], "transaction_id"],
        ["Transfers", body.transfers || [], "transfer_id"],
        ["Investments", body.investments || [], "investment_id"]
      ];
      collections.forEach(([sheetName, rows, key]) => {
        if (!Array.isArray(rows)) throw new Error("Invalid " + sheetName + " collection.");
        received += rows.length;
        const result = upsertRows_(ss.getSheetByName(sheetName), SHEET_HEADERS[sheetName], rows, key);
        created += result.created;
        updated += result.updated;
      });
      refreshDerivedTabs_(ss);
      refreshMoneyReport_(ss);
    } finally {
      lock.releaseLock();
    }
    appendSyncLog_(ss, started, new Date(), received, created, updated, "SUCCESS", "Sync completed.", body.clientVersion || "");
    return json_({ ok: true, received, created, updated, synced_at: new Date().toISOString() });
  } catch (err) {
    try {
      const ss = getSpreadsheet_();
      appendSyncLog_(ss, started, new Date(), received, created, updated, "ERROR", String(err.message || err), "");
    } catch (_) {}
    return json_({ ok: false, error: String(err.message || "Sync failed.") });
  }
}

function getSpreadsheet_() {
  const id = PropertiesService.getScriptProperties().getProperty("SPREADSHEET_ID");
  if (!id) throw new Error("Spreadsheet ID is not configured.");
  return SpreadsheetApp.openById(id);
}

function ensureSheets_(ss) {
  Object.keys(SHEET_HEADERS).forEach(name => {
    let sh = ss.getSheetByName(name);
    if (!sh) {
      sh = ss.insertSheet(name);
      sh.getRange(1, 1, 1, SHEET_HEADERS[name].length).setValues([SHEET_HEADERS[name]]);
      sh.setFrozenRows(1);
      sh.getRange(1, 1, 1, SHEET_HEADERS[name].length).setFontWeight("bold");
    }
  });
  seedCategories_(ss);
}

function upsertRows_(sheet, headers, objects, keyName) {
  const keyCol = headers.indexOf(keyName) + 1;
  const last = sheet.getLastRow();
  const index = {};
  if (last > 1) {
    const keys = sheet.getRange(2, keyCol, last - 1, 1).getValues();
    keys.forEach((r, i) => { if (r[0] !== "") index[String(r[0])] = i + 2; });
  }
  let created = 0, updated = 0;
  objects.forEach(obj => {
    if (!obj || typeof obj !== "object") return;
    const key = String(obj[keyName] || "");
    if (!key) return;
    const row = headers.map(h => safeCell_(obj[h]));
    const existingRow = index[key];
    if (existingRow) {
      sheet.getRange(existingRow, 1, 1, headers.length).setValues([row]);
      updated++;
    } else {
      sheet.appendRow(row);
      index[key] = sheet.getLastRow();
      created++;
    }
  });
  return { created, updated };
}

function refreshDerivedTabs_(ss) {
  const tx = readObjects_(ss.getSheetByName("Transactions"), SHEET_HEADERS.Transactions);
  const transfers = readObjects_(ss.getSheetByName("Transfers"), SHEET_HEADERS.Transfers);
  const accounts = readObjects_(ss.getSheetByName("Accounts"), SHEET_HEADERS.Accounts);
  const investments = readObjects_(ss.getSheetByName("Investments"), SHEET_HEADERS.Investments);
  const now = new Date();

  const monthMap = {};
  tx.forEach(t => {
    const d = String(t.transaction_date || "");
    const month = d.slice(0, 7);
    if (!month) return;
    if (!monthMap[month]) monthMap[month] = { income: 0, expense: 0, count: 0 };
    const amount = Number(t.amount || 0);
    if (String(t.transaction_type).toLowerCase() === "income") monthMap[month].income += amount;
    if (String(t.transaction_type).toLowerCase() === "expense") monthMap[month].expense += amount;
    monthMap[month].count++;
  });
  const transferByMonth = {};
  transfers.forEach(t => {
    const m = String(t.transfer_date || "").slice(0, 7);
    if (!transferByMonth[m]) transferByMonth[m] = { in: 0, out: 0 };
    const a = Number(t.amount || 0);
    transferByMonth[m].in += a;
    transferByMonth[m].out += a;
  });
  const investmentByMonth = {};
  investments.forEach(i => {
    const m = String(i.investment_date || "").slice(0, 7);
    investmentByMonth[m] = (investmentByMonth[m] || 0) + Number(i.amount_invested || 0);
  });

  const months = Array.from(new Set(Object.keys(monthMap).concat(Object.keys(transferByMonth), Object.keys(investmentByMonth)))).sort();
  const summary = ss.getSheetByName("Monthly Summary");
  clearBelowHeader_(summary);
  let runningOpening = accounts.reduce((s, a) => s + Number(a.opening_balance || 0), 0);
  const summaryRows = [];
  months.forEach(m => {
    const x = monthMap[m] || { income: 0, expense: 0, count: 0 };
    const tr = transferByMonth[m] || { in: 0, out: 0 };
    const inv = investmentByMonth[m] || 0;
    const net = x.income - x.expense;
    const closing = runningOpening + net;
    summaryRows.push([m, "INR", runningOpening, x.income, x.expense, net, inv, tr.in, tr.out, closing, x.count, now.toISOString()]);
    runningOpening = closing;
  });
  if (summaryRows.length) summary.getRange(2, 1, summaryRows.length, summaryRows[0].length).setValues(summaryRows);

  const history = ss.getSheetByName("Balance History");
  clearBelowHeader_(history);
  const accountRows = accounts.map(a => {
    const id = String(a.account_id || "");
    let income = 0, expense = 0, tin = 0, tout = 0, inv = 0;
    tx.filter(t => String(t.account_id) === id).forEach(t => {
      if (String(t.transaction_type).toLowerCase() === "income") income += Number(t.amount || 0);
      if (String(t.transaction_type).toLowerCase() === "expense") expense += Number(t.amount || 0);
    });
    transfers.forEach(t => {
      if (String(t.to_account_id) === id) tin += Number(t.amount || 0);
      if (String(t.from_account_id) === id) tout += Number(t.amount || 0);
    });
    investments.filter(i => String(i.account_id) === id).forEach(i => inv += Number(i.amount_invested || 0));
    const opening = Number(a.opening_balance || 0);
    const closing = opening + income - expense + tin - tout - inv;
    return [Utilities.getUuid(), Utilities.formatDate(now, Session.getScriptTimeZone(), "yyyy-MM-dd"), id, a.account_name || "", a.account_type || "", opening, income, expense, tin, tout, inv, closing, a.currency || "INR", now.toISOString()];
  });
  if (accountRows.length) history.getRange(2, 1, accountRows.length, accountRows[0].length).setValues(accountRows);
}

function readObjects_(sheet, headers) {
  const last = sheet.getLastRow();
  if (last < 2) return [];
  return sheet.getRange(2, 1, last - 1, headers.length).getValues().map(row => {
    const o = {};
    headers.forEach((h, i) => o[h] = row[i]);
    return o;
  });
}

function seedCategories_(ss) {
  const sh = ss.getSheetByName("Categories");
  if (sh.getLastRow() > 1) return;
  const now = new Date().toISOString();
  const defaults = [
    ["cat_food", "Food & Dining", "Groceries", "expense", "shopping-basket", "", true, true, now, now],
    ["cat_food_out", "Food & Dining", "Restaurants", "expense", "utensils", "", true, true, now, now],
    ["cat_travel", "Transport", "Fuel", "expense", "car", "", true, true, now, now],
    ["cat_bills", "Bills", "Utilities", "expense", "receipt", "", true, true, now, now],
    ["cat_shopping", "Shopping", "Clothing", "expense", "shopping-bag", "", true, true, now, now],
    ["cat_health", "Health", "Medical", "expense", "heart-pulse", "", true, true, now, now],
    ["cat_salary", "Income", "Salary", "income", "wallet", "", true, true, now, now],
    ["cat_other", "Other", "Miscellaneous", "expense", "circle-ellipsis", "", true, true, now, now]
  ];
  sh.getRange(2, 1, defaults.length, defaults[0].length).setValues(defaults);
}

function appendSyncLog_(ss, start, end, received, created, updated, status, message, version) {
  const sh = ss.getSheetByName("Sync Log");
  if (!sh) return;
  sh.appendRow([Utilities.getUuid(), start.toISOString(), end.toISOString(), received, created, updated, status, message, version]);
}

function clearBelowHeader_(sheet) {
  if (sheet.getLastRow() > 1) sheet.getRange(2, 1, sheet.getLastRow() - 1, sheet.getLastColumn()).clearContent();
}
function safeCell_(v) {
  if (v === null || v === undefined) return "";
  if (typeof v === "object") return JSON.stringify(v);
  if (typeof v === "string" && /^[=+\-@]/.test(v)) return "'" + v;
  return v;
}
function constantTimeEquals_(a, b) {
  if (a.length !== b.length) return false;
  let result = 0;
  for (let i = 0; i < a.length; i++) result |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return result === 0;
}
function json_(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj)).setMimeType(ContentService.MimeType.JSON);
}
