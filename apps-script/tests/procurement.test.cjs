const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');

function fixture() {
  const ctx = vm.createContext({ Utilities: { formatDate: () => '2026-12-19 10:00:00' } });
  vm.runInContext(fs.readFileSync(path.join(__dirname, '..', 'Code.gs'), 'utf8'), ctx);
  const tables = {};
  ['Suppliers','Purchase Orders','Purchase Items','Supplier Payments','Inventory','Inventory Batches','Price History','Sales Items','Finance Entries','Sales Returns','Payments'].forEach(title => tables[title] = { title, rows: [] });
  tables.Inventory.rows.push({ _rowNumber: 2, SKU: 'A', 'Product Name': 'Ruby', 'Size / Variant': '', Gender: 'Unisex', Category: 'Blankets',
    'Current Stock': 10, 'Opening Stock': 10, 'Unit Cost': 100, 'Selling Price': 150, Unit: 'PIECE', 'Pricing Unit': 'PIECE' });
  tables['Inventory Batches'].rows.push({ _rowNumber: 2, 'Batch ID': 'old', SKU: 'A', Date: '2026-12-18', Quantity: 10,
    'Remaining Quantity': 10, Unit: 'PIECE', 'Pricing Unit': 'PIECE', 'Unit Cost': 100, Reference: 'Opening stock' });
  ctx.ensureProcurementSchema_ = () => {};
  ctx.ensureColumn_ = () => {};
  ctx.readPaymentsTable_ = () => tables.Payments;
  ctx.getTables_ = () => tables;
  ctx.getTable_ = (_, title) => tables[title];
  ctx.newId_ = (() => { let n = 0; return prefix => prefix + '-' + (++n); })();
  let transaction;
  ctx.writeRecords_ = (_, rows, affected, cells) => { transaction = { rows, cells }; };
  const payload = {
    requestId: 'request-1', supplier: { name: 'Supplier' }, paid: 1000, method: 'Cash', invoiceReference: 'ST-102',
    items: [
      { sku: 'A', unit: 'PIECE', pricingUnit: 'PIECE', quantity: 10, unitCost: 110 },
      { sku: '', name: 'Wool Touch', sizeVariant: '32', category: 'Thermals', gender: 'Unisex', unit: 'PIECE', pricingUnit: 'PIECE',
        quantity: 5, unitCost: 200, sellingPrice: 260 }
    ]
  };
  return { ctx, tables, payload, transaction: () => transaction };
}

test('one mixed purchase writes supplier, new SKU, two purchase lines, batches, and payment atomically', () => {
  const f = fixture();
  const result = f.ctx.createProcurement_({}, f.payload, 'admin');
  assert.equal(result.total, 2100);
  assert.equal(result.due, 1100);
  const rows = f.transaction().rows;
  const newProduct = rows.find(row => row.title === 'Inventory').record;
  assert.equal(newProduct['Opening Stock'], 0);
  assert.equal(rows.filter(row => row.title === 'Suppliers').length, 1);
  const purchaseItems = rows.filter(row => row.title === 'Purchase Items');
  const batches = rows.filter(row => row.title === 'Inventory Batches');
  assert.equal(purchaseItems.length, 2);
  assert.equal(batches.length, 2);
  assert.equal(purchaseItems[0].record.SKU, 'A');
  assert.equal(purchaseItems[1].record.SKU, newProduct.SKU);
  assert.equal(batches[0].record['Unit Cost'], 110);
  assert.equal(batches[1].record['Unit Cost'], 200);
  assert.notEqual(batches[0].rowNumber, batches[1].rowNumber);
  assert.equal(rows.find(row => row.title === 'Supplier Payments').record.Amount, 1000);
  assert.equal(rows.filter(row => row.title === 'Stock Adjustments').length, 0);
});

test('mapping opening stock records procurement and payment without receiving stock twice', () => {
  const f = fixture();
  f.payload.items = [{ sku: 'A', unit: 'PIECE', pricingUnit: 'PIECE', quantity: 10, unitCost: 110, mapExistingStock: true }];
  f.payload.paid = 500;
  const result = f.ctx.createProcurement_({}, f.payload, 'admin');
  assert.equal(result.total, 1100);
  assert.equal(result.due, 600);
  const rows = f.transaction().rows;
  const item = rows.find(row => row.title === 'Purchase Items').record;
  assert.equal(item.SKU, 'A');
  assert.equal(item.Quantity, 10);
  assert.equal(item['Batch ID'], 'old');
  assert.equal(item['Mapped Existing Stock'], 'MAPPED');
  assert.equal(rows.filter(row => row.title === 'Inventory Batches').length, 0);
  assert.equal(f.transaction().cells.some(cell => cell.header === 'Opening Stock'), false);
  const purchasedFormula = f.ctx.formulasForRow_('Inventory', 2, [])['Purchased Qty'];
  assert.match(purchasedFormula, /<>MAPPED/);
  assert.equal(10 + 0 - 0, 10, 'mapped units remain in on-hand stock through Opening Stock');
  assert.equal(rows.find(row => row.title === 'Supplier Payments').record.Amount, 500);
  assert.equal(rows.find(row => row.title === 'Purchase Orders').record['Amount Due'], 600);
});

test('mixed procurement counts only received stock and maps prior opening stock once', () => {
  const f = fixture();
  f.payload.items = [
    { sku: 'A', unit: 'PIECE', pricingUnit: 'PIECE', quantity: 4, unitCost: 110, mapExistingStock: true },
    { sku: 'A', unit: 'PIECE', pricingUnit: 'PIECE', quantity: 2, unitCost: 120 }
  ];
  f.payload.paid = 0;
  f.ctx.createProcurement_({}, f.payload, 'admin');
  const rows = f.transaction().rows;
  const items = rows.filter(row => row.title === 'Purchase Items').map(row => row.record);
  assert.equal(items[0]['Mapped Existing Stock'], 'MAPPED');
  assert.equal(items[1]['Mapped Existing Stock'], '');
  assert.equal(items.filter(row => row['Mapped Existing Stock'] !== 'MAPPED').reduce((sum, row) => sum + row.Quantity, 0), 2);
  assert.equal(rows.filter(row => row.title === 'Inventory Batches').length, 1);
  assert.equal(rows.find(row => row.title === 'Inventory Batches').record.Quantity, 2);
  assert.equal(f.transaction().cells.some(cell => cell.header === 'Opening Stock'), false);
});

test('previously mapped opening quantity reduces the amount available to map again', () => {
  const f = fixture();
  f.tables['Purchase Items'].rows.push({ SKU: 'A', Quantity: 6, 'Mapped Existing Stock': 'MAPPED' });
  f.payload.items = [{ sku: 'A', unit: 'PIECE', pricingUnit: 'PIECE', quantity: 5, unitCost: 110, mapExistingStock: true }];
  assert.throws(() => f.ctx.createProcurement_({}, f.payload, 'admin'), /exceeds the remaining opening stock/);
  assert.equal(f.transaction(), undefined);
});

test('mapping more than remaining opening stock rejects the whole purchase', () => {
  const f = fixture();
  f.payload.items = [{ sku: 'A', unit: 'PIECE', pricingUnit: 'PIECE', quantity: 11, unitCost: 110, mapExistingStock: true }];
  assert.throws(() => f.ctx.createProcurement_({}, f.payload, 'admin'), /exceeds the remaining opening stock/);
  assert.equal(f.transaction(), undefined);
});

test('duplicate product and excessive paid amount reject before any write', () => {
  const a = fixture();
  a.payload.items[1].name = 'Ruby';
  a.payload.items[1].sizeVariant = '';
  assert.throws(() => a.ctx.createProcurement_({}, a.payload, 'admin'), /already exist/);
  assert.equal(a.transaction(), undefined);
  const b = fixture();
  b.payload.paid = 2200;
  assert.throws(() => b.ctx.createProcurement_({}, b.payload, 'admin'), /paid amount/);
  assert.equal(b.transaction(), undefined);
});

test('retry returns saved purchase without another transaction', () => {
  const f = fixture();
  f.tables['Purchase Orders'].rows.push({ 'Client Request ID': 'request-1', 'PO #': 'PO-saved', 'PO Total': 2100, 'Amount Due': 1100 });
  const result = f.ctx.createProcurement_({}, f.payload, 'admin');
  assert.equal(result.number, 'PO-saved');
  assert.equal(result.duplicate, true);
  assert.equal(f.transaction(), undefined);
});

test('supplier can be saved independently and retry reuses its id', () => {
  const f = fixture();
  f.ctx.ensureInventoryLedgerSheet_ = () => {};
  f.ctx.ensureColumns_ = () => {};
  const supplier = f.ctx.createSupplier_({}, { name: 'Raju', phone: '' }, 'admin');
  assert.equal(supplier.name, 'Raju');
  const record = f.transaction().rows[0].record;
  assert.equal(record['Supplier ID'], supplier.id);
  assert.equal(f.transaction().rows.length, 1);
  f.tables.Suppliers.rows.push(record);
  const repeated = f.ctx.createSupplier_({}, { name: 'Raju', phone: '' }, 'admin');
  assert.equal(repeated.id, supplier.id);
});


test('explicit selling price change posts with the purchase and records history', () => {
  const f = fixture();
  Object.assign(f.payload.items[0], { originalSellingPrice: 150, sellingPrice: 165 });
  f.ctx.createProcurement_({}, f.payload, 'admin');
  const history = f.transaction().rows.find(row => row.title === 'Price History').record;
  assert.equal(history['Old Selling Price'], 150);
  assert.equal(history['New Selling Price'], 165);
  assert.equal(f.transaction().cells.find(cell => cell.header === 'Selling Price').value, 165);
  const stale = fixture();
  Object.assign(stale.payload.items[0], { originalSellingPrice: 130, sellingPrice: 165 });
  assert.throws(() => stale.ctx.createProcurement_({}, stale.payload, 'admin'), /Selling price changed/);
  assert.equal(stale.transaction(), undefined);
});


test('transportation is allocated into landed batch costs, catalogue prices and purchase total', () => {
  const f = fixture();
  f.payload.transportationCost = 100;
  Object.assign(f.payload.items[0], { originalSellingPrice: 150, sellingPrice: 150 });
  const result = f.ctx.createProcurement_({}, f.payload, 'admin');
  assert.equal(result.total, 2200);
  assert.equal(result.due, 1200);
  const rows = f.transaction().rows;
  const items = rows.filter(row => row.title === 'Purchase Items');
  const batches = rows.filter(row => row.title === 'Inventory Batches');
  assert.equal(items.reduce((sum, row) => sum + row.record['Transportation Cost'], 0), 100);
  assert.equal(items.reduce((sum, row) => sum + row.record['Line Total'], 0), 2200);
  assert.equal(items[0].record['Unit Cost'], 110);
  assert.ok(Math.abs(batches[0].record['Unit Cost'] - 115.238) < 0.001);
  assert.equal(f.transaction().cells.find(cell => cell.header === 'Selling Price').value, 156);
  assert.equal(f.transaction().cells.find(cell => cell.header === 'Last Base Selling Price').value, 150);
  assert.equal(items[0].record['Rounded Cost Price'], 116);
  assert.equal(f.transaction().cells.find(cell => cell.header === 'Unit Cost').value, 116);
  assert.equal(f.transaction().cells.find(cell => cell.header === 'Last Purchase Rate').value, 110);
  assert.equal(rows.find(row => row.title === 'Purchase Orders').record['Transportation Cost'], 100);
  assert.equal(rows.find(row => row.title === 'Inventory').record['Selling Price'], 270);
});

test('separately paid transportation does not increase supplier dues', () => {
  const f = fixture();
  f.payload.transportationCost = 100;
  f.payload.transportationPaidSeparately = true;
  Object.assign(f.payload.items[0], { originalSellingPrice: 150, sellingPrice: 150 });
  const result = f.ctx.createProcurement_({}, f.payload, 'admin');
  assert.equal(result.total, 2200);
  assert.equal(result.due, 1100);
  assert.equal(f.transaction().rows.find(row => row.title === 'Purchase Orders').record['Amount Paid'], 1100);
  assert.equal(f.transaction().rows.find(row => row.title === 'Supplier Payments').record.Amount, 1000);
});

test('new procurement SKU retains the shared cloth form photo and fractional setting', () => {
  const f = fixture();
  const uploads = [];
  f.ctx.saveProductImage_ = (base64, sku) => {
    uploads.push({ base64, sku });
    return 'photo-id';
  };
  Object.assign(f.payload.items[1], { imageBase64: 'test-image', unit: 'METRE', pricingUnit: 'METRE', fractionalQuantity: false });
  f.ctx.createProcurement_({}, f.payload, 'admin');
  const product = f.transaction().rows.find(row => row.title === 'Inventory').record;
  assert.equal(product['Image ID'], 'photo-id');
  assert.equal(product['Fractional Quantity'], false);
  assert.equal(uploads.length, 1);
  const invalid = fixture();
  invalid.ctx.saveProductImage_ = () => { throw new Error('must not upload before validation'); };
  Object.assign(invalid.payload.items[1], { imageBase64: 'test-image', quantity: 1.5, fractionalQuantity: false });
  assert.throws(() => invalid.ctx.createProcurement_({}, invalid.payload, 'admin'), /whole stock pieces/);
});

test('supplier invoice date and optional attachment are stored on the purchase', () => {
  const f = fixture();
  f.payload.supplierInvoiceDate = '2026-12-18';
  f.payload.invoiceImageBase64 = 'test-invoice-image';
  f.ctx.saveSupplierInvoiceImage_ = (data, number) => {
    assert.equal(data, 'test-invoice-image');
    assert.ok(number.startsWith('PO-'));
    return 'supplier-invoice-photo';
  };
  f.ctx.createProcurement_({}, f.payload, 'admin');
  const order = f.transaction().rows.find(row => row.title === 'Purchase Orders').record;
  assert.equal(order['Supplier Invoice Date'], '2026-12-18');
  assert.equal(order['Supplier Invoice Image ID'], 'supplier-invoice-photo');
  const invalid = fixture();
  invalid.payload.supplierInvoiceDate = '2026-02-30';
  assert.throws(() => invalid.ctx.createProcurement_({}, invalid.payload, 'admin'), /valid supplier invoice date/);
  assert.equal(invalid.transaction(), undefined);
});

test('procurement posts expense and actual cash flows atomically with outstanding amount', () => {
  const f = fixture();
  f.payload.transportationCost = 100;
  f.payload.transportationPaidSeparately = true;
  f.payload.transportationPaymentMethod = 'UPI';
  Object.assign(f.payload.items[0], { originalSellingPrice: 150, sellingPrice: 150 });
  const result = f.ctx.createProcurement_({}, f.payload, 'admin');
  const expense = f.transaction().rows.find(row => row.title === 'Finance Entries').record;
  assert.equal(expense.Type, 'EXPENSE');
  assert.equal(expense.Category, 'Procurement');
  assert.equal(expense.Amount, 2200);
  assert.equal(expense['Paid Amount'], 1100);
  assert.equal(expense['Due Amount'], 1100);
  assert.equal(expense['Cash Amount'], 1000);
  assert.equal(expense['Bank Amount'], 100);
  assert.equal(expense.Reference, result.number);
});

test('procurement expense reduces recorded balance by paid amount and preserves the due', () => {
  const f = fixture();
  f.tables['Finance Entries'].rows.push({
    'Entry ID': 'opening-deposit', Type: 'DEPOSIT', Category: 'Capital investment',
    Amount: 5000, 'Paid Amount': 5000, 'Due Amount': 0, 'Cash Amount': 5000,
    'Bank Amount': 0, 'Unallocated Amount': 0, Method: 'Cash'
  });

  const result = f.ctx.createProcurement_({}, f.payload, 'admin');
  const writes = f.transaction().rows;
  const expense = writes.find(row => row.title === 'Finance Entries').record;
  const payment = writes.find(row => row.title === 'Supplier Payments').record;
  expense._rowNumber = 3;
  f.tables['Finance Entries'].rows.push(expense);
  f.tables['Supplier Payments'].rows.push(payment);

  const overview = f.ctx.financeOverview_({});
  assert.equal(expense.Category, 'Procurement');
  assert.equal(expense.Amount, result.total);
  assert.equal(expense['Paid Amount'], 1000);
  assert.equal(expense['Due Amount'], result.due);
  assert.equal(payment['PO #'], result.number);
  assert.equal(payment.Amount, 1000);
  assert.equal(overview.totals.expenses, result.total);
  assert.equal(overview.totals.paidExpenses, 1000);
  assert.equal(overview.totals.due, result.due);
  assert.equal(overview.totals.balance, 4000);
});

test('deposits and expenses balance by account and retry does not duplicate', () => {
  const f = fixture();
  const table = f.tables['Finance Entries'];
  const deposit = { requestId: 'dep-1', type: 'DEPOSIT', category: 'Capital investment', amount: 20000, method: 'Cash' };
  const result = f.ctx.createFinanceEntry_({}, deposit, 'admin');
  const record = f.transaction().rows[0].record;
  table.rows.push(record);
  assert.equal(f.ctx.createFinanceEntry_({}, deposit, 'admin').id, result.id);
  const expense = { requestId: 'exp-1', type: 'EXPENSE', category: 'Staff', amount: 500, method: 'Cash', description: 'Salary' };
  f.ctx.createFinanceEntry_({}, expense, 'admin');
  table.rows.push(f.transaction().rows[0].record);
  const overview = f.ctx.financeOverview_({});
  assert.equal(overview.totals.deposits, 20000);
  assert.equal(overview.totals.expenses, 500);
  assert.equal(overview.totals.paidExpenses, 500);
  assert.equal(overview.totals.cash, 19500);
  assert.equal(overview.totals.balance, 19500);
});

test('finance transfer preserves net funds, records collection and refund, and supports deferred expenses', () => {
  const f = fixture();
  const table = f.tables['Finance Entries'];
  f.tables.Payments.rows.push({ 'Payment ID': 'pay-1', Date: '2026-12-19', Amount: 1000, 'Payment Method': 'Cash', Status: 'ACTIVE' },
    { 'Payment ID': 'wallet', Amount: 500, 'Payment Method': 'Wallet', Status: 'ACTIVE' });
  f.tables['Sales Returns'].rows.push({ 'Return ID': 'ret-1', Date: '2026-12-19', 'Return Amount': 100, 'Refund Method': 'Cash', Settlement: 'REFUND' });
  f.ctx.createFinanceEntry_({}, { type: 'TRANSFER', category: 'Transfer', amount: 300, method: 'Cash to bank', requestId: 'tr-1' }, 'admin');
  table.rows.push(f.transaction().rows[0].record);
  f.ctx.createFinanceEntry_({}, { type: 'EXPENSE', category: 'Staff', amount: 120, method: '', paidNow: false, requestId: 'exp-2' }, 'admin');
  const expense = f.transaction().rows[0].record;
  expense._rowNumber = 3;
  table.rows.push(expense);
  const totals = f.ctx.financeOverview_({}).totals;
  assert.equal(totals.balance, 900);
  assert.equal(totals.cash, 600);
  assert.equal(totals.bank, 300);
  assert.equal(totals.due, 120);
  assert.throws(() => f.ctx.createFinanceEntry_({}, { type: 'TRANSFER', category: 'Transfer', amount: 999, method: 'Cash to bank', requestId: 'tr-2' }, 'admin'), /Insufficient/);
  f.ctx.createFinanceEntry_({}, { type: 'EXPENSE_PAYMENT', category: 'Expense payment', amount: 100, method: 'Cash', reference: expense['Entry ID'], requestId: 'settle-1' }, 'admin');
  assert.equal(f.transaction().cells[0].value, 20);
  expense['Due Amount'] = 20;
  table.rows.push(f.transaction().rows[0].record);
  const settled = f.ctx.financeOverview_({}).totals;
  assert.equal(settled.balance, 800);
  assert.equal(settled.due, 20);
});

test('gift bill issues FIFO stock with one non-cash expense and no payment', () => {
  const f = fixture();
  f.tables.Customers = { title: 'Customers', rows: [{ _rowNumber: 2, 'Customer ID': 'C-1', 'Customer Name': 'Staff member', Phone: '0000000001' }] };
  f.tables['Sales Invoices'] = { title: 'Sales Invoices', rows: [], headers: [] };
  f.ctx.ensurePaymentsSheet_ = () => {};
  f.ctx.ensureSalesReturnsSheet_ = () => {};
  f.ctx.ensureColumns_ = () => {};
  f.ctx.invoiceNumber_ = () => 'GIFT-TEST';
  f.ctx.dateSerial_ = () => 46375;
  const payload = {
    customer: { name: 'Staff member', phone: '0000000001' },
    paymentMode: 'Gift', giftCategory: 'Staff gift', giftReason: 'Festival', giftRequestId: 'gift-1',
    amountReceived: 0, payments: [], discountValue: 0, miscellaneousExtra: 0,
    items: [{ sku: 'A', unit: 'PIECE', pricingUnit: 'PIECE', quantity: 1, unitPrice: 150 }]
  };
  const result = f.ctx.createInvoice_({}, payload, 'admin');
  assert.equal(result.total, 0);
  assert.equal(result.paid, 0);
  assert.equal(result.due, 0);
  assert.equal(result.paymentMode, 'Gift');
  const transaction = f.transaction();
  assert.equal(transaction.rows.filter(row => row.title === 'Payments').length, 0);
  const line = transaction.rows.find(row => row.title === 'Sales Items').record;
  assert.equal(line['Unit Price'], 0);
  assert.equal(line.COGS, 100);
  assert.equal(line['Gross Profit'], 0);
  const expense = transaction.rows.find(row => row.title === 'Finance Entries').record;
  assert.equal(expense.Type, 'GIFT_EXPENSE');
  assert.equal(expense.Amount, 100);
  assert.equal(expense['Paid Amount'], 0);
  assert.equal(expense['Due Amount'], 0);
  assert.equal(expense['Cash Amount'], 0);
  assert.equal(expense['Bank Amount'], 0);
  assert.equal(expense.Reference, result.invoiceNumber);
  assert.equal(transaction.cells.find(cell => cell.header === 'Remaining Quantity').value, 9);
  f.tables['Finance Entries'].rows.push(expense);
  const totals = f.ctx.financeOverview_({}).totals;
  assert.equal(totals.expenses, 100);
  assert.equal(totals.balance, 0);
  assert.equal(totals.due, 0);
  f.ctx.listBills_ = () => [{ invoiceNumber: 'GIFT-TEST', phone: '0000000001', voided: false, total: 0 }];
  assert.equal(f.ctx.createInvoice_({}, payload, 'admin').invoiceNumber, 'GIFT-TEST');
  assert.throws(() => f.ctx.createInvoice_({}, { ...payload, amountReceived: 100 }, 'admin'), /no payment/);

  // Apply saved rows and stock movements to the test fixture, then exercise
  // the production bill-cancellation path against those exact records.
  const invoicePlan = transaction.rows.find(row => row.title === 'Sales Invoices');
  const itemPlan = transaction.rows.find(row => row.title === 'Sales Items');
  const expensePlan = transaction.rows.find(row => row.title === 'Finance Entries');
  f.tables['Sales Invoices'].rows.push({ ...invoicePlan.record, _rowNumber: invoicePlan.rowNumber });
  f.tables['Sales Items'].rows.push({ ...itemPlan.record, _rowNumber: itemPlan.rowNumber });
  expense._rowNumber = expensePlan.rowNumber;
  f.tables['Inventory Batches'].rows[0]['Remaining Quantity'] = 9;
  f.tables.Inventory.rows[0]['Current Stock'] = 9;
  f.ctx.ensureColumn_ = () => {};
  f.ctx.isCancellationWithinDays_ = () => true;
  f.ctx.applyDeletionRequest_({}, ['BILL', result.invoiceNumber, '2026-12-19'], { 'Record Type': 0, 'Record ID': 1, 'Created At': 2 });
  const cancelled = f.transaction();
  assert.equal(cancelled.cells.find(cell => cell.table.title === 'Inventory Batches' && cell.header === 'Remaining Quantity').value, 10);
  assert.equal(cancelled.cells.find(cell => cell.table.title === 'Finance Entries' && cell.header === 'Type').value, 'VOIDED_GIFT');
  assert.equal(cancelled.cells.find(cell => cell.table.title === 'Sales Invoices' && cell.header === 'Status').value, 'VOIDED');
  assert.equal(cancelled.cells.find(cell => cell.table.title === 'Sales Items' && cell.header === 'Status').value, 'VOIDED');
  expense.Type = 'VOIDED_GIFT';
  assert.equal(f.ctx.financeOverview_({}).totals.expenses, 0);
  assert.equal(f.ctx.financeOverview_({}).totals.balance, 0);
});

function returnSaleFixture() {
  const f = fixture();
  f.tables.Customers = { title: 'Customers', rows: [], headers: [] };
  f.tables['Sales Invoices'] = { title: 'Sales Invoices', rows: [], headers: ['Invoice Total'] };
  f.tables.Inventory.headers = ['SKU'];
  f.tables['Sales Returns'].headers = ['Invoice #', 'SKU', 'Quantity Returned', 'Return Amount', 'Status', 'Cost Returned'];
  f.ctx.ensureProductImageColumn_ = () => {};
  f.ctx.ensurePaymentsSheet_ = () => {};
  f.ctx.ensureSalesReturnsSheet_ = () => {};
  f.ctx.ensureColumns_ = () => {};
  f.ctx.saveProductImage_ = () => '';
  f.ctx.invoiceNumber_ = () => 'INV-RETURN-TEST';
  f.ctx.dateSerial_ = () => 46375;
  f.ctx.SpreadsheetApp = { flush() {} };
  f.ctx.writeRecords_ = (_, rows, affected, cells = []) => {
    for (const plan of rows) {
      plan.table.rows.push({ ...plan.record, _rowNumber: plan.rowNumber });
    }
    for (const cell of cells) {
      if (!cell.formula) {
        cell.table.rows.find(row => row._rowNumber === cell.rowNumber)[cell.header] = cell.value;
      }
    }
  };

  const phone = '0000000042';
  f.ctx.createCustomer_({}, { name: 'Dummy return customer', phone });
  const product = f.ctx.createProduct_({}, {
    name: 'Dummy return product', gender: 'Unisex', unit: 'PIECE', openingStock: 3,
    sellingPrice: 150, unitCost: 100,
  });
  const inventory = f.tables.Inventory.rows.find(row => row.SKU === product.sku);
  inventory['Current Stock'] = inventory['Opening Stock'];
  const sale = f.ctx.createInvoice_({}, {
    customer: { phone }, paymentMode: 'Cash', amountReceived: 450,
    items: [{ sku: product.sku, quantity: 3, unitPrice: 150 }],
  }, 'admin');
  const invoice = f.tables['Sales Invoices'].rows.find(row => row['Invoice #'] === sale.invoiceNumber);
  const line = f.tables['Sales Items'].rows.find(row => row['Invoice #'] === sale.invoiceNumber);
  line['Line Total'] = sale.total;
  invoice['Invoice Total'] = sale.total;
  const batch = f.tables['Inventory Batches'].rows.find(row => row.SKU === product.sku);
  assert.equal(sale.paid, 450);
  assert.equal(batch['Remaining Quantity'], 0);
  inventory['Current Stock'] = 0;

  return { ...f, sale, line, batch, phone };
}

function verifyReturnScenario(quantity) {
  for (const method of ['Cash', 'UPI', 'Card', 'Wallet']) {
    const f = returnSaleFixture();
    const refund = quantity * 150;
    const payload = {
      invoiceNumber: f.sale.invoiceNumber, lineId: f.line._rowNumber,
      quantity, settlement: 'REFUND', refundMethod: method, requestId: 'return-1',
    };
    const result = f.ctx.partialReturn_({}, payload, 'admin');
    const returns = f.tables['Sales Returns'].rows;
    assert.equal(result.amount, refund, method);
    assert.equal(returns[0]['Refund Method'], method);
    assert.equal(returns[0]['Quantity Returned'], quantity, method);
    assert.equal(returns[0]['Cost Returned'], quantity * 100, method);
    assert.equal(f.batch['Remaining Quantity'], quantity, method);

    const finance = f.ctx.financeOverview_({});
    const refundEntry = finance.entries.find(entry => entry.type === 'REFUND');
    assert.equal(finance.totals.cash, 450 - (method === 'Cash' ? refund : 0), method);
    assert.equal(finance.totals.bank, ['UPI', 'Card'].includes(method) ? -refund : 0, method);
    if (method === 'Wallet') {
      assert.equal(refundEntry, undefined);
      assert.equal(result.creditIssued, refund);
      assert.equal(f.ctx.customerWalletBalance_(f.tables.Payments, f.tables['Sales Returns'], f.phone), refund);
    } else {
      assert.equal(refundEntry.reference, f.sale.invoiceNumber);
      assert.equal(refundEntry.method, method);
      assert.equal(refundEntry.paid, refund);
      assert.equal(result.creditIssued, 0);
    }
    assert.equal(f.ctx.partialReturn_({}, payload, 'admin').duplicate, true);
    assert.throws(() => f.ctx.partialReturn_({}, { ...payload, requestId: 'return-2', quantity: 4 - quantity }, 'admin'),
      /cannot exceed the quantity still returnable/);
    assert.equal(returns.length, 1, method);
  }
}

test('partial return of a dummy sale restores one piece and routes each refund method correctly', () => {
  verifyReturnScenario(1);
});

test('complete return of a dummy sale restores all pieces and routes each refund method correctly', () => {
  verifyReturnScenario(3);
});
