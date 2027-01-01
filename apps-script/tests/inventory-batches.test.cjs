const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');

const context = vm.createContext({});
vm.runInContext(fs.readFileSync(path.join(__dirname, '..', 'Code.gs'), 'utf8'), context);
const { allocateFifo_, allocationCost_, sliceBatchAllocations_, restoreBatchAllocations_, ensureOpeningBatch_, batchState_ } = context;
const batch = (id, quantity, cost, unit = 'PIECE', pricingUnit = unit) => ({ id, quantity, remaining: quantity, unit, pricingUnit, unitCost: cost });

test('12 pieces consume 10 at 100 and 2 at 110', () => {
  const batches = [batch('old', 10, 100), batch('new', 10, 110)];
  const allocations = allocateFifo_(batches, 12, 12, 'PIECE', 'PIECE');
  assert.equal(allocationCost_(allocations), 1220);
  assert.deepEqual(batches.map(b => b.remaining), [0, 8]);
  assert.equal(12 * 150 - allocationCost_(allocations), 580);
});

test('measured pieces distribute the actual sale measure across batches', () => {
  const batches = [batch('old', 1, 100, 'PIECE', 'KG'), batch('new', 2, 110, 'PIECE', 'KG')];
  const allocations = allocateFifo_(batches, 2, 9, 'PIECE', 'KG');
  assert.equal(allocationCost_(allocations), 945);
  assert.equal(allocations[0].pricedQuantity, 4.5);
  assert.deepEqual(batches.map(b => b.remaining), [0, 1]);
});

test('partial returns restore original batches without double restoration', () => {
  const batches = [batch('old', 10, 100), batch('new', 10, 110)];
  const allocation = allocateFifo_(batches, 12, 12, 'PIECE', 'PIECE');
  restoreBatchAllocations_(batches, sliceBatchAllocations_(allocation, 0, 9));
  restoreBatchAllocations_(batches, sliceBatchAllocations_(allocation, 9, 3));
  assert.deepEqual(batches.map(b => b.remaining), [10, 10]);
  assert.throws(() => restoreBatchAllocations_(batches, sliceBatchAllocations_(allocation, 0, 1)));
});

test('editing or cancelling a bill releases its allocation and permits reallocation', () => {
  const batches = [batch('old', 10, 100), batch('new', 10, 110)];
  const previous = allocateFifo_(batches, 12, 12, 'PIECE', 'PIECE');
  restoreBatchAllocations_(batches, previous);
  const revised = allocateFifo_(batches, 11, 11, 'PIECE', 'PIECE');
  assert.equal(allocationCost_(revised), 1110);
  assert.deepEqual(batches.map(b => b.remaining), [0, 9]);
});

test('stock and unit mismatches fail rather than invent inventory', () => {
  assert.throws(() => allocateFifo_([batch('old', 1, 100)], 2, 2, 'PIECE', 'PIECE'));
  assert.throws(() => allocateFifo_([batch('old', 1, 100)], 1, 1, 'PIECE', 'KG'));
  assert.throws(() => ensureOpeningBatch_({}, [batch('old', 1, 100)], { 'Current Stock': 2, 'Product Name': 'Test' }));
});

test('batch ordering uses receipt date then row number', () => {
  const row = (id, date, n) => ({ 'Batch ID': id, Date: date, SKU: 'A', Quantity: 1, 'Remaining Quantity': 1, Unit: 'PIECE', 'Pricing Unit': 'PIECE', 'Unit Cost': 100, _rowNumber: n });
  const batches = batchState_({ rows: [row('new', '2026-12-19', 3), row('old', '2026-12-18', 2)] }, 'A');
  assert.equal(batches[0].id, 'old');
});

test('restocking writes the legacy opening snapshot and receipt batch together', () => {
  const ctx = vm.createContext({ Utilities: { formatDate: () => '2026-12-19 10:00:00', getUuid: () => Math.random().toString().slice(2) } });
  vm.runInContext(fs.readFileSync(path.join(__dirname, '..', 'Code.gs'), 'utf8'), ctx);
  const tables = {
    Inventory: { rows: [{ SKU: 'A', 'Product Name': 'Product', 'Current Stock': 10, 'Unit Cost': 100, Unit: 'PIECE', 'Pricing Unit': 'PIECE' }] },
    'Inventory Batches': { title: 'Inventory Batches', rows: [] },
    'Stock Adjustments': { title: 'Stock Adjustments', rows: [] }
  };
  ctx.getTables_ = () => tables;
  ctx.ensureColumn_ = () => {};
  ctx.ensureStockAdjustmentsSheet_ = () => {};
  ctx.newId_ = (() => { let n = 0; return prefix => prefix + '-' + (++n); })();
  let transaction;
  ctx.writeRecords_ = (_, rows, affected, cells) => { transaction = { rows, cells }; };
  ctx.addStockAdjustment_({}, { sku: 'A', quantity: 10, unitCost: 110 }, 'admin');
  const receipts = transaction.rows.filter(r => r.title === 'Inventory Batches');
  assert.equal(receipts.length, 2);
  assert.equal(receipts[0].record['Unit Cost'], 100);
  assert.equal(receipts[1].record['Unit Cost'], 110);
  assert.equal(receipts[1].record.Reference, transaction.rows[0].record['Adjustment ID']);
  assert.notEqual(receipts[0].rowNumber, receipts[1].rowNumber);
});

test('inventory formulas reference stock fields by header instead of confusing unit cost with quantity', () => {
  const row = 66;
  const formulas = context.formulasForRow_('Inventory', row);
  assert.match(formulas['Current Stock'], /I66\+K66-L66\+SUMIFS/);
  assert.match(formulas['Stock Status'], /M66<=0.*M66<=J66/);
  assert.match(formulas['Stock Value'], /AND\(U66<>"",U66<>T66\)/);

  const reordered = ['SKU', 'Opening Stock', 'Purchased Qty', 'Sold Qty', 'Unit Cost',
    'Current Stock', 'Reorder Level', 'Pricing Unit', 'Unit'];
  const moved = context.formulasForRow_('Inventory', row, reordered);
  assert.match(moved['Current Stock'], /B66\+C66-D66\+SUMIFS/);
  assert.match(moved['Stock Status'], /F66<=0.*F66<=G66/);
  assert.match(moved['Stock Value'], /AND\(H66<>"",H66<>I66\)/);
});
