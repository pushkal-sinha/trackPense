/**
 * TrackPense report layout, based on the four-page Money Dashboard reference.
 * Personal Apps Script prototype only. Run setupTrackPenseSheet(), then
 * rebuildMoneyReport() once. Code.gs calls refreshMoneyReport_ after each sync.
 * Set REPORT_YEAR in Script Properties (e.g. 2026); default is current year.
 * Raw Accounts, Transactions, Transfers and Investments remain the source of truth.
 */
function rebuildMoneyReport() {
  const ss = getSpreadsheet_();
  ensureSheets_(ss);
  const lock = LockService.getScriptLock();
  lock.waitLock(20000);
  try { refreshMoneyReport_(ss); } finally { lock.releaseLock(); }
}

function refreshMoneyReport_(ss) {
  const tz = ss.getSpreadsheetTimeZone();
  const year = PropertiesService.getScriptProperties().getProperty("REPORT_YEAR") ||
    Utilities.formatDate(new Date(), tz, "yyyy");
  if (!/^\d{4}$/.test(year)) throw new Error("REPORT_YEAR must be a four-digit year.");
  const tx = readObjects_(ss.getSheetByName("Transactions"), SHEET_HEADERS.Transactions);
  const inv = readObjects_(ss.getSheetByName("Investments"), SHEET_HEADERS.Investments);
  const tr = readObjects_(ss.getSheetByName("Transfers"), SHEET_HEADERS.Transfers);
  const accounts = readObjects_(ss.getSheetByName("Accounts"), SHEET_HEADERS.Accounts);
  const dateKey = v => v instanceof Date ? Utilities.formatDate(v, tz, "yyyy-MM-dd") : String(v || "").slice(0, 10);
  const num = v => Number(v) || 0;
  const type = v => String(v || "").toLowerCase();
  const inYear = v => dateKey(v).slice(0, 4) === year;
  const months = ["Jan","Feb","Mar","Apr","May","Jun","Jul","Aug","Sep","Oct","Nov","Dec"];
  const m = months.map(name => ({name, income:0, expense:0, investment:0}));
  const fund = {};
  const ledger = [];
  const monthIndex = v => Number(dateKey(v).slice(5, 7)) - 1;
  const addLedger = (date, kind, name, amount, ref, from, to) => {
    ledger.push([dateKey(date), kind, name || "", amount, ref || "", from || "", to || ""]);
  };
  tx.forEach(t => {
    if (!inYear(t.transaction_date)) return;
    const i = monthIndex(t.transaction_date), k = type(t.transaction_type), a = num(t.amount);
    if (i < 0 || i > 11) return;
    if (k === "income") m[i].income += a;
    if (k === "expense") m[i].expense += a;
    addLedger(t.transaction_date, t.transaction_type, t.merchant_or_payee || t.category,
      a, t.reference_number, k === "expense" ? t.account_name : "", k === "income" ? t.account_name : "");
  });
  inv.forEach(t => {
    if (!inYear(t.investment_date)) return;
    const i = monthIndex(t.investment_date), a = num(t.amount_invested);
    if (i < 0 || i > 11) return;
    m[i].investment += a;
    const name = t.scheme_or_asset || t.provider_or_fund || "Unspecified";
    fund[name] = (fund[name] || 0) + a;
    addLedger(t.investment_date, "Investment", name, a, t.folio_or_reference, t.account_name, "");
  });
  tr.forEach(t => {
    if (inYear(t.transfer_date)) addLedger(t.transfer_date, "Transfer", t.description || "Transfer",
      num(t.amount), t.reference_number, t.from_account_name, t.to_account_name);
  });
  ledger.sort((a,b) => String(a[0]).localeCompare(String(b[0])));
  const totals = m.reduce((s,x) => ({income:s.income+x.income, expense:s.expense+x.expense,
    investment:s.investment+x.investment}), {income:0,expense:0,investment:0});
  const currency = '"₹"#,##0.00;[Red]-"₹"#,##0.00';
  const navy = "#203864", pale = "#D9E5F5";
  // These report tabs are regenerated; do not enter data in them.
  function report(name) {
    const sh = ss.getSheetByName(name) || ss.insertSheet(name);
    sh.getCharts().forEach(c => sh.removeChart(c));
    sh.clear();
    return sh;
  }
  function header(sh, row, labels) {
    sh.getRange(row,1,1,labels.length).setValues([labels]).setBackground(navy)
      .setFontColor("#ffffff").setFontWeight("bold");
  }
  function write(sh, row, values) {
    if (values.length) sh.getRange(row,1,values.length,values[0].length)
      .setValues(values.map(r => r.map(safeCell_)));
  }
  const monthly = report("Monthly Report");
  header(monthly,1,["Month","Income","Expense","Investment","Savings"]);
  write(monthly,2,m.map(x => [x.name,x.income,x.expense,x.investment,x.income-x.expense]));
  write(monthly,14,[["Total",totals.income,totals.expense,totals.investment,totals.income-totals.expense]]);
  monthly.getRange(14,1,1,5).setBackground(pale).setFontWeight("bold");
  monthly.getRange(2,2,13,4).setNumberFormat(currency);
  monthly.setFrozenRows(1); monthly.autoResizeColumns(1,5);

  const balance = report("Account Balances");
  header(balance,1,["Account","Opening balance","Money in","Money out","Current balance"]);
  // Account opening balances are the starting balances for all recorded history,
  // not necessarily 1 January. Transfers and investments affect cash balances.
  const rows = accounts.map(a => {
    const id = String(a.account_id || "");
    let incoming = 0, outgoing = 0;
    tx.forEach(t => {
      if (String(t.account_id) !== id) return;
      if (type(t.transaction_type) === "income") incoming += num(t.amount);
      if (type(t.transaction_type) === "expense") outgoing += num(t.amount);
    });
    tr.forEach(t => {
      if (String(t.to_account_id) === id) incoming += num(t.amount);
      if (String(t.from_account_id) === id) outgoing += num(t.amount);
    });
    inv.forEach(t => { if (String(t.account_id) === id) outgoing += num(t.amount_invested); });
    const opening = num(a.opening_balance);
    return [a.account_name,opening,incoming,outgoing,opening+incoming-outgoing];
  });
  write(balance,2,rows);
  if (rows.length) balance.getRange(2,2,rows.length,4).setNumberFormat(currency);
  balance.setFrozenRows(1); balance.autoResizeColumns(1,5);

  const ledgerSh = report("Transaction Ledger");
  header(ledgerSh,1,["Date","Type","Name","Amount (₹)","Order ID","From Account","To Account"]);
  write(ledgerSh,2,ledger);
  if (ledger.length) ledgerSh.getRange(2,4,ledger.length,1).setNumberFormat(currency);
  ledgerSh.setFrozenRows(1); ledgerSh.autoResizeColumns(1,7);

  // Monthly views are regenerated from the ledger, including empty months.
  // Keep source edits in the app/raw tabs, not in these report tabs.
  months.forEach((month, i) => {
    const sh = report(month + " " + year);
    const prefix = year + "-" + String(i + 1).padStart(2, "0");
    const entries = ledger.filter(row => String(row[0]).slice(0, 7) === prefix);
    header(sh, 1, ["Date","Type","Name","Amount (₹)","Order ID","From Account","To Account"]);
    write(sh, 2, entries);
    if (entries.length) sh.getRange(2,4,entries.length,1).setNumberFormat(currency);
    sh.setFrozenRows(1);
    sh.autoResizeColumns(1,7);
  });

  const dash = report("Money Dashboard");
  dash.getRange("A1:D1").merge().setValue("Money Dashboard " + year).setFontSize(18).setFontWeight("bold");
  header(dash,3,["Income","Expense","Investment","Savings"]);
  write(dash,4,[[totals.income,totals.expense,totals.investment,totals.income-totals.expense]]);
  dash.getRange("A4:D4").setBackground(pale).setFontWeight("bold").setNumberFormat(currency);
  // Hidden chart source ranges keep the visible layout clean.
  dash.getRange(1,10,13,4).setValues([["Month","Income","Expense","Investment"]]
    .concat(m.map(x => [x.name,x.income,x.expense,x.investment])));
  const funds = Object.keys(fund).sort().map(k => [k,fund[k]]);
  header(dash,24,["Fund","Amount"]);
  write(dash,25,funds);
  if (funds.length) dash.getRange(25,2,funds.length,1).setNumberFormat(currency);
  const chart = dash.newChart().setChartType(Charts.ChartType.COLUMN)
    .addRange(dash.getRange(1,10,13,4)).setNumHeaders(1)
    .setOption("title","Income, expense and investment by month")
    .setPosition(6,1,0,0).setOption("width",680).setOption("height",320).build();
  dash.insertChart(chart);
  if (funds.length) {
    const pie = dash.newChart().setChartType(Charts.ChartType.PIE)
      .addRange(dash.getRange(24,1,funds.length+1,2)).setNumHeaders(1)
      .setOption("title","Investment by fund").setOption("pieHole",0.45)
      .setPosition(24,4,0,0).setOption("width",560).setOption("height",320).build();
    dash.insertChart(pie);
  }
  dash.setColumnWidths(1,4,160);
  dash.setColumnWidth(1,300);
  dash.hideColumns(10,4);
  dash.setFrozenRows(4);
}
