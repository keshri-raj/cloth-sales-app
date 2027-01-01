/**
 * Sales App API for Google Apps Script.
 *
 * Configure the Script Properties documented in apps-script/README.md, then
 * deploy this project as a web app that executes as its owner. The endpoint
 * validates each Google ID token against Google's token verification service
 * and an explicit staff allowlist before reading or writing Shop data.
 */

const APP = {
  maxRows: 1000,
  maxRequestBytes: 256 * 1024,
  timeZone: 'Asia/Kolkata',
  invoiceFolderName: 'Sales App Invoices',
  sheets: {
    Inventory: ['SKU', 'Product Name', 'Gender', 'Size / Variant', 'Category', 'Supplier', 'Unit Cost', 'Selling Price', 'Opening Stock', 'Reorder Level', 'Purchased Qty', 'Sold Qty', 'Current Stock', 'Stock Value', 'Stock Status', 'QR Code', 'Image ID', 'Availability', 'Fractional Quantity', 'Unit', 'Pricing Unit', 'Date Added', 'Last Purchase Rate', 'Last Base Selling Price', 'Last Adjusted Selling Price'],
    Customers: ['Customer ID', 'Customer Name', 'Phone', 'Email', 'City / Address', 'Customer Type', 'Total Orders', 'Total Spent', 'Last Purchase Date'],
    'Sales Invoices': ['Invoice #', 'Date', 'Customer ID', 'Customer Name', 'Items', 'Invoice Total', 'Gross Profit', 'Payment Mode', 'Invoice File', 'Customer Phone', 'Status', 'Miscellaneous Extra'],
    'Sales Items': ['Invoice #', 'Date', 'SKU', 'Product Name', 'Category', 'Quantity', 'Unit Price', 'Discount', 'Line Total', 'COGS', 'Gross Profit', 'Status', 'Unit', 'Pricing Unit', 'Measure Quantity'],
    'Sales Returns': ['Return ID', 'Date', 'Invoice #', 'Sales Item Row', 'Customer ID', 'Customer Name', 'Customer Phone', 'SKU', 'Product Name', 'Quantity Returned', 'Unit', 'Measure Quantity Returned', 'Pricing Unit', 'Unit Price', 'Return Amount', 'Settlement', 'Refund Method', 'Credit Issued', 'Reason', 'Processed By', 'Status', 'Client Request ID'],
    Payments: ['Payment ID', 'Date', 'Customer ID', 'Customer Phone', 'Invoice #', 'Amount', 'Payment Method', 'Received By', 'Notes', 'Receipt #', 'Client Request ID', 'Status'],
    Suppliers: ['Supplier ID', 'Name', 'Phone', 'Created By'],
    'Purchase Orders': ['PO #', 'Date', 'Supplier', 'Items', 'PO Total', 'Payment Status', 'Supplier ID', 'Invoice Reference', 'Amount Paid', 'Amount Due', 'Client Request ID', 'Created By', 'Transportation Cost', 'Transportation Paid Separately', 'Supplier Invoice Date', 'Supplier Invoice Image ID', 'Transportation Payment Method', 'Supplier Discount'],
    'Purchase Items': ['PO #', 'Date', 'SKU', 'Product Name', 'Category', 'Quantity', 'Unit Cost', 'Line Total', 'Unit', 'Pricing Unit', 'Measure Quantity', 'Batch ID', 'Transportation Cost', 'Landed Unit Cost', 'Rounded Cost Price', 'Mapped Existing Stock'],
    'Finance Entries': ['Entry ID', 'Date', 'Type', 'Category', 'Amount', 'Paid Amount', 'Due Amount', 'Cash Amount', 'Bank Amount', 'Unallocated Amount', 'Method', 'Description', 'Reference', 'Client Request ID', 'Created By'],
    'Supplier Payments': ['Payment ID', 'Date', 'Supplier ID', 'PO #', 'Amount', 'Method', 'Recorded By'],
    'Price History': ['Change ID', 'Date', 'SKU', 'Old Cost', 'New Cost', 'Old Selling Price', 'New Selling Price', 'Changed By'],
    'Inventory Batches': ['Batch ID', 'Date', 'SKU', 'Quantity', 'Remaining Quantity', 'Unit', 'Pricing Unit', 'Unit Cost', 'Reference'],
    'Stock Adjustments': ['Adjustment ID', 'Date', 'SKU', 'Quantity Added', 'Reason', 'Adjusted By'],
  },
  primaryKey: { 'Finance Entries': 'Entry ID', Suppliers: 'Supplier ID', 'Purchase Orders': 'PO #', 'Purchase Items': 'PO #', 'Supplier Payments': 'Payment ID', 'Price History': 'Change ID', 'Inventory Batches': 'Batch ID', Inventory: 'SKU', Customers: 'Customer ID', 'Sales Invoices': 'Invoice #', 'Sales Items': 'Invoice #', 'Sales Returns': 'Return ID', Payments: 'Payment ID', 'Stock Adjustments': 'Adjustment ID' },
};

function doGet(event) {
  if (event && event.parameter && event.parameter.health === '1') {
    return json_({ ok: true, service: 'sales-app-api', mode: 'apps-script' });
  }
  const page = HtmlService.createTemplateFromFile('Index');
  page.googleClientId = String(PropertiesService.getScriptProperties().getProperty('GOOGLE_OAUTH_CLIENT_ID') || '').trim();
  return page.evaluate()
    .setTitle('Avani Suto | Shop')
    .addMetaTag('viewport', 'width=device-width, initial-scale=1');
}

function doPost(event) {
  const raw = event && event.postData ? String(event.postData.contents || '') : '';
  const maxProcurementRequestBytes = 17 * 1024 * 1024;
  if (!raw || raw.length > maxProcurementRequestBytes) return json_({ ok: false, error: 'Request is empty or too large.' });
  try {
    const request = JSON.parse(raw);
    if (raw.length > APP.maxRequestBytes && (!request || request.action !== 'createProcurement')) {
      return json_({ ok: false, error: 'Request is empty or too large.' });
    }
    return json_(dispatchApi_(request));
  } catch (error) {
    console.error(error && error.stack ? error.stack : error);
    return json_({ ok: false, error: 'The request could not be completed. Try again or contact the manager.' });
  }
}

/** Browser calls use google.script.run, avoiding cross-origin API restrictions. */
function webApi(action, payload, idToken) {
  return dispatchApi_({ action: action, payload: payload || {}, idToken: idToken });
}

function dispatchApi_(request) {
  try {
    const config = config_();
    const user = authenticate_(request && request.idToken, config);
    const payload = request && request.payload || {};
    let result;

    switch (String(request && request.action || '')) {
      case 'products':
        result = listProducts_(config, String(payload.query || ''));
        break;
      case 'session':
        result = { role: user.role, email: user.email };
        break;
      case 'requestDeletion':
        result = withWriteLock_(function () { return requestDeletion_(config, payload, user.email); });
        break;
      case 'listDeletionRequests':
        requireAdmin_(user);
        result = { requests: listDeletionRequests_(config, String(payload.type || '')) };
        break;
      case 'reviewDeletionRequest':
        requireAdmin_(user);
        result = withWriteLock_(function () { return reviewDeletionRequest_(config, payload, user.email); });
        break;
      case 'setProductAvailability':
        requireAdmin_(user);
        result = withWriteLock_(function () { return setProductAvailability_(config, payload); });
        break;
      case 'updateProduct':
        requireAdmin_(user);
        result = withWriteLock_(function () { return updateProduct_(config, payload, user.email); });
        break;
      case 'homeDashboard':
        requireAdmin_(user);
        result = withWriteLock_(function() {
          const tables = getTables_(config, ['Sales Invoices', 'Inventory', 'Inventory Batches']);
          const today = Utilities.formatDate(new Date(), APP.timeZone, 'yyyy-MM-dd');
          return homeDashboard_(tables, today);
        });
        break;
      case 'financeOverview':
        requireAdmin_(user);
        result = withWriteLock_(function() { return financeOverview_(config); });
        break;
      case 'createFinanceEntry':
        requireAdmin_(user);
        result = withWriteLock_(function() { return createFinanceEntry_(config, payload, user.email); });
        break;
      case 'procurementOverview':
        requireAdmin_(user);
        result = withWriteLock_(function() { return procurementOverview_(config); });
        break;
      case 'procurementInvoicePhoto':
        requireAdmin_(user);
        result = procurementInvoicePhoto_(config, String(payload.number || '').trim());
        break;
      case 'createSupplier':
        requireAdmin_(user);
        result = withWriteLock_(function() { return createSupplier_(config, payload, user.email); });
        break;
      case 'createProcurement':
        requireAdmin_(user);
        result = withWriteLock_(function() { return createProcurement_(config, payload, user.email); });
        break;
      case 'deleteProcurement':
        requireAdmin_(user);
        result = withWriteLock_(function() { return deleteProcurement_(config, payload); });
        break;
      case 'inventoryBatches':
        requireAdmin_(user);
        result = listInventoryBatches_(config, String(payload.sku || '').trim());
        break;
      case 'addStockAdjustment':
        requireAdmin_(user);
        result = withWriteLock_(function () { return addStockAdjustment_(config, payload, user.email); });
        break;
      case 'findCustomer':
        result = { customer: findCustomer_(config, String(payload.phone || '')) };
        break;
      case 'searchCustomers':
        result = { customers: searchCustomers_(config, String(payload.phone || '')) };
        break;
      case 'listCustomers':
        result = { customers: listCustomers_(config) };
        break;
      case 'createCustomer':
        result = withWriteLock_(function () { return { customer: createCustomer_(config, payload) }; });
        break;
      case 'productImage':
        result = productImage_(payload);
        break;
      case 'updateProductImage':
        result = withWriteLock_(function () { return updateProductImage_(config, payload); });
        break;
      case 'listBills':
        result = { bills: listBills_(config, String(payload.phone || '')) };
        break;
      case 'productHistory':
        result = { events: productHistory_(config, String(payload.sku || '').trim()) };
        break;
      case 'partialReturn':
        result = withWriteLock_(function () { return partialReturn_(config, payload, user.email); });
        break;
      case 'historyBill':
        const historyNumber = String(payload.invoiceNumber || '').trim();
        if (!historyNumber) throw apiError_('Choose a bill.', 400);
        const historyBill = listBills_(config, '', historyNumber)[0];
        if (!historyBill) throw apiError_('This bill was not found.', 404);
        result = { bill: historyBill };
        break;
      case 'invoicePdf':
        result = invoicePdf_(config, payload);
        break;
      case 'generateInvoicePdf':
        result = withWriteLock_(function () { return generateInvoicePdf_(config, payload); });
        break;
      case 'customerFinance':
        result = customerFinance_(config, String(payload.phone || ''));
        break;
      case 'customerWallet':
        const walletPhone = normalizedPhone_(payload.phone);
        if (walletPhone.length < 8) throw apiError_('Enter a valid customer phone number.', 400);
        result = { balance: customerWalletBalance_(readPaymentsTable_(config), getTable_(config, 'Sales Returns'), walletPhone) };
        break;
      case 'listCustomerWallets':
        result = { balances: listCustomerWallets_(config) };
        break;
      case 'listPayments':
        result = { payments: listPayments_(config) };
        break;
      case 'receivePayment':
        result = withWriteLock_(function () { return receivePayment_(config, payload, user.email); });
        break;
      case 'receiveCustomerPayment':
        result = withWriteLock_(function () { return receiveCustomerPayment_(config, payload, user.email); });
        break;
      case 'listOrderRequests':
        result = { requests: listOrderRequests_(config, String(payload.phone || '')) };
        break;
      case 'createOrderRequest':
        result = withWriteLock_(function () { return createOrderRequest_(config, payload, user.email); });
        break;
      case 'createProduct':
        result = withWriteLock_(function () { return createProduct_(config, payload); });
        break;
      case 'createInvoice':
        if (String(payload.paymentMode || '').trim() === 'Gift') requireAdmin_(user);
        result = withWriteLock_(function () { return createInvoice_(config, payload, user.email); });
        break;
      case 'updateInvoice':
        if (String(payload.paymentMode || '').trim() === 'Gift') throw apiError_('Gift bills must be created as a new bill.', 400);
        result = withWriteLock_(function () { return createInvoice_(config, payload, user.email, String(payload.invoiceNumber || '').trim()); });
        break;
      default:
        throw apiError_('Unknown Sales App action.', 404);
    }
    return Object.assign({ ok: true }, result);
  } catch (error) {
    const message = error && error.apiMessage ? error.apiMessage : 'The request could not be completed. Try again or contact the manager.';
    if (!error || !error.apiMessage) console.error(error && error.stack ? error.stack : error);
    return { ok: false, error: message };
  }
}

/** Run once from the Apps Script editor to create a private invoice folder. */
function setupInvoiceFolder() {
  const properties = PropertiesService.getScriptProperties();
  const config = config_(true);
  if (config.invoiceFolderId) return config.invoiceFolderId;
  const folder = Drive.Files.create({
    name: APP.invoiceFolderName,
    mimeType: 'application/vnd.google-apps.folder',
  }, null, { fields: 'id,name,webViewLink' });
  properties.setProperty('INVOICE_FOLDER_ID', folder.id);
  return folder.id;
}

function config_(allowMissingFolder) {
  const properties = PropertiesService.getScriptProperties();
  const config = {
    spreadsheetId: String(properties.getProperty('SHOP_SPREADSHEET_ID') || '').trim(),
    oauthClientId: String(properties.getProperty('GOOGLE_OAUTH_CLIENT_ID') || '').trim(),
    invoiceFolderId: String(properties.getProperty('INVOICE_FOLDER_ID') || '').trim(),
    authorizedEmails: new Set(String(properties.getProperty('AUTHORIZED_EMAILS') || '')
      .split(',').map(function (email) { return email.trim().toLowerCase(); }).filter(Boolean)),
  };
  if (!config.spreadsheetId || !config.oauthClientId || config.authorizedEmails.size === 0 || (!allowMissingFolder && !config.invoiceFolderId)) {
    throw apiError_('Sales App is not fully configured. Ask the manager to finish setup.', 503);
  }
  return config;
}

function authenticate_(idToken, config) {
  if (!idToken || String(idToken).length > 10000) throw apiError_('Sign in to use Sales App.', 401);
  // Apps Script has no built-in Google ID-token verifier. Google verifies the
  // token signature and claims; this endpoint then checks our OAuth audience
  // and staff allowlist. Requests fail closed if verification is unavailable.
  const response = UrlFetchApp.fetch('https://oauth2.googleapis.com/tokeninfo', {
    method: 'post',
    payload: { id_token: String(idToken) },
    muteHttpExceptions: true,
    followRedirects: false,
  });
  if (response.getResponseCode() !== 200) throw apiError_('Your sign-in expired. Sign in again.', 401);
  let claims;
  try { claims = JSON.parse(response.getContentText()); } catch (_) { throw apiError_('Could not verify your Google sign-in.', 401); }
  const email = String(claims.email || '').trim().toLowerCase();
  const expiry = Number(claims.exp || 0);
  if (claims.aud !== config.oauthClientId || !['accounts.google.com', 'https://accounts.google.com'].includes(String(claims.iss || '')) || expiry <= Math.floor(Date.now() / 1000)) {
    throw apiError_('Your sign-in is invalid or expired. Sign in again.', 401);
  }
  if (claims.email_verified !== 'true' && claims.email_verified !== true) throw apiError_('Use a verified Google account.', 403);
  if (!email || !config.authorizedEmails.has(email)) throw apiError_('This Google account is not allowed to use Sales App.', 403);
  return { email: email, role: 'ADMIN' };
}

function requireAdmin_(user) {
  if (!user || user.role !== 'ADMIN') throw apiError_('Administrator access is required for this action.', 403);
}

function ensureColumn_(config, title, header) {
  ensureColumns_(config, title, [header]);
}

function ensureColumns_(config, title, headersToEnsure) {
  const sheet = SpreadsheetApp.openById(config.spreadsheetId).getSheetByName(title);
  if (!sheet) throw apiError_("Required tab '" + title + "' is missing from Shop.", 500);
  const width = Math.max(1, sheet.getLastColumn());
  const headers = sheet.getRange(1, 1, 1, width).getDisplayValues()[0];
  const missing = headersToEnsure.filter(function (header) { return headers.indexOf(header) < 0; });
  if (missing.length) sheet.getRange(1, width + 1, 1, missing.length).setValues([missing]).setFontWeight('bold');
}

function getDeletionRequestsSheet_(config, create) {
  const spreadsheet = SpreadsheetApp.openById(config.spreadsheetId);
  let sheet = spreadsheet.getSheetByName('Deletion Requests');
  const headers = ['Request ID', 'Created At', 'Requested By', 'Record Type', 'Record ID', 'Summary', 'Reason', 'Status', 'Reviewed By', 'Reviewed At', 'Decision Note', 'Snapshot'];
  if (!sheet && create) sheet = spreadsheet.insertSheet('Deletion Requests');
  if (!sheet) return null;
  if (sheet.getLastRow() === 0) {
    sheet.getRange(1, 1, 1, headers.length).setValues([headers]).setFontWeight('bold');
    sheet.setFrozenRows(1);
  } else {
    const existing = sheet.getRange(1, 1, 1, Math.max(1, sheet.getLastColumn())).getDisplayValues()[0];
    headers.forEach(function (header) {
      if (existing.indexOf(header) < 0) sheet.getRange(1, sheet.getLastColumn() + 1).setValue(header).setFontWeight('bold');
    });
  }
  return sheet;
}

function cancellationDate_(value) {
  if (value instanceof Date) value = Utilities.formatDate(value, APP.timeZone, 'yyyy-MM-dd');
  if (typeof value === 'number' && Number.isFinite(value)) {
    const date = new Date(Date.UTC(1899, 11, 30) + Math.floor(value) * 86400000);
    return new Date(Date.UTC(date.getUTCFullYear(), date.getUTCMonth(), date.getUTCDate()));
  }
  const text = String(value || '').trim();
  const iso = text.match(/^(\d{4})-(\d{2})-(\d{2})/);
  if (iso) return new Date(Date.UTC(Number(iso[1]), Number(iso[2]) - 1, Number(iso[3])));
  const parsed = new Date(text);
  if (Number.isNaN(parsed.getTime())) return null;
  return new Date(Date.UTC(parsed.getFullYear(), parsed.getMonth(), parsed.getDate()));
}

function isCancellationWithinDays_(recordDate, requestDate, maxDays) {
  const created = cancellationDate_(recordDate);
  const requested = cancellationDate_(requestDate);
  if (!created || !requested) return false;
  const age = Math.floor((requested.getTime() - created.getTime()) / 86400000);
  return age >= 0 && age <= maxDays;
}

function requestDeletion_(config, payload, userEmail) {
  const type = String(payload.type || '').trim().toUpperCase();
  const recordId = String(payload.recordId || '').trim();
  const reason = String(payload.reason || '').trim();
  if (!['PAYMENT', 'BILL', 'PRODUCT', 'ORDER', 'RESTOCK'].includes(type)) throw apiError_('Choose a payment, bill, product, order, or restock request.', 400);
  if (!recordId || recordId.length > 120) throw apiError_('Choose the entry you want corrected.', 400);
  if (reason.length < 4 || reason.length > 500) throw apiError_('Enter a short reason for this request.', 400);

  let summary = '';
  let snapshot = {};
  if (type === 'PAYMENT') {
    const payments = ensurePaymentsTable_(config);
    const rows = payments.rows.filter(function (row) {
      return String(row['Receipt #'] || '').trim() === recordId || String(row['Payment ID'] || '').trim() === recordId;
    });
    if (!rows.length || rows.every(isVoidedPayment_)) throw apiError_('That payment is no longer active in Shop.', 404);
    summary = '₹' + rows.reduce(function (sum, row) { return sum + Number(row.Amount || 0); }, 0) + ' · ' + String(rows[0]['Customer Phone'] || '');
    snapshot = rows.map(function (row) { return { id: row['Payment ID'], receipt: row['Receipt #'], invoice: row['Invoice #'], amount: row.Amount, status: row.Status || 'ACTIVE' }; });
  } else if (type === 'BILL') {
    ensureColumn_(config, 'Sales Invoices', 'Status');
    const row = getTable_(config, 'Sales Invoices').rows.find(function (item) { return String(item['Invoice #'] || '').trim() === recordId; });
    if (!row || String(row.Status || '').toUpperCase() === 'VOIDED') throw apiError_('That bill is no longer active in Shop.', 404);
    if (!isCancellationWithinDays_(row.Date, new Date(), 7)) throw apiError_('Bills can only be cancelled within 7 days of their date.', 409);
    summary = String(row['Customer Name'] || row['Customer Phone'] || '') + ' · ₹' + String(row['Invoice Total'] || '');
    snapshot = { invoice: recordId, customer: row['Customer Phone'], total: row['Invoice Total'], status: row.Status || 'ACTIVE' };
  } else if (type === 'ORDER') {
    const sheet = SpreadsheetApp.openById(config.spreadsheetId).getSheetByName('Order Requests');
    if (!sheet || sheet.getLastRow() < 2) throw apiError_('That order request was not found.', 404);
    const values = sheet.getDataRange().getValues();
    const columns = headerIndexes_(values[0]);
    const matchingRows = values.slice(1).filter(function (row) { return String(row[columns['Request #']] || '').trim() === recordId; });
    if (!matchingRows.length) throw apiError_('That order request was not found.', 404);
    if (matchingRows.some(function (row) { return String(row[columns.Status] || '').toUpperCase() !== 'PENDING'; })) {
      throw apiError_('Only pending order requests can be cancelled.', 409);
    }
    summary = String(matchingRows[0][columns['Customer Name']] || matchingRows[0][columns['Customer Phone']] || '') + ' · ' + recordId;
    snapshot = { requestNumber: recordId, customerPhone: matchingRows[0][columns['Customer Phone']], status: 'PENDING' };
  } else {
    ensureColumn_(config, 'Inventory', 'Availability');
    const row = getTable_(config, 'Inventory').rows.find(function (item) { return String(item.SKU || '').trim() === recordId; });
    if (!row) throw apiError_('That cloth was not found in Shop.', 404);
    summary = String(row['Product Name'] || recordId);
    snapshot = { sku: recordId, name: row['Product Name'], availability: row.Availability || 'Available' };
  }

  const sheet = getDeletionRequestsSheet_(config, true);
  const values = sheet.getDataRange().getDisplayValues();
  const columns = headerIndexes_(values[0]);
  const pendingDuplicate = values.slice(1).some(function (row) {
    return String(row[columns['Record Type']] || '').toUpperCase() === type &&
      String(row[columns['Record ID']] || '') === recordId && String(row[columns.Status] || '').toUpperCase() === 'PENDING';
  });
  if (pendingDuplicate) throw apiError_('There is already a pending request for this entry.', 409);
  const requestId = newId_('DEL');
  const record = {
    'Request ID': requestId,
    'Created At': Utilities.formatDate(new Date(), APP.timeZone, 'yyyy-MM-dd HH:mm:ss'),
    'Requested By': userEmail,
    'Record Type': type,
    'Record ID': recordId,
    Summary: summary,
    Reason: reason,
    Status: 'PENDING',
    'Reviewed By': '',
    'Reviewed At': '',
    'Decision Note': '',
    Snapshot: JSON.stringify(snapshot),
  };
  const row = new Array(values[0].length).fill('');
  Object.keys(record).forEach(function (key) { row[columns[key]] = record[key]; });
  sheet.getRange(sheet.getLastRow() + 1, 1, 1, row.length).setValues([row]);
  return { request: {
    id: requestId, date: record['Created At'], requestedBy: userEmail, type: type,
    recordId: recordId, summary: summary, reason: reason, status: 'PENDING',
  } };
}

function listDeletionRequests_(config, type) {
  const sheet = getDeletionRequestsSheet_(config, false);
  if (!sheet || sheet.getLastRow() < 2) return [];
  const values = sheet.getDataRange().getDisplayValues();
  const columns = headerIndexes_(values[0]);
  const filterType = String(type || '').trim().toUpperCase();
  return values.slice(1).map(function (row) {
    return {
      id: row[columns['Request ID']] || '',
      date: row[columns['Created At']] || '',
      requestedBy: row[columns['Requested By']] || '',
      type: row[columns['Record Type']] || '',
      recordId: row[columns['Record ID']] || '',
      summary: row[columns.Summary] || '',
      reason: row[columns.Reason] || '',
      status: row[columns.Status] || '',
      reviewedBy: row[columns['Reviewed By']] || '',
      decisionNote: row[columns['Decision Note']] || '',
    };
  }).filter(function (request) {
    return request.id && (!filterType || request.type.toUpperCase() === filterType);
  }).reverse().slice(0, 100);
}

function reviewDeletionRequest_(config, payload, adminEmail) {
  const requestId = String(payload.requestId || '').trim();
  const decision = String(payload.decision || '').trim().toUpperCase();
  const decisionNote = String(payload.note || '').trim().slice(0, 500);
  if (!requestId || !['APPROVE', 'REJECT'].includes(decision)) throw apiError_('Choose approve or reject for the request.', 400);
  const sheet = getDeletionRequestsSheet_(config, false);
  if (!sheet) throw apiError_('There are no deletion requests in Shop.', 404);
  const values = sheet.getDataRange().getDisplayValues();
  const columns = headerIndexes_(values[0]);
  const index = values.findIndex(function (row, rowIndex) { return rowIndex > 0 && String(row[columns['Request ID']] || '') === requestId; });
  if (index < 1) throw apiError_('That request was not found.', 404);
  const rowNumber = index + 1;
  const row = values[index];
  if (String(row[columns.Status] || '').toUpperCase() !== 'PENDING') throw apiError_('That request has already been reviewed.', 409);
  if (decision === 'APPROVE') applyDeletionRequest_(config, row, columns);
  const status = decision === 'APPROVE' ? 'APPROVED' : 'REJECTED';
  sheet.getRange(rowNumber, columns.Status + 1).setValue(status);
  sheet.getRange(rowNumber, columns['Reviewed By'] + 1).setValue(adminEmail);
  sheet.getRange(rowNumber, columns['Reviewed At'] + 1).setValue(Utilities.formatDate(new Date(), APP.timeZone, 'yyyy-MM-dd HH:mm:ss'));
  sheet.getRange(rowNumber, columns['Decision Note'] + 1).setValue(decisionNote);
  return { requestId: requestId, status: status };
}

function applyDeletionRequest_(config, requestRow, columns) {
  const type = String(requestRow[columns['Record Type']] || '').toUpperCase();
  const recordId = String(requestRow[columns['Record ID']] || '').trim();
  if (type === 'PAYMENT') {
    const table = ensurePaymentsTable_(config);
    const matches = table.rows.filter(function (row) { return String(row['Receipt #'] || '').trim() === recordId || String(row['Payment ID'] || '').trim() === recordId; });
    if (!matches.length) throw apiError_('That payment was not found.', 404);
    matches.forEach(function (row) { setTableCell_(table, row._rowNumber, 'Status', 'VOIDED'); });
    const walletInvoiceNumbers = matches.filter(function (row) {
      return String(row['Payment Method'] || '').trim().toLowerCase() === 'wallet' && Number(row.Amount) > 0;
    }).map(function (row) { return String(row['Invoice #'] || '').trim(); }).filter(Boolean);
    if (walletInvoiceNumbers.length) {
      table.rows.filter(function (row) {
        return walletInvoiceNumbers.indexOf(String(row['Invoice #'] || '').trim()) >= 0 &&
          String(row['Payment Method'] || '').trim().toLowerCase() === 'wallet debit' && !isVoidedPayment_(row);
      }).forEach(function (row) { setTableCell_(table, row._rowNumber, 'Status', 'VOIDED'); });
    }
  } else if (type === 'BILL') {
    ensureColumn_(config, 'Sales Invoices', 'Status');
    ensureColumn_(config, 'Sales Items', 'Status');
    const invoices = getTable_(config, 'Sales Invoices');
    const invoice = invoices.rows.find(function (row) { return String(row['Invoice #'] || '').trim() === recordId; });
    if (!invoice) throw apiError_('That bill was not found.', 404);
    if (!isCancellationWithinDays_(invoice.Date, requestRow[columns['Created At']], 7)) throw apiError_('This bill cancellation request was not made within 7 days.', 409);
    if (String(invoice.Status || '').toUpperCase() !== 'VOIDED') {
      const affected = ['Sales Invoices', 'Sales Items', 'Inventory', 'Customers', 'Payments', 'Inventory Batches'];
      const tables = getTables_(config, ['Sales Items', 'Sales Returns', 'Inventory', 'Inventory Batches', 'Payments'].concat(String(invoice['Payment Mode']) === 'Gift' ? ['Finance Entries'] : []));
      if (tables['Sales Returns'].rows.some(function(r) { return String(r['Invoice #']) === recordId && String(r.Status || '').toUpperCase() !== 'VOIDED'; })) {
        throw apiError_('This bill has a return and cannot be cancelled. Review the returns first.', 409);
      }
      const items = tables['Sales Items'];
      const batchTable = tables['Inventory Batches'];
      const originalRows = batchTable.rows.slice();
      const groups = {};
      const plans = [], cells = [{ table: invoices, rowNumber: invoice._rowNumber, header: 'Status', value: 'VOIDED' }];
      items.rows.filter(function(row) { return String(row['Invoice #'] || '').trim() === recordId && String(row.Status || '').toUpperCase() !== 'VOIDED'; }).forEach(function(row) {
        const sku = String(row.SKU);
        const product = tables.Inventory.rows.find(function(p) { return String(p.SKU) === sku; });
        if (!product) throw apiError_('Original bill product is missing.', 409);
        if (!groups[sku]) {
          groups[sku] = batchState_({ rows: originalRows }, sku);
          ensureOpeningBatch_(batchTable, groups[sku], product);
          groups[sku].filter(function(b) { return b.fresh; }).forEach(function(b) { batchTable.rows.push({ _rowNumber: b.row }); });
        }
        const allocations = parseBatchAllocations_(row);
        if (allocations.length) restoreBatchAllocations_(groups[sku], allocations);
        else {
          const restored = restoreLegacyBatch_(batchTable, groups[sku], product, row, Number(row.Quantity), 'Legacy bill cancellation');
          batchTable.rows.push({ _rowNumber: restored.row });
        }
        cells.push({ table: items, rowNumber: row._rowNumber, header: 'Status', value: 'VOIDED' });
      });
      const payments = tables.Payments;
      payments.rows.filter(function(row) { return String(row['Invoice #'] || '').trim() === recordId && !isVoidedPayment_(row); }).forEach(function(row) {
        cells.push({ table: payments, rowNumber: row._rowNumber, header: 'Status', value: 'VOIDED' });
      });
      Object.values(groups).forEach(function(batches) { batchWritePlans_(batchTable, batches, plans, cells); });
      if (String(invoice['Payment Mode']) === 'Gift') {
        const finance = tables['Finance Entries'];
        finance.rows.filter(function(row) { return row.Type === 'GIFT_EXPENSE' && String(row.Reference) === recordId; }).forEach(function(row) {
          cells.push({ table: finance, rowNumber: row._rowNumber, header: 'Type', value: 'VOIDED_GIFT' });
        });
        affected.push('Finance Entries');
      }
      writeRecords_(config, plans, affected, cells);
    }
  } else if (type === 'ORDER') {
    const sheet = SpreadsheetApp.openById(config.spreadsheetId).getSheetByName('Order Requests');
    if (!sheet || sheet.getLastRow() < 2) throw apiError_('That order request was not found.', 404);
    const values = sheet.getDataRange().getValues();
    const columns = headerIndexes_(values[0]);
    const matchingRows = [];
    values.slice(1).forEach(function (row, index) {
      if (String(row[columns['Request #']] || '').trim() === recordId) matchingRows.push({ row: row, rowNumber: index + 2 });
    });
    if (!matchingRows.length) throw apiError_('That order request was not found.', 404);
    if (matchingRows.some(function (item) { return String(item.row[columns.Status] || '').toUpperCase() !== 'PENDING'; })) {
      throw apiError_('Only pending order requests can be cancelled.', 409);
    }
    matchingRows.forEach(function (item) { sheet.getRange(item.rowNumber, columns.Status + 1).setValue('CANCELLED'); });
  } else if (type === 'RESTOCK') {
    const inventory = getTable_(config, 'Inventory');
    const product = inventory.rows.find(function (item) { return String(item.SKU || '').trim() === recordId; });
    if (!product) throw apiError_('That cloth was not found in Shop.', 404);
    // Approval acknowledges the request. The administrator records actual stock
    // received separately through addStockAdjustment_ so the quantity is audited.
  } else if (type === 'PRODUCT') {
    setProductAvailability_(config, { sku: recordId, available: false });
  } else {
    throw apiError_('This request type cannot be applied.', 400);
  }
}

function setProductAvailability_(config, payload) {
  const sku = String(payload.sku || '').trim();
  if (!sku) throw apiError_('Choose a cloth first.', 400);
  ensureColumn_(config, 'Inventory', 'Availability');
  const table = getTable_(config, 'Inventory');
  const product = table.rows.find(function (row) { return String(row.SKU || '').trim() === sku; });
  if (!product) throw apiError_('That cloth was not found in Shop.', 404);
  const available = payload.available === true || String(payload.available).toLowerCase() === 'true';
  setTableCell_(table, product._rowNumber, 'Availability', available ? 'Available' : 'Unavailable');
  return { sku: sku, available: available };
}

function updateProduct_(config, payload, adminEmail) {
  const sku = String(payload.sku || '').trim();
  const name = String(payload.name || '').trim();
  const sizeVariant = String(payload.sizeVariant || '').trim();
  const gender = payload.gender === undefined ? null : normalizedGender_(payload.gender);
  const category = String(payload.category || 'Other').trim() || 'Other';
  const sellingPrice = Number(payload.sellingPrice);
  const unitCost = payload.unitCost === undefined ? null : Number(payload.unitCost);
  if (unitCost !== null && (!Number.isInteger(unitCost) || unitCost < 0)) throw apiError_('Enter a valid whole-rupee cost price.', 400);
  const unit = normalizedProductUnit_(payload.unit, payload.fractionalQuantity);
  const pricingUnit = normalizedPricingUnit_(payload.pricingUnit) || unit;
  const fractionalQuantity = payload.fractionalQuantity === true && unit !== 'PIECE';
  const allowedPricingUnits = unit === 'PIECE' ? ['PIECE', 'METRE', 'KG'] : [unit];
  if (allowedPricingUnits.indexOf(pricingUnit) < 0) throw apiError_('Price unit must match the metre or kg selling unit.', 400);
  if (!sku || !name || name.length > 120 || sizeVariant.length > 80 || category.length > 100 || (gender !== null && !gender) || !Number.isInteger(sellingPrice) || sellingPrice < 0) {
    throw apiError_('Enter a cloth name, category, and valid whole-rupee price.', 400);
  }
  ensureColumn_(config, 'Inventory', 'Fractional Quantity');
  ensureColumn_(config, 'Inventory', 'Unit');
  ensureColumn_(config, 'Inventory', 'Pricing Unit');
  ensureColumn_(config, 'Inventory', 'Size / Variant');
  ensureColumn_(config, 'Inventory', 'Gender');
  const table = getTable_(config, 'Inventory');
  const row = table.rows.find(function (item) { return String(item.SKU || '').trim() === sku; });
  if (!row) throw apiError_('That cloth was not found in Shop.', 404);
  const duplicate = table.rows.find(function (item) {
    return String(item.SKU || '').trim() !== sku &&
      String(item['Product Name'] || '').trim().toLowerCase() === name.toLowerCase() &&
      normalizedGender_(item.Gender) === (gender === null ? normalizedGender_(row.Gender) : gender) &&
      String(item['Size / Variant'] || '').trim().toLowerCase() === sizeVariant.toLowerCase();
  });
  if (duplicate) throw apiError_('That cloth name and size / variant already exist.', 409);
  const batchTable = getTable_(config, 'Inventory Batches');
  const batches = batchState_(batchTable, sku);
  const oldUnit = productUnit_(row);
  const oldPriceUnit = normalizedPricingUnit_(row['Pricing Unit']) || oldUnit;
  const unitChanged = oldUnit !== unit || oldPriceUnit !== pricingUnit;
  if (unitChanged && batches.some(function(b) { return b.remaining > 0; })) {
    throw apiError_('Cannot change the pricing or selling unit while a purchase batch has stock.', 409);
  }
  const plans = [], cells = [];
  if (unitCost !== null && unitCost !== Number(row['Unit Cost'])) {
    if (!unitChanged) ensureOpeningBatch_(batchTable, batches, row);
    const sales = getTable_(config, 'Sales Items');
    sales.rows.filter(function(r) { return String(r.SKU) === sku; }).forEach(function(r) {
      if (r.COGS !== '' && Number.isFinite(Number(r.COGS))) cells.push({ table: sales, rowNumber: r._rowNumber, header: 'COGS', value: Number(r.COGS) });
    });
    batchWritePlans_(batchTable, batches, plans, cells);
  }
  const oldCost = Number(row['Unit Cost'] || 0);
  const newCost = unitCost === null ? oldCost : unitCost;
  const oldSelling = Number(row['Selling Price'] || 0);
  if (oldCost !== newCost || oldSelling !== sellingPrice) {
    const history = getTable_(config, 'Price History');
    plans.push({ title: 'Price History', table: history, rowNumber: nextFreeRow_(history), record: {
      'Change ID': newId_('PRICE'), Date: Utilities.formatDate(new Date(), APP.timeZone, 'yyyy-MM-dd HH:mm:ss'),
      SKU: sku, 'Old Cost': oldCost, 'New Cost': newCost,
      'Old Selling Price': oldSelling, 'New Selling Price': sellingPrice, 'Changed By': adminEmail
    } });
  }
  const changes = {
    'Product Name': name, 'Size / Variant': sizeVariant, Category: category,
    'Selling Price': sellingPrice, 'Fractional Quantity': fractionalQuantity, Unit: unit, 'Pricing Unit': pricingUnit
  };
  if (gender !== null) changes.Gender = gender;
  if (unitCost !== null) changes['Unit Cost'] = unitCost;
  Object.keys(changes).forEach(function(header) {
    cells.push({ table: table, rowNumber: row._rowNumber, header: header, value: changes[header] });
  });
  writeRecords_(config, plans, ['Inventory', 'Inventory Batches', 'Sales Items', 'Price History'], cells);
  return { sku: sku, name: name, sizeVariant: sizeVariant, gender: gender || normalizedGender_(row.Gender), category: category, price: sellingPrice, fractionalQuantity: fractionalQuantity, unit: unit, pricingUnit: pricingUnit };
}

function ensureStockAdjustmentsSheet_(config) {
  const spreadsheet = SpreadsheetApp.openById(config.spreadsheetId);
  let sheet = spreadsheet.getSheetByName('Stock Adjustments');
  const headers = APP.sheets['Stock Adjustments'];
  if (!sheet) sheet = spreadsheet.insertSheet('Stock Adjustments');
  if (sheet.getLastRow() === 0) {
    sheet.getRange(1, 1, 1, headers.length).setValues([headers]).setFontWeight('bold');
    sheet.setFrozenRows(1);
  }
}

// A SKU has one current selling price, but each receipt keeps its purchase cost.
// Quantities in the ledger are stock units; for measured pricing we distribute
// the sale's actual total measure proportionally across the FIFO pieces.
function ensureInventoryLedgerSheet_(config, title) {
  const ss = SpreadsheetApp.openById(config.spreadsheetId);
  let sheet = ss.getSheetByName(title);
  if (!sheet) sheet = ss.insertSheet(title);
  if (!sheet.getLastRow()) {
    const headers = APP.sheets[title];
    sheet.getRange(1, 1, 1, headers.length).setValues([headers]).setFontWeight('bold');
    sheet.setFrozenRows(1);
  }
}

/**
 * Run once from the Apps Script editor after publishing the batch-aware API.
 * Idempotent and serialized with normal stock/price/bill writes.
 */
function initializeInventoryBatches() {
  return withWriteLock_(function () {
    const config = config_(true);
    ensureColumns_(config, 'Sales Items', ['Batch Allocations']);
    ensureColumn_(config, 'Sales Returns', 'Cost Returned');
    ensureColumn_(config, 'Stock Adjustments', 'Unit Cost');
    const tables = getTables_(config, ['Inventory', 'Inventory Batches', 'Price History', 'Sales Items']);
    const batchTable = tables['Inventory Batches'];
    const originalRows = batchTable.rows.slice();
    const plans = [], cells = [];
    let seeded = 0;
    tables.Inventory.rows.forEach(function(product) {
      const batches = batchState_({ rows: originalRows }, String(product.SKU));
      if (!batches.length) {
        ensureOpeningBatch_(batchTable, batches, product);
        batches.forEach(function(b) { batchTable.rows.push({ _rowNumber: b.row }); });
        batchWritePlans_(batchTable, batches, plans, cells);
        seeded++;
      } else ensureOpeningBatch_(batchTable, batches, product);
      cells.push({ table: tables.Inventory, rowNumber: product._rowNumber, header: 'Stock Value',
        formula: batchStockValueFormula_(product._rowNumber, tables.Inventory.headers) });
    });
    // Preserve the existing historical cost values at the migration boundary.
    // Older receipts may not have exact purchase cost data, so this is the
    // best available legacy snapshot rather than reconstructed FIFO costing.
    if (seeded > 0) tables['Sales Items'].rows.forEach(function(row) {
      if (!String(row['Batch Allocations'] || '').trim() && row.COGS !== '' && Number.isFinite(Number(row.COGS))) {
        cells.push({ table: tables['Sales Items'], rowNumber: row._rowNumber, header: 'COGS', value: Number(row.COGS) });
      }
    });
    writeRecords_(config, plans, ['Inventory Batches', 'Inventory', 'Sales Items'], cells);
    const summary = { products: tables.Inventory.rows.length, seeded: seeded, existing: tables.Inventory.rows.length - seeded };
    console.log(JSON.stringify(summary));
    return summary;
  });
}

function inventoryCell_(row, headers, header) {
  const columns = headers && headers.length ? headers : APP.sheets.Inventory;
  const index = columns.indexOf(header);
  if (index < 0) throw apiError_('Inventory is missing the ' + header + ' column.', 500);
  return columnLetter_(index + 1) + row;
}

function batchStockValueFormula_(row, headers) {
  const sku = inventoryCell_(row, headers, 'SKU');
  const unit = inventoryCell_(row, headers, 'Unit');
  const priceUnit = inventoryCell_(row, headers, 'Pricing Unit');
  return `=IF(${sku}="","",IF(AND(${priceUnit}<>"",${priceUnit}<>${unit}),"",SUMPRODUCT(('Inventory Batches'!$C$2:$C$1000=${sku})*'Inventory Batches'!$E$2:$E$1000*'Inventory Batches'!$H$2:$H$1000)))`;
}

function batchQuantity_(value) {
  return Math.round(value * 1000) / 1000;
}

function batchCost_(value) {
  return Math.round(value * 100) / 100;
}

function batchPrice_(value) {
  const cost = Number(value);
  if (!Number.isFinite(cost) || cost < 0) throw apiError_('Enter a valid purchase cost.', 400);
  return cost;
}

function batchState_(table, sku) {
  return table.rows.filter(function (r) { return String(r.SKU) === sku; })
    .map(function (r) {
      return { id: String(r['Batch ID']), row: r._rowNumber, date: String(r.Date || ''), sku: sku,
        quantity: Number(r.Quantity), remaining: Number(r['Remaining Quantity']),
        unit: String(r.Unit), pricingUnit: String(r['Pricing Unit']), unitCost: batchPrice_(r['Unit Cost']),
        reference: String(r.Reference || ''), fresh: false, dirty: false };
    }).sort(function (a,b) { return a.date.localeCompare(b.date) || a.row - b.row; });
}

function addReceiptBatch_(table, batches, product, quantity, cost, reference) {
  const occupied = new Set(table.rows.map(function (r) { return r._rowNumber; }));
  batches.forEach(function (b) { occupied.add(b.row); });
  let row = 2;
  while (occupied.has(row) && row <= APP.maxRows) row++;
  if (row > APP.maxRows) throw apiError_('Inventory Batches is full. Ask the manager to extend it.', 409);
  const unit = productUnit_(product);
  const batch = { id: newId_('BAT'), row: row, date: Utilities.formatDate(new Date(), APP.timeZone, 'yyyy-MM-dd HH:mm:ss'),
    sku: String(product.SKU), quantity: quantity, remaining: quantity, unit: unit,
    pricingUnit: normalizedPricingUnit_(product['Pricing Unit']) || unit, unitCost: batchPrice_(cost),
    reference: reference, fresh: true, dirty: true };
  batches.push(batch);
  return batch;
}

function ensureOpeningBatch_(table, batches, product) {
  if (!batches.length) {
    const stock = Number(product['Current Stock']);
    if (!Number.isFinite(stock) || stock < 0) throw apiError_('Correct the product stock before enabling batches.', 409);
    addReceiptBatch_(table, batches, product, stock, product['Unit Cost'], 'Opening balance (migration)');
  }
  const total = batchQuantity_(batches.reduce(function(sum,b) { return sum + b.remaining; },0));
  if (Math.abs(total - Number(product['Current Stock'])) > 0.0001) {
    throw apiError_('Batch stock does not match Inventory for ' + product['Product Name'] + '. Ask the manager to reconcile the stock.', 409);
  }
}

function allocateFifo_(batches, quantity, pricedQuantity, unit, pricingUnit) {
  let remaining = quantity;
  const allocations = [];
  if (!Number.isFinite(quantity) || quantity <= 0 || !Number.isFinite(pricedQuantity) || pricedQuantity <= 0) throw apiError_('Enter valid sale quantities.', 400);
  if (batches.some(function(b) { return !Number.isFinite(b.remaining) || b.remaining < 0 || b.remaining > b.quantity + 0.0001; })) throw apiError_('Invalid batch balance. Ask the manager to reconcile the stock.', 409);
  for (const batch of batches) {
    if (remaining <= 0.0000001) break;
    if (batch.remaining <= 0) continue;
    if (batch.unit !== unit || batch.pricingUnit !== pricingUnit) throw apiError_('Batch units do not match this product. Ask the manager to correct the units.', 409);
    const taken = Math.min(remaining, batch.remaining);
    const measure = pricedQuantity * taken / quantity;
    allocations.push({ batchId: batch.id, quantity: taken, pricedQuantity: measure, unitCost: batch.unitCost });
    batch.remaining = batchQuantity_(batch.remaining - taken);
    batch.dirty = true;
    remaining = batchQuantity_(remaining - taken);
  }
  if (remaining > 0.0000001) throw apiError_('Not enough batch stock is available.', 409);
  return allocations;
}

function allocationCost_(allocations) {
  return batchCost_(allocations.reduce(function(sum,a) { return sum + a.pricedQuantity * a.unitCost; },0));
}

function parseBatchAllocations_(row) {
  const raw = String(row['Batch Allocations'] || '');
  if (!raw) return [];
  const allocations = JSON.parse(raw);
  if (!Array.isArray(allocations)) throw apiError_('Invalid saved batch allocation.', 500);
  return allocations;
}

// A return releases the next portion of the original allocation. For measured
// items, the original cost is reversed proportionally to the stock portion;
// actual return weight is used for the refund, never for changing historical COGS.
function sliceBatchAllocations_(allocations, skip, quantity) {
  let remaining = quantity;
  const result = [];
  for (const a of allocations) {
    const skipped = Math.min(skip, a.quantity);
    skip = batchQuantity_(skip - skipped);
    const take = Math.min(remaining, a.quantity - skipped);
    if (take > 0.0000001) {
      result.push({ batchId: a.batchId, quantity: take, pricedQuantity: a.pricedQuantity * take / a.quantity, unitCost: a.unitCost });
      remaining = batchQuantity_(remaining - take);
    }
  }
  if (remaining > 0.0000001) throw apiError_('Return exceeds the original batch allocation.', 409);
  return result;
}

function restoreBatchAllocations_(batches, allocations) {
  allocations.forEach(function (a) {
    const batch = batches.find(function (b) { return b.id === a.batchId; });
    if (!batch || batch.remaining + a.quantity > batch.quantity + 0.0001) throw apiError_('Could not restore the original inventory batch.', 409);
    batch.remaining = batchQuantity_(batch.remaining + a.quantity);
    batch.dirty = true;
  });
}

function restoreLegacyBatch_(table, batches, product, line, quantity, reference) {
  const basis = invoicePriceQuantity_(line.Quantity, line['Measure Quantity'], line.Unit || productUnit_(product), line['Pricing Unit'] || product['Pricing Unit']);
  const cost = basis > 0 ? Number(line.COGS || 0) / basis : Number(product['Unit Cost'] || 0);
  return addReceiptBatch_(table, batches, product, quantity, cost, reference);
}

function batchWritePlans_(table, batches, rows, cells) {
  batches.forEach(function(b) {
    if (!b.dirty) return;
    if (b.fresh) rows.push({ title: table.title, table: table, rowNumber: b.row, record: {
      'Batch ID': b.id, Date: b.date, SKU: b.sku, Quantity: b.quantity, 'Remaining Quantity': b.remaining,
      Unit: b.unit, 'Pricing Unit': b.pricingUnit, 'Unit Cost': b.unitCost, Reference: b.reference
    } });
    else cells.push({ table: table, rowNumber: b.row, header: 'Remaining Quantity', value: b.remaining });
  });
}

function listInventoryBatches_(config, sku) {
  const tables = getTables_(config, ['Inventory', 'Inventory Batches']);
  const product = tables.Inventory.rows.find(function(r) { return String(r.SKU) === sku; });
  if (!product) throw apiError_('Product not found.', 404);
  const batches = batchState_(tables['Inventory Batches'], sku);
  if (!batches.length) {
    const unit = productUnit_(product);
    const stock = Number(product['Current Stock']);
    return { batches: [{ id: 'opening', date: '', quantity: stock, remaining: stock, unitCost: Number(product['Unit Cost'] || 0), pricingUnit: normalizedPricingUnit_(product['Pricing Unit']) || unit, reference: 'Existing stock (estimated cost)' }] };
  }
  ensureOpeningBatch_(tables['Inventory Batches'], batches, product);
  return { batches: batches.map(function(b) { return { id: b.id, date: b.date, quantity: b.quantity, remaining: b.remaining, unitCost: b.unitCost, pricingUnit: b.pricingUnit, reference: b.reference }; }) };
}

/**
 * A receipt can onboard new SKUs and replenish existing variants in the same
 * locked transaction. Purchase Items increases stock; the batch ledger records
 * acquisition cost without duplicating Stock Adjustments.
 */
function ensureProcurementSchema_(config) {
  const spreadsheet = SpreadsheetApp.openById(config.spreadsheetId);
  const purchaseItemsSheet = spreadsheet.getSheetByName('Purchase Items');
  const hadMappingColumn = purchaseItemsSheet && purchaseItemsSheet.getLastColumn() > 0 &&
    purchaseItemsSheet.getRange(1, 1, 1, purchaseItemsSheet.getLastColumn()).getValues()[0].indexOf('Mapped Existing Stock') >= 0;
  ['Suppliers', 'Purchase Orders', 'Purchase Items', 'Supplier Payments'].forEach(function(title) {
    ensureInventoryLedgerSheet_(config, title);
    ensureColumns_(config, title, APP.sheets[title]);
  });
  if (!hadMappingColumn) migratePurchasedQuantityFormula_(spreadsheet);
}

function migratePurchasedQuantityFormula_(spreadsheet) {
  const inventory = spreadsheet.getSheetByName('Inventory');
  const purchaseItems = spreadsheet.getSheetByName('Purchase Items');
  if (!inventory || !purchaseItems || inventory.getLastRow() < 2) return;
  const inventoryHeaders = inventory.getRange(1, 1, 1, inventory.getLastColumn()).getValues()[0];
  const purchaseHeaders = purchaseItems.getRange(1, 1, 1, purchaseItems.getLastColumn()).getValues()[0];
  const skuColumn = inventoryHeaders.indexOf('SKU') + 1;
  const purchasedColumn = inventoryHeaders.indexOf('Purchased Qty') + 1;
  const mappedColumn = purchaseHeaders.indexOf('Mapped Existing Stock') + 1;
  if (!skuColumn || !purchasedColumn || !mappedColumn) return;
  const mappedLetter = columnLetter_(mappedColumn);
  const skuLetter = columnLetter_(skuColumn);
  const rowCount = inventory.getLastRow() - 1;
  const formulas = Array.from({ length: rowCount }, function(_, index) {
    const row = index + 2;
    return ['=IF(' + skuLetter + row + '="","",SUMIFS(\'Purchase Items\'!$F$2:$F$1000,\'Purchase Items\'!$C$2:$C$1000,' + skuLetter + row + ',\'Purchase Items\'!$' + mappedLetter + '$2:$' + mappedLetter + '$1000,"<>MAPPED"))'];
  });
  inventory.getRange(2, purchasedColumn, rowCount, 1).setFormulas(formulas);
}

function financeAccountAmounts_(amount, method) {
  const normalized = String(method || '').trim().toLowerCase();
  return {
    cash: normalized === 'cash' ? amount : 0,
    bank: ['bank', 'bank transfer', 'upi', 'card'].includes(normalized) ? amount : 0,
    unallocated: ['cash', 'bank', 'bank transfer', 'upi', 'card'].includes(normalized) ? 0 : amount
  };
}

function financeRecord_(type, category, amount, paid, method, description, reference, requestId, userEmail, date, allocation) {
  const accounts = allocation || financeAccountAmounts_(paid, method);
  return {
    'Entry ID': newId_('FIN'), Date: date, Type: type, Category: category,
    Amount: amount, 'Paid Amount': paid, 'Due Amount': batchCost_(amount - paid),
    'Cash Amount': batchCost_(accounts.cash), 'Bank Amount': batchCost_(accounts.bank),
    'Unallocated Amount': batchCost_(accounts.unallocated), Method: method,
    Description: description, Reference: reference, 'Client Request ID': requestId, 'Created By': userEmail
  };
}

function homeDashboard_(tables, today) {
  const date = new Date(today + 'T00:00:00Z');
  const year = date.getUTCFullYear();
  const month = date.getUTCMonth();
  const day = date.getUTCDate();
  function shiftedDate(years, months) {
    const lastDay = new Date(Date.UTC(year + years, month + months + 1, 0)).getUTCDate();
    return new Date(Date.UTC(year + years, month + months, Math.min(day, lastDay))).toISOString().slice(0, 10);
  }
  const starts = {
    TODAY: today,
    DAYS_7: new Date(Date.UTC(year, month, day - 6)).toISOString().slice(0, 10),
    MONTH_1: shiftedDate(0, -1),
    YEAR_1: shiftedDate(-1, 0),
    YTD: year + '-01-01',
    YEARS_5: shiftedDate(-5, 0),
    ALL: '',
  };
  const sales = {};
  const dailySales = {};
  Object.keys(starts).forEach(function(period) { sales[period] = 0; });
  tables['Sales Invoices'].rows.forEach(function(row) {
    const mode = String(row['Payment Mode'] || '').trim();
    if (!['Cash', 'UPI', 'Card', 'Credit', 'Split', 'Wallet'].includes(mode) ||
        String(row.Status || '').trim().toUpperCase() === 'VOIDED' ||
        String(row['Invoice #'] || '').startsWith('ORD')) return;
    const date = historyDate_(row.Date);
    const total = Number(row['Invoice Total']);
    if (!date || date > today || !Number.isFinite(total) || total < 0) return;
    dailySales[date] = batchCost_((dailySales[date] || 0) + total);
    Object.keys(starts).forEach(function(period) {
      if (date >= starts[period]) sales[period] += total;
    });
  });
  Object.keys(sales).forEach(function(period) { sales[period] = batchCost_(sales[period]); });

  const batchesBySku = new Map();
  tables['Inventory Batches'].rows.forEach(function(batch) {
    const sku = String(batch.SKU);
    if (!batchesBySku.has(sku)) batchesBySku.set(sku, []);
    batchesBySku.get(sku).push(batch);
  });
  const stock = { costValue: 0, inStockSkus: 0, estimatedSkus: 0, unvaluedSkus: 0, items: [] };
  function cost(value) {
    return value === '' || value == null ? NaN : Number(value);
  }
  tables.Inventory.rows.forEach(function(product) {
    const quantity = Number(product['Current Stock']);
    const batches = batchesBySku.get(String(product.SKU)) || [];
    const batchQuantity = batches.reduce(function(sum, batch) { return sum + Number(batch['Remaining Quantity']); }, 0);
    if (quantity === 0 && batchQuantity === 0) return;
    if (quantity > 0) stock.inStockSkus++;
    const unit = productUnit_(product);
    const priceUnit = normalizedPricingUnit_(product['Pricing Unit']) || unit;
    function record(value, estimated) {
      const costValue = value === null ? null : batchCost_(value);
      stock.items.push({
        sku: String(product.SKU), name: String(product['Product Name'] || ''),
        quantity: Number.isFinite(quantity) ? quantity : null, unit: unit,
        costValue: costValue, estimated: estimated,
      });
      if (costValue === null) stock.unvaluedSkus++;
      else stock.costValue += costValue;
      if (estimated) stock.estimatedSkus++;
    }
    // The sheet stores pieces, but has no measured balance for weight-priced pieces.
    if (!Number.isFinite(quantity) || quantity <= 0 || priceUnit !== unit ||
        (batches.length && Math.abs(batchQuantity - quantity) > 0.0001)) {
      record(null, false);
      return;
    }
    if (!batches.length) {
      const unitCost = cost(product['Unit Cost']);
      if (!Number.isFinite(unitCost) || unitCost < 0) record(null, false);
      else record(quantity * unitCost, true);
      return;
    }
    let value = 0;
    let estimated = false;
    for (const batch of batches) {
      const remaining = Number(batch['Remaining Quantity']);
      const unitCost = cost(batch['Unit Cost']);
      if (!Number.isFinite(remaining) || remaining < 0 || remaining > Number(batch.Quantity) + 0.0001 ||
          (remaining > 0 && (!Number.isFinite(unitCost) || unitCost < 0 || batch.Unit !== unit || batch['Pricing Unit'] !== priceUnit))) {
        record(null, false);
        return;
      }
      if (remaining > 0) {
        value += remaining * unitCost;
        if (/migration|estimated/i.test(String(batch.Reference || ''))) estimated = true;
      }
    }
    record(value, estimated);
  });
  stock.items.sort(function(a,b) { return a.sku.localeCompare(b.sku); });
  stock.costValue = batchCost_(stock.costValue);
  return { sales: sales, stock: stock, today: today, periodStarts: starts, dailySales: dailySales };
}

function financeOverview_(config) {
  const table = getTable_(config, 'Finance Entries');
  const totals = { deposits: 0, expenses: 0, paidExpenses: 0, due: 0, cash: 0, bank: 0, unallocated: 0 };
  const sourceRows = table.rows.filter(function(row) { return row.Type !== 'VOIDED_GIFT'; });
  const paymentTable = readPaymentsTable_(config);
  if (paymentTable) paymentTable.rows.forEach(function(row) {
    const amount = Number(row.Amount || 0), method = String(row['Payment Method'] || '');
    if (isVoidedPayment_(row) || amount <= 0 || !['Cash', 'UPI', 'Card'].includes(method)) return;
    const accounts = financeAccountAmounts_(amount, method);
    sourceRows.push({ 'Entry ID': 'RECEIPT-' + row['Payment ID'], Date: row.Date, Type: 'RECEIPT', Category: 'Customer payment',
      Amount: amount, 'Paid Amount': amount, 'Cash Amount': accounts.cash, 'Bank Amount': accounts.bank, Method: method, Reference: row['Invoice #'] || row['Receipt #'] });
  });
  getTable_(config, 'Sales Returns').rows.forEach(function(row) {
    const amount = Number(row['Return Amount'] || 0), method = String(row['Refund Method'] || '');
    if (String(row.Status || '').toUpperCase() === 'VOIDED' || String(row.Settlement || '').toUpperCase() !== 'REFUND' || amount <= 0 || !['Cash', 'UPI', 'Card'].includes(method)) return;
    const accounts = financeAccountAmounts_(amount, method);
    sourceRows.push({ 'Entry ID': 'REFUND-' + row['Return ID'], Date: row.Date, Type: 'REFUND', Category: 'Customer refund',
      Amount: amount, 'Paid Amount': amount, 'Cash Amount': accounts.cash, 'Bank Amount': accounts.bank, Method: method, Reference: row['Invoice #'] });
  });
  const entries = sourceRows.map(function(row) {
    const type = String(row.Type || '');
    const amount = Number(row.Amount || 0), paid = Number(row['Paid Amount'] || 0), due = Number(row['Due Amount'] || 0);
    const sign = ['EXPENSE', 'REFUND', 'EXPENSE_PAYMENT'].includes(type) ? -1 : 1;
    if (type === 'DEPOSIT' || type === 'RECEIPT') totals.deposits += amount;
    if (type === 'GIFT_EXPENSE') totals.expenses += amount;
    if (type === 'EXPENSE') {
      totals.expenses += amount;
      totals.paidExpenses += paid;
      totals.due += due;
    }
    if (type === 'REFUND' || type === 'EXPENSE_PAYMENT') totals.paidExpenses += paid;
    totals.cash += sign * Number(row['Cash Amount'] || 0);
    totals.bank += sign * Number(row['Bank Amount'] || 0);
    totals.unallocated += sign * Number(row['Unallocated Amount'] || 0);
    return { id: String(row['Entry ID']), date: typeof row.Date === 'string' && /^\d{4}-\d{2}-\d{2}/.test(row.Date) ? row.Date : historyDate_(row.Date), type: type, category: String(row.Category),
      amount: amount, paid: paid, due: due, method: String(row.Method || ''), description: String(row.Description || ''),
      reference: String(row.Reference || ''), cash: Number(row['Cash Amount'] || 0),
      bank: Number(row['Bank Amount'] || 0), unallocated: Number(row['Unallocated Amount'] || 0) };
  }).reverse().sort(function(a,b) { return b.date.localeCompare(a.date); });
  Object.keys(totals).forEach(function(key) { totals[key] = batchCost_(totals[key]); });
  totals.balance = batchCost_(totals.deposits - totals.paidExpenses);
  return { entries: entries, totals: totals };
}

function createFinanceEntry_(config, payload, userEmail) {
  const type = String(payload.type || '');
  const category = String(payload.category || '').trim();
  const amount = Number(payload.amount);
  const method = String(payload.method || '').trim();
  const description = String(payload.description || '').trim().slice(0, 200);
  const requestId = String(payload.requestId || '').trim();
  const transfer = type === 'TRANSFER';
  const settlement = type === 'EXPENSE_PAYMENT';
  const paid = type === 'EXPENSE' && payload.paidNow === false ? 0 : amount;
  const categories = type === 'DEPOSIT' ? ['Capital investment', 'Other deposit'] : transfer ? ['Transfer'] : settlement ? ['Expense payment'] :
    ['Staff', 'Travel / petrol', 'Transportation', 'Rent', 'Utilities', 'Other'];
  const validMethod = transfer ? ['Cash to bank', 'Bank to cash'].includes(method) :
    paid === 0 ? method === '' : ['Cash', 'Bank transfer', 'UPI', 'Card'].includes(method);
  if (!['DEPOSIT', 'EXPENSE', 'TRANSFER', 'EXPENSE_PAYMENT'].includes(type) || !categories.includes(category) ||
      !Number.isFinite(amount) || amount <= 0 || amount > 100000000 ||
      Math.abs(amount * 100 - Math.round(amount * 100)) > 0.000001 ||
      !validMethod || !requestId || requestId.length > 120) {
    throw apiError_('Enter a valid finance entry.', 400);
  }
  const table = getTable_(config, 'Finance Entries');
  const duplicate = table.rows.find(function(row) { return String(row['Client Request ID']) === requestId; });
  if (duplicate) return { id: String(duplicate['Entry ID']) };
  const date = Utilities.formatDate(new Date(), APP.timeZone, 'yyyy-MM-dd HH:mm:ss');
  let allocation;
  if (transfer) {
    const fromCash = method === 'Cash to bank';
    const totals = financeOverview_(config).totals;
    if (amount > (fromCash ? totals.cash : totals.bank)) throw apiError_('Insufficient recorded funds in the source account.', 409);
    allocation = { cash: fromCash ? -amount : amount, bank: fromCash ? amount : -amount, unallocated: 0 };
  } else if (paid === 0) allocation = { cash: 0, bank: 0, unallocated: 0 };
  const reference = String(payload.reference || '');
  const cells = [];
  if (settlement) {
    const expense = table.rows.find(function(row) { return String(row['Entry ID']) === reference && row.Type === 'EXPENSE' && row.Category !== 'Procurement'; });
    if (!expense || amount > Number(expense['Due Amount'] || 0)) throw apiError_('The expense has insufficient outstanding balance.', 409);
    cells.push({ table: table, rowNumber: expense._rowNumber, header: 'Due Amount', value: batchCost_(Number(expense['Due Amount']) - amount) });
  }
  const record = financeRecord_(type, category, amount, paid, method, description, reference, requestId, userEmail, date, allocation);
  writeRecords_(config, [{ title: table.title, table: table, rowNumber: nextFreeRow_(table), record: record }], ['Finance Entries'], cells);
  return { id: record['Entry ID'] };
}

function procurementOverview_(config) {
  ensureProcurementSchema_(config);
  const tables = getTables_(config, ['Suppliers', 'Purchase Orders']);
  return {
    suppliers: tables.Suppliers.rows.map(function(row) {
      const id = String(row['Supplier ID']);
      const due = tables['Purchase Orders'].rows.filter(function(p) { return String(p['Supplier ID']) === id; })
        .reduce(function(sum, p) { return sum + Number(p['Amount Due'] || 0); }, 0);
      return { id: id, name: String(row.Name), phone: String(row.Phone || ''), due: batchCost_(due) };
    }),
    purchases: tables['Purchase Orders'].rows.map(function(row) {
      return { number: String(row['PO #']), date: historyDate_(row.Date), supplier: String(row.Supplier || ''),
        total: Number(row['PO Total'] || 0), paid: Number(row['Amount Paid'] || 0), supplierDiscount: Number(row['Supplier Discount'] || 0),
        due: Number(row['Amount Due'] || 0), items: Number(row.Items || 0),
        supplierInvoiceDate: String(row['Supplier Invoice Date'] || ''), hasInvoicePhoto: !!String(row['Supplier Invoice Image ID'] || '').trim() };
    }).reverse()
  };
}

function deleteProcurement_(config, payload) {
  ensureProcurementSchema_(config);
  const number = String(payload.number || '').trim();
  if (!number) throw apiError_('Choose a purchase to delete.', 400);
  const tables = getTables_(config, ['Purchase Orders', 'Purchase Items', 'Supplier Payments', 'Finance Entries']);
  const orders = tables['Purchase Orders'];
  const purchase = orders.rows.find(function(row) { return String(row['PO #']) === number; });
  if (!purchase) throw apiError_('Purchase not found.', 404);
  const lines = tables['Purchase Items'].rows.filter(function(row) { return String(row['PO #']) === number; });
  if (!lines.length || !lines.every(function(row) { return String(row['Mapped Existing Stock'] || '') === 'MAPPED'; })) {
    throw apiError_('Only purchases mapped to existing opening stock can be deleted. Received stock must be returned or reconciled first.', 409);
  }
  if (String(purchase['Supplier Invoice Image ID'] || '').trim()) {
    throw apiError_('Remove the attached supplier invoice before deleting this purchase.', 409);
  }

  const rowsByTable = [
    { table: tables['Purchase Items'], rows: lines },
    { table: orders, rows: [purchase] },
    { table: tables['Supplier Payments'], rows: tables['Supplier Payments'].rows.filter(function(row) { return String(row['PO #']) === number; }) },
    { table: tables['Finance Entries'], rows: tables['Finance Entries'].rows.filter(function(row) {
      return String(row.Reference || '') === number && String(row.Category || '') === 'Procurement' && String(row.Type || '') === 'EXPENSE';
    }) }
  ];
  const requests = [];
  rowsByTable.forEach(function(group) {
    group.rows.slice().sort(function(a, b) { return b._rowNumber - a._rowNumber; }).forEach(function(row) {
      requests.push({ deleteDimension: { range: { sheetId: group.table.sheetId, dimension: 'ROWS',
        startIndex: row._rowNumber - 1, endIndex: row._rowNumber } } });
    });
  });
  if (!requests.length) throw apiError_('No purchase records were found to delete.', 404);
  Sheets.Spreadsheets.batchUpdate({ requests: requests }, config.spreadsheetId);
  SpreadsheetApp.flush();
  return { deleted: true, number: number };
}

function procurementInvoicePhoto_(config, number) {
  ensureProcurementSchema_(config);
  const order = getTable_(config, 'Purchase Orders').rows.find(function(row) { return String(row['PO #']) === number; });
  if (!order) throw apiError_('Purchase not found.', 404);
  return productImage_({ imageId: String(order['Supplier Invoice Image ID'] || '') });
}

function saveSupplierInvoiceImage_(imageBase64, number) {
  if (!imageBase64) return '';
  if (imageBase64.length > 160000) throw apiError_('Supplier bill picture is too large.', 413);
  const properties = PropertiesService.getScriptProperties();
  let folderId = String(properties.getProperty('SUPPLIER_INVOICE_FOLDER_ID') || '').trim();
  if (!folderId) {
    const folder = Drive.Files.create({ name: 'Sales App Supplier Invoices', mimeType: 'application/vnd.google-apps.folder' }, null, { fields: 'id' });
    folderId = folder.id;
    properties.setProperty('SUPPLIER_INVOICE_FOLDER_ID', folderId);
  }
  const name = number + '-supplier-invoice.jpg';
  const blob = Utilities.newBlob(Utilities.base64Decode(imageBase64), 'image/jpeg', name);
  return Drive.Files.create({ name: name, mimeType: 'image/jpeg', parents: [folderId] }, blob, { fields: 'id' }).id;
}

function createSupplier_(config, payload, userEmail) {
  ensureInventoryLedgerSheet_(config, 'Suppliers');
  ensureColumns_(config, 'Suppliers', APP.sheets.Suppliers);
  const table = getTables_(config, ['Suppliers']).Suppliers;
  const name = String(payload.name || '').trim();
  const phone = String(payload.phone || '').trim();
  if (!name || name.length > 120 || (phone && normalizedPhone_(phone).length < 8)) {
    throw apiError_('Enter a valid supplier name and phone if available.', 400);
  }
  const match = table.rows.find(function(row) {
    return String(row.Name).trim().toLowerCase() === name.toLowerCase() ||
      (phone && normalizedPhone_(phone) === normalizedPhone_(row.Phone));
  });
  if (match) {
    if (String(match.Name).trim().toLowerCase() !== name.toLowerCase() ||
      normalizedPhone_(phone) !== normalizedPhone_(match.Phone)) {
      throw apiError_('Supplier already exists. Select the saved supplier.', 409);
    }
    return { id: String(match['Supplier ID']), name: String(match.Name), phone: String(match.Phone || '') };
  }
  const id = newId_('SUP');
  writeRecords_(config, [{ title: 'Suppliers', table: table, rowNumber: nextFreeRow_(table),
    record: { 'Supplier ID': id, Name: name, Phone: phone, 'Created By': userEmail } }], ['Suppliers']);
  return { id: id, name: name, phone: phone };
}

function allocateProcurementTransportation_(inputs, transportation) {
  const values = inputs.map(function(input) {
    if (!input || typeof input !== 'object') throw apiError_('Invalid purchase item.', 400);
    const basis = Number(input.unit === input.pricingUnit ? input.quantity : input.measureQuantity);
    const cost = batchPrice_(input.unitCost);
    if (!Number.isFinite(basis) || basis <= 0 || basis > 100000 || cost > 100000000) {
      throw apiError_('Enter a valid purchase quantity and cost.', 400);
    }
    return batchCost_(basis * cost);
  });
  const total = values.reduce(function(sum, value) { return sum + value; }, 0);
  const weights = total > 0 ? values : values.map(function() { return 1; });
  const denominator = weights.reduce(function(sum, value) { return sum + value; }, 0);
  let cumulative = 0, allocated = 0;
  const freightCents = Math.round(transportation * 100);
  return weights.map(function(weight) {
    cumulative += weight;
    const next = Math.round(freightCents * cumulative / denominator);
    const share = (next - allocated) / 100;
    allocated = next;
    return share;
  });
}

function createProcurement_(config, payload, userEmail) {
  ensureProcurementSchema_(config);
  ensureColumn_(config, 'Inventory', 'Gender');
  const requestId = String(payload.requestId || '').trim();
  if (!requestId || requestId.length > 120) throw apiError_('Purchase request is invalid.', 400);
  const tables = getTables_(config, ['Suppliers', 'Purchase Orders', 'Purchase Items', 'Supplier Payments', 'Inventory', 'Inventory Batches', 'Finance Entries']);
  const orders = tables['Purchase Orders'];
  const duplicate = orders.rows.find(function(row) { return String(row['Client Request ID']) === requestId; });
  if (duplicate) return { number: String(duplicate['PO #']), total: Number(duplicate['PO Total']), due: Number(duplicate['Amount Due']), duplicate: true };
  const inputs = payload.items;
  if (!Array.isArray(inputs) || !inputs.length || inputs.length > 100) throw apiError_('Add between 1 and 100 purchase items.', 400);
  const transportation = Number(payload.transportationCost === undefined ? 0 : payload.transportationCost);
  if (!Number.isFinite(transportation) || transportation < 0 || transportation > 100000000 ||
      Math.abs(transportation * 100 - Math.round(transportation * 100)) > 0.000001) {
    throw apiError_('Enter a valid transportation cost.', 400);
  }
  const transportationShares = allocateProcurementTransportation_(inputs, transportation);
  const invoiceDate = String(payload.supplierInvoiceDate || '').trim();
  if (invoiceDate) {
    const parsed = new Date(invoiceDate + 'T00:00:00Z');
    if (!/^\d{4}-\d{2}-\d{2}$/.test(invoiceDate) || !Number.isFinite(parsed.getTime()) || parsed.toISOString().slice(0,10) !== invoiceDate) {
      throw apiError_('Enter a valid supplier invoice date.', 400);
    }
  }
  const invoiceImageBase64 = String(payload.invoiceImageBase64 || '');
  if (invoiceImageBase64.length > 160000) throw apiError_('Supplier bill picture is too large.', 413);
  const supplier = payload.supplier || {};
  const suppliers = tables.Suppliers;
  const plans = [], cells = [], imageUploads = [];
  let supplierRow;
  if (supplier.id) {
    supplierRow = suppliers.rows.find(function(row) { return String(row['Supplier ID']) === String(supplier.id); });
    if (!supplierRow) throw apiError_('Supplier no longer exists. Refresh suppliers.', 409);
  } else {
    const name = String(supplier.name || '').trim();
    const phone = String(supplier.phone || '').trim();
    if (!name || name.length > 120 || (phone && normalizedPhone_(phone).length < 8)) throw apiError_('Enter a valid supplier name and phone if available.', 400);
    const normalizedName = name.toLowerCase();
    if (suppliers.rows.some(function(row) { return String(row.Name).trim().toLowerCase() === normalizedName || (phone && normalizedPhone_(phone) === normalizedPhone_(row.Phone)); })) {
      throw apiError_('Supplier already exists. Select the saved supplier.', 409);
    }
    supplierRow = { 'Supplier ID': newId_('SUP'), Name: name, Phone: phone, 'Created By': userEmail };
    plans.push({ title: 'Suppliers', table: suppliers, rowNumber: nextFreeRow_(suppliers), record: supplierRow });
  }
  const inventory = tables.Inventory, batchTable = tables['Inventory Batches'];
  const originalBatches = batchTable.rows.slice(), groups = {};
  const number = newId_('PO');
  const date = Utilities.formatDate(new Date(), APP.timeZone, 'yyyy-MM-dd HH:mm:ss');
  const orderRow = nextFreeRow_(orders);
  const itemTable = tables['Purchase Items'];
  const itemRows = nextFreeRows_(itemTable, inputs.length);
  const newProductRows = nextFreeRows_(inventory, inputs.filter(function(item) { return !String(item && item.sku || '').trim(); }).length);
  let newProductIndex = 0, total = 0;
  const sellingPriceChanges = new Map();
  const costUpdates = new Map();
  const mappedOpeningStock = new Map();
  const identities = new Set(inventory.rows.map(function(row) { return String(row['Product Name'] || '').trim().toLowerCase() + '|' + normalizedGender_(row.Gender).toLowerCase() + '|' + String(row['Size / Variant'] || '').trim().toLowerCase(); }));
  inputs.forEach(function(input, index) {
    if (!input || typeof input !== 'object') throw apiError_('Invalid purchase item.', 400);
    const sku = String(input.sku || '').trim();
    const mapExisting = input.mapExistingStock === true;
    const quantity = Number(input.quantity);
    if (mapExisting && !sku) throw apiError_('Only an existing product can be mapped from opening stock.', 400);
    const cost = batchPrice_(input.unitCost);
    if (input.unitCost === undefined || input.unitCost === null || input.unitCost === "" || cost > 100000000) throw apiError_("Enter a valid purchase cost.", 400);
    if (!Number.isFinite(quantity) || quantity <= 0 || quantity > 100000 || Math.abs(quantity * 1000 - Math.round(quantity * 1000)) > 0.000001) throw apiError_('Enter a valid purchase quantity.', 400);
    const transportationShare = transportationShares[index];
    const pricingBasis = Number(input.unit === input.pricingUnit ? quantity : input.measureQuantity);
    const freightPerUnit = transportationShare / pricingBasis;
    const landedCost = cost + freightPerUnit;
    const roundedCost = Math.ceil(Number(landedCost.toFixed(8)));
    const baseSellingPrice = Number(input.sellingPrice);
    const finalSellingPrice = Math.ceil(Number((baseSellingPrice + freightPerUnit).toFixed(8)));
    if (landedCost > 100000000 || (input.sellingPrice !== undefined &&
        (!Number.isInteger(Number(input.sellingPrice)) || Number(input.sellingPrice) < 0 || finalSellingPrice > 2147483647))) {
      throw apiError_('Enter a valid landed cost and selling price.', 400);
    }
    let product, batches;
    if (sku) {
      product = inventory.rows.find(function(row) { return String(row.SKU) === sku; });
      if (!product) throw apiError_('Selected SKU no longer exists.', 409);
      if (input.originalSellingPrice !== undefined && input.originalSellingPrice !== null) {
        const nextPrice = finalSellingPrice;
        const previousPrice = Number(product['Selling Price'] || 0);
        if (!Number.isInteger(nextPrice) || nextPrice < 0) throw apiError_('Enter a valid selling price.', 400);
        if (previousPrice !== Number(input.originalSellingPrice)) throw apiError_('Selling price changed. Refresh catalogue before updating it.', 409);
        if (sellingPriceChanges.has(sku) && (sellingPriceChanges.get(sku).price !== nextPrice || sellingPriceChanges.get(sku).base !== baseSellingPrice)) throw apiError_('Use one selling price per SKU in a purchase.', 400);
        sellingPriceChanges.set(sku, { product: product, price: nextPrice, base: baseSellingPrice });
      }
      if (!groups[sku]) {
        batches = batchState_({ rows: originalBatches }, sku);
        ensureOpeningBatch_(batchTable, batches, product);
        batches.filter(function(b) { return b.fresh; }).forEach(function(b) { batchTable.rows.push({ _rowNumber: b.row }); });
        groups[sku] = batches;
      }
      batches = groups[sku];
      if (input.unit !== productUnit_(product) || input.pricingUnit !== (normalizedPricingUnit_(product['Pricing Unit']) || productUnit_(product))) throw apiError_('Product units changed; refresh catalogue.', 409);
      if (mapExisting) {
        const opening = Number(product['Opening Stock'] || 0);
        const previouslyMapped = itemTable.rows.filter(function(row) {
          return String(row.SKU) === sku && String(row['Mapped Existing Stock'] || '') === 'MAPPED';
        }).reduce(function(sum, row) { return sum + Number(row.Quantity || 0); }, 0);
        const priorMapped = mappedOpeningStock.has(sku) ? mappedOpeningStock.get(sku) : previouslyMapped;
        if (!Number.isFinite(opening) || opening < 0 || priorMapped + quantity > opening + 0.000001) {
          throw apiError_('Mapped quantity exceeds the remaining opening stock for ' + product['Product Name'] + '.', 409);
        }
        const openingBatch = batches.find(function(batch) { return /^opening(?:\s|$)/i.test(batch.reference); });
        if (!openingBatch) throw apiError_('Opening stock batch could not be matched for ' + product['Product Name'] + '. Refresh or reconcile inventory before mapping it.', 409);
        mappedOpeningStock.set(sku, priorMapped + quantity);
      }
    } else {
      const name = String(input.name || '').trim(), variant = String(input.sizeVariant || '').trim(), category = String(input.category || '').trim();
      const gender = normalizedGender_(input.gender);
      const unit = String(input.unit || '').trim(), pricingUnit = String(input.pricingUnit || '').trim();
      const sell = finalSellingPrice;
      const identity = name.toLowerCase() + '|' + gender.toLowerCase() + '|' + variant.toLowerCase();
      if (!name || name.length > 120 || variant.length > 80 || !category || category.length > 100 || !gender || !Number.isInteger(sell) || sell < 0 ||
          !['PIECE', 'METRE', 'KG'].includes(unit) || !(unit === 'PIECE' ? ['PIECE','METRE','KG'] : [unit]).includes(pricingUnit)) {
        throw apiError_('Enter name, category, valid units and selling price for the new SKU.', 400);
      }
      if (identities.has(identity)) throw apiError_('Product and variant already exist: ' + name + '. Use its existing SKU.', 409);
      identities.add(identity);
      const newSku = newId_('SKU');
      const sourceProduct = input.sourceSku ? inventory.rows.find(function(row) { return String(row.SKU) === String(input.sourceSku); }) : null;
      product = { SKU: newSku, 'Product Name': name, 'Size / Variant': variant, Gender: gender, Category: category,
        Supplier: String(supplierRow.Name), 'Unit Cost': roundedCost, 'Last Purchase Rate': cost, 'Selling Price': sell, 'Last Base Selling Price': baseSellingPrice,
        'Last Adjusted Selling Price': sell, 'Opening Stock': 0,
        'Fractional Quantity': unit !== 'PIECE' && input.fractionalQuantity !== false, Unit: unit, 'Pricing Unit': pricingUnit,
        Availability: 'Available', 'Date Added': date.slice(0,10), 'Reorder Level': 0, 'Image ID': sourceProduct ? String(sourceProduct['Image ID'] || '') : '' };
      const imageBase64 = String(input.imageBase64 || '');
      if (imageBase64.length > 160000) throw apiError_('Product picture is too large. Choose a smaller picture.', 413);
      if (imageBase64) imageUploads.push({ record: product, base64: imageBase64 });
      plans.push({ title: 'Inventory', table: inventory, rowNumber: newProductRows[newProductIndex++], record: product });
      batches = [];
      groups[newSku] = batches;
    }
    const unit = productUnit_(product), pricingUnit = normalizedPricingUnit_(product['Pricing Unit']) || unit;
    if (!fractionalQuantityEnabled_(product['Fractional Quantity']) && !Number.isInteger(quantity)) throw apiError_('Enter whole stock pieces.', 400);
    const measure = pricingUnit === unit ? 0 : Number(input.measureQuantity);
    const basis = pricingUnit === unit ? quantity : measure;
    if (!Number.isFinite(basis) || basis <= 0 || basis > 100000 || Math.abs(basis * 1000 - Math.round(basis * 1000)) > 0.000001) throw apiError_('Enter the total purchase weight or length.', 400);
    const lineTotal = batchCost_(batchCost_(basis * cost) + transportationShare);
    if (!Number.isFinite(lineTotal) || lineTotal < 0) throw apiError_('Invalid line total.', 400);
    total = batchCost_(total + lineTotal);
    if (sku) {
      const update = costUpdates.get(sku) || { product: product, basis: 0, rawTotal: 0, landedTotal: 0 };
      update.basis += basis;
      update.rawTotal += basis * cost;
      update.landedTotal += basis * landedCost;
      costUpdates.set(sku, update);
    }
    let batch;
    if (mapExisting) {
      batch = batches.find(function(existing) { return /^opening(?:\s|$)/i.test(existing.reference); });
    } else {
      batch = addReceiptBatch_(batchTable, batches, product, quantity, landedCost, number);
      batchTable.rows.push({ _rowNumber: batch.row });
    }
    plans.push({ title: 'Purchase Items', table: itemTable, rowNumber: itemRows[index], record: {
      'PO #': number, Date: date, SKU: String(product.SKU), 'Product Name': String(product['Product Name']),
      Category: String(product.Category), Quantity: quantity, 'Unit Cost': cost, 'Line Total': lineTotal,
      Unit: unit, 'Pricing Unit': pricingUnit, 'Measure Quantity': measure || '', 'Batch ID': batch.id,
      'Transportation Cost': transportationShare, 'Landed Unit Cost': landedCost, 'Rounded Cost Price': roundedCost,
      'Mapped Existing Stock': mapExisting ? 'MAPPED' : ''
    } });
  });
  const transportationPaidSeparately = payload.transportationPaidSeparately === true && transportation > 0;
  const transportationMethod = transportationPaidSeparately ? String(payload.transportationPaymentMethod || '').trim() : '';
  if (transportationMethod && !['Cash', 'UPI', 'Card', 'Bank transfer'].includes(transportationMethod)) {
    throw apiError_('Choose a valid transportation payment method.', 400);
  }
  const merchandiseTotal = batchCost_(total - transportation);
  const supplierDiscount = Number(payload.supplierDiscount === undefined ? 0 : payload.supplierDiscount);
  if (!Number.isFinite(supplierDiscount) || supplierDiscount < 0 || supplierDiscount > merchandiseTotal + 0.000001 ||
      Math.abs(supplierDiscount * 100 - Math.round(supplierDiscount * 100)) > 0.000001) {
    throw apiError_('Enter a valid supplier discount no greater than the items total.', 400);
  }
  const netTotal = batchCost_(total - supplierDiscount);
  const supplierTotal = batchCost_(netTotal - (transportationPaidSeparately ? transportation : 0));
  const paid = Number(payload.paid || 0), method = String(payload.method || '').trim();
  if (!Number.isFinite(paid) || paid < 0 || paid > supplierTotal || Math.abs(paid * 100 - Math.round(paid * 100)) > 0.000001 ||
      (paid > 0 && !['Cash','UPI','Card','Bank transfer'].includes(method))) throw apiError_('Enter a valid paid amount and payment method.', 400);
  const due = batchCost_(supplierTotal - paid);
  const totalPaid = batchCost_(paid + (transportationPaidSeparately ? transportation : 0));
  const reference = String(payload.invoiceReference || '').trim().slice(0,120);
  const orderRecord = {
    'PO #': number, Date: date, Supplier: String(supplierRow.Name), Items: inputs.length, 'PO Total': netTotal,
    'Payment Status': due === 0 ? 'Paid' : totalPaid === 0 ? 'Due' : 'Partial',
    'Supplier ID': String(supplierRow['Supplier ID']), 'Invoice Reference': reference,
    'Amount Paid': totalPaid, 'Amount Due': due, 'Client Request ID': requestId, 'Created By': userEmail,
    'Transportation Cost': transportation, 'Transportation Paid Separately': transportationPaidSeparately,
    'Supplier Invoice Date': invoiceDate, 'Supplier Invoice Image ID': '', 'Transportation Payment Method': transportationMethod,
    'Supplier Discount': supplierDiscount
  };
  plans.push({ title: 'Purchase Orders', table: orders, rowNumber: orderRow, record: orderRecord });
  if (paid > 0) {
    const payments = tables['Supplier Payments'];
    plans.push({ title: payments.title, table: payments, rowNumber: nextFreeRow_(payments), record: {
      'Payment ID': newId_('SPAY'), Date: date, 'Supplier ID': String(supplierRow['Supplier ID']), 'PO #': number,
      Amount: paid, Method: method, 'Recorded By': userEmail
    } });
  }
  const supplierAllocation = financeAccountAmounts_(paid, method);
  const freightAllocation = financeAccountAmounts_(transportationPaidSeparately ? transportation : 0, transportationMethod);
  const finance = tables['Finance Entries'];
  const allocation = {
    cash: supplierAllocation.cash + freightAllocation.cash,
    bank: supplierAllocation.bank + freightAllocation.bank,
    unallocated: supplierAllocation.unallocated + freightAllocation.unallocated
  };
  const paymentMethods = [paid > 0 ? method : '', transportationMethod].filter(Boolean);
  const financeRecord = financeRecord_('EXPENSE', 'Procurement', netTotal, totalPaid,
    Array.from(new Set(paymentMethods)).join(' + '), String(supplierRow.Name), number, 'procurement:' + requestId, userEmail, date, allocation);
  plans.push({ title: finance.title, table: finance, rowNumber: nextFreeRow_(finance), record: financeRecord });
  const priceUpdates = [];
  const changedCostSkus = new Set();
  costUpdates.forEach(function(update, sku) {
    const product = update.product;
    const oldCost = Number(product['Unit Cost'] || 0);
    const newCost = Math.ceil(Number((update.landedTotal / update.basis).toFixed(8)));
    const oldSelling = Number(product['Selling Price'] || 0);
    const newSelling = sellingPriceChanges.has(sku) ? sellingPriceChanges.get(sku).price : oldSelling;
    cells.push({ table: inventory, rowNumber: product._rowNumber, header: 'Last Purchase Rate', value: update.rawTotal / update.basis });
    if (oldCost !== newCost) {
      changedCostSkus.add(sku);
      cells.push({ table: inventory, rowNumber: product._rowNumber, header: 'Unit Cost', value: newCost });
    }
    if (sellingPriceChanges.has(sku)) {
      cells.push({ table: inventory, rowNumber: product._rowNumber, header: 'Last Base Selling Price', value: sellingPriceChanges.get(sku).base });
      cells.push({ table: inventory, rowNumber: product._rowNumber, header: 'Last Adjusted Selling Price', value: newSelling });
    }
    if (oldSelling !== newSelling) cells.push({ table: inventory, rowNumber: product._rowNumber, header: 'Selling Price', value: newSelling });
    if (oldCost !== newCost || oldSelling !== newSelling) priceUpdates.push({
      'Change ID': newId_('PRICE'), Date: date, SKU: sku, 'Old Cost': oldCost, 'New Cost': newCost,
      'Old Selling Price': oldSelling, 'New Selling Price': newSelling, 'Changed By': userEmail
    });
  });
  if (changedCostSkus.size) {
    const sales = getTable_(config, 'Sales Items');
    sales.rows.filter(function(row) { return changedCostSkus.has(String(row.SKU)); }).forEach(function(row) {
      if (row.COGS !== '' && Number.isFinite(Number(row.COGS))) {
        cells.push({ table: sales, rowNumber: row._rowNumber, header: 'COGS', value: Number(row.COGS) });
      }
    });
  }
  if (priceUpdates.length) {
    const history = getTable_(config, 'Price History');
    const rows = nextFreeRows_(history, priceUpdates.length);
    priceUpdates.forEach(function(record, index) {
      plans.push({ title: 'Price History', table: history, rowNumber: rows[index], record: record });
    });
  }
  Object.values(groups).forEach(function(batches) { batchWritePlans_(batchTable, batches, plans, cells); });
  const uploaded = [];
  try {
    imageUploads.forEach(function(image) {
      const id = saveProductImage_(image.base64, image.record.SKU);
      image.record['Image ID'] = id;
      uploaded.push(id);
    });
    if (invoiceImageBase64) {
      const id = saveSupplierInvoiceImage_(invoiceImageBase64, number);
      orderRecord['Supplier Invoice Image ID'] = id;
      uploaded.push(id);
    }
    writeRecords_(config, plans, ['Suppliers', 'Purchase Orders', 'Purchase Items', 'Supplier Payments', 'Inventory', 'Inventory Batches', 'Price History', 'Sales Items', 'Finance Entries'], cells);
  } catch (error) {
    if (uploaded.length) {
      try {
        const persisted = getTables_(config, ['Inventory', 'Purchase Orders']);
        const savedIds = new Set(persisted.Inventory.rows.map(function(row) { return String(row['Image ID'] || ''); })
          .concat(persisted['Purchase Orders'].rows.map(function(row) { return String(row['Supplier Invoice Image ID'] || ''); })));
        uploaded.filter(function(id) { return !savedIds.has(id); }).forEach(function(id) {
          Drive.Files.update({ trashed: true }, id);
        });
      } catch (_) {
        // Keep uploaded files if the purchase outcome cannot be confirmed.
      }
    }
    throw error;
  }
  return { number: number, total: netTotal, due: due };
}

function addStockAdjustment_(config, payload, adminEmail) {
  ensureStockAdjustmentsSheet_(config);
  const sku = String(payload.sku || '').trim();
  const quantity = Number(payload.quantity);
  const reason = String(payload.reason || 'Restock').trim().slice(0, 200) || 'Restock';
  if (!sku || !Number.isFinite(quantity) || quantity <= 0 || quantity > 100000 || Math.abs(quantity * 1000 - Math.round(quantity * 1000)) > 0.000001) {
    throw apiError_('Enter a stock quantity greater than zero.', 400);
  }
  ensureColumn_(config, 'Stock Adjustments', 'Unit Cost');
  const tables = getTables_(config, ['Inventory', 'Inventory Batches', 'Stock Adjustments']);
  const inventory = tables.Inventory;
  const product = inventory.rows.find(function (row) { return String(row.SKU || '').trim() === sku; });
  if (!product) throw apiError_('That cloth was not found in Shop.', 404);
  if (!fractionalQuantityEnabled_(product['Fractional Quantity']) && !Number.isInteger(quantity)) {
    throw apiError_('This cloth is counted in whole pieces. Enter a whole number.', 400);
  }
  const table = tables['Stock Adjustments'];
  const batchTable = tables['Inventory Batches'];
  const batches = batchState_(batchTable, sku);
  ensureOpeningBatch_(batchTable, batches, product);
  const cost = batchPrice_(payload.unitCost === undefined ? product['Unit Cost'] : payload.unitCost);
  const record = {
    'Adjustment ID': newId_('STK'),
    Date: Utilities.formatDate(new Date(), APP.timeZone, 'yyyy-MM-dd HH:mm:ss'),
    SKU: sku,
    'Quantity Added': quantity,
    Reason: reason,
    'Adjusted By': adminEmail,
    'Unit Cost': cost,
  };
  addReceiptBatch_(batchTable, batches, product, quantity, cost, record['Adjustment ID']);
  const plans = [{ title: 'Stock Adjustments', table: table, rowNumber: nextFreeRow_(table), record: record }], cells = [];
  batchWritePlans_(batchTable, batches, plans, cells);
  writeRecords_(config, plans, ['Stock Adjustments', 'Inventory', 'Inventory Batches'], cells);
  return { sku: sku, quantityAdded: quantity };
}

function historyDate_(value) {
  if (typeof value === 'number' && Number.isFinite(value) && value > 0) {
    return Utilities.formatDate(new Date(Date.UTC(1899, 11, 30) + value * 86400000), 'UTC', 'yyyy-MM-dd');
  }
  const text = String(value || '').trim();
  const match = text.match(/^(\d{4}-\d{2}-\d{2})/);
  return match ? match[1] : '';
}

// Purchase Items is an optional legacy tab used by the inventory formula.
function purchaseHistory_(config, sku) {
  const sheet = SpreadsheetApp.openById(config.spreadsheetId).getSheetByName('Purchase Items');
  if (!sheet) return [];
  const values = Sheets.Spreadsheets.Values.get(config.spreadsheetId, "'Purchase Items'!A1:Z" + APP.maxRows, {
    valueRenderOption: 'UNFORMATTED_VALUE',
  }).values || [];
  const headers = (values[0] || []).map(function (v) { return String(v).trim().toLowerCase(); });
  const dateIndex = headers.findIndex(function (h) { return h === 'date' || h === 'purchase date'; });
  const statusIndex = headers.indexOf('status');
  const referenceIndex = headers.findIndex(function (h) { return ['po #', 'purchase #', 'purchase id', 'purchase number'].includes(h); });
  return values.slice(1).map(function (row, index) {
    const quantity = Number(row[5]);
    if (String(row[2] || '').trim() !== sku || !Number.isFinite(quantity) || quantity <= 0 ||
        (statusIndex >= 0 && String(row[statusIndex] || '').toUpperCase() === 'VOIDED')) return null;
    return { id: 'purchase:' + (index + 2), type: 'restock', date: dateIndex >= 0 ? historyDate_(row[dateIndex]) : '',
      quantity: quantity, reason: 'Purchase', reference: referenceIndex >= 0 ? String(row[referenceIndex] || '') : '' };
  }).filter(Boolean);
}

function productHistory_(config, sku) {
  if (!sku) throw apiError_('Choose a product.', 400);
  ensureColumn_(config, 'Sales Items', 'Unit');
  ensureColumn_(config, 'Sales Items', 'Pricing Unit');
  ensureColumn_(config, 'Sales Items', 'Measure Quantity');
  const tables = getTables_(config, ['Inventory', 'Sales Items', 'Sales Invoices', 'Customers', 'Stock Adjustments']);
  const product = tables.Inventory.rows.find(function (r) { return String(r.SKU).trim() === sku; });
  if (!product) throw apiError_('Product not found.', 404);
  const invoices = {};
  tables['Sales Invoices'].rows.forEach(function (r) { invoices[String(r['Invoice #']).trim()] = r; });
  const customers = {};
  tables.Customers.rows.forEach(function (r) { customers[String(r['Customer ID']).trim()] = r; });
  const events = [];
  tables['Sales Items'].rows.forEach(function (r) {
    const number = String(r['Invoice #'] || '').trim();
    const invoice = invoices[number];
    const quantity = Number(r.Quantity);
    if (String(r.SKU || '').trim() !== sku || !number || !Number.isFinite(quantity) || quantity <= 0 ||
        String(r.Status || '').toUpperCase() === 'VOIDED' ||
        (invoice && String(invoice.Status || '').toUpperCase() === 'VOIDED')) return;
    events.push({ id: 'sale:' + r._rowNumber, type: invoice && String(invoice['Payment Mode']) === 'Gift' ? 'gift' : 'sale', date: historyDate_((invoice || {}).Date || r.Date),
      quantity: -quantity, customer: String((invoice || {})['Customer Name'] ||
        (customers[String((invoice || {})['Customer ID'] || '').trim()] || {})['Customer Name'] || ''),
      invoiceNumber: invoice ? number : '', reference: number });
  });
  tables['Stock Adjustments'].rows.forEach(function (r) {
    const quantity = Number(r['Quantity Added']);
    if (String(r.SKU || '').trim() !== sku || !Number.isFinite(quantity) || quantity === 0) return;
    events.push({ id: 'adjustment:' + r['Adjustment ID'], type: quantity > 0 ? 'restock' : 'adjustment',
      date: historyDate_(r.Date), quantity: quantity, reason: String(r.Reason || ''),
      reference: String(r['Adjustment ID'] || '') });
  });
  const returns = getTable_(config, 'Sales Returns');
  returns.rows.forEach(function (r) {
    const quantity = Number(r['Quantity Returned']);
    if (String(r.SKU || '').trim() !== sku || !Number.isFinite(quantity) || quantity <= 0 || String(r.Status || '').toUpperCase() === 'VOIDED') return;
    events.push({ id: 'return:' + r['Return ID'], type: 'return', date: historyDate_(r.Date),
      quantity: quantity, customer: String(r['Customer Name'] || ''), invoiceNumber: String(r['Invoice #'] || ''),
      reference: String(r['Invoice #'] || ''), reason: String(r.Reason || '') });
  });
  Array.prototype.push.apply(events, purchaseHistory_(config, sku));
  getTable_(config, 'Price History').rows.forEach(function(r) {
    if (String(r.SKU) !== sku) return;
    const oldCost = Number(r['Old Cost']), newCost = Number(r['New Cost']);
    const oldSelling = Number(r['Old Selling Price']), newSelling = Number(r['New Selling Price']);
    const notes = [];
    if (oldCost !== newCost) notes.push('Cost: ₹' + oldCost + ' → ₹' + newCost);
    if (oldSelling !== newSelling) notes.push('Selling: ₹' + oldSelling + ' → ₹' + newSelling);
    events.push({ id: 'price:' + r['Change ID'], type: 'price', date: historyDate_(r.Date), quantity: 0, reason: notes.join(' · '), reference: String(r.Date || ''), customer: String(r['Changed By'] || '') });
  });
  const opening = Number(product['Opening Stock'] || 0);
  if (opening > 0) events.push({ id: 'opening:' + sku, type: 'opening', date: historyDate_(product['Date Added']), quantity: opening });
  const current = Number(product['Current Stock']);
  const sum = events.reduce(function (total, e) { return total + e.quantity; }, 0);
  // Sales have day-level dates. Only show end-of-day balances when the ledger reconciles.
  const reconciled = Number.isFinite(current) && events.every(function (e) { return !!e.date; }) && Math.abs(sum - current) < 0.001;
  events.sort(function (a, b) { return b.date.localeCompare(a.date) || b.id.localeCompare(a.id); });
  if (reconciled) {
    let balance = current;
    for (let i = 0; i < events.length;) {
      let end = i;
      let change = 0;
      while (end < events.length && events[end].date === events[i].date) { change += events[end].quantity; end++; }
      for (let j = i; j < end; j++) events[j].dayEndStock = Math.round(balance * 1000) / 1000;
      balance -= change;
      i = end;
    }
  }
  return events;
}

function ensureSalesReturnsSheet_(config) {
  const spreadsheet = SpreadsheetApp.openById(config.spreadsheetId);
  let sheet = spreadsheet.getSheetByName('Sales Returns');
  if (!sheet) sheet = spreadsheet.insertSheet('Sales Returns');
  const headers = APP.sheets['Sales Returns'];
  if (sheet.getLastRow() === 0) {
    sheet.getRange(1, 1, 1, headers.length).setValues([headers]).setFontWeight('bold');
    sheet.setFrozenRows(1);
  } else {
    const existing = sheet.getRange(1, 1, 1, Math.max(1, sheet.getLastColumn())).getDisplayValues()[0];
    headers.forEach(function (header) {
      if (existing.indexOf(header) < 0) sheet.getRange(1, sheet.getLastColumn() + 1).setValue(header).setFontWeight('bold');
    });
  }
  return sheet;
}

function partialReturn_(config, payload, userEmail) {
  const invoiceNumber = String(payload.invoiceNumber || '').trim();
  const lineNumber = Number(payload.lineId);
  const quantity = Number(payload.quantity);
  const measureQuantity = Number(payload.measureQuantity || 0);
  const settlement = String(payload.settlement || '').trim().toUpperCase();
  const refundMethod = String(payload.refundMethod || '').trim();
  const reason = String(payload.reason || '').trim().slice(0, 500);
  const requestId = String(payload.requestId || '').trim();
  if (!invoiceNumber || !Number.isInteger(lineNumber) || lineNumber < 2) throw apiError_('Choose a bill item to return.', 400);
  if (!Number.isFinite(quantity) || quantity <= 0 || !Number.isFinite(measureQuantity) || measureQuantity < 0) throw apiError_('Enter a valid return quantity.', 400);
  if (settlement !== 'REFUND') throw apiError_('Choose the refund option.', 400);
  if (!['Cash', 'UPI', 'Card', 'Wallet'].includes(refundMethod)) throw apiError_('Choose Cash, UPI, Card, or Wallet for the refund.', 400);
  if (!requestId || requestId.length > 120) throw apiError_('The return request is invalid. Try again.', 400);

  ensureSalesReturnsSheet_(config);
  ensureColumn_(config, 'Sales Returns', 'Cost Returned');
  ensureColumn_(config, 'Sales Invoices', 'Status');
  ensureColumn_(config, 'Sales Items', 'Status');
  const tables = getTables_(config, ['Sales Invoices', 'Sales Items', 'Inventory', 'Sales Returns', 'Payments', 'Inventory Batches']);
  const duplicate = tables['Sales Returns'].rows.find(function (row) { return String(row['Client Request ID'] || '') === requestId; });
  if (duplicate) return { returnId: duplicate['Return ID'], amount: Number(duplicate['Return Amount'] || 0), creditIssued: Number(duplicate['Credit Issued'] || 0), duplicate: true };
  const invoice = tables['Sales Invoices'].rows.find(function (row) {
    return String(row['Invoice #'] || '').trim() === invoiceNumber && String(row.Status || '').toUpperCase() !== 'VOIDED';
  });
  if (!invoice) throw apiError_('This bill is no longer active.', 404);
  if (String(invoice['Payment Mode']) === 'Gift') throw apiError_('Cancel the gift bill to restore its stock.', 409);
  const line = tables['Sales Items'].rows.find(function (row) { return row._rowNumber === lineNumber && String(row['Invoice #'] || '').trim() === invoiceNumber && String(row.Status || '').toUpperCase() !== 'VOIDED'; });
  if (!line) throw apiError_('This bill item is no longer available for return.', 404);
  const product = tables.Inventory.rows.find(function (row) { return String(row.SKU || '').trim() === String(line.SKU || '').trim(); }) || {};
  const soldQuantity = Number(line.Quantity || 0);
  const soldMeasure = Number(line['Measure Quantity'] || 0);
  const unit = normalizedProductUnit_(line.Unit, product['Fractional Quantity']);
  const pricingUnit = normalizedPricingUnit_(line['Pricing Unit'] || product['Pricing Unit']) || unit;
  const measuredPricing = pricingUnit !== unit;
  const existingReturns = tables['Sales Returns'].rows.filter(function (row) {
    return Number(row['Sales Item Row']) === lineNumber && String(row.Status || '').toUpperCase() !== 'VOIDED';
  });
  const returnedQuantity = existingReturns.reduce(function (sum, row) { return sum + Number(row['Quantity Returned'] || 0); }, 0);
  const returnedMeasure = existingReturns.reduce(function (sum, row) { return sum + Number(row['Measure Quantity Returned'] || 0); }, 0);
  const previousReturnValue = existingReturns.reduce(function (sum, row) { return sum + Number(row['Return Amount'] || 0); }, 0);
  const remainingQuantity = Math.max(0, soldQuantity - returnedQuantity);
  const remainingMeasure = measuredPricing ? Math.max(0, soldMeasure - returnedMeasure) : remainingQuantity;
  const fractional = fractionalQuantityEnabled_(product['Fractional Quantity']);
  if (quantity > remainingQuantity + 0.0001 || (!fractional && Math.abs(quantity - Math.round(quantity)) > 0.0001)) {
    throw apiError_('Return quantity cannot exceed the quantity still returnable.', 409);
  }
  if (measuredPricing) {
    if (measureQuantity <= 0 || measureQuantity > remainingMeasure + 0.0001) throw apiError_('Enter the returned weight or length. It cannot exceed the remaining amount on the bill.', 409);
  } else if (Math.abs(measureQuantity) > 0.0001) {
    throw apiError_('This item does not need a separate weight or length.', 400);
  }
  const basisSold = measuredPricing ? soldMeasure : soldQuantity;
  const basisReturning = measuredPricing ? measureQuantity : quantity;
  const basisRemaining = Math.max(0, basisSold - (measuredPricing ? returnedMeasure : returnedQuantity));
  const originalLineValue = Number(line['Line Total'] || 0);
  const remainingLineValue = Math.max(0, originalLineValue - previousReturnValue);
  const returnAmount = Math.min(remainingLineValue, Math.max(0, Math.round(remainingLineValue * basisReturning / Math.max(0.000001, basisRemaining))));
  if (returnAmount <= 0) throw apiError_('The return value must be greater than zero.', 400);
  const invoiceTotal = Math.max(0, Number(invoice['Invoice Total'] || 0));
  const paymentsByInvoice = paymentsByInvoice_(tables.Payments);
  const recordedPaid = Number(paymentsByInvoice[invoiceNumber] || 0);
  const previousRefunds = tables['Sales Returns'].rows.filter(function (row) {
    return String(row['Invoice #'] || '').trim() === invoiceNumber && String(row.Settlement || '').toUpperCase() === 'REFUND' && ['CASH', 'UPI', 'CARD'].includes(String(row['Refund Method'] || '').trim().toUpperCase()) && String(row.Status || '').toUpperCase() !== 'VOIDED';
  }).reduce(function (sum, row) { return sum + Number(row['Return Amount'] || 0); }, 0);
  const netPaid = Math.max(0, recordedPaid - previousRefunds);
  if (refundMethod !== 'Wallet' && returnAmount > netPaid) throw apiError_('The bill has only ₹' + netPaid + ' paid and available to refund. Choose Wallet for the remainder.', 409);
  const dueBeforeReturn = Math.max(0, invoiceTotal - netPaid);
  const creditIssued = refundMethod === 'Wallet' ? Math.max(0, returnAmount - dueBeforeReturn) : 0;
  const date = Utilities.formatDate(new Date(), APP.timeZone, 'yyyy-MM-dd HH:mm:ss');
  const returnId = newId_('RET');
  const record = {
    'Return ID': returnId, Date: date, 'Invoice #': invoiceNumber, 'Sales Item Row': lineNumber,
    'Customer ID': String(invoice['Customer ID'] || ''), 'Customer Name': String(invoice['Customer Name'] || ''),
    'Customer Phone': String(invoice['Customer Phone'] || ''), SKU: String(line.SKU || ''),
    'Product Name': String(line['Product Name'] || product['Product Name'] || ''), 'Quantity Returned': quantity,
    Unit: unit, 'Measure Quantity Returned': measuredPricing ? measureQuantity : 0, 'Pricing Unit': pricingUnit,
    'Unit Price': Number(line['Unit Price'] || 0), 'Return Amount': returnAmount, Settlement: settlement,
    'Refund Method': refundMethod, 'Credit Issued': creditIssued,
    Reason: reason, 'Processed By': userEmail, Status: 'ACTIVE', 'Client Request ID': requestId,
  };
  const rowPlan = { title: 'Sales Returns', table: tables['Sales Returns'], rowNumber: nextFreeRow_(tables['Sales Returns']), record: record };
  const invoiceTotalColumn = tables['Sales Invoices'].headers.indexOf('Invoice Total');
  const skuColumn = tables.Inventory.headers.indexOf('SKU');
  const inventoryRow = tables.Inventory.rows.find(function (row) { return String(row.SKU || '').trim() === String(line.SKU || '').trim(); });
  if (invoiceTotalColumn < 0 || skuColumn < 0 || !inventoryRow) throw apiError_('The return could not update bill and stock totals.', 500);
  const invoiceRowNumber = invoice._rowNumber;
  const inventoryRowNumber = inventoryRow._rowNumber;
  const retAmountColumn = columnLetter_(tables['Sales Returns'].headers.indexOf('Return Amount') + 1);
  const retInvoiceColumn = columnLetter_(tables['Sales Returns'].headers.indexOf('Invoice #') + 1);
  const retStatusColumn = columnLetter_(tables['Sales Returns'].headers.indexOf('Status') + 1);
  const invoiceFormula = '=IF(A' + invoiceRowNumber + '="","",SUMIFS(\'Sales Items\'!$I$2:$I$1000,\'Sales Items\'!$A$2:$A$1000,A' + invoiceRowNumber + ',\'Sales Items\'!$L$2:$L$1000,"<>VOIDED")+IFERROR(L' + invoiceRowNumber + ',0)-SUMIFS(\'Sales Returns\'!$' + retAmountColumn + '$2:$' + retAmountColumn + '$1000,\'Sales Returns\'!$' + retInvoiceColumn + '$2:$' + retInvoiceColumn + '$1000,A' + invoiceRowNumber + ',\'Sales Returns\'!$' + retStatusColumn + '$2:$' + retStatusColumn + '$1000,"<>VOIDED"))';
  const retSkuColumn = columnLetter_(tables['Sales Returns'].headers.indexOf('SKU') + 1);
  const retQtyColumn = columnLetter_(tables['Sales Returns'].headers.indexOf('Quantity Returned') + 1);
  const soldFormula = '=IF(A' + inventoryRowNumber + '="","",SUMIFS(\'Sales Items\'!$F$2:$F$1000,\'Sales Items\'!$C$2:$C$1000,A' + inventoryRowNumber + ',\'Sales Items\'!$L$2:$L$1000,"<>VOIDED")-SUMIFS(\'Sales Returns\'!$' + retQtyColumn + '$2:$' + retQtyColumn + '$1000,\'Sales Returns\'!$' + retSkuColumn + '$2:$' + retSkuColumn + '$1000,A' + inventoryRowNumber + ',\'Sales Returns\'!$' + retStatusColumn + '$2:$' + retStatusColumn + '$1000,"<>VOIDED"))';
  const batchTable = tables['Inventory Batches'];
  const batches = batchState_(batchTable, String(line.SKU));
  ensureOpeningBatch_(batchTable, batches, product);
  const originalAllocations = parseBatchAllocations_(line);
  let restoredCost;
  if (originalAllocations.length) {
    const returnedAllocations = sliceBatchAllocations_(originalAllocations, returnedQuantity, quantity);
    restoreBatchAllocations_(batches, returnedAllocations);
    restoredCost = allocationCost_(returnedAllocations);
  } else {
    restoreLegacyBatch_(batchTable, batches, product, line, quantity, returnId);
    restoredCost = batchCost_(Number(line.COGS || 0) * quantity / soldQuantity);
  }
  record['Cost Returned'] = restoredCost;
  const batchPlans = [rowPlan], batchCells = [];
  tables['Sales Returns'].rows.filter(function(r) {
    return String(r['Invoice #']) === invoiceNumber && r['Cost Returned'] === '' && String(r.Status || '').toUpperCase() !== 'VOIDED';
  }).forEach(function(r) {
    const original = tables['Sales Items'].rows.find(function(item) { return item._rowNumber === Number(r['Sales Item Row']) && String(item['Invoice #']) === invoiceNumber; });
    if (!original || Number(original.Quantity) <= 0) return;
    batchCells.push({ table: tables['Sales Returns'], rowNumber: r._rowNumber, header: 'Cost Returned',
      value: batchCost_(Number(original.COGS || 0) * Number(r['Quantity Returned']) / Number(original.Quantity)) });
  });
  batchWritePlans_(batchTable, batches, batchPlans, batchCells);
  const costColumn = columnLetter_(tables['Sales Returns'].headers.indexOf('Cost Returned') + 1);
  const grossProfitFormula = formulasForRow_('Sales Invoices', invoiceRowNumber, tables['Sales Invoices'].headers)['Gross Profit'].slice(0, -1) +
    "-SUMIFS('Sales Returns'!$" + retAmountColumn + "$2:$" + retAmountColumn + "$1000,'Sales Returns'!$" + retInvoiceColumn + "$2:$" + retInvoiceColumn + "$1000,A" + invoiceRowNumber + ",'Sales Returns'!$" + retStatusColumn + "$2:$" + retStatusColumn + "$1000,\"<>VOIDED\")" +
    "+SUMIFS('Sales Returns'!$" + costColumn + "$2:$" + costColumn + "$1000,'Sales Returns'!$" + retInvoiceColumn + "$2:$" + retInvoiceColumn + "$1000,A" + invoiceRowNumber + ",'Sales Returns'!$" + retStatusColumn + "$2:$" + retStatusColumn + "$1000,\"<>VOIDED\"))";
  batchCells.push(
    { table: tables['Sales Invoices'], rowNumber: invoiceRowNumber, header: 'Gross Profit', formula: grossProfitFormula },
    { table: tables['Sales Invoices'], rowNumber: invoiceRowNumber, header: 'Invoice Total', formula: invoiceFormula },
    { table: tables.Inventory, rowNumber: inventoryRowNumber, header: 'Sold Qty', formula: soldFormula }
  );
  writeRecords_(config, batchPlans, ['Sales Returns', 'Inventory Batches', 'Sales Invoices', 'Inventory'], batchCells);
  SpreadsheetApp.flush();
  return { returnId: returnId, amount: returnAmount, creditIssued: creditIssued, invoiceNumber: invoiceNumber, sku: String(line.SKU || '') };
}

function setTableCell_(table, rowNumber, header, value) {
  const column = table.headers.indexOf(header);
  if (column < 0) throw apiError_('Shop is missing the ' + header + ' column.', 500);
  Sheets.Spreadsheets.batchUpdate({ requests: [{ updateCells: {
    range: { sheetId: table.sheetId, startRowIndex: rowNumber - 1, endRowIndex: rowNumber, startColumnIndex: column, endColumnIndex: column + 1 },
    rows: [{ values: [{ userEnteredValue: cellValue_(value) }] }], fields: 'userEnteredValue',
  } }] }, table.spreadsheetId || configSpreadsheetIdFromTable_(table));
}

function configSpreadsheetIdFromTable_(table) {
  return table.spreadsheetId;
}

function headerIndexes_(headers) {
  const indexes = {};
  (headers || []).forEach(function (header, index) { indexes[String(header)] = index; });
  return indexes;
}

function isVoidedPayment_(row) {
  return String(row.Status || '').trim().toUpperCase() === 'VOIDED';
}

function fractionalQuantityEnabled_(value) {
  return value === true || ['true', 'yes', 'y', '1'].indexOf(String(value || '').trim().toLowerCase()) >= 0;
}

function normalizedProductUnit_(value, fractionalQuantity) {
  const unit = String(value || '').trim().toUpperCase();
  if (['KG', 'KGS', 'KILOGRAM', 'KILOGRAMS'].indexOf(unit) >= 0) return 'KG';
  if (['M', 'METRE', 'METRES', 'METER', 'METERS'].indexOf(unit) >= 0) return 'METRE';
  if (['PIECE', 'PIECES', 'PCS', 'PC', 'UNIT'].indexOf(unit) >= 0) return 'PIECE';
  return fractionalQuantityEnabled_(fractionalQuantity) ? 'METRE' : 'PIECE';
}

function normalizedGender_(value) {
  const gender = String(value || '').trim().toLowerCase();
  if (gender === 'men' || gender === 'male') return 'Men';
  if (gender === 'women' || gender === 'female') return 'Women';
  if (gender === 'unisex') return 'Unisex';
  return '';
}

function productUnit_(row) {
  return normalizedProductUnit_(row && row.Unit, row && row['Fractional Quantity']);
}

function listProducts_(config, query) {
  ensureProductImageColumn_(config);
  ensureColumn_(config, 'Inventory', 'Availability');
  ensureColumn_(config, 'Inventory', 'Fractional Quantity');
  ensureColumn_(config, 'Inventory', 'Unit');
  ensureColumn_(config, 'Inventory', 'Pricing Unit');
  ensureColumn_(config, 'Inventory', 'Size / Variant');
  ensureColumn_(config, 'Inventory', 'Gender');
  ensureColumn_(config, 'Inventory', 'Date Added');
  const normalizedQuery = query.trim().toLowerCase();
  if (!normalizedQuery) voidOrphanedSalesItems_(config);
  const table = getTable_(config, 'Inventory');
  const products = table.rows.filter(function (row) {
    return !normalizedQuery || String(row.SKU).toLowerCase().includes(normalizedQuery) || String(row['Product Name']).toLowerCase().includes(normalizedQuery) || String(row['Size / Variant'] || '').toLowerCase().includes(normalizedQuery) || String(row.Gender || '').toLowerCase().includes(normalizedQuery);
  }).slice(0, 1000).map(function (row) {
    return {
      sku: String(row.SKU),
      name: String(row['Product Name'] || ''),
      sizeVariant: String(row['Size / Variant'] || ''),
      gender: normalizedGender_(row.Gender),
      dateAdded: productDateAdded_(row['Date Added']),
      category: String(row.Category || ''),
      price: Number(row['Selling Price'] || 0),
      costPrice: Number(row['Unit Cost'] || 0),
      lastPurchaseRate: row['Last Purchase Rate'] === '' || row['Last Purchase Rate'] === undefined ? null : Number(row['Last Purchase Rate']),
      baseSellingPrice: row['Last Base Selling Price'] !== '' && row['Last Base Selling Price'] !== undefined &&
        row['Last Adjusted Selling Price'] !== '' && Number(row['Last Adjusted Selling Price']) === Number(row['Selling Price']) ? Number(row['Last Base Selling Price']) : null,
      stock: Number(row['Current Stock'] || 0),
      fractionalQuantity: fractionalQuantityEnabled_(row['Fractional Quantity']),
      unit: productUnit_(row),
      pricingUnit: normalizedPricingUnit_(row['Pricing Unit']),
      status: String(row['Stock Status'] || ''),
      imageId: String(row['Image ID'] || ''),
      available: String(row.Availability || 'Available').trim().toLowerCase() !== 'unavailable' && String(row.Availability || 'Available').trim().toLowerCase() !== 'false',
    };
  });
  return { products: products };
}

function voidOrphanedSalesItems_(config) {
  const tables = getTables_(config, ['Sales Invoices', 'Sales Items']);
  const activeInvoices = new Set(tables['Sales Invoices'].rows
    .filter(function (row) { return String(row.Status || '').toUpperCase() !== 'VOIDED'; })
    .map(function (row) { return String(row['Invoice #'] || '').trim(); }));
  const items = tables['Sales Items'];
  const statusColumn = items.headers.indexOf('Status');
  const requests = items.rows.filter(function (row) {
    return String(row.Status || '').toUpperCase() !== 'VOIDED' &&
      !activeInvoices.has(String(row['Invoice #'] || '').trim()) && !String(row['Batch Allocations'] || '').trim();
  }).map(function (row) {
    return { updateCells: {
      range: { sheetId: items.sheetId, startRowIndex: row._rowNumber - 1, endRowIndex: row._rowNumber, startColumnIndex: statusColumn, endColumnIndex: statusColumn + 1 },
      rows: [{ values: [{ userEnteredValue: { stringValue: 'VOIDED' } }] }],
      fields: 'userEnteredValue',
    } };
  });
  if (requests.length) {
    Sheets.Spreadsheets.batchUpdate({ requests: requests }, config.spreadsheetId);
    SpreadsheetApp.flush();
  }
}

function createCustomer_(config, payload) {
  const name = String(payload.name || '').trim();
  const phone = String(payload.phone || '').trim();
  const email = String(payload.email || '').trim();
  const address = String(payload.address || '').trim();
  const customerType = String(payload.customerType || '').trim().toLowerCase() === 'shop owner' ? 'Shop Owner' : 'Retail';
  if (!name) throw apiError_('Enter the customer name.', 400);
  if (normalizedPhone_(phone).length < 8) throw apiError_('Enter a valid customer phone number.', 400);
  const table = getTable_(config, 'Customers');
  if (table.rows.some(function (row) { return normalizedPhone_(row.Phone) === normalizedPhone_(phone); })) {
    throw apiError_('A customer with this phone number already exists.', 409);
  }
  const customer = { 'Customer ID': newId_('CUS'), 'Customer Name': name, Phone: phone, Email: email, 'City / Address': address, 'Customer Type': customerType };
  writeRecords_(config, [{ title: 'Customers', table: table, rowNumber: nextFreeRow_(table), record: customer }], ['Customers']);
  return mapCustomer_(customer);
}

function listOrderRequests_(config, phone) {
  const rawPhone = String(phone || '').trim();
  const digits = normalizedPhone_(phone);
  if (rawPhone && digits.length < 8) throw apiError_('Enter a valid customer phone number.', 400);
  const sheet = SpreadsheetApp.openById(config.spreadsheetId).getSheetByName('Order Requests');
  if (!sheet || sheet.getLastRow() < 2) return [];
  const values = sheet.getDataRange().getDisplayValues();
  const headers = values[0];
  const column = {};
  headers.forEach(function (header, index) { column[header] = index; });
  const grouped = {};
  values.slice(1).forEach(function (row, index) {
    if (digits && normalizedPhone_(row[column['Customer Phone']]) !== digits) return;
    const number = row[column['Request #']] || '';
    if (!number) return;
    if (!grouped[number]) grouped[number] = {
      number: number, date: row[column.Date] || '', customerName: row[column['Customer Name']] || '',
      customerPhone: row[column['Customer Phone']] || '', items: [], quantity: 0,
      status: row[column.Status] || '', notes: row[column.Notes] || '', lastRow: index + 2,
    };
    const group = grouped[number];
    const productName = row[column['Product Name']] || '';
    const quantity = Number(row[column.Quantity] || 0);
    group.items.push({ name: productName, sku: row[column.SKU] || '', quantity: quantity });
    group.quantity += quantity;
  });
  return Object.keys(grouped).map(function (number) {
    const group = grouped[number];
    return {
      number: group.number, date: group.date,
      customerName: group.customerName, customerPhone: group.customerPhone,
      productName: group.items.map(function (item) { return item.name + ' ×' + item.quantity; }).join(', '),
      items: group.items, quantity: group.quantity, status: group.status, notes: group.notes, lastRow: group.lastRow,
    };
  }).sort(function (a, b) { return b.lastRow - a.lastRow; }).slice(0, 100)
    .map(function (group) {
      return { number: group.number, date: group.date, customerName: group.customerName, customerPhone: group.customerPhone, productName: group.productName, items: group.items, quantity: group.quantity, status: group.status, notes: group.notes };
    });
}

function ensureProductImageColumn_(config) {
  const sheet = SpreadsheetApp.openById(config.spreadsheetId).getSheetByName('Inventory');
  if (!sheet) throw apiError_('The Inventory tab was not found.', 500);
  const width = Math.max(1, sheet.getLastColumn());
  const headers = sheet.getRange(1, 1, 1, width).getDisplayValues()[0];
  if (headers.indexOf('Image ID') < 0) sheet.getRange(1, width + 1).setValue('Image ID');
}

function saveProductImage_(imageBase64, sku) {
  if (!imageBase64) return '';
  if (imageBase64.length > 160000) throw apiError_('Product picture is too large. Choose a smaller picture.', 413);
  const properties = PropertiesService.getScriptProperties();
  let folderId = String(properties.getProperty('PRODUCT_IMAGE_FOLDER_ID') || '').trim();
  if (!folderId) {
    const folder = Drive.Files.create({ name: 'Sales App Product Photos', mimeType: 'application/vnd.google-apps.folder' }, null, { fields: 'id' });
    folderId = folder.id;
    properties.setProperty('PRODUCT_IMAGE_FOLDER_ID', folderId);
  }
  const blob = Utilities.newBlob(Utilities.base64Decode(imageBase64), 'image/jpeg', sku + '.jpg');
  const file = Drive.Files.create({ name: sku + '.jpg', mimeType: 'image/jpeg', parents: [folderId] }, blob, { fields: 'id' });
  return file.id;
}

function productImage_(payload) {
  const imageId = String(payload.imageId || '').trim();
  if (!imageId) return { data: '' };
  const response = UrlFetchApp.fetch('https://www.googleapis.com/drive/v3/files/' + encodeURIComponent(imageId) + '?alt=media', {
    headers: { Authorization: 'Bearer ' + ScriptApp.getOAuthToken() },
    muteHttpExceptions: true,
  });
  if (response.getResponseCode() !== 200) throw apiError_('Could not load the product picture.', 404);
  const blob = response.getBlob();
  return { data: Utilities.base64Encode(blob.getBytes()), mimeType: blob.getContentType() };
}

function updateProductImage_(config, payload) {
  const sku = String(payload.sku || '').trim();
  const imageBase64 = String(payload.imageBase64 || '');
  if (!sku) throw apiError_('Choose a product before adding its picture.', 400);
  if (!imageBase64) throw apiError_('Choose a picture before saving.', 400);
  ensureProductImageColumn_(config);
  const table = getTable_(config, 'Inventory');
  const row = table.rows.find(function (item) { return String(item.SKU || '').trim() === sku; });
  if (!row) throw apiError_('This product was not found in Shop. Sync products and try again.', 404);
  const imageId = saveProductImage_(imageBase64, sku);
  setTableCell_(table, row._rowNumber, 'Image ID', imageId);
  return { sku: sku, imageId: imageId };
}

function findCustomer_(config, phone) {
  const digits = normalizedPhone_(phone);
  if (digits.length < 8) throw apiError_('Enter a valid phone number first.', 400);
  const table = getTable_(config, 'Customers');
  const row = table.rows.find(function (candidate) { return normalizedPhone_(candidate.Phone) === digits; });
  return row ? mapCustomer_(row) : null;
}

function searchCustomers_(config, phonePrefix) {
  const digits = normalizedPhone_(phonePrefix);
  if (digits.length < 3) return [];
  return getTable_(config, 'Customers').rows
    .filter(function (row) { return normalizedPhone_(row.Phone).indexOf(digits) === 0; })
    .slice(0, 8)
    .map(mapCustomer_);
}

function listCustomers_(config) {
  return getTable_(config, 'Customers').rows.map(mapCustomer_);
}

function createOrderRequest_(config, payload, userEmail) {
  const items = Array.isArray(payload.items) ? payload.items : [{
    productName: payload.productName,
    sku: payload.sku,
    quantity: payload.quantity,
  }];
  const customerPhone = String(payload.customerPhone || '').trim();
  const customerName = String(payload.customerName || '').trim();
  const phoneDigits = normalizedPhone_(customerPhone);
  if (phoneDigits.length < 8) throw apiError_('Enter a valid customer phone number.', 400);
  if (!Array.isArray(items) || items.length < 1) throw apiError_('Add at least one cloth before sending the order.', 400);
  const inventory = getTable_(config, 'Inventory');
  const resolvedItems = items.map(function (item) {
    const productName = String(item && item.productName || '').trim();
    const sku = String(item && item.sku || '').trim();
    const quantity = Number(item && item.quantity);
    if (!productName || !sku) throw apiError_('An order item is missing its cloth name or code. Remove it and add it again.', 400);
    const product = inventory.rows.find(function (row) { return String(row.SKU || '') === sku; });
    if (!product || String(product.Availability || 'Available').toLowerCase() === 'unavailable' || String(product.Availability || '').toLowerCase() === 'false') throw apiError_('That cloth is unavailable. Sync the catalog and choose another cloth.', 409);
    const fractionalAllowed = fractionalQuantityEnabled_(product['Fractional Quantity']);
    if (!Number.isFinite(quantity) || quantity < 0.001 || (!fractionalAllowed && !Number.isInteger(quantity)) || (fractionalAllowed && Math.abs(quantity * 1000 - Math.round(quantity * 1000)) > 0.000001)) {
      throw apiError_((fractionalAllowed ? 'Enter a positive quantity with up to three decimal places for ' : 'Enter a whole-number quantity greater than zero for ') + productName + '.', 400);
    }
    return { productName: productName, sku: sku, quantity: quantity };
  });
  if (!customerName) {
    const customers = getTable_(config, 'Customers');
    const existing = customers.rows.find(function (row) { return normalizedPhone_(row.Phone) === phoneDigits; });
    if (!existing) throw apiError_('Enter the customer name before sending this order.', 400);
  }

  const headers = ['Request #', 'Date', 'Customer Name', 'Customer Phone', 'SKU', 'Product Name', 'Quantity', 'Notes', 'Status', 'Requested By'];
  const spreadsheet = SpreadsheetApp.openById(config.spreadsheetId);
  const sheet = spreadsheet.getSheetByName('Order Requests') || spreadsheet.insertSheet('Order Requests');
  if (sheet.getLastRow() === 0) {
    sheet.getRange(1, 1, 1, headers.length).setValues([headers]).setFontWeight('bold');
    sheet.setFrozenRows(1);
  }
  const requiredLastRow = sheet.getLastRow() + resolvedItems.length;
  if (requiredLastRow > sheet.getMaxRows()) {
    sheet.insertRowsAfter(sheet.getMaxRows(), requiredLastRow - sheet.getMaxRows());
  }

  const customers = getTable_(config, 'Customers');
  let customer = customers.rows.find(function (row) { return normalizedPhone_(row.Phone) === phoneDigits; });
  if (!customer) {
    const created = createCustomer_(config, {
      name: customerName,
      phone: customerPhone,
      email: String(payload.customerEmail || '').trim(),
      address: String(payload.customerAddress || '').trim(),
    });
    customer = { 'Customer Name': created.name };
  }
  const requestNumber = newId_('REQ');
  const date = Utilities.formatDate(new Date(), APP.timeZone, 'yyyy-MM-dd HH:mm:ss');
  const rows = resolvedItems.map(function (item) { return [
    requestNumber, date, String(customer['Customer Name'] || customerName), customerPhone,
    item.sku, item.productName, item.quantity, String(payload.notes || '').trim(), 'Pending', userEmail,
  ]; });
  sheet.getRange(sheet.getLastRow() + 1, 1, rows.length, headers.length).setValues(rows);
  return { requestNumber: requestNumber, status: 'Pending' };
}

function listBills_(config, phone, requestedNumber) {
  const digits = normalizedPhone_(phone);
  if (phone.trim() && digits.length < 8) throw apiError_('Enter a valid phone number to search bills.', 400);
  const invoices = getTable_(config, 'Sales Invoices');
  const customers = getTable_(config, 'Customers');
  ensureColumn_(config, 'Sales Items', 'Unit');
  ensureColumn_(config, 'Sales Items', 'Pricing Unit');
  ensureColumn_(config, 'Sales Items', 'Measure Quantity');
  ensureColumn_(config, 'Inventory', 'Unit');
  ensureColumn_(config, 'Inventory', 'Pricing Unit');
  const salesItems = getTable_(config, 'Sales Items');
  const payments = readPaymentsTable_(config);
  const inventory = getTable_(config, 'Inventory');
  const returns = getTable_(config, 'Sales Returns');
  const returnsByLine = {};
  const returnAmountByInvoice = {};
  const cashRefundByInvoice = {};
  const creditIssuedByInvoice = {};
  returns.rows.forEach(function (r) {
    if (String(r.Status || '').toUpperCase() === 'VOIDED') return;
    const invoiceNumber = String(r['Invoice #'] || '').trim();
    const lineNumber = String(r['Sales Item Row'] || '').trim();
    const quantity = Number(r['Quantity Returned'] || 0);
    const measure = Number(r['Measure Quantity Returned'] || 0);
    const amount = Number(r['Return Amount'] || 0);
    if (lineNumber) {
      if (!returnsByLine[lineNumber]) returnsByLine[lineNumber] = { quantity: 0, measure: 0, amount: 0 };
      returnsByLine[lineNumber].quantity += quantity;
      returnsByLine[lineNumber].measure += measure;
      returnsByLine[lineNumber].amount += amount;
    }
    returnAmountByInvoice[invoiceNumber] = (returnAmountByInvoice[invoiceNumber] || 0) + amount;
    if (String(r.Settlement || '').toUpperCase() === 'REFUND' && ['CASH', 'UPI', 'CARD'].includes(String(r['Refund Method'] || '').trim().toUpperCase())) cashRefundByInvoice[invoiceNumber] = (cashRefundByInvoice[invoiceNumber] || 0) + amount;
    creditIssuedByInvoice[invoiceNumber] = (creditIssuedByInvoice[invoiceNumber] || 0) + Number(r['Credit Issued'] || 0);
  });
  const inventoryBySku = {};
  inventory.rows.forEach(function (row) { inventoryBySku[String(row.SKU || '')] = row; });
  const paidByInvoice = paymentsByInvoice_(payments);
  const customerById = {};
  customers.rows.forEach(function (row) { customerById[String(row['Customer ID'])] = row; });
  const itemsByInvoice = {};
  const invoiceLinesByInvoice = {};
  salesItems.rows.forEach(function (row) {
    const invoiceNumber = String(row['Invoice #'] || '').trim();
    const sku = String(row.SKU || '').trim();
    const quantity = Number(row.Quantity);
    if (invoiceNumber && sku && Number.isFinite(quantity) && quantity > 0) {
      itemsByInvoice[invoiceNumber] = (itemsByInvoice[invoiceNumber] || 0) + 1;
      if (!invoiceLinesByInvoice[invoiceNumber]) invoiceLinesByInvoice[invoiceNumber] = [];
      invoiceLinesByInvoice[invoiceNumber].push({
        lineId: row._rowNumber,
        sku: sku,
        name: String(row['Product Name'] || ''),
        category: String(row.Category || ''),
        quantity: quantity,
        fractionalQuantity: fractionalQuantityEnabled_((inventoryBySku[sku] || {})['Fractional Quantity']),
        unit: normalizedProductUnit_(row.Unit, (inventoryBySku[sku] || {})['Fractional Quantity']),
        measureQuantity: Number(row['Measure Quantity'] || 0),
        pricingUnit: normalizedPricingUnit_(row['Pricing Unit']),
        unitPrice: Number(row['Unit Price'] || 0),
        discount: Number(row.Discount || 0),
        lineTotal: Number(row['Line Total'] || 0),
        returnedQuantity: (returnsByLine[String(row._rowNumber)] || {}).quantity || 0,
        returnedMeasureQuantity: (returnsByLine[String(row._rowNumber)] || {}).measure || 0,
        returnedAmount: (returnsByLine[String(row._rowNumber)] || {}).amount || 0,
        voided: String(row.Status || '').toUpperCase() === 'VOIDED',
      });
    }
  });
  return invoices.rows
    .filter(function (row) {
      const invoiceNumber = String(row['Invoice #'] || '').trim();
      const customerPhone = normalizedPhone_(row['Customer Phone']);
      const total = Number(row['Invoice Total']);
      const paymentMode = String(row['Payment Mode'] || '').trim();
      if (requestedNumber) return invoiceNumber === requestedNumber;
      return invoiceNumber && customerPhone.length >= 8 && Number.isFinite(total) && total >= 0 &&
        (itemsByInvoice[invoiceNumber] || 0) > 0 && ['Cash', 'UPI', 'Card', 'Credit', 'Split', 'Wallet', 'Gift'].includes(paymentMode) &&
        (!requestedNumber || invoiceNumber === requestedNumber) &&
        (!digits || customerPhone === digits);
    })
    .sort(function (a, b) { return b._rowNumber - a._rowNumber; })
    .slice(0, 100)
    .map(function (row) {
      const customer = customerById[String(row['Customer ID'])] || {};
      const invoiceNumber = String(row['Invoice #'] || '');
      const total = Math.max(0, Number(row['Invoice Total'] || 0));
      const voided = String(row.Status || '').toUpperCase() === 'VOIDED';
      const paid = voided ? 0 : Math.max(0, paidAmountForInvoice_(payments, paidByInvoice, invoiceNumber, row, Number(row['Invoice Total'] || 0)) - (cashRefundByInvoice[invoiceNumber] || 0));
      const dateValue = row.Date;
      const date = typeof dateValue === 'number'
        ? Utilities.formatDate(new Date(Date.UTC(1899, 11, 30) + dateValue * 86400000), APP.timeZone, 'yyyy-MM-dd')
        : String(dateValue || '');
      return {
        invoiceNumber: String(row['Invoice #'] || ''),
        date: date,
        customerName: String(row['Customer Name'] || customer['Customer Name'] || ''),
        phone: String(row['Customer Phone'] || customer.Phone || ''),
        total: total,
        subtotal: (invoiceLinesByInvoice[invoiceNumber] || []).filter(function (line) { return !line.voided; }).reduce(function (sum, line) { return sum + line.lineTotal + line.discount; }, 0),
        discount: (invoiceLinesByInvoice[invoiceNumber] || []).filter(function (line) { return !line.voided; }).reduce(function (sum, line) { return sum + line.discount; }, 0),
        miscellaneousExtra: Number(row['Miscellaneous Extra'] || 0),
        returnedAmount: returnAmountByInvoice[invoiceNumber] || 0,
        storeCreditIssued: creditIssuedByInvoice[invoiceNumber] || 0,
        paymentMode: String(row['Payment Mode'] || ''),
        paymentBreakdown: (payments ? payments.rows : []).filter(function (payment) { return String(payment['Invoice #'] || '').trim() === invoiceNumber && !isVoidedPayment_(payment); }).reduce(function (map, payment) {
          const method = String(payment['Payment Method'] || '').trim();
          if (method) map[method] = (map[method] || 0) + Number(payment.Amount || 0);
          return map;
        }, {}),
        pdfUrl: String(row['Invoice File'] || ''),
        paid: Math.min(total, paid),
        due: voided ? 0 : Math.max(0, total - paid),
        voided: voided,
        items: invoiceLinesByInvoice[invoiceNumber] || [],
      };
    });
}

function invoicePdf_(config, payload) {
  const invoiceNumber = String(payload.invoiceNumber || '').trim();
  if (!invoiceNumber) throw apiError_('Choose a bill before sharing its PDF.', 400);
  const invoiceRow = getTable_(config, 'Sales Invoices').rows.find(function (row) {
    return String(row['Invoice #'] || '').trim() === invoiceNumber;
  });
  if (!invoiceRow) throw apiError_('This bill was not found in Shop. Sync bills and try again.', 404);
  if (String(invoiceRow.Status || '').toUpperCase() === 'VOIDED') throw apiError_('This bill has been cancelled by the administrator.', 409);
  let fileUrl = String(invoiceRow['Invoice File'] || '').trim();
  let match = fileUrl.match(/\/file\/d\/([A-Za-z0-9_-]+)/) || fileUrl.match(/[?&]id=([A-Za-z0-9_-]+)/);
  if (!match) {
    const generated = generateInvoicePdf_(config, { invoiceNumber: invoiceNumber });
    fileUrl = generated.pdfUrl;
    match = fileUrl.match(/\/file\/d\/([A-Za-z0-9_-]+)/) || fileUrl.match(/[?&]id=([A-Za-z0-9_-]+)/);
  }
  if (!match) throw apiError_('The bill PDF is still being prepared. Try again shortly.', 503);
  const fileId = match[1];
  const metadata = Drive.Files.get(fileId, { fields: 'id,mimeType,parents,name' });
  if (metadata.mimeType !== 'application/pdf' || !Array.isArray(metadata.parents) || metadata.parents.indexOf(config.invoiceFolderId) < 0) {
    throw apiError_('The bill PDF is not available in the private invoice folder.', 404);
  }
  const total = Number(invoiceRow['Invoice Total'] || 0);
  const payments = readPaymentsTable_(config);
  const paidByInvoice = paymentsByInvoice_(payments);
  const recordedPaid = paidAmountForInvoice_(payments, paidByInvoice, invoiceNumber, invoiceRow, total);
  const paid = Math.min(total, recordedPaid);
  const dateValue = invoiceRow.Date;
  const date = typeof dateValue === 'number'
    ? Utilities.formatDate(new Date(Date.UTC(1899, 11, 30) + dateValue * 86400000), APP.timeZone, 'yyyy-MM-dd')
    : String(dateValue || '');
  ensureColumn_(config, 'Sales Items', 'Unit');
  ensureColumn_(config, 'Sales Items', 'Pricing Unit');
  ensureColumn_(config, 'Sales Items', 'Measure Quantity');
  ensureColumn_(config, 'Inventory', 'Unit');
  ensureColumn_(config, 'Inventory', 'Pricing Unit');
  const itemRows = getTable_(config, 'Sales Items').rows.filter(function (row) {
    return String(row['Invoice #'] || '').trim() === invoiceNumber;
  });
  const lines = itemRows.map(function (row) {
    const quantity = Number(row.Quantity || 0);
    const unitPrice = Number(row['Unit Price'] || 0);
    const discount = Number(row.Discount || 0);
    const product = getTable_(config, 'Inventory').rows.find(function (candidate) { return String(candidate.SKU || '') === String(row.SKU || ''); }) || {};
    return {
      sku: String(row.SKU || ''), name: String(row['Product Name'] || ''), category: String(row.Category || ''),
      quantity: quantity, fractionalQuantity: fractionalQuantityEnabled_(product['Fractional Quantity']), unit: normalizedProductUnit_(row.Unit, product['Fractional Quantity']), unitPrice: unitPrice, unitCost: 0, discount: discount,
      measureQuantity: Number(row['Measure Quantity'] || 0), pricingUnit: normalizedPricingUnit_(row['Pricing Unit']),
      lineTotal: Number(row['Line Total'] || Math.max(0, invoicePriceQuantity_(quantity, Number(row['Measure Quantity'] || 0), normalizedProductUnit_(row.Unit, product['Fractional Quantity']), normalizedPricingUnit_(row['Pricing Unit']) || productUnit_(product)) * unitPrice - discount)),
    };
  });
  if (!lines.length || lines.some(function (line) { return !line.name || line.quantity < 0.001 || (String(invoiceRow['Payment Mode']) !== 'Gift' && line.unitPrice <= 0); })) {
    throw apiError_('Bill items are incomplete, so its PDF cannot be refreshed. Ask the manager to check this bill.', 409);
  }
  const invoice = {
    number: invoiceNumber, date: date,
    subtotal: lines.reduce(function (sum, line) { return sum + Math.round(invoicePriceQuantity_(line.quantity, line.measureQuantity, line.unit, line.pricingUnit) * line.unitPrice); }, 0),
    discount: lines.reduce(function (sum, line) { return sum + line.discount; }, 0),
    miscellaneousExtra: Number(invoiceRow['Miscellaneous Extra'] || 0),
    total: total,
    paymentMode: String(invoiceRow['Payment Mode'] || ''), paid: paid, due: Math.max(0, total - paid), giftCategory: String(invoiceRow['Gift Category'] || ''), giftReason: String(invoiceRow['Gift Reason'] || ''),
  };
  const customer = { name: String(invoiceRow['Customer Name'] || ''), phone: String(invoiceRow['Customer Phone'] || '') };
  const pdf = buildInvoicePdf_(invoice, customer, lines);
  Drive.Files.update({ name: invoiceNumber + '.pdf' }, fileId, pdf, { fields: 'id,mimeType,parents,name' });
  const bytes = pdf.getBytes();
  if (bytes.length > 4 * 1024 * 1024) throw apiError_('This bill PDF is too large to share from the phone.', 413);
  return {
    fileName: invoiceNumber + '.pdf',
    mimeType: 'application/pdf',
    data: Utilities.base64Encode(bytes),
  };
}

function generateInvoicePdf_(config, payload) {
  const invoiceNumber = String(payload.invoiceNumber || '').trim();
  if (!invoiceNumber) throw apiError_('Choose a bill before generating its PDF.', 400);
  const invoices = getTable_(config, 'Sales Invoices');
  const invoiceRow = invoices.rows.find(function (row) { return String(row['Invoice #'] || '').trim() === invoiceNumber; });
  if (!invoiceRow) throw apiError_('This bill was not found in Shop. Sync bills and try again.', 404);
  if (String(invoiceRow.Status || '').toUpperCase() === 'VOIDED') throw apiError_('This bill has been cancelled by the administrator.', 409);
  const existingUrl = String(invoiceRow['Invoice File'] || '').trim();
  if (/\/file\/d\/[A-Za-z0-9_-]+/.test(existingUrl) || /[?&]id=[A-Za-z0-9_-]+/.test(existingUrl)) {
    return { pdfUrl: existingUrl, ready: true };
  }

  const total = Number(invoiceRow['Invoice Total'] || 0);
  const payments = readPaymentsTable_(config);
  const paidByInvoice = paymentsByInvoice_(payments);
  const paid = Math.min(total, paidAmountForInvoice_(payments, paidByInvoice, invoiceNumber, invoiceRow, total));
  const dateValue = invoiceRow.Date;
  const date = typeof dateValue === 'number'
    ? Utilities.formatDate(new Date(Date.UTC(1899, 11, 30) + dateValue * 86400000), APP.timeZone, 'yyyy-MM-dd')
    : String(dateValue || '');
  ensureColumn_(config, 'Sales Items', 'Unit');
  ensureColumn_(config, 'Sales Items', 'Pricing Unit');
  ensureColumn_(config, 'Sales Items', 'Measure Quantity');
  ensureColumn_(config, 'Inventory', 'Unit');
  ensureColumn_(config, 'Inventory', 'Pricing Unit');
  const inventoryRows = getTable_(config, 'Inventory').rows;
  const itemRows = getTable_(config, 'Sales Items').rows.filter(function (row) {
    return String(row['Invoice #'] || '').trim() === invoiceNumber;
  });
  const lines = itemRows.map(function (row) {
    const quantity = Number(row.Quantity || 0);
    const unitPrice = Number(row['Unit Price'] || 0);
    const discount = Number(row.Discount || 0);
    const product = inventoryRows.find(function (candidate) { return String(candidate.SKU || '') === String(row.SKU || ''); }) || {};
    return {
      sku: String(row.SKU || ''), name: String(row['Product Name'] || product['Product Name'] || ''),
      category: String(row.Category || product.Category || ''), quantity: quantity,
      fractionalQuantity: fractionalQuantityEnabled_(product['Fractional Quantity']),
      unit: normalizedProductUnit_(row.Unit, product['Fractional Quantity']), unitPrice: unitPrice,
      unitCost: 0, discount: discount, measureQuantity: Number(row['Measure Quantity'] || 0),
      pricingUnit: normalizedPricingUnit_(row['Pricing Unit'] || product['Pricing Unit']),
      lineTotal: Number(row['Line Total'] || Math.max(0, invoicePriceQuantity_(quantity, Number(row['Measure Quantity'] || 0), normalizedProductUnit_(row.Unit, product['Fractional Quantity']), normalizedPricingUnit_(row['Pricing Unit'] || product['Pricing Unit']) || productUnit_(product)) * unitPrice - discount)),
    };
  });
  const gift = String(invoiceRow['Payment Mode']) === 'Gift';
  if ((!gift && total <= 0) || !lines.length || lines.some(function (line) { return !line.name || line.quantity < 0.001 || (!gift && (line.unitPrice <= 0 || line.lineTotal <= 0)); })) {
    throw apiError_('The bill is saved, but its PDF details are incomplete. Ask the manager to check the bill.', 409);
  }
  const invoice = {
    number: invoiceNumber, date: date,
    subtotal: lines.reduce(function (sum, line) { return sum + Math.round(invoicePriceQuantity_(line.quantity, line.measureQuantity, line.unit, line.pricingUnit) * line.unitPrice); }, 0),
    discount: lines.reduce(function (sum, line) { return sum + line.discount; }, 0),
    miscellaneousExtra: Number(invoiceRow['Miscellaneous Extra'] || 0),
    total: total, paymentMode: String(invoiceRow['Payment Mode'] || ''), paid: paid, due: Math.max(0, total - paid), giftCategory: String(invoiceRow['Gift Category'] || ''), giftReason: String(invoiceRow['Gift Reason'] || ''),
  };
  const customer = { name: String(invoiceRow['Customer Name'] || ''), phone: String(invoiceRow['Customer Phone'] || '') };
  const pdf = buildInvoicePdf_(invoice, customer, lines);
  let fileId = '';
  try {
    const file = Drive.Files.create({
      name: invoiceNumber + '.pdf', mimeType: 'application/pdf', parents: [config.invoiceFolderId],
    }, pdf, { fields: 'id,webViewLink' });
    fileId = file.id;
    shareInvoice_(file.id, config.authorizedEmails);
    const invoiceFileColumn = invoices.headers.indexOf('Invoice File');
    if (invoiceFileColumn < 0) throw apiError_('The Sales Invoices tab is missing its Invoice File column.', 500);
    const pdfUrl = file.webViewLink || 'https://drive.google.com/file/d/' + file.id + '/view';
    Sheets.Spreadsheets.batchUpdate({ requests: [{
      updateCells: {
        range: { sheetId: invoices.sheetId, startRowIndex: invoiceRow._rowNumber - 1, endRowIndex: invoiceRow._rowNumber, startColumnIndex: invoiceFileColumn, endColumnIndex: invoiceFileColumn + 1 },
        rows: [{ values: [{ userEnteredValue: { stringValue: pdfUrl } }] }], fields: 'userEnteredValue',
      },
    }] }, config.spreadsheetId);
    return { pdfUrl: pdfUrl, ready: true };
  } catch (error) {
    if (fileId) { try { Drive.Files.delete(fileId); } catch (cleanupError) { console.error(cleanupError); } }
    throw error;
  }
}

function customerFinance_(config, phone) {
  const digits = normalizedPhone_(phone);
  if (digits.length < 8) throw apiError_('Enter a valid customer phone number.', 400);
  const invoices = getTable_(config, 'Sales Invoices').rows.filter(function (row) {
    const total = Number(row['Invoice Total']);
    return normalizedPhone_(row['Customer Phone']) === digits && String(row.Status || '').toUpperCase() !== 'VOIDED' && String(row['Invoice #'] || '').trim() && Number.isFinite(total) && total >= 0;
  });
  const payments = readPaymentsTable_(config);
  const returns = getTable_(config, 'Sales Returns');
  const paidByInvoice = paymentsByInvoice_(payments);
  const advanceBalance = customerWalletBalance_(payments, returns, digits);
  let totalPurchases = 0;
  let totalPaid = 0;
  invoices.forEach(function (row) {
    const number = String(row['Invoice #']);
    const total = Number(row['Invoice Total']);
    const refunded = returns.rows.filter(function (returnRow) { return String(returnRow['Invoice #'] || '').trim() === number && String(returnRow.Settlement || '').toUpperCase() === 'REFUND' && ['CASH', 'UPI', 'CARD'].includes(String(returnRow['Refund Method'] || '').trim().toUpperCase()) && String(returnRow.Status || '').toUpperCase() !== 'VOIDED'; }).reduce(function (sum, returnRow) { return sum + Number(returnRow['Return Amount'] || 0); }, 0);
    const paid = Math.max(0, paidAmountForInvoice_(payments, paidByInvoice, number, row, total) - refunded);
    totalPurchases += total;
    totalPaid += Math.min(total, paid);
  });
  const customerId = invoices.length ? String(invoices[0]['Customer ID'] || '') : '';
  const receiptGroups = {};
  (payments ? payments.rows : [])
    .filter(function (row) { return normalizedPhone_(row['Customer Phone']) === digits && Number(row.Amount) > 0; })
    .forEach(function (row) {
      const receiptNumber = String(row['Receipt #'] || row['Payment ID'] || '');
      if (!receiptGroups[receiptNumber]) receiptGroups[receiptNumber] = {
        id: receiptNumber, receiptNumber: receiptNumber, date: String(row.Date || ''),
        invoiceNumbers: [], amount: 0, advanceAmount: 0, method: String(row['Payment Method'] || ''),
        note: String(row.Notes || ''), requestId: String(row['Client Request ID'] || ''),
        voided: false, lastRow: row._rowNumber,
      };
      const receipt = receiptGroups[receiptNumber];
      receipt.voided = receipt.voided || isVoidedPayment_(row);
      const invoiceNumber = String(row['Invoice #'] || '');
      if (invoiceNumber && receipt.invoiceNumbers.indexOf(invoiceNumber) < 0) receipt.invoiceNumbers.push(invoiceNumber);
      if (!invoiceNumber && !isVoidedPayment_(row)) receipt.advanceAmount += Number(row.Amount || 0);
      receipt.amount += Number(row.Amount || 0);
      receipt.lastRow = Math.max(receipt.lastRow, row._rowNumber);
    });
  const recentPayments = Object.keys(receiptGroups).map(function (key) { return receiptGroups[key]; })
    .sort(function (a, b) { return b.lastRow - a.lastRow; })
    .slice(0, 50)
    .map(function (receipt) {
      return {
        id: receipt.id, receiptNumber: receipt.receiptNumber, date: receipt.date,
        invoiceNumber: receipt.invoiceNumbers.join(', '), amount: receipt.amount,
        advanceAmount: receipt.advanceAmount,
        method: receipt.method, note: receipt.note, requestId: receipt.requestId, voided: receipt.voided,
      };
    });
  return {
    summary: {
      totalPurchases: totalPurchases,
      totalPaid: totalPaid,
      currentDue: Math.max(0, totalPurchases - totalPaid),
      advanceBalance: advanceBalance,
      invoiceCount: invoices.length,
      customerId: customerId,
    },
    payments: recentPayments,
  };
}

function listCustomerWallets_(config) {
  function groupByPhone(table) {
    const groups = {};
    (table ? table.rows : []).forEach(function (row) {
      const phone = normalizedPhone_(row['Customer Phone']);
      if (phone.length < 8) return;
      if (!groups[phone]) groups[phone] = { rows: [] };
      groups[phone].rows.push(row);
    });
    return groups;
  }
  const payments = groupByPhone(readPaymentsTable_(config));
  const returns = groupByPhone(getTable_(config, 'Sales Returns'));
  const balances = {};
  listCustomers_(config).forEach(function (customer) {
    const phone = normalizedPhone_(customer.phone);
    if (phone.length >= 8) balances[phone] = customerWalletBalance_(payments[phone], returns[phone], phone);
  });
  return balances;
}

function customerWalletBalance_(payments, returns, normalizedPhone) {
  const paymentBalance = (payments ? payments.rows : []).reduce(function (sum, row) {
    if (isVoidedPayment_(row) || normalizedPhone_(row['Customer Phone']) !== normalizedPhone) return sum;
    const method = String(row['Payment Method'] || '').trim().toLowerCase();
    const amount = Number(row.Amount || 0);
    if (method === 'wallet debit' && amount < 0) return sum + amount;
    if (!String(row['Invoice #'] || '').trim() && amount > 0) return sum + amount;
    return sum;
  }, 0);
  const returnCredit = (returns ? returns.rows : []).filter(function (row) {
    return normalizedPhone_(row['Customer Phone']) === normalizedPhone && String(row.Status || '').toUpperCase() !== 'VOIDED';
  }).reduce(function (sum, row) { return sum + Number(row['Credit Issued'] || 0); }, 0);
  return Math.max(0, Math.round(paymentBalance + returnCredit));
}

function listPayments_(config) {
  const payments = readPaymentsTable_(config);
  if (!payments) return [];
  const customersByPhone = {};
  getTable_(config, 'Customers').rows.forEach(function (row) {
    customersByPhone[normalizedPhone_(row.Phone)] = String(row['Customer Name'] || '');
  });
  const groups = {};
  payments.rows.filter(function (row) { return Number(row.Amount) > 0; }).forEach(function (row) {
    const receiptNumber = String(row['Receipt #'] || row['Payment ID'] || '');
    if (!groups[receiptNumber]) groups[receiptNumber] = {
      id: receiptNumber, receiptNumber: receiptNumber, date: String(row.Date || ''),
      customerName: customersByPhone[normalizedPhone_(row['Customer Phone'])] || '',
      customerPhone: String(row['Customer Phone'] || ''), invoiceNumbers: [], amount: 0, advanceAmount: 0,
      method: String(row['Payment Method'] || ''), note: String(row.Notes || ''),
      requestId: String(row['Client Request ID'] || ''), voided: isVoidedPayment_(row), lastRow: row._rowNumber,
    };
    const group = groups[receiptNumber];
    group.voided = group.voided || isVoidedPayment_(row);
    const invoiceNumber = String(row['Invoice #'] || '').trim();
    if (invoiceNumber && group.invoiceNumbers.indexOf(invoiceNumber) < 0) group.invoiceNumbers.push(invoiceNumber);
    if (!invoiceNumber && !isVoidedPayment_(row)) group.advanceAmount += Number(row.Amount || 0);
    group.amount += Number(row.Amount || 0);
    group.lastRow = Math.max(group.lastRow, row._rowNumber);
  });
  return Object.keys(groups).map(function (key) { return groups[key]; })
    .sort(function (a, b) { return b.lastRow - a.lastRow; })
    .slice(0, 200)
    .map(function (group) {
      return {
        id: group.id, receiptNumber: group.receiptNumber, date: group.date,
        customerName: group.customerName, customerPhone: group.customerPhone,
        invoiceNumber: group.invoiceNumbers.join(', '), amount: group.amount,
        advanceAmount: group.advanceAmount,
        method: group.method, note: group.note, requestId: group.requestId, voided: group.voided,
      };
    });
}

function receivePayment_(config, payload, userEmail) {
  const phone = String(payload.phone || '').trim();
  const digits = normalizedPhone_(phone);
  const invoiceNumber = String(payload.invoiceNumber || '').trim();
  const amount = Number(payload.amount);
  const method = String(payload.method || '').trim();
  const requestId = paymentRequestId_(payload.requestId);
  if (digits.length < 8) throw apiError_('Enter a valid customer phone number.', 400);
  if (!invoiceNumber) throw apiError_('Choose the bill this payment is for.', 400);
  if (!Number.isInteger(amount) || amount < 1) throw apiError_('Enter a whole-number payment amount greater than zero.', 400);
  if (!['Cash', 'UPI', 'Card'].includes(method)) throw apiError_('Choose Cash, UPI, or Card for this payment.', 400);

  const invoices = getTable_(config, 'Sales Invoices');
  const invoice = invoices.rows.find(function (row) {
    return String(row['Invoice #'] || '').trim() === invoiceNumber && String(row.Status || '').toUpperCase() !== 'VOIDED' && normalizedPhone_(row['Customer Phone']) === digits;
  });
  if (!invoice) throw apiError_('That bill was not found for this customer.', 404);
  const total = Number(invoice['Invoice Total']);
  if (!Number.isFinite(total) || total <= 0) throw apiError_('This bill does not have a valid total.', 400);
  const payments = ensurePaymentsTable_(config);
  const invoiceReturns = getTable_(config, 'Sales Returns').rows.filter(function (row) { return String(row['Invoice #'] || '').trim() === invoiceNumber && String(row.Status || '').toUpperCase() !== 'VOIDED'; });
  const cashRefunds = invoiceReturns.filter(function (row) { return String(row.Settlement || '').toUpperCase() === 'REFUND' && ['CASH', 'UPI', 'CARD'].includes(String(row['Refund Method'] || '').trim().toUpperCase()); }).reduce(function (sum, row) { return sum + Number(row['Return Amount'] || 0); }, 0);
  const previousRows = payments.rows.filter(function (row) { return String(row['Client Request ID'] || '') === requestId; });
  if (previousRows.length) {
    if (previousRows.every(isVoidedPayment_)) throw apiError_('This payment was cancelled by the administrator. Record a new payment if the customer has paid again.', 409);
    const existing = previousRows[0];
    if (String(existing['Invoice #'] || '').trim() !== invoiceNumber || normalizedPhone_(existing['Customer Phone']) !== digits) {
      throw apiError_('This payment reference was already used for a different bill.', 409);
    }
    const recordedAmount = Math.max(0, payments.rows.filter(function (row) { return !isVoidedPayment_(row) && String(row['Invoice #'] || '').trim() === invoiceNumber && Number(row.Amount) > 0; })
      .reduce(function (sum, row) { return sum + Number(row.Amount || 0); }, 0) - cashRefunds);
    return {
      payment: {
        id: existing['Payment ID'], receiptNumber: existing['Receipt #'], date: existing.Date,
        invoiceNumber: existing['Invoice #'], amount: Number(existing.Amount || amount),
        method: existing['Payment Method'], note: existing.Notes, requestId: requestId,
      },
      invoiceDue: Math.max(0, total - recordedAmount),
    };
  }
  const invoicePaymentRows = payments.rows.filter(function (row) { return !isVoidedPayment_(row) && String(row['Invoice #'] || '').trim() === invoiceNumber && Number(row.Amount) > 0; });
  const recordedAmount = Math.max(0, invoicePaymentRows.reduce(function (sum, row) { return sum + Number(row.Amount || 0); }, 0) - cashRefunds);
  const hasPaymentRows = payments.rows.some(function (row) { return String(row['Invoice #'] || '').trim() === invoiceNumber; });
  const alreadyPaid = hasPaymentRows ? recordedAmount
    : (String(invoice['Payment Mode'] || '').trim() === 'Credit' ? 0 : total);
  const due = Math.max(0, total - alreadyPaid);
  if (due <= 0) throw apiError_('This bill is already paid in full.', 409);
  if (amount > due) throw apiError_('Payment is greater than the current due of ₹' + due + '.', 400);
  const date = Utilities.formatDate(new Date(), APP.timeZone, 'yyyy-MM-dd HH:mm:ss');
  const receiptNumber = newId_('RCPT');
  const payment = {
    'Payment ID': newId_('PAY'), Date: date,
    'Customer ID': String(invoice['Customer ID'] || ''), 'Customer Phone': phone,
    'Invoice #': invoiceNumber, Amount: amount, 'Payment Method': method,
    'Received By': userEmail, Notes: String(payload.note || '').trim(), 'Receipt #': receiptNumber,
    'Client Request ID': requestId, Status: 'ACTIVE',
  };
  writeRecords_(config, [{ title: 'Payments', table: payments, rowNumber: nextFreeRow_(payments), record: payment }], ['Payments']);
  return {
    payment: {
      id: payment['Payment ID'], receiptNumber: receiptNumber, date: date, invoiceNumber: invoiceNumber,
      amount: amount, method: method, note: payment.Notes, requestId: requestId,
    },
    invoiceDue: due - amount,
  };
}

function ensurePaymentsTable_(config) {
  ensurePaymentsSheet_(config);
  ensureSalesReturnsSheet_(config);
  return getTable_(config, 'Payments');
}

function ensurePaymentsSheet_(config) {
  const spreadsheet = SpreadsheetApp.openById(config.spreadsheetId);
  let sheet = spreadsheet.getSheetByName('Payments');
  if (!sheet) sheet = spreadsheet.insertSheet('Payments');
  if (sheet.getLastRow() === 0) {
    sheet.getRange(1, 1, 1, APP.sheets.Payments.length).setValues([APP.sheets.Payments]).setFontWeight('bold');
    sheet.setFrozenRows(1);
  } else {
    const width = Math.max(1, sheet.getLastColumn());
    const headers = sheet.getRange(1, 1, 1, width).getDisplayValues()[0];
    APP.sheets.Payments.forEach(function (header) {
      if (headers.indexOf(header) < 0) {
        const nextColumn = sheet.getLastColumn() + 1;
        sheet.getRange(1, nextColumn).setValue(header).setFontWeight('bold');
        headers.push(header);
      }
    });
  }
  return sheet;
}

function readPaymentsTable_(config) {
  const spreadsheet = SpreadsheetApp.openById(config.spreadsheetId);
  return spreadsheet.getSheetByName('Payments') ? ensurePaymentsTable_(config) : null;
}

function receiveCustomerPayment_(config, payload, userEmail) {
  const phone = String(payload.phone || '').trim();
  const digits = normalizedPhone_(phone);
  const amount = Number(payload.amount);
  const method = String(payload.method || '').trim();
  const requestId = paymentRequestId_(payload.requestId);
  if (digits.length < 8) throw apiError_('Enter a valid customer phone number.', 400);
  if (!Number.isInteger(amount) || amount < 1) throw apiError_('Enter a whole-number payment amount greater than zero.', 400);
  if (!['Cash', 'UPI', 'Card'].includes(method)) throw apiError_('Choose Cash, UPI, or Card for this payment.', 400);

  const invoices = getTable_(config, 'Sales Invoices');
  const payments = ensurePaymentsTable_(config);
  const customer = getTable_(config, 'Customers').rows.find(function (row) { return normalizedPhone_(row.Phone) === digits; });
  if (!customer) throw apiError_('Customer not found. Add the customer before recording a payment.', 404);
  const paidByInvoice = paymentsByInvoice_(payments);
  const previousRows = payments.rows.filter(function (row) { return String(row['Client Request ID'] || '') === requestId; });
  if (previousRows.length) {
    if (previousRows.every(isVoidedPayment_)) throw apiError_('This payment was cancelled by the administrator. Record a new payment if the customer has paid again.', 409);
    if (previousRows.some(function (row) { return normalizedPhone_(row['Customer Phone']) !== digits; })) {
      throw apiError_('This payment reference was already used for a different customer.', 409);
    }
    const invoiceMap = {};
    previousRows.forEach(function (row) {
      const number = String(row['Invoice #'] || '').trim();
      if (number) invoiceMap[number] = (invoiceMap[number] || 0) + Number(row.Amount || 0);
    });
    const allocations = Object.keys(invoiceMap).map(function (number) {
      const invoice = invoices.rows.find(function (row) { return String(row['Invoice #'] || '').trim() === number; });
      const total = invoice ? Number(invoice['Invoice Total'] || 0) : 0;
      return { invoiceNumber: number, amount: invoiceMap[number], dueAfter: Math.max(0, total - paidAmountForInvoice_(payments, paidByInvoice, number, invoice, total)) };
    });
    return {
      receiptNumber: previousRows[0]['Receipt #'], requestId: requestId,
      date: previousRows[0].Date, amount: previousRows.reduce(function (sum, row) { return sum + Number(row.Amount || 0); }, 0),
      method: previousRows[0]['Payment Method'], note: previousRows[0].Notes,
      allocations: allocations,
      advanceAmount: previousRows.filter(function (row) { return !String(row['Invoice #'] || '').trim() && !isVoidedPayment_(row); })
        .reduce(function (sum, row) { return sum + Number(row.Amount || 0); }, 0),
    };
  }
  const candidates = invoices.rows
    .filter(function (row) { return String(row.Status || '').toUpperCase() !== 'VOIDED' && normalizedPhone_(row['Customer Phone']) === digits && String(row['Invoice #'] || '').trim(); })
    .map(function (row) {
      const total = Number(row['Invoice Total']);
      if (!Number.isFinite(total) || total <= 0) return null;
      const number = String(row['Invoice #']);
      const rows = payments.rows.filter(function (payment) { return !isVoidedPayment_(payment) && String(payment['Invoice #'] || '').trim() === number; });
      const paid = paidAmountForInvoice_(payments, paidByInvoice, number, row, total);
      return { row: row, number: number, total: total, due: Math.max(0, total - paid) };
    })
    .filter(function (candidate) { return candidate && candidate.due > 0; })
    .sort(function (a, b) { return a.row._rowNumber - b.row._rowNumber; });
  const totalDue = candidates.reduce(function (sum, candidate) { return sum + candidate.due; }, 0);

  const receiptNumber = newId_('RCPT');
  const date = Utilities.formatDate(new Date(), APP.timeZone, 'yyyy-MM-dd HH:mm:ss');
  let remaining = amount;
  const allocations = [];
  candidates.forEach(function (candidate) {
    if (remaining <= 0) return;
    const allocated = Math.min(candidate.due, remaining);
    allocations.push({ candidate: candidate, amount: allocated });
    remaining -= allocated;
  });
  const advanceAmount = remaining;
  const rowCount = allocations.length + (advanceAmount > 0 ? 1 : 0);
  const rows = nextFreeRows_(payments, rowCount);
  const note = String(payload.note || '').trim();
  const plans = allocations.map(function (allocation, index) {
    return {
      title: 'Payments', table: payments, rowNumber: rows[index],
      record: {
        'Payment ID': newId_('PAY'), Date: date,
        'Customer ID': String(allocation.candidate.row['Customer ID'] || ''), 'Customer Phone': phone,
        'Invoice #': allocation.candidate.number, Amount: allocation.amount, 'Payment Method': method,
        'Received By': userEmail, Notes: note || 'Customer payment allocated to oldest due bills', 'Receipt #': receiptNumber,
        'Client Request ID': requestId, Status: 'ACTIVE',
      },
    };
  });
  if (advanceAmount > 0) {
    plans.push({
      title: 'Payments', table: payments, rowNumber: rows[allocations.length],
      record: {
        'Payment ID': newId_('PAY'), Date: date,
        'Customer ID': String(customer['Customer ID'] || ''), 'Customer Phone': phone,
        'Invoice #': '', Amount: advanceAmount, 'Payment Method': method,
        'Received By': userEmail, Notes: note || 'Customer advance credit', 'Receipt #': receiptNumber,
        'Client Request ID': requestId, Status: 'ACTIVE',
      },
    });
  }
  writeRecords_(config, plans, ['Payments']);
  return { receiptNumber: receiptNumber, requestId: requestId, date: date, amount: amount, method: method, note: note, advanceAmount: advanceAmount, allocations: allocations.map(function (allocation) {
    return { invoiceNumber: allocation.candidate.number, amount: allocation.amount, dueAfter: allocation.candidate.due - allocation.amount };
  }) };
}

function paymentRequestId_(value) {
  const requestId = String(value || '').trim() || newId_('CLIENT');
  if (requestId.length > 120) throw apiError_('The payment reference is invalid. Try again.', 400);
  return requestId;
}

function paymentsByInvoice_(table) {
  const result = {};
  (table ? table.rows : []).forEach(function (row) {
    if (isVoidedPayment_(row)) return;
    const invoiceNumber = String(row['Invoice #'] || '').trim();
    const amount = Number(row.Amount);
    if (invoiceNumber && Number.isFinite(amount) && amount > 0) result[invoiceNumber] = (result[invoiceNumber] || 0) + amount;
  });
  return result;
}

function paidAmountForInvoice_(table, paidByInvoice, invoiceNumber, invoiceRow, total) {
  const hasPaymentRows = (table ? table.rows : []).some(function (row) {
    return String(row['Invoice #'] || '').trim() === invoiceNumber;
  });
  if (hasPaymentRows) return Number(paidByInvoice[invoiceNumber] || 0);
  return invoiceRow && String(invoiceRow['Payment Mode'] || '').trim() === 'Credit' ? 0 : total;
}

function createProduct_(config, payload) {
  ensureProductImageColumn_(config);
  ensureColumn_(config, 'Inventory', 'Availability');
  ensureColumn_(config, 'Inventory', 'Fractional Quantity');
  ensureColumn_(config, 'Inventory', 'Unit');
  ensureColumn_(config, 'Inventory', 'Pricing Unit');
  ensureColumn_(config, 'Inventory', 'Size / Variant');
  ensureColumn_(config, 'Inventory', 'Gender');
  ensureColumn_(config, 'Inventory', 'Date Added');
  const name = String(payload.name || '').trim();
  const sizeVariant = String(payload.sizeVariant || '').trim();
  const gender = normalizedGender_(payload.gender);
  const category = String(payload.category || 'Other').trim() || 'Other';
  const sellingPrice = Number(payload.sellingPrice);
  const unitCost = Number(payload.unitCost || 0);
  const stock = Number(payload.openingStock);
  const unit = normalizedProductUnit_(payload.unit, payload.fractionalQuantity);
  const pricingUnit = normalizedPricingUnit_(payload.pricingUnit) || unit;
  const fractionalQuantity = payload.fractionalQuantity === true && unit !== 'PIECE';
  if (!name || name.length > 120 || sizeVariant.length > 80 || !gender || !Number.isFinite(sellingPrice) || sellingPrice < 0 || !Number.isFinite(unitCost) || unitCost < 0 || !Number.isFinite(stock) || stock < 0 || stock > 100000 || (!fractionalQuantity && !Number.isInteger(stock)) || (fractionalQuantity && Math.abs(stock * 1000 - Math.round(stock * 1000)) > 0.000001)) {
    throw apiError_('Enter a product name, valid prices, and a valid opening quantity.', 400);
  }
  const table = getTable_(config, 'Inventory');
  const duplicate = table.rows.find(function (row) {
    return String(row['Product Name'] || '').trim().toLowerCase() === name.toLowerCase() &&
      normalizedGender_(row.Gender) === gender &&
      String(row['Size / Variant'] || '').trim().toLowerCase() === sizeVariant.toLowerCase();
  });
  if (duplicate) throw apiError_('That product name and size / variant already exist. SKU: ' + duplicate.SKU, 409);
  const sku = newId_('SKU');
  const dateAdded = Utilities.formatDate(new Date(), APP.timeZone, 'yyyy-MM-dd');
  const imageId = saveProductImage_(String(payload.imageBase64 || ''), sku);
  const rowNumber = nextFreeRow_(table);
  const batchTable = getTable_(config, 'Inventory Batches');
  const batches = [];
  addReceiptBatch_(batchTable, batches, { SKU: sku, Unit: unit, 'Pricing Unit': pricingUnit, 'Fractional Quantity': fractionalQuantity }, stock, unitCost, 'Opening stock');
  const plans = [{
    title: 'Inventory', table: table, rowNumber: rowNumber,
    record: {
      SKU: sku,
      'Product Name': name,
      'Size / Variant': sizeVariant,
      Gender: gender,
      'Date Added': dateAdded,
      Category: category,
      Supplier: String(payload.supplier || '').trim(),
      'Unit Cost': unitCost,
      'Selling Price': sellingPrice,
      'Opening Stock': stock,
      'Fractional Quantity': fractionalQuantity,
      Unit: unit,
      'Pricing Unit': pricingUnit,
      'Reorder Level': Number(payload.reorderLevel || 0),
      'Image ID': imageId,
      Availability: 'Available',
    },
  }], cells = [];
  batchWritePlans_(batchTable, batches, plans, cells);
  writeRecords_(config, plans, ['Inventory', 'Inventory Batches'], cells);
  return { sku: sku, name: name, sizeVariant: sizeVariant, gender: gender, dateAdded: dateAdded, price: sellingPrice, costPrice: unitCost, stock: stock, imageId: imageId, fractionalQuantity: fractionalQuantity, unit: unit, pricingUnit: pricingUnit, qrValue: sku };
}

function normalizedPricingUnit_(value) {
  const unit = String(value || '').trim().toUpperCase();
  if (unit === 'KG' || unit === 'KGS' || unit === 'KILOGRAM' || unit === 'KILOGRAMS') return 'KG';
  if (unit === 'METRE' || unit === 'METER' || unit === 'M') return 'METRE';
  if (unit === 'PIECE' || unit === 'PIECES' || unit === 'PCS' || unit === 'PC' || unit === 'UNIT') return 'PIECE';
  return '';
}

function invoicePriceQuantity_(quantity, measureQuantity, soldUnit, pricingUnit) {
  const sold = normalizedProductUnit_(soldUnit, false);
  const priced = normalizedPricingUnit_(pricingUnit) || sold;
  return priced === sold ? Number(quantity || 0) : Number(measureQuantity || 0);
}

function createInvoice_(config, payload, userEmail, editingInvoiceNumber) {
  const customerInput = payload.customer || {};
  const phone = String(customerInput.phone || '').trim();
  const name = String(customerInput.name || '').trim();
  const paymentMode = String(payload.paymentMode || '').trim();
  const items = payload.items;
  const gift = paymentMode === 'Gift';
  const giftCategory = String(payload.giftCategory || '').trim();
  const giftReason = String(payload.giftReason || '').trim().slice(0, 200);
  const giftRequestId = String(payload.giftRequestId || '').trim();
  if (gift && (editingInvoiceNumber || !['Staff gift', 'Promotional gift', 'Other gift'].includes(giftCategory) || !giftRequestId || giftRequestId.length > 120 ||
      Number(payload.amountReceived || 0) !== 0 || Number(payload.discountValue || 0) !== 0 || Number(payload.miscellaneousExtra || 0) !== 0 ||
      (Array.isArray(payload.payments) && payload.payments.length))) throw apiError_('Gift bills require a category and have no payment, discount or extra.', 400);
  if (normalizedPhone_(phone).length < 8) throw apiError_('Enter a valid customer phone number.', 400);
  if (!['Cash', 'UPI', 'Card', 'Wallet', 'Credit', 'Split', 'Gift'].includes(paymentMode)) throw apiError_('Choose Cash, UPI, Card, Wallet, Credit, or Split.', 400);
  if (!Array.isArray(items) || items.length === 0 || items.length > 100) throw apiError_('Add between 1 and 100 clothes before saving the bill.', 400);
  if (items.some(function (item) { return !item || typeof item !== 'object' || !String(item.sku || '').trim(); })) {
    throw apiError_('One or more bill items are missing a cloth code. Remove the incomplete item and add it again.', 400);
  }

  ensurePaymentsSheet_(config);
  ensureSalesReturnsSheet_(config);
  // These are line-level fields; make sure the live Shop schema is ready before
  // reading headers or reserving rows for a measured-price sale.
  ensureColumns_(config, 'Sales Items', ['Status', 'Unit', 'Pricing Unit', 'Measure Quantity', 'Batch Allocations']);
  ensureColumns_(config, 'Sales Invoices', ['Miscellaneous Extra']);
  if (gift) ensureColumns_(config, 'Sales Invoices', ['Gift Category', 'Gift Reason']);
  const targets = ['Inventory', 'Customers', 'Sales Invoices', 'Sales Items', 'Payments', 'Sales Returns', 'Inventory Batches'];
  if (gift) targets.push('Finance Entries');
  const tables = getTables_(config, targets);
  if (gift) {
    const previous = tables['Finance Entries'].rows.find(function(row) { return String(row['Client Request ID']) === giftRequestId; });
    if (previous) {
      if (previous.Type !== 'GIFT_EXPENSE' || previous.Category !== giftCategory) throw apiError_('This gift request was already used or cancelled.', 409);
      const bill = listBills_(config, '', String(previous.Reference))[0];
      if (!bill || bill.voided || normalizedPhone_(bill.phone) !== normalizedPhone_(phone)) throw apiError_('This gift reference cannot be reused.', 409);
      return bill;
    }
  }
  const inventory = tables.Inventory;
  const customers = tables.Customers;
  const invoices = tables['Sales Invoices'];
  const salesItems = tables['Sales Items'];
  const paymentTable = tables.Payments;
  const existingInvoice = editingInvoiceNumber
    ? invoices.rows.find(function (row) { return String(row['Invoice #'] || '').trim() === editingInvoiceNumber && String(row.Status || '').toUpperCase() !== 'VOIDED'; })
    : null;
  if (existingInvoice && String(existingInvoice['Payment Mode']) === 'Gift') throw apiError_('Cancel the gift bill before recording a replacement.', 409);
  if (editingInvoiceNumber && !existingInvoice) throw apiError_('That saved bill is no longer active. Sync the bills and try again.', 404);
  if (editingInvoiceNumber && getTable_(config, 'Sales Returns').rows.some(function (row) {
    return String(row['Invoice #'] || '').trim() === editingInvoiceNumber && String(row.Status || '').toUpperCase() !== 'VOIDED';
  })) throw apiError_('This bill has a recorded return and can no longer be edited.', 409);
  if (existingInvoice && !isCancellationWithinDays_(existingInvoice.Date, new Date(), 7)) throw apiError_('Bills can only be edited within 7 days of their date.', 409);
  const oldActiveItems = editingInvoiceNumber ? salesItems.rows.filter(function (row) { return String(row['Invoice #'] || '').trim() === editingInvoiceNumber && String(row.Status || '').toUpperCase() !== 'VOIDED'; }) : [];
  const oldActivePayments = editingInvoiceNumber ? paymentTable.rows.filter(function (row) { return String(row['Invoice #'] || '').trim() === editingInvoiceNumber && !isVoidedPayment_(row); }) : [];
  const oldQuantityBySku = {};
  oldActiveItems.forEach(function (row) { const sku = String(row.SKU || ''); oldQuantityBySku[sku] = (oldQuantityBySku[sku] || 0) + Number(row.Quantity || 0); });
  let customer = customers.rows.find(function (row) { return normalizedPhone_(row.Phone) === normalizedPhone_(phone); });
  const plans = [];
  if (!customer) {
    if (!name) throw apiError_('This number is new. Enter the customer name.', 400);
    const customerRow = nextFreeRow_(customers);
    const customerRecord = {
      'Customer ID': newId_('CUST'),
      'Customer Name': name,
      Phone: phone,
      Email: String(customerInput.email || '').trim(),
      'City / Address': String(customerInput.address || '').trim(),
      'Customer Type': 'Retail',
    };
    customer = Object.assign({ _rowNumber: customerRow }, customerRecord);
    plans.push({ title: 'Customers', table: customers, rowNumber: customerRow, record: customerRecord });
  }

  const batchTable = tables['Inventory Batches'];
  const allBatchGroups = {};
  const originalRows = batchTable.rows.slice();
  function batchesFor(product) {
    const sku = String(product.SKU);
    if (allBatchGroups[sku]) return allBatchGroups[sku];
    const batches = batchState_({ rows: originalRows }, sku);
    ensureOpeningBatch_(batchTable, batches, product);
    allBatchGroups[sku] = batches;
    batches.filter(function(b) { return b.fresh; }).forEach(function(b) { batchTable.rows.push({ _rowNumber: b.row }); });
    return batches;
  }
  oldActiveItems.forEach(function(row) {
    const product = inventory.rows.find(function(p) { return String(p.SKU) === String(row.SKU); });
    if (!product) throw apiError_('Original bill product is missing.', 409);
    const batches = batchesFor(product);
    const allocations = parseBatchAllocations_(row);
    if (allocations.length) restoreBatchAllocations_(batches, allocations);
    else {
      const restored = restoreLegacyBatch_(batchTable, batches, product, row, Number(row.Quantity), 'Legacy bill edit');
      batchTable.rows.push({ _rowNumber: restored.row });
    }
  });
  const resolvedLines = items.map(function (item) {
    const product = inventory.rows.find(function (row) { return String(row.SKU) === String(item.sku); });
    if (!product) throw apiError_('Cloth ' + item.sku + ' was not found. Remove it from the bill and add it again.', 400);
    if (String(product.Availability || 'Available').trim().toLowerCase() === 'unavailable' || String(product.Availability || '').trim().toLowerCase() === 'false') {
      throw apiError_('Cloth ' + String(product['Product Name'] || item.sku) + ' is unavailable. Sync the catalog and remove it from the bill.', 409);
    }
    if (!String(product['Product Name'] || '').trim()) throw apiError_('A selected cloth is missing its name in Inventory. Ask the manager to correct it before billing.', 400);
    const quantity = Number(item.quantity);
    const fractionalAllowed = fractionalQuantityEnabled_(product['Fractional Quantity']);
    const unit = productUnit_(product);
    const pricingUnit = normalizedPricingUnit_(product['Pricing Unit']) || unit;
    const submittedUnit = String(item.unit || '').trim();
    const submittedPricingUnit = normalizedPricingUnit_(item.pricingUnit);
    if (submittedUnit && normalizedProductUnit_(submittedUnit, fractionalAllowed) !== unit) {
      throw apiError_('The unit for ' + product['Product Name'] + ' changed. Refresh the catalog and add it again.', 409);
    }
    if (submittedPricingUnit && submittedPricingUnit !== pricingUnit) {
      throw apiError_('The price unit for ' + product['Product Name'] + ' changed. Refresh the catalog and add it again.', 409);
    }
    if (!Number.isFinite(quantity) || quantity < 0.001 || (!fractionalAllowed && !Number.isInteger(quantity)) || (fractionalAllowed && Math.abs(quantity * 1000 - Math.round(quantity * 1000)) > 0.000001)) {
      throw apiError_((fractionalAllowed ? 'Enter a valid quantity with up to three decimal places for ' : 'Enter a whole-number quantity for ') + product['Product Name'] + '.', 400);
    }
    const stock = Number(product['Current Stock']);
    if (!Number.isFinite(stock) || stock < 0) throw apiError_('Stock information is incomplete for ' + product['Product Name'] + '. Ask the manager to update Inventory.', 400);
    const availableStock = stock + (oldQuantityBySku[String(product.SKU)] || 0);
    if (quantity > availableStock) throw apiError_('Only ' + availableStock + ' units of ' + product['Product Name'] + ' are available to this bill.', 409);
    const submittedUnitPrice = item.unitPrice;
    const unitPrice = gift ? 0 : submittedUnitPrice === undefined || submittedUnitPrice === null || submittedUnitPrice === ''
      ? Number(product['Selling Price'])
      : Number(submittedUnitPrice);
    if (!Number.isFinite(unitPrice) || (!gift && unitPrice <= 0)) throw apiError_('A valid selling price is missing for ' + product['Product Name'] + '. Ask the manager to correct it before billing.', 400);
    const unitCostValue = product['Unit Cost'] === '' ? 0 : Number(product['Unit Cost']);
    if (!Number.isFinite(unitCostValue) || unitCostValue < 0) throw apiError_('Cost information is invalid for ' + product['Product Name'] + '. Ask the manager to correct it before billing.', 400);
    const sellAtCost = !gift && item.sellAtCost === true;
    if (sellAtCost && Math.abs(unitPrice - unitCostValue) > 0.001) {
      throw apiError_('Cost-price sale must use the exact cost price for ' + product['Product Name'] + '.', 400);
    }
    if (!gift && !sellAtCost && unitPrice < unitCostValue) {
      throw apiError_('Unit price cannot be below cost for ' + product['Product Name'] + '. Use the cost-price option to sell at cost.', 400);
    }
    const discount = Number(item.discount || 0);
    const measureQuantity = Number(item.measureQuantity || 0);
    const pricedQuantity = invoicePriceQuantity_(quantity, measureQuantity, unit, pricingUnit);
    if (pricingUnit !== unit && (!Number.isFinite(measureQuantity) || measureQuantity <= 0 || measureQuantity > 100000 || Math.abs(measureQuantity * 1000 - Math.round(measureQuantity * 1000)) > 0.000001)) {
      throw apiError_('Enter the total ' + (pricingUnit === 'KG' ? 'weight in kg' : pricingUnit === 'METRE' ? 'length in metres' : 'priced quantity') + ' for ' + product['Product Name'] + '.', 400);
    }
    if (!Number.isFinite(discount) || discount < 0 || discount > unitPrice * pricedQuantity) throw apiError_('Discount must be between zero and the item total.', 400);
    const batchAllocations = allocateFifo_(batchesFor(product), quantity, pricedQuantity, unit, pricingUnit);
    return {
      batchAllocations: batchAllocations, batchCost: allocationCost_(batchAllocations),
      sku: String(product.SKU), name: String(product['Product Name']), category: String(product.Category || ''),
      quantity: quantity, measureQuantity: pricingUnit !== unit ? measureQuantity : 0, pricingUnit: pricingUnit,
      fractionalQuantity: fractionalAllowed, unit: unit, unitPrice: unitPrice, unitCost: unitCostValue, discount: discount,
      lineTotal: Math.max(0, Math.round(pricedQuantity * unitPrice - discount)),
    };
  });

  if (resolvedLines.length !== items.length || resolvedLines.some(function (line) {
    return !line.sku || !line.name || !Number.isFinite(line.quantity) || line.quantity < 0.001 ||
      !Number.isFinite(line.unitPrice) || (!gift && line.unitPrice <= 0) || !Number.isFinite(line.lineTotal) || (!gift && line.lineTotal <= 0);
  })) throw apiError_('Some bill details are incomplete. Check the cloth, price, and quantity, then try again.', 400);
  const subtotal = resolvedLines.reduce(function (sum, line) { return sum + line.lineTotal; }, 0);
  const discountValue = Number(payload.discountValue || 0);
  if (String(payload.discountType || '').trim().toUpperCase() === 'PERCENT') {
    throw apiError_('Percentage discounts are not supported. Enter the discount as a rupee amount.', 400);
  }
  if (!Number.isFinite(discountValue) || discountValue < 0) {
    throw apiError_('Enter a valid bill discount.', 400);
  }
  const billDiscount = Math.round(discountValue);
  if (billDiscount > subtotal) throw apiError_('Discount cannot be more than the bill subtotal.', 400);
  const miscellaneousExtraInput = Number(payload.miscellaneousExtra || 0);
  if (!Number.isFinite(miscellaneousExtraInput) || miscellaneousExtraInput < 0 || !Number.isInteger(miscellaneousExtraInput)) {
    throw apiError_('Enter a valid miscellaneous extra amount.', 400);
  }
  const miscellaneousExtra = miscellaneousExtraInput;
  if (billDiscount > 0 && subtotal > 0) {
    const allocations = resolvedLines.map(function (line, index) {
      const exact = billDiscount * line.lineTotal / subtotal;
      const floor = Math.floor(exact);
      return { index: index, amount: floor, remainder: exact - floor };
    });
    let remaining = billDiscount - allocations.reduce(function (sum, item) { return sum + item.amount; }, 0);
    allocations.slice().sort(function (a, b) { return b.remainder - a.remainder; }).forEach(function (allocation) {
      if (remaining > 0) { allocations[allocation.index].amount += 1; remaining -= 1; }
    });
    allocations.forEach(function (allocation) {
      const line = resolvedLines[allocation.index];
      line.discount += allocation.amount;
      line.lineTotal -= allocation.amount;
    });
  }
  const merchandiseTotal = subtotal - billDiscount;
  const total = merchandiseTotal + miscellaneousExtra;
  if (!Number.isFinite(total) || (!gift && total <= 0)) throw apiError_('The bill total must be greater than zero. Check the item prices and discounts.', 400);
  const combinedCost = resolvedLines.reduce(function (sum, line) { return sum + line.batchCost; }, 0);
  if (!gift && merchandiseTotal + 0.000001 < combinedCost) {
    throw apiError_('The bill total cannot be below the FIFO purchase cost of the items (₹' + batchCost_(combinedCost) + '). Review the selling prices or discount.', 400);
  }
  if (!String(customer['Customer Name'] || name || '').trim()) throw apiError_('Enter the customer name before saving this bill.', 400);
  const submittedPayments = Array.isArray(payload.payments) ? payload.payments : [];
  const paymentParts = submittedPayments.map(function (payment) {
    return { method: String(payment && payment.method || '').trim(), amount: Number(payment && payment.amount || 0) };
  });
  if (!paymentParts.length && paymentMode === 'Credit' && Number(payload.amountReceived || 0) > 0) {
    paymentParts.push({ method: String(payload.paymentMethod || '').trim(), amount: Number(payload.amountReceived) });
  }
  if (!paymentParts.length && ['Cash', 'UPI', 'Card', 'Wallet'].includes(paymentMode)) paymentParts.push({ method: paymentMode, amount: total });
  if (paymentParts.some(function (payment) { return !['Cash', 'UPI', 'Card', 'Wallet'].includes(payment.method) || !Number.isInteger(payment.amount) || payment.amount <= 0; })) {
    throw apiError_('Each payment must have a valid Cash, UPI, Card, or Wallet amount.', 400);
  }
  const walletAmount = paymentParts.filter(function (payment) { return payment.method === 'Wallet'; }).reduce(function (sum, payment) { return sum + payment.amount; }, 0);
  if (walletAmount > 0) {
    const currentWallet = customerWalletBalance_(paymentTable, tables['Sales Returns'], normalizedPhone_(phone));
    const oldWalletDebit = oldActivePayments.reduce(function (sum, row) {
      return String(row['Payment Method'] || '').trim().toLowerCase() === 'wallet debit' && Number(row.Amount) < 0
        ? sum - Number(row.Amount) : sum;
    }, 0);
    if (walletAmount > currentWallet + oldWalletDebit) throw apiError_('The customer wallet balance changed. Refresh it and try again.', 409);
  }
  const amountReceived = paymentMode === 'Credit' || paymentMode === 'Split'
    ? paymentParts.reduce(function (sum, payment) { return sum + payment.amount; }, 0)
    : total;
  const paymentMethod = paymentMode === 'Credit' || paymentMode === 'Split' ? 'Split' : paymentMode;
  const submittedPaymentTotal = paymentParts.reduce(function (sum, payment) { return sum + payment.amount; }, 0);
  if (!Number.isInteger(amountReceived) || amountReceived < 0 || amountReceived > total) {
    throw apiError_('Amount received must be between ₹0 and the bill total of ₹' + total + '.', 400);
  }
  if (paymentMode !== 'Credit' && submittedPaymentTotal !== total) throw apiError_('Payment amounts must add up to the bill total of ₹' + total + '.', 400);
  if (['Cash', 'UPI', 'Card', 'Wallet'].includes(paymentMode) && paymentParts.some(function (payment) { return payment.method !== paymentMode; })) {
    throw apiError_('The selected payment method does not match the payment details.', 400);
  }
  if (paymentMode === 'Split' && amountReceived !== total) throw apiError_('Split payment amounts must add up to the bill total of ₹' + total + '.', 400);
  if (paymentMode === 'Credit' && (amountReceived <= 0 || amountReceived >= total)) throw apiError_('For Due / credit, enter a payment greater than zero and less than the bill total.', 400);
  const due = total - amountReceived;
  const savedPaymentMode = due > 0 ? 'Credit' : paymentMethod;
  // Reserve all bill, item, and payment rows before writing the transaction.
  const invoiceRow = existingInvoice ? existingInvoice._rowNumber : nextFreeRow_(invoices);
  const salesRows = nextFreeRows_(salesItems, resolvedLines.length);
  const paymentRows = amountReceived > 0 ? nextFreeRows_(paymentTable, paymentParts.length + (walletAmount > 0 ? 1 : 0)) : [];
  const number = existingInvoice ? editingInvoiceNumber : invoiceNumber_();
  const date = Utilities.formatDate(new Date(), APP.timeZone, 'yyyy-MM-dd');
  const customerSummary = { name: name || String(customer['Customer Name']), phone: phone };
  try {
    if (!existingInvoice) plans.push({
      title: 'Sales Invoices', table: invoices, rowNumber: invoiceRow,
      record: {
        'Invoice #': number,
        Date: dateSerial_(date),
        'Customer ID': customer['Customer ID'],
        'Payment Mode': savedPaymentMode,
        'Invoice File': '',
        'Customer Phone': phone,
        Status: 'ACTIVE',
        'Miscellaneous Extra': miscellaneousExtra,
        ...(gift ? { 'Gift Category': giftCategory, 'Gift Reason': giftReason, 'Gross Profit': 0 } : {}),
      },
    });
    resolvedLines.forEach(function (line, index) {
      plans.push({
        title: 'Sales Items', table: salesItems, rowNumber: salesRows[index],
        record: { 'Invoice #': number, SKU: line.sku, Quantity: line.quantity, 'Unit Price': line.unitPrice, Discount: line.discount, Status: 'ACTIVE', Unit: line.unit, 'Pricing Unit': line.pricingUnit, 'Measure Quantity': line.measureQuantity || '', 'Batch Allocations': JSON.stringify(line.batchAllocations), COGS: line.batchCost, ...(gift ? { 'Gross Profit': 0 } : {}) },
      });
    });
    paymentParts.forEach(function (part, index) {
      plans.push({
        title: 'Payments', table: paymentTable, rowNumber: paymentRows[index],
        record: {
          'Payment ID': newId_('PAY'), Date: Utilities.formatDate(new Date(), APP.timeZone, 'yyyy-MM-dd HH:mm:ss'),
          'Customer ID': String(customer['Customer ID']), 'Customer Phone': phone,
          'Invoice #': number, Amount: part.amount, 'Payment Method': part.method,
          'Received By': userEmail, Notes: 'Initial payment at bill creation', 'Receipt #': newId_('RCPT'), Status: 'ACTIVE',
        },
      });
    });
    if (walletAmount > 0) {
      plans.push({
        title: 'Payments', table: paymentTable, rowNumber: paymentRows[paymentParts.length],
        record: {
          'Payment ID': newId_('PAY'), Date: Utilities.formatDate(new Date(), APP.timeZone, 'yyyy-MM-dd HH:mm:ss'),
          'Customer ID': String(customer['Customer ID']), 'Customer Phone': phone,
          'Invoice #': number, Amount: -walletAmount, 'Payment Method': 'Wallet debit',
          'Received By': userEmail, Notes: 'Customer wallet applied to bill', 'Receipt #': '', Status: 'ACTIVE',
        },
      });
    }
    const cellPlans = [];
    if (existingInvoice) {
      oldActiveItems.forEach(function (row) { cellPlans.push({ table: salesItems, rowNumber: row._rowNumber, header: 'Status', value: 'VOIDED' }); });
      oldActivePayments.forEach(function (row) { cellPlans.push({ table: paymentTable, rowNumber: row._rowNumber, header: 'Status', value: 'VOIDED' }); });
      [['Customer ID', customer['Customer ID']], ['Customer Phone', phone], ['Payment Mode', savedPaymentMode], ['Invoice File', ''], ['Status', 'ACTIVE'], ['Miscellaneous Extra', miscellaneousExtra]].forEach(function (entry) {
        if (invoices.headers.indexOf(entry[0]) >= 0) cellPlans.push({ table: invoices, rowNumber: invoiceRow, header: entry[0], value: entry[1] });
      });
    }
    Object.values(allBatchGroups).forEach(function(batches) { batchWritePlans_(batchTable, batches, plans, cellPlans); });
    const affected = ['Inventory', 'Customers', 'Sales Invoices', 'Sales Items', 'Payments', 'Inventory Batches'];
    if (gift) {
      const finance = tables['Finance Entries'];
      const expense = financeRecord_('GIFT_EXPENSE', giftCategory, batchCost_(combinedCost), batchCost_(combinedCost), 'Non-cash',
        customerSummary.name + (giftReason ? ' · ' + giftReason : ''), number, giftRequestId, userEmail, date, { cash: 0, bank: 0, unallocated: 0 });
      expense['Paid Amount'] = 0;
      plans.push({ title: finance.title, table: finance, rowNumber: nextFreeRow_(finance), record: expense });
      affected.push('Finance Entries');
    }
    writeRecords_(config, plans, affected, cellPlans);
    const paymentBreakdown = paymentParts.reduce(function (map, payment) { map[payment.method] = (map[payment.method] || 0) + payment.amount; return map; }, {});
    return { invoiceNumber: number, customer: customerSummary, items: resolvedLines, subtotal: subtotal, discount: billDiscount, miscellaneousExtra: miscellaneousExtra, total: total, paid: amountReceived, due: due, paymentMode: savedPaymentMode === 'Credit' ? 'Credit' : paymentMode === 'Split' ? 'Split' : paymentMethod, paymentBreakdown: paymentBreakdown, pdfUrl: '' };
  } catch (error) {
    throw error;
  }
}

function getTable_(config, title) {
  return getTables_(config, [title])[title];
}

/** Read multiple Shop tabs with one metadata request and one Sheets batchGet. */
function getTables_(config, requestedTitles) {
  const titles = Array.from(new Set(requestedTitles));
  titles.forEach(function (title) {
    if (!APP.sheets[title]) throw apiError_('Unsupported sheet tab: ' + title, 500);
    if (title === 'Stock Adjustments') ensureStockAdjustmentsSheet_(config);
    if (title === 'Inventory Batches' || title === 'Price History' || title === 'Finance Entries') ensureInventoryLedgerSheet_(config, title);
    if (title === 'Sales Returns') ensureSalesReturnsSheet_(config);
    if (title === 'Inventory') {
      ensureSalesReturnsSheet_(config);
      ensureStockAdjustmentsSheet_(config);
      ensureColumns_(config, title, ['Availability', 'Fractional Quantity', 'Unit', 'Pricing Unit', 'Size / Variant', 'Gender', 'Date Added', 'Last Purchase Rate', 'Last Base Selling Price', 'Last Adjusted Selling Price']);
    }
    if (title === 'Sales Invoices' || title === 'Sales Items') ensureColumn_(config, title, 'Status');
  });

  const spreadsheet = Sheets.Spreadsheets.get(config.spreadsheetId, { fields: 'sheets(properties(sheetId,title))' });
  const propertiesByTitle = {};
  (spreadsheet.sheets || []).forEach(function (sheet) { propertiesByTitle[sheet.properties.title] = sheet.properties; });
  const ranges = titles.map(function (title) {
    if (!propertiesByTitle[title]) throw apiError_("Required tab '" + title + "' is missing from Shop.", 500);
    return "'" + title.replace(/'/g, "''") + "'!A1:Z" + APP.maxRows;
  });
  const batch = Sheets.Spreadsheets.Values.batchGet(config.spreadsheetId, {
    ranges: ranges,
    valueRenderOption: 'UNFORMATTED_VALUE',
  });
  const result = {};
  titles.forEach(function (title, tableIndex) {
    const values = ((batch.valueRanges || [])[tableIndex] || {}).values || [];
    const headers = (values[0] || []).map(String);
    const missing = APP.sheets[title].filter(function (header) { return headers.indexOf(header) < 0; });
    if (missing.length) throw apiError_('Tab ' + title + ' is missing columns: ' + missing.join(', '), 500);
    const rows = [];
    for (let index = 1; index < APP.maxRows; index += 1) {
      const valuesRow = values[index] || [];
      const row = { _rowNumber: index + 1 };
      headers.forEach(function (header, column) { row[header] = valuesRow[column] === undefined ? '' : valuesRow[column]; });
      if (String(row[APP.primaryKey[title]] || '').trim()) rows.push(row);
    }
    result[title] = {
      sheetId: propertiesByTitle[title].sheetId,
      spreadsheetId: config.spreadsheetId,
      headers: headers,
      rows: rows,
      title: title,
    };
  });
  return result;
}

function nextFreeRow_(table) {
  const occupied = new Set(table.rows.map(function (row) { return row._rowNumber; }));
  for (let rowNumber = 2; rowNumber <= APP.maxRows; rowNumber += 1) if (!occupied.has(rowNumber)) return rowNumber;
  throw apiError_('Tab has reached its current 1,000-row limit.', 409);
}

function nextFreeRows_(table, count) {
  const occupied = new Set(table.rows.map(function (row) { return row._rowNumber; }));
  const available = [];
  for (let rowNumber = 2; rowNumber <= APP.maxRows && available.length < count; rowNumber += 1) {
    if (!occupied.has(rowNumber)) available.push(rowNumber);
  }
  if (available.length !== count) throw apiError_('There is not enough room for all bill items. Ask the manager to make space in Sales Items.', 409);
  return available;
}

function writeRecords_(config, rowPlans, affectedTables, cellPlans) {
  // Refill formulas only in rows written by this transaction. Rewriting every
  // formula row on every sale makes Sheets recalculate the whole workbook and
  // needlessly delays the bill response. Existing formulas recalculate from
  // the changed cells automatically.
  const requests = [];
  rowPlans.forEach(function (plan) {
    requests.push.apply(requests, updateRowRequest_(plan.table, plan.rowNumber, plan.record));
    const formulas = formulasForRow_(plan.title, plan.rowNumber, plan.table.headers);
    Object.keys(formulas).forEach(function (header) {
      const columnIndex = plan.table.headers.indexOf(header);
      if (columnIndex < 0 || (header === 'COGS' && Object.prototype.hasOwnProperty.call(plan.record, header)) || (header === 'Gross Profit' && Object.prototype.hasOwnProperty.call(plan.record, header))) return;
      requests.push({
        updateCells: {
          range: { sheetId: plan.table.sheetId, startRowIndex: plan.rowNumber - 1, endRowIndex: plan.rowNumber, startColumnIndex: columnIndex, endColumnIndex: columnIndex + 1 },
          rows: [{ values: [{ userEnteredValue: { formulaValue: formulas[header] } }] }],
          fields: 'userEnteredValue',
        },
      });
    });
  });
  (cellPlans || []).forEach(function (plan) {
    const columnIndex = plan.table.headers.indexOf(plan.header);
    if (columnIndex < 0) throw apiError_('Shop is missing the ' + plan.header + ' column.', 500);
    requests.push(updateCellsRequest_(plan.table, plan.rowNumber, columnIndex, columnIndex + 1, [{ userEnteredValue: plan.formula ? { formulaValue: plan.formula } : cellValue_(plan.value) }]));
  });
  if (requests.length) Sheets.Spreadsheets.batchUpdate({ requests: requests }, config.spreadsheetId);
}

function updateRowRequest_(table, rowNumber, record) {
  const values = table.headers.map(function () { return { userEnteredValue: { stringValue: '' } }; });
  Object.keys(record).forEach(function (header) {
    const index = table.headers.indexOf(header);
    if (index >= 0) values[index] = { userEnteredValue: cellValue_(record[header]) };
  });
  // Inventory's QR Code cell contains a spilling MAP formula. Never write into
  // the spill range; updating the SKU lets that formula produce the new QR.
  const qrIndex = table.title === 'Inventory' ? table.headers.indexOf('QR Code') : -1;
  if (qrIndex >= 0) {
    const requests = [];
    if (qrIndex > 0) requests.push(updateCellsRequest_(table, rowNumber, 0, qrIndex, values.slice(0, qrIndex)));
    if (qrIndex + 1 < table.headers.length) requests.push(updateCellsRequest_(table, rowNumber, qrIndex + 1, table.headers.length, values.slice(qrIndex + 1)));
    return requests;
  }
  return [updateCellsRequest_(table, rowNumber, 0, table.headers.length, values)];
}

function updateCellsRequest_(table, rowNumber, startColumnIndex, endColumnIndex, values) {
  return {
    updateCells: {
      range: { sheetId: table.sheetId, startRowIndex: rowNumber - 1, endRowIndex: rowNumber, startColumnIndex: startColumnIndex, endColumnIndex: endColumnIndex },
      rows: [{ values: values }],
      fields: 'userEnteredValue',
    },
  };
}

function formulasForRow_(title, row, headers) {
  if (title === 'Inventory') {
    const cell = function(header) { return inventoryCell_(row, headers, header); };
    const sku = cell('SKU');
    const stock = cell('Current Stock');
    const reorder = cell('Reorder Level');
    const mapped = columnLetter_(APP.sheets['Purchase Items'].indexOf('Mapped Existing Stock') + 1);
    return {
      'Purchased Qty': `=IF(${sku}="","",SUMIFS('Purchase Items'!$F$2:$F$1000,'Purchase Items'!$C$2:$C$1000,${sku},'Purchase Items'!$${mapped}$2:$${mapped}$1000,"<>MAPPED"))`,
      'Sold Qty': `=IF(${sku}="","",SUMIFS('Sales Items'!$F$2:$F$1000,'Sales Items'!$C$2:$C$1000,${sku},'Sales Items'!$L$2:$L$1000,"<>VOIDED")-SUMIFS('Sales Returns'!$J$2:$J$1000,'Sales Returns'!$H$2:$H$1000,${sku},'Sales Returns'!$U$2:$U$1000,"<>VOIDED"))`,
      'Current Stock': `=IF(${sku}="","",${cell('Opening Stock')}+${cell('Purchased Qty')}-${cell('Sold Qty')}+SUMIFS('Stock Adjustments'!$D$2:$D$1000,'Stock Adjustments'!$C$2:$C$1000,${sku}))`,
      'Stock Value': batchStockValueFormula_(row, headers),
      'Stock Status': `=IF(${sku}="","",IF(${stock}<=0,"Out of Stock",IF(${stock}<=${reorder},"Low Stock","OK")))`,
    };
  }
  if (title === 'Customers') return {
    'Total Orders': '=IF(A' + row + '="","",COUNTIFS(\'Sales Invoices\'!$C$2:$C$1000,A' + row + ',\'Sales Invoices\'!$K$2:$K$1000,"<>VOIDED"))',
    'Total Spent': '=IF(A' + row + '="","",SUMIFS(\'Sales Invoices\'!$F$2:$F$1000,\'Sales Invoices\'!$C$2:$C$1000,A' + row + ',\'Sales Invoices\'!$K$2:$K$1000,"<>VOIDED"))',
    'Last Purchase Date': '=IF(A' + row + '="","",IF(COUNTIFS(\'Sales Invoices\'!$C$2:$C$1000,A' + row + ',\'Sales Invoices\'!$K$2:$K$1000,"<>VOIDED")=0,"",MAXIFS(\'Sales Invoices\'!$B$2:$B$1000,\'Sales Invoices\'!$C$2:$C$1000,A' + row + ',\'Sales Invoices\'!$K$2:$K$1000,"<>VOIDED")))',
  };
  if (title === 'Sales Invoices') {
    const miscellaneousExtraIndex = (headers || []).indexOf('Miscellaneous Extra');
    const miscellaneousExtraColumn = miscellaneousExtraIndex >= 0 ? columnLetter_(miscellaneousExtraIndex + 1) : '';
    const miscellaneousExtraFormula = miscellaneousExtraColumn ? '+IFERROR(' + miscellaneousExtraColumn + row + ',0)' : '';
    return {
    'Customer Name': '=IF(C' + row + '="","",IFERROR(VLOOKUP(C' + row + ',Customers!$A$2:$I$1000,2,FALSE),""))',
    Items: '=IF(A' + row + '="","",COUNTIFS(\'Sales Items\'!$A$2:$A$1000,A' + row + ',\'Sales Items\'!$L$2:$L$1000,"<>VOIDED"))',
    'Invoice Total': '=IF(A' + row + '="","",SUMIFS(\'Sales Items\'!$I$2:$I$1000,\'Sales Items\'!$A$2:$A$1000,A' + row + ',\'Sales Items\'!$L$2:$L$1000,"<>VOIDED")' + miscellaneousExtraFormula + '-SUMIFS(\'Sales Returns\'!$O$2:$O$1000,\'Sales Returns\'!$C$2:$C$1000,A' + row + ',\'Sales Returns\'!$U$2:$U$1000,"<>VOIDED"))',
    'Gross Profit': '=IF(A' + row + '="","",SUMIFS(\'Sales Items\'!$K$2:$K$1000,\'Sales Items\'!$A$2:$A$1000,A' + row + ',\'Sales Items\'!$L$2:$L$1000,"<>VOIDED"))',
    };
  }
  if (title === 'Sales Items') return {
    Date: '=IF(A' + row + '="","",IFERROR(VLOOKUP(A' + row + ',\'Sales Invoices\'!$A$2:$H$1000,2,FALSE),""))',
    'Product Name': '=IF(C' + row + '="","",IFERROR(VLOOKUP(C' + row + ',Inventory!$A$2:$M$1000,2,FALSE),""))',
    Category: '=IF(C' + row + '="","",IFERROR(VLOOKUP(C' + row + ',Inventory!$A$2:$M$1000,3,FALSE),""))',
    'Line Total': '=IF(OR(C' + row + '="",F' + row + '=""),"",ROUND(MAX(0,IF(AND(N' + row + '<>"",N' + row + '<>M' + row + '),O' + row + ',F' + row + ')*G' + row + '-H' + row + '),0))',
    COGS: '=IF(OR(C' + row + '="",F' + row + '=""),"",IF(AND(N' + row + '<>"",N' + row + '<>M' + row + '),O' + row + ',F' + row + ')*IFERROR(VLOOKUP(C' + row + ',Inventory!$A$2:$M$1000,5,FALSE),0))',
    'Gross Profit': '=IF(OR(C' + row + '="",F' + row + '=""),"",I' + row + '-J' + row + ')',
  };
  return {};
}

function columnLetter_(columnNumber) {
  let result = '';
  while (columnNumber > 0) {
    const remainder = (columnNumber - 1) % 26;
    result = String.fromCharCode(65 + remainder) + result;
    columnNumber = Math.floor((columnNumber - 1) / 26);
  }
  return result;
}

function buildInvoicePdf_(invoice, customer, lines) {
  const escape = function (value) { return String(value == null ? '' : value).replace(/[&<>"']/g, function (char) { return ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[char]; }); };
  const money = function (value) {
    const parts = Number(value || 0).toFixed(2).split('.');
    const lastThree = parts[0].slice(-3);
    const otherDigits = parts[0].slice(0, -3).replace(/\B(?=(\d{2})+(?!\d))/g, ',');
    return '₹' + (otherDigits ? otherDigits + ',' : '') + lastThree + '.' + parts[1];
  };
  const gift = invoice.paymentMode === 'Gift';
  const status = gift ? 'GIFT' : invoice.due > 0 ? 'DUE' : 'PAID';
  const statusColor = invoice.due > 0 ? '#a95b25' : '#32815c';
  const monthNames = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December'];
  const dateParts = String(invoice.date || '').split('-');
  const dateLabel = dateParts.length === 3 && Number(dateParts[1]) >= 1 && Number(dateParts[1]) <= 12
    ? Number(dateParts[2]) + ' ' + monthNames[Number(dateParts[1]) - 1] + ' ' + dateParts[0]
    : String(invoice.date || '');
  const bodyRows = lines.map(function (line) {
    const unit = normalizedProductUnit_(line.unit, line.fractionalQuantity);
    const quantityUnit = unit === 'KG' ? ' kg' : unit === 'METRE' ? ' m' : ' pcs';
    const pricedMeasure = normalizedPricingUnit_(line.pricingUnit) || unit;
    const quantityLabel = pricedMeasure !== unit ? Number(line.quantity) + quantityUnit + ' · ' + Number(line.measureQuantity) + (pricedMeasure === 'KG' ? ' kg' : pricedMeasure === 'METRE' ? ' m' : ' pcs') : Number(line.quantity) + quantityUnit;
    const priceUnit = pricedMeasure === 'PIECE' ? ' each' : ' / ' + (pricedMeasure === 'KG' ? 'kg' : 'm');
    return '<tr><td class="item">' + escape(line.name) + '</td><td class="sku">' + escape(line.sku || '') + '</td><td class="num">' + quantityLabel + '</td><td class="num">' + money(line.unitPrice) + priceUnit + '</td><td class="num">' + money(line.lineTotal) + '</td></tr>';
  }).join('');
  const logo = '<svg class="brand-mark" viewBox="0 0 100 74" role="img" aria-label="Avani Suto logo"><path fill="#102f50" d="M8 67 38 8c3-6 10-6 13 0l26 59H60L43 28 24 67Z"/><path fill="#df713f" d="m44 7 8 1 28 59H65L49 32 39 51 31 55Z"/><path fill="#102f50" d="M22 47 63 39l7 12-54 9Z"/><path fill="#df713f" d="M66 58h15l4 8H70Z"/></svg>';
  const html = '<!doctype html><html><head><meta charset="utf-8"><style>' +
    '@page{size:A5 portrait;margin:12mm 14mm 20mm}html{-webkit-print-color-adjust:exact;print-color-adjust:exact}*{box-sizing:border-box}body{font-family:Arial,sans-serif;color:#1d2936;font-size:10pt;margin:0}.invoice{position:relative;z-index:1;min-height:170mm}.top{display:flex;justify-content:space-between;align-items:flex-start;min-height:26mm}.brand{width:42%;text-align:center}.brand-mark{display:block;width:28mm;height:20mm;margin:0 auto 1mm}.brand-name{font-family:Georgia,serif;font-size:13pt;letter-spacing:1.1px;color:#102f50}.number{text-align:right;padding-top:2mm}.number-label{font-size:9pt;font-weight:bold;color:#596574;letter-spacing:.5px}.number-value{font-size:12pt;margin-top:2mm;white-space:nowrap}.title{font-family:Georgia,serif;color:#102f50;font-size:43pt;line-height:1;font-weight:bold;margin:1mm 0 3mm;letter-spacing:.3px}.date{display:flex;gap:10px;font-size:11pt;margin:0 0 6mm}.date b{font-weight:bold}.parties{display:flex;gap:10mm;margin-bottom:5mm}.party{width:50%;line-height:1.3}.party h2{font-size:12pt;margin:0 0 1mm;color:#202a35}.party .name{font-size:11pt;margin:0 0 1mm}.party .details{font-size:10pt;color:#556170;margin:0}.items{width:100%;border-collapse:collapse;table-layout:fixed;margin:0 0 2mm}.items th{background:#e9edef;font-weight:bold;text-align:left;padding:2mm 2.5mm;font-size:10pt}.items td{padding:4mm 2.5mm;border-bottom:1px solid #d1d8dd;font-size:10pt;vertical-align:middle}.items .item{width:29%;overflow-wrap:anywhere;font-weight:bold}.items .sku{width:18%;font-size:10pt;font-weight:normal;overflow-wrap:anywhere}.items .qty{width:14%}.items .price{width:21%}.items .amount{width:18%}.num{text-align:right;white-space:nowrap}.total-row{display:flex;justify-content:flex-end;align-items:center;gap:12mm;border-bottom:1px solid #cbd3da;padding:1.5mm 2mm;font-size:10.5pt;font-weight:bold}.total-row strong{color:#102f50;font-size:13pt}.total-row.final{padding:2mm 2mm 2.5mm;font-size:13pt}.total-row.final strong{font-size:16pt}.payment{display:flex;justify-content:space-between;align-items:center;position:relative;padding:4mm 0 1mm;min-height:23mm}.payment-details{line-height:1.65;font-size:10.5pt}.payment-details b{display:inline-block;min-width:34mm}.stamp{border:2px solid ' + statusColor + ';border-radius:5px;color:' + statusColor + ';font-size:18pt;font-weight:bold;letter-spacing:1.5px;padding:1mm 5mm;transform:rotate(-10deg);margin-right:3mm}.thanks{font-size:10pt;color:#566372;margin-top:4mm}.footer-wave{position:absolute;left:-14mm;bottom:-20mm;width:148mm;height:25mm;z-index:-1}.items thead{display:table-header-group}.items tr{page-break-inside:avoid;break-inside:avoid}.total-row,.payment,.thanks{page-break-inside:avoid;break-inside:avoid}' +
    '</style></head><body><main class="invoice">' +
    '<header class="top"><div class="brand">' + logo + '<div class="brand-name">AVANI SUTO</div></div><div class="number"><div class="number-label">INVOICE NO.</div><div class="number-value">' + escape(invoice.number) + '</div></div></header>' +
    '<h1 class="title">' + (gift ? 'GIFT BILL' : 'INVOICE') + '</h1><p class="date"><b>Date</b><span>' + escape(dateLabel) + '</span></p>' +
    '<section class="parties"><div class="party"><h2>Billed to</h2><p class="name">' + escape(customer.name || 'Walk-in customer') + '</p><p class="details">' + escape(customer.phone || '') + '</p></div><div class="party"><h2>From</h2><p class="name"><b>Avani Suto</b></p><p class="details">Main Road, Ward No 11<br>Simri Bakhtiarpur<br>Saharsa-852127, Bihar</p></div></section>' +
    '<table class="items"><thead><tr><th class="item">Item</th><th class="sku">SKU</th><th class="qty num">Quantity</th><th class="price num">Price</th><th class="amount num">Amount</th></tr></thead><tbody>' + bodyRows + '</tbody></table>' +
    (invoice.discount > 0 || invoice.miscellaneousExtra > 0 ? '<div class="total-row"><span>Subtotal</span><strong>' + money(invoice.subtotal) + '</strong></div>' + (invoice.discount > 0 ? '<div class="total-row"><span>Discount</span><strong>− ' + money(invoice.discount) + '</strong></div>' : '') + (invoice.miscellaneousExtra > 0 ? '<div class="total-row"><span>Miscellaneous extra</span><strong>+ ' + money(invoice.miscellaneousExtra) + '</strong></div>' : '') : '') +
    '<div class="total-row final"><span>Total</span><strong>' + money(invoice.total) + '</strong></div>' +
    (gift ? '<section class="payment"><div class="payment-details"><div><b>Gift category</b> ' + escape(invoice.giftCategory) + '</div><div><b>Amount payable</b> ' + money(0) + '</div></div><div class="stamp">GIFT</div></section>' :
      '<section class="payment"><div class="payment-details"><div><b>Payment method</b> ' + escape(invoice.paymentMode) + '</div><div><b>Amount paid</b> ' + money(invoice.paid) + '</div><div><b>Balance due</b> ' + money(invoice.due) + '</div></div><div class="stamp">' + status + '</div></section>') +
    '<p class="thanks">Thank you for shopping with Avani Suto.</p><svg class="footer-wave" viewBox="0 0 600 110" preserveAspectRatio="none" aria-hidden="true"><path fill="#e3e8eb" d="M0 45C125 21 208 22 317 44c112 23 191 27 283-18v84H0Z"/><path fill="#102f50" d="M0 81c123-45 262-53 388-38 84 10 149 1 212-43v110H0Z"/></svg></main></body></html>';
  return HtmlService.createHtmlOutput(html).getBlob().getAs(MimeType.PDF).setName(invoice.number + '.pdf');
}

function shareInvoice_(fileId, authorizedEmails) {
  const ownerEmail = String(Session.getEffectiveUser().getEmail() || '').trim().toLowerCase();
  authorizedEmails.forEach(function (email) {
    if (email === ownerEmail) return;
    try {
      Drive.Permissions.create({ type: 'user', role: 'reader', emailAddress: email }, fileId, { sendNotificationEmail: false });
    } catch (error) {
      // The owner may already have access; permission failures for other staff
      // must not silently make the invoice public.
      if (!String(error && error.message || error).toLowerCase().includes('already')) throw error;
    }
  });
}

function mapCustomer_(row) {
  return { id: String(row['Customer ID'] || ''), name: String(row['Customer Name'] || ''), phone: String(row.Phone || ''), email: String(row.Email || ''), customerType: String(row['Customer Type'] || 'Retail') };
}

function normalizedPhone_(value) {
  const digits = String(value || '').replace(/\D/g, '');
  return digits.length === 12 && digits.indexOf('91') === 0 ? digits.slice(-10) : digits;
}

function newId_(prefix) { return prefix + '-' + Utilities.getUuid().replace(/-/g, '').slice(0, 10).toUpperCase(); }

function invoiceNumber_() {
  const date = Utilities.formatDate(new Date(), APP.timeZone, 'yyyyMMdd');
  return 'INV-' + date + '-' + Utilities.getUuid().slice(0, 6).toUpperCase();
}

function dateSerial_(isoDate) {
  const parts = isoDate.split('-').map(Number);
  return (Date.UTC(parts[0], parts[1] - 1, parts[2]) - Date.UTC(1899, 11, 30)) / 86400000;
}

function productDateAdded_(value) {
  if (value instanceof Date) return Utilities.formatDate(value, APP.timeZone, 'yyyy-MM-dd');
  if (typeof value === 'number' && Number.isFinite(value)) {
    const date = new Date(Date.UTC(1899, 11, 30) + Math.floor(value) * 86400000);
    return Utilities.formatDate(date, APP.timeZone, 'yyyy-MM-dd');
  }
  return String(value || '').trim().slice(0, 10);
}

function cellValue_(value) {
  if (typeof value === 'number' && Number.isFinite(value)) return { numberValue: value };
  if (typeof value === 'boolean') return { boolValue: value };
  return { stringValue: String(value == null ? '' : value) };
}

function withWriteLock_(callback) {
  const lock = LockService.getScriptLock();
  if (!lock.tryLock(20000)) throw apiError_('Another sale is being saved. Please try again in a moment.', 409);
  try { return callback(); } finally { lock.releaseLock(); }
}

function apiError_(message, status) {
  const error = new Error(message);
  error.apiMessage = message;
  error.status = status || 400;
  return error;
}

function json_(value) {
  return ContentService.createTextOutput(JSON.stringify(value)).setMimeType(ContentService.MimeType.JSON);
}
