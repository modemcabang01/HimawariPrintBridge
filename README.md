# Himawari Print Bridge v0.3.2

Android bridge: PHP Web POS → Android deep link → Bluetooth Classic SPP → ESC/POS thermal printer.

Target printer tested by project owner on v0.3.1: PUTIAN POS58-01 / RPP02N, 58 mm.

## v0.3.2 changes
- Adds manual reprint of the most recent successful receipt with confirmation.
- Adds in-memory sequential print queue for incoming jobs while the app process is alive.
- Prevents the same receipt ID from being queued twice or printed twice automatically.
- Persists the most recently successful receipt for manual reprint after app restart.
- Sends callback events PRINTING, SUCCESS, FAILED, and DUPLICATE when callback_url is included.
- Logs callback failures separately without cancelling local printing.
- Keeps the ESC/POS encoder and PHP deep-link payload structure compatible with v0.3.1.

## Build using GitHub Actions
1. Extract this ZIP.
2. Upload the contents directly to the repository root, including `.github` and `app`.
3. Commit changes.
4. Open Actions → Android APK → Run workflow.
5. Download artifact `HimawariPrintBridge-debug`.

Build configuration: JDK 17, Gradle 8.9, Android Gradle Plugin 8.7.3, Kotlin 2.0.21.

## PHP payload
The app expects Base64 URL-safe JSON in `himawariprint://print?data=...`.

```json
{
  "id": "INV-2026-0001",
  "request_id": "REQ-2026-0001",
  "store": "TOKO HIMAWARI",
  "date": "08-12-2026 10:30",
  "cashier": "Kasir 01",
  "items": [
    {"name": "Produk A", "qty": "2", "price": "5.000", "total": "10.000"}
  ],
  "subtotal": "10.000",
  "discount": "0",
  "tax": "0",
  "grand_total": "10.000",
  "payment": "Tunai",
  "footer": "Terima kasih",
  "callback_url": "https://example.com/print-callback.php",
  "callback_token": "GANTI_TOKEN_RAHASIA"
}
```

Callback fields are optional. Callback requests use `Content-Type: application/json` and optional `X-Bridge-Token`. Use HTTPS in production.

## Important behavior and limitations
- The print queue is in-memory and is lost if Android kills the app before queued jobs finish. It is not a durable offline queue.
- Queue processing is sequential while the activity process is alive.
- Anti-duplicate IDs and last receipt are stored locally. Clearing app data removes them.
- Manual reprint is available for the latest successful receipt only.
- SUCCESS means bytes were written/flushed through the Bluetooth socket; it does not confirm physical paper output.
- Callback errors are logged as CALLBACK_FAILED; they do not cancel printing. Callback is synchronous in the print worker with 5-second connection/read timeouts.
- The app only lists already-paired Bluetooth devices.
- No USB or LAN printing in this version.
- This source ZIP has not been compiled or physically tested by the assistant. Build with GitHub Actions and test on the target phone/printer before operational use.
