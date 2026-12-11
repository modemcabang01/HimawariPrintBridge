package id.himawari.printbridge

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle

/** Transparent deep-link trampoline: starts the print service without showing the home screen. */
class PrintEntryActivity : Activity() {
    private var receipt: Receipt? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        receive(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        receive(intent)
    }

    private fun receive(intent: Intent?) {
        try {
            if (intent?.action != Intent.ACTION_VIEW || intent.data == null) error("Perintah cetak tidak ditemukan")
            val parsed = Receipt.fromDeepLink(intent.data!!)
            if (parsed.id.isBlank()) error("ID transaksi wajib ada")
            val cb = parsed.callbackUrl
            if (cb != null && !(cb.startsWith("http://", true) || cb.startsWith("https://", true))) error("callback_url harus http/https")
            receipt = parsed
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), REQUEST_BT)
                return
            }
            startPrint(parsed)
        } catch (error: Exception) {
            PrintStore(this).addDiagnostic("(unknown)", "ENTRY_ERROR", error.message ?: "Perintah cetak tidak valid")
            finish()
        }
    }

    private fun startPrint(value: Receipt) {
        try {
            PrintForegroundService.enqueue(this, value)
        } catch (error: Exception) {
            PrintStore(this).addDiagnostic(value.id, "SERVICE_START_FAILED", error.message ?: "Service cetak tidak dapat dimulai")
        }
        finish()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_BT) {
            val value = receipt
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED && value != null) startPrint(value)
            else {
                PrintStore(this).addDiagnostic(value?.id ?: "(unknown)", "BT_PERMISSION_DENIED", "Izin Bluetooth ditolak; struk tidak diantrekan. Berikan izin lalu kirim ulang.")
                finish()
            }
        }
    }

    companion object { private const val REQUEST_BT = 81 }
}
