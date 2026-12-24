# Changelog

## 1.0.13 — 2026-12-24

### Procurement

- Added catalogue gender to product data and made procurement mapping of previously entered opening stock explicit. Receive-stock and map-opening-stock can be mixed across different SKUs in one purchase.
- Kept procurement drafts locally, including supplier, selected products, per-SKU mode, quantities, prices, payment, freight, discount, and invoice details. The catalogue picker uses product name, gender, and natural size ordering.
- Made Cash, UPI, and Card visible as initial supplier payment choices.
- Enforced one row per SKU in a purchase draft. Picking the same SKU again does not add a second row; choosing the other stock mode replaces that SKU's mode. Reopening an older draft collapses duplicate SKU rows.
- Added admin-only deletion for purchases that exclusively map opening stock and have no attached supplier invoice image. The purchase, item rows, linked supplier payment, and matching procurement expense are deleted; inventory and product prices remain unchanged. Received-stock purchases are not eligible.
- Added regression tests for repeated SKU selection, cached duplicate cleanup, mixed modes across distinct SKUs, procurement expenses, paid amounts, and supplier balances.

### Schema and deployment notes

- The Shop sheet uses the existing `Inventory.Gender`, `Purchase Items.Mapped Existing Stock`, and purchase discount/payment fields. Purchase deletion and draft deduplication add no sheet columns.
- The procurement UI and local draft format changed; no new backend schema is required for one-row-per-SKU behavior.
- The Apps Script purchase-history deletion action is admin-only. Its restrictions are documented in [`apps-script/README.md`](apps-script/README.md).

### Verification

- Android procurement unit tests pass, including unique-SKU and restored-draft scenarios.
- All 18 Apps Script procurement tests pass.
- Debug Android build succeeds and was installed on the connected Samsung device.
