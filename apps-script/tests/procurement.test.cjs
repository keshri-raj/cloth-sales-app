const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');

function fixture() {
  const ctx = vm.createContext({ Utilities: { formatDate: () => '2026-12-19 10:00:00' } });
  vm.runInContext(fs.readFileSync(path.join(__dirname, '..', 'Code.gs'), 'utf8'), ctx);
  const tables = {};
  ['Suppliers','Purchase Orders','Purchase Items','Supplier Payments','Inventory','Inventory Batches'].forEach(title => tables[title] = { title, rows: [] });
  tables.Inventory.rows.push({ _rowNumber: 2, SKU: 'A', 'Product Name': 'Ruby', 'Size / Variant': '', Category: 'Blankets',
    'Current Stock': 10, 'Unit Cost': 100, Unit: 'PIECE', 'Pricing Unit': 'PIECE' });
  tables['Inventory Batches'].rows.push({ _rowNumber: 2, 'Batch ID': 'old', SKU: 'A', Date: '2026-12-18', Quantity: 10,
    'Remaining Quantity': 10, Unit: 'PIECE', 'Pricing Unit': 'PIECE', 'Unit Cost': 100, Reference: 'Opening' });
  ctx.ensureProcurementSchema_ = () => {};
  ctx.getTables_ = () => tables;
  ctx.newId_ = (() => { let n = 0; return prefix => prefix + '-' + (++n); })();
  let transaction;
  ctx.writeRecords_ = (_, rows, affected, cells) => { transaction = { rows, cells }; };
  const payload = {
    requestId: 'request-1', supplier: { name: 'Supplier' }, paid: 1000, method: 'Cash', invoiceReference: 'ST-102',
    items: [
      { sku: 'A', unit: 'PIECE', pricingUnit: 'PIECE', quantity: 10, unitCost: 110 },
      { sku: '', name: 'Wool Touch', sizeVariant: '32', category: 'Thermals', unit: 'PIECE', pricingUnit: 'PIECE',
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
