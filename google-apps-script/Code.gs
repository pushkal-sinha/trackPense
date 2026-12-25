/**
 * TrackPense -> existing personal finance workbook.
 *
 * PERSONAL-USE PROTOTYPE ONLY.
 * Configure Script Properties:
 *   SPREADSHEET_ID = your spreadsheet ID
 *   TRACKPENSE_SECRET = a random secret of at least 32 characters
 *
 * Deploy as Web App, Execute as: Me. Do not distribute an APK containing
 * the shared secret. Replace this prototype with per-user Google OAuth
 * before any public/multi-user release.
 *
 * This script writes only to the existing data tables. It does not create
 * replacement tabs, clear sheets, or overwrite report formulas.
 */

const TRACKPENSE_SPREADSHEET_ID = "1KbOaA-hIJCNQqHg_9y4b7F1vUrnHBial0W5698vGI6Y";

const TABLES = {
  accounts: { sheet: "Accounts", headerRow: 3, firstDataRow: 4, idColumn: 8, idHeader: "TrackPense ID" },
  transactions: { sheet: "Transactions", headerRow: 3, firstDataRow: 4, idColumn: 15, idHeader: "TrackPense ID" },
  transfers: { sheet: "Transfers", headerRow: 3, firstDataRow: 4, idColumn: 8, idHeader: "TrackPense ID" },
  investments: { sheet: "Investments", headerRow: 3, firstDataRow: 4, idColumn: 12, idHeader: "TrackPense ID" }
};

function doGet() {
  return json_({ ok: true, service: "TrackPense Sheets endpoint", message: "Endpoint is available." });
}

function doPost(e) {
  const started = new Date();
  let received = 0;
  try {
    const expected = PropertiesService.getScriptProperties().getProperty("TRACKPENSE_SECRET");
    if (!expected || expected.length < 32) throw new Error("Server secret is not configured.");
    const body = JSON.parse((e && e.postData && e.postData.contents) || "{}");
    if (!constantTimeEquals_(String(body.secret || ""), expected)) {
      return json_({ ok: false, error: "Unauthorized" });
    }
    if (body.action === "ping") return json_({ ok: true, message: "TrackPense connected." });
    if (body.action !== "sync") throw new Error("Unsupported action.");

    const ss = getSpreadsheet_();
    const lock = LockService.getScriptLock();
    lock.waitLock(20000);
    let created = 0;
    let updated = 0;
    let ignored = 0;
    const counts = {};
    try {
      const collections = [
        ["accounts", body.accounts || [], upsertAccount_],
        ["transactions", body.transactions || [], upsertTransaction_],
        ["transfers", body.transfers || [], upsertTransfer_],
        ["investments", body.investments || [], upsertInvestment_]
      ];
      collections.forEach(([name, rows, writer]) => {
        if (!Array.isArray(rows)) throw new Error("Invalid " + name + " collection.");
        counts[name] = { received: rows.length, created: 0, updated: 0, ignored: 0 };
        rows.forEach(item => {
          if (!item || typeof item !== "object") { counts[name].ignored++; ignored++; return; }
          received++;
          const result = writer(ss, item);
          if (result === "created") { created++; counts[name].created++; }
          else if (result === "updated") { updated++; counts[name].updated++; }
          else { ignored++; counts[name].ignored++; }
        });
      });
    } finally {
      lock.releaseLock();
    }
    return json_({
      ok: true, received: received, created: created, updated: updated, ignored: ignored,
      collections: counts,
      synced_at: new Date().toISOString(),
      message: "Synced to the existing TrackPense workbook."
    });
  } catch (err) {
    return json_({ ok: false, error: String(err && err.message || "Sync failed.") });
  }
}

function getSpreadsheet_() {
  const id = PropertiesService.getScriptProperties().getProperty("SPREADSHEET_ID") ||
    TRACKPENSE_SPREADSHEET_ID;
  return SpreadsheetApp.openById(id);
}

function getTable_(ss, key) {
  const config = TABLES[key];
  const sheet = ss.getSheetByName(config.sheet);
  if (!sheet) throw new Error("Missing existing tab: " + config.sheet);
  const current = String(sheet.getRange(config.headerRow, config.idColumn).getDisplayValue()).trim();
  if (current && current !== config.idHeader) {
    throw new Error("Cannot add sync ID: " + config.sheet + " column " + config.idColumn + " is already in use.");
  }
  if (!current) sheet.getRange(config.headerRow, config.idColumn).setValue(config.idHeader);
  try { sheet.hideColumns(config.idColumn); } catch (_) {}
  return { sheet: sheet, config: config };
}

function findOrAppendRow_(table, id) {
  if (!id) throw new Error("A record is missing its stable ID.");
  const sheet = table.sheet;
  const cfg = table.config;

  // Do not use sheet.getLastRow(): Transactions has month/year formulas filled
  // down the sheet, so getLastRow() can point hundreds of blank rows too low.
  const rowCount = sheet.getMaxRows() - cfg.firstDataRow + 1;
  const ids = sheet.getRange(cfg.firstDataRow, cfg.idColumn, rowCount, 1).getDisplayValues();
  let existingRow = 0;
  let firstEmptyRow = 0;
  for (let i = 0; i < ids.length; i++) {
    const value = String(ids[i][0] || "").trim();
    const row = cfg.firstDataRow + i;
    if (value === String(id)) existingRow = row;
    if (!value && !firstEmptyRow) firstEmptyRow = row;
  }

  if (existingRow) {
    // Earlier versions appended below the pre-filled formulas. Move such
    // records into the first available ID row while preserving B:C formulas.
    if (firstEmptyRow && existingRow > firstEmptyRow) {
      const width = cfg.idColumn;
      const oldValues = sheet.getRange(existingRow, 1, 1, width).getValues()[0];
      sheet.getRange(firstEmptyRow, 1).setValue(oldValues[0]);
      if (width >= 4) sheet.getRange(firstEmptyRow, 4, 1, width - 3).setValues([oldValues.slice(3, width)]);
      sheet.getRange(existingRow, 1).clearContent();
      if (width >= 4) sheet.getRange(existingRow, 4, 1, width - 3).clearContent();
      return { row: firstEmptyRow, exists: true };
    }
    return { row: existingRow, exists: true };
  }

  const row = firstEmptyRow || (cfg.firstDataRow + rowCount);
  if (row > sheet.getMaxRows()) sheet.insertRowsAfter(sheet.getMaxRows(), row - sheet.getMaxRows());
  sheet.getRange(row, cfg.idColumn).setValue(String(id));
  return { row: row, exists: false };
}

function put_(sheet, row, column, value) {
  if (value !== undefined && value !== null) sheet.getRange(row, column).setValue(value);
}

function parseDate_(value) {
  const s = String(value || "").slice(0, 10);
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(s);
  if (!m) return value || "";
  return new Date(Number(m[1]), Number(m[2]) - 1, Number(m[3]));
}

function upsertAccount_(ss, a) {
  const t = getTable_(ss, "accounts");
  const found = findOrAppendRow_(t, a.account_id);
  const r = found.row, sh = t.sheet;
  put_(sh,r,1,a.account_name); put_(sh,r,2,a.institution); put_(sh,r,3,a.account_type);
  put_(sh,r,4,a.currency || "INR"); put_(sh,r,5,Number(a.opening_balance || 0));
  // Column F is the user's manually maintained current balance; do not overwrite it.
  put_(sh,r,7,a.notes || "");
  return found.exists ? "updated" : "created";
}

function upsertTransaction_(ss, tx) {
  const type = String(tx.transaction_type || "").toLowerCase();
  if (type === "transfer") return "ignored";
  if (type === "investment") {
    return upsertInvestment_(ss, {
      investment_id: tx.transaction_id,
      investment_date: tx.transaction_date,
      investment_type: "Investment",
      provider_or_fund: tx.description || tx.category || "Investment",
      scheme_or_asset: tx.category || "",
      account_name: tx.account_name || "",
      amount_invested: tx.amount || 0,
      transaction_kind: "Contribution",
      notes: tx.notes || ""
    });
  }
  if (type !== "income" && type !== "expense") return "ignored";

  const t = getTable_(ss, "transactions");
  const found = findOrAppendRow_(t, tx.transaction_id);
  const r = found.row, sh = t.sheet;
  const date = parseDate_(tx.transaction_date);
  put_(sh,r,1,date);
  // Columns B and C are workbook month/year formulas and are deliberately untouched.
  put_(sh,r,4,tx.description || tx.merchant_or_payee || tx.category || "");
  put_(sh,r,5,tx.category || "Other");
  put_(sh,r,6,tx.subcategory || "");
  put_(sh,r,7,type === "income" ? Number(tx.amount || 0) : "");
  put_(sh,r,8,type === "expense" ? Number(tx.amount || 0) : "");
  put_(sh,r,9,tx.account_name || "");
  put_(sh,r,10,tx.payment_method || "");
  put_(sh,r,12,tx.is_recurring ? "Yes" : "No");
  put_(sh,r,13,tx.notes || "");
  put_(sh,r,14,tx.reference_number || tx.transaction_id || "");
  return found.exists ? "updated" : "created";
}

function upsertTransfer_(ss, tr) {
  const t = getTable_(ss, "transfers");
  const found = findOrAppendRow_(t, tr.transfer_id);
  const r = found.row, sh = t.sheet;
  put_(sh,r,1,parseDate_(tr.transfer_date));
  put_(sh,r,2,tr.from_account_name || "");
  put_(sh,r,3,tr.to_account_name || "");
  put_(sh,r,4,Number(tr.amount || 0));
  put_(sh,r,5,Number(tr.transfer_fee || 0));
  put_(sh,r,6,tr.reference_number || tr.description || "");
  put_(sh,r,7,tr.notes || "");
  return found.exists ? "updated" : "created";
}

function upsertInvestment_(ss, inv) {
  const t = getTable_(ss, "investments");
  const found = findOrAppendRow_(t, inv.investment_id);
  const r = found.row, sh = t.sheet;
  put_(sh,r,1,parseDate_(inv.investment_date));
  put_(sh,r,2,inv.provider_or_fund || inv.scheme_or_asset || "Investment");
  put_(sh,r,3,inv.investment_type || "Investment");
  put_(sh,r,4,inv.platform || "");
  put_(sh,r,5,inv.folio_or_reference || inv.account_name || "");
  const kind = String(inv.transaction_kind || "Contribution").toLowerCase();
  put_(sh,r,6,kind === "redemption" ? 0 : Number(inv.amount_invested || 0));
  put_(sh,r,7,kind === "redemption" ? Number(inv.redemption_amount || inv.amount_invested || 0) : 0);
  put_(sh,r,8,inv.units === undefined ? "" : inv.units);
  put_(sh,r,9,inv.latest_value === undefined ? "" : inv.latest_value);
  put_(sh,r,10,inv.goal || "");
  put_(sh,r,11,inv.notes || "");
  return found.exists ? "updated" : "created";
}

function constantTimeEquals_(a, b) {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

function json_(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}
