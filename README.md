# Himawari Print Bridge v0.3.3

Android bridge: PHP Web POS → Android deep link → Bluetooth Classic SPP → ESC/POS thermal printer.

Target printer: PUTIAN POS58-01 / RPP02N, 58 mm.

## v0.3.3 — Bluetooth transmission stability update
- Adds a short settling interval after RFCOMM connection.
- Keeps the Bluetooth socket open for 1.4 seconds after writing/flushing the receipt bytes before closing.
- Avoids immediately closing the output stream after flush.
- Retains the v0.3.2 sequential queue, manual reprint, anti-duplicate, and callback behavior.
- The purpose is to address printers that accept the first job but do not reliably consume a following job when the RFCOMM socket is closed too quickly.

## Build with GitHub Actions
1. Extract this ZIP.
2. Upload all contents directly to the repository root, including `.github` and `app`.
3. Commit changes.
4. Open Actions → Android APK → Run workflow.
5. Download artifact `HimawariPrintBridge-debug`.

Build configuration remains JDK 17 / Gradle 8.9 / AGP 8.7.3 / Kotlin 2.0.21.

## Test procedure
1. Pair the RPP02N in Android Bluetooth settings.
2. Install the v0.3.3 APK.
3. Send receipt A from PHP and wait for the paper to finish.
4. Send receipt B with a different unique `id`.
5. Confirm both papers physically print.
6. Repeat with two receipts sent close together to test the in-app queue.

## Important notes
- `SUCCESS` still means bytes were written and flushed through the Bluetooth socket; it is not a physical paper sensor confirmation.
- The added settling delay is a compatibility measure, not a guarantee for every printer firmware.
- The queue remains in-memory and is not durable if Android kills the app.
- Callback failures do not cancel local printing.
- Test on the target printer before using for live transactions.
- This source ZIP has not been compiled or physically tested by the assistant.
