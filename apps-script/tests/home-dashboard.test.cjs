const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const ctx = vm.createContext({
  Utilities: { formatDate: date => date.toISOString().slice(0, 10) },
});
vm.runInContext(fs.readFileSync(path.join(__dirname, '..', 'Code.gs'), 'utf8'), ctx);

function dashboard(date, invoices = [], products = [], batches = []) {
  return ctx.homeDashboard_({
    'Sales Invoices': { rows: invoices },
    Inventory: { rows: products },
    'Inventory Batches': { rows: batches },
  }, date);
}

function stockTotals({ items, ...totals }) {
  return totals;
}

test('net sales use the full invoice history and shop-date period boundaries', () => {
  const sale = (date, total, overrides = {}) => ({
    'Invoice #': 'INV-TEST', Date: date, 'Invoice Total': total, 'Payment Mode': 'Cash', ...overrides,
  });
  const invoices = [
    sale('2026-03-31 19:00:00', 50),
    sale('2026-03-25', 25),
    sale('2026-03-24', 20),
    sale('2026-02-28', 15, { 'Payment Mode': 'Credit' }),
    sale('2026-01-01', 10),
    sale('2025-03-31', 5),
    sale('2021-03-31', 4),
    ...Array.from({ length: 101 }, () => sale('2020-03-31', 1)),
    sale('2026-04-01', 999),
    sale('2026-03-31', 999, { Status: 'VOIDED' }),
    sale('2026-03-31', 999, { 'Payment Mode': 'Gift' }),
    sale('2026-03-31', 999, { 'Invoice #': 'ORD-TEST' }),
  ];
  const { sales, dailySales, periodStarts, today } = dashboard('2026-03-31', invoices);
  assert.deepEqual({ ...sales }, {
    TODAY: 50, DAYS_7: 75, MONTH_1: 110, YEAR_1: 125, YTD: 120, YEARS_5: 129, ALL: 230,
  });
  assert.equal(today, '2026-03-31');
  assert.equal(periodStarts.MONTH_1, '2026-02-28');
  assert.equal(dailySales['2026-03-31'], 50);
  assert.equal(dailySales['2020-03-31'], 101);
  assert.equal(dailySales['2026-04-01'], undefined);
  assert.equal(Object.values(dailySales).reduce((sum, amount) => sum + amount, 0), sales.ALL);
});

test('stock audit values mixed batches and flags estimated or unvalued inventory', () => {
  const product = (sku, quantity, overrides = {}) => ({
    SKU: sku, 'Current Stock': quantity, Unit: 'PIECE', 'Pricing Unit': 'PIECE', ...overrides,
  });
  const batch = (sku, quantity, remaining, cost, overrides = {}) => ({
    SKU: sku, Quantity: quantity, 'Remaining Quantity': remaining, 'Unit Cost': cost,
    Unit: 'PIECE', 'Pricing Unit': 'PIECE', ...overrides,
  });
  const { stock } = dashboard('2026-03-31', [], [
    product('mixed', 5, { 'Unit Cost': 999, Availability: 'Unavailable' }),
    product('legacy', 1.5, { 'Unit Cost': 100, Unit: 'METRE', 'Pricing Unit': 'METRE' }),
    product('migration', 1),
    product('weight-priced', 5, { 'Pricing Unit': 'KG', 'Unit Cost': 200 }),
    product('mismatch', 2),
    product('missing-cost', 1),
    product('sold-out', 0),
  ], [
    batch('mixed', 10, 2, 100),
    batch('mixed', 10, 3, 110.25),
    batch('mixed', 4, 0, 999),
    batch('migration', 1, 1, 40, { Reference: 'Opening balance (migration)' }),
    batch('mismatch', 3, 3, 50),
  ]);
  assert.deepEqual(stockTotals(stock), { costValue: 720.75, inStockSkus: 6, estimatedSkus: 2, unvaluedSkus: 3 });
  assert.equal(stock.items.length, 6);
  assert.deepEqual({ ...stock.items.find(item => item.sku === 'mixed') }, {
    sku: 'mixed', name: '', quantity: 5, unit: 'PIECE', costValue: 530.75, estimated: false,
  });
  assert.equal(stock.items.find(item => item.sku === 'legacy').estimated, true);
  assert.equal(stock.items.find(item => item.sku === 'weight-priced').costValue, null);
  assert.equal(stock.items.reduce((sum, item) => sum + (item.costValue || 0), 0), stock.costValue);
});

test('leap-day periods use calendar boundaries and retain net invoices on their original dates', () => {
  const invoice = (number, date, total, mode) => ({
    'Invoice #': number, Date: date, 'Invoice Total': total, 'Payment Mode': mode,
  });
  const result = dashboard('2024-02-29', [
    invoice('INV-1', '2023-02-27', 50, 'Cash'),
    invoice('INV-2', '2023-02-28', 120, 'Credit'),
    invoice('INV-3', '2024-01-01', 35, 'Split'),
    invoice('INV-4', '2024-02-29', 40, 'Wallet'),
    invoice('INV-5', '2024-02-29', 0, 'Card'),
  ]);

  assert.equal(result.periodStarts.YEAR_1, '2023-02-28');
  assert.equal(result.periodStarts.YEARS_5, '2019-02-28');
  assert.equal(result.sales.YEAR_1, 195);
  assert.equal(result.sales.YTD, 75);
  assert.equal(result.sales.ALL, 245);
  assert.equal(result.dailySales['2023-02-28'], 120);
  assert.equal(result.dailySales['2024-02-29'], 40);
});

test('empty shop returns zero sales and stock without chart history', () => {
  const { sales, dailySales, stock } = dashboard('2026-12-31');
  assert.equal(Object.keys(sales).length, 7);
  assert.ok(Object.values(sales).every(amount => amount === 0));
  assert.deepEqual({ ...dailySales }, {});
  assert.deepEqual(stockTotals(stock), { costValue: 0, inStockSkus: 0, estimatedSkus: 0, unvaluedSkus: 0 });
});

test('stock audit excludes an entire SKU when one remaining batch cannot be valued', () => {
  const product = (sku, quantity) => ({
    SKU: sku, 'Current Stock': quantity, Unit: 'PIECE', 'Pricing Unit': 'PIECE',
  });
  const batch = (sku, remaining, cost, overrides = {}) => ({
    SKU: sku, Quantity: 5, 'Remaining Quantity': remaining, 'Unit Cost': cost,
    Unit: 'PIECE', 'Pricing Unit': 'PIECE', ...overrides,
  });
  const { stock } = dashboard('2026-12-31', [], [
    product('valid', 2),
    product('mixed-missing-cost', 2),
    product('wrong-unit', 1),
    product('overfilled-batch', 6),
  ], [
    batch('valid', 2, 175.25),
    batch('mixed-missing-cost', 1, 120),
    batch('mixed-missing-cost', 1, ''),
    batch('wrong-unit', 1, 80, { 'Pricing Unit': 'KG' }),
    batch('overfilled-batch', 6, 20),
  ]);

  assert.deepEqual(stockTotals(stock), { costValue: 350.50, inStockSkus: 4, estimatedSkus: 0, unvaluedSkus: 3 });
});

test('stock audit accepts explicit zero cost and ignores depleted batches with no cost', () => {
  const { stock } = dashboard('2026-12-31', [], [
    { SKU: 'free', 'Current Stock': 2, Unit: 'PIECE', 'Pricing Unit': 'PIECE' },
    { SKU: 'measured', 'Current Stock': 1.25, Unit: 'METRE', 'Pricing Unit': 'METRE' },
  ], [
    { SKU: 'free', Quantity: 2, 'Remaining Quantity': 2, Unit: 'PIECE', 'Pricing Unit': 'PIECE', 'Unit Cost': 0 },
    { SKU: 'free', Quantity: 4, 'Remaining Quantity': 0, Unit: 'PIECE', 'Pricing Unit': 'PIECE', 'Unit Cost': '' },
    { SKU: 'measured', Quantity: 2.5, 'Remaining Quantity': 1.25, Unit: 'METRE', 'Pricing Unit': 'METRE', 'Unit Cost': 80.125 },
  ]);

  assert.deepEqual(stockTotals(stock), { costValue: 100.16, inStockSkus: 2, estimatedSkus: 0, unvaluedSkus: 0 });
});
