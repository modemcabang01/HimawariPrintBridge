# Himawari Print Bridge v0.3.0
MVP Android Bluetooth Classic SPP receipt bridge for PUTIAN POS58-01 / RPP02N, 58 mm.

## New in v0.3.0
- Receives receipt JSON through `himawariprint://print`.
- Manual and auto invocation from PHP/JavaScript.
- ESC/POS receipt formatter; 32-column text layout.
- Remembers selected paired printer.
- GitHub Actions APK build.

## Build
Upload all contents of this folder to the root of your GitHub repository, branch `main`.
Open Actions, run Build Himawari Print Bridge APK, and download artifact
`HimawariPrintBridge-v0.3.0-debug`.

## Test on iQOO 13
1. Install APK and pair RPP02N in Android Bluetooth settings.
2. Open the app, grant Bluetooth/Nearby devices permission, choose RPP02N.
3. Test Print once.
4. Serve `web-pos-php/receipt-example.php` from a PHP server.
5. Open it in Chrome on the same phone and tap Cetak Struk.

## Limitations
This is an MVP and still requires a real build and physical printer test.
The deep link launches the Android app; Android/browser may show a chooser or confirmation.
It does not guarantee silent background printing or return a print-success callback to PHP.
Text is transliterated to basic ASCII; unsupported characters print as `?`.
58 mm layout is 32 columns; actual printer font width can differ.
USB OTG, LAN, QR/barcode, release signing, and print queue are not included.
Only call auto-print after the PHP backend has committed the sale successfully.
