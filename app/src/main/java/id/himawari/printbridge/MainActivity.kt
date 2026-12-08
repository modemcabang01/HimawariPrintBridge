package id.himawari.printbridge

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothDevice
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var printer: BluetoothPrinter
    private lateinit var store: PrintStore
    private lateinit var status: TextView
    private lateinit var history: TextView
    private lateinit var spinner: Spinner
    private var devices: List<BluetoothDevice> = emptyList()
    private val worker = Executors.newSingleThreadExecutor()
    private var processing = false
    private var pendingReceipt: Receipt? = null
    private var activityReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        printer = BluetoothPrinter(this)
        store = PrintStore(this)
        store.recoverInterruptedJobs()
        if (store.hasPendingCallbacks()) CallbackRetryScheduler.enqueue(this)
        buildUi()
        activityReady = true
        requestBtPermission()
        handleIntent(intent)
        processNext()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 24, 24, 24) }
        root.addView(TextView(this).apply { text = "Himawari Print Bridge 0.4.1"; textSize = 22f })
        status = TextView(this).apply { text = "Memulihkan antrean cetak..."; textSize = 16f }
        root.addView(status)
        spinner = Spinner(this)
        root.addView(spinner)
        root.addView(Button(this).apply { text = "Muat ulang printer"; setOnClickListener { loadDevices(); processNext() } })
        root.addView(Button(this).apply { text = "Cetak tes"; setOnClickListener { printTest() } })
        root.addView(Button(this).apply { text = "Cetak ulang transaksi terakhir"; setOnClickListener { confirmReprintLast() } })
        root.addView(Button(this).apply { text = "Tinjau pekerjaan bermasalah"; setOnClickListener { reviewProblemJobs() } })
        root.addView(Button(this).apply { text = "Perbarui riwayat"; setOnClickListener { refreshHistory() } })
        history = TextView(this).apply { textSize = 12f }
        root.addView(ScrollView(this).apply { addView(history) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        loadDevices()
        refreshHistory()
    }

    private fun requestBtPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), REQUEST_BT_PERMISSION)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_BT_PERMISSION) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                loadDevices()
                pendingReceipt?.let { pendingReceipt = null; enqueueReceipt(it) }
                processNext()
            } else status.text = "Izin Bluetooth diperlukan untuk mencetak."
        }
    }

    private fun loadDevices() {
        try {
            devices = printer.pairedDevices()
            spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
                devices.map { "${it.name ?: "Printer"} (${it.address})" })
            status.text = if (devices.isEmpty()) "Tidak ada printer ter-pair. Pair printer dari Pengaturan Android." else "Printer ditemukan: ${devices.size}"
        } catch (error: Exception) { status.text = "Izin Bluetooth diperlukan: ${error.message}" }
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW || intent.data == null) return
        try {
            val receipt = Receipt.fromDeepLink(intent.data!!)
            if (receipt.id.isBlank()) error("ID transaksi wajib ada")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                pendingReceipt = receipt
                requestBtPermission()
                return
            }
            enqueueReceipt(receipt)
        } catch (error: Exception) { status.text = "Data cetak tidak valid: ${error.message}" }
    }

    private fun enqueueReceipt(receipt: Receipt, manualRetry: Boolean = false, parentJobId: String? = null) {
        val jobId = store.enqueue(receipt, parentJobId, manualRetry)
        if (jobId == null) {
            status.text = "Transaksi ${receipt.id} sudah memiliki riwayat pekerjaan. Gunakan Tinjau pekerjaan bermasalah untuk cetak ulang dengan konfirmasi."
            store.addDiagnostic(receipt.id, "DUPLICATE", "Permintaan cetak otomatis ditolak karena receipt_id sudah memiliki pekerjaan")
            postCallbackSafely(receipt, "DUPLICATE", "Receipt ID sudah memiliki pekerjaan; cetak otomatis dicegah", null)
            refreshHistory()
            return
        }
        status.text = "Transaksi ${receipt.id} masuk antrean."
        worker.execute { postCallbackSafely(receipt, "QUEUED", "Masuk antrean cetak", null) }
        refreshHistory()
        processNext()
    }

    private fun processNext() {
        if (!activityReady || processing) return
        val device = selected()
        if (device == null) {
            status.text = "Pilih/pair printer Bluetooth. Antrean QUEUED tetap tersimpan dan tidak dihapus."
            return
        }
        val job = store.claimNextQueued() ?: return
        processing = true
        status.text = "Mencetak ${job.receipt.id}..."
        refreshHistory()
        worker.execute {
            val printerLabel = device.name ?: device.address
            postCallbackSafely(job.receipt, "PRINTING", "Proses cetak dimulai", printerLabel)
            try {
                printer.send(device, EscPosEncoder.encode(job.receipt))
                store.setStatus(job, "SUCCESS", "Data struk terkirim ke $printerLabel; keluaran kertas tidak dapat dikonfirmasi oleh Bluetooth")
                store.saveLastReceipt(job.receipt)
                postCallbackSafely(job.receipt, "SUCCESS", "Data struk terkirim melalui Bluetooth", printerLabel)
                runOnUiThread {
                    processing = false
                    status.text = "Pengiriman selesai: ${job.receipt.id}"
                    refreshHistory()
                    processNext()
                }
            } catch (error: Exception) {
                val state = (error as? BluetoothPrintException)?.printStatus ?: "FAILED"
                val detail = error.message ?: "Koneksi Bluetooth gagal"
                store.setStatus(job, state, detail)
                postCallbackSafely(job.receipt, state, detail, printerLabel)
                runOnUiThread {
                    processing = false
                    status.text = "$state: ${job.receipt.id}. Periksa struk fisik sebelum mencoba ulang."
                    refreshHistory()
                    processNext()
                    if (state == "PARTIAL" || state == "UNKNOWN") showReviewPrompt(job)
                }
            }
        }
    }

    private fun selected(): BluetoothDevice? = devices.getOrNull(spinner.selectedItemPosition)

    private fun showReviewPrompt(job: StoredPrintJob) {
        AlertDialog.Builder(this)
            .setTitle("Periksa hasil pencetakan")
            .setMessage("Pekerjaan ${job.receipt.id} terputus saat mencetak. Sebagian atau seluruh struk mungkin sudah keluar. Periksa kertas terlebih dahulu. Cetak ulang hanya jika Anda yakin diperlukan.")
            .setNegativeButton("Nanti", null)
            .setPositiveButton("Tinjau cetak ulang") { _, _ -> confirmRetry(job) }
            .show()
    }

    private fun reviewProblemJobs() {
        val jobs = store.reviewJobs()
        if (jobs.isEmpty()) {
            AlertDialog.Builder(this).setMessage("Tidak ada pekerjaan FAILED, PARTIAL, atau UNKNOWN.").setPositiveButton("OK", null).show()
            return
        }
        val labels = jobs.map { "${it.receipt.id} • ${it.status}\n${it.detail}" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Pilih pekerjaan untuk ditinjau")
            .setItems(labels) { _, which -> confirmRetry(jobs[which]) }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun confirmRetry(job: StoredPrintJob) {
        AlertDialog.Builder(this)
            .setTitle("Konfirmasi cetak ulang")
            .setMessage("Cetak ulang ${job.receipt.id}? Pastikan printer sudah tersambung dan periksa apakah struk sebelumnya sudah tercetak. Percobaan baru akan dibuat tanpa menghapus riwayat lama.")
            .setNegativeButton("Batal", null)
            .setPositiveButton("Ya, cetak ulang") { _, _ -> enqueueReceipt(job.receipt, manualRetry = true, parentJobId = job.jobId) }
            .show()
    }

    private fun confirmReprintLast() {
        val receipt = store.lastReceipt()
        if (receipt == null) {
            status.text = "Belum ada transaksi berhasil untuk dicetak ulang."
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Cetak ulang transaksi?")
            .setMessage("Cetak ulang ${receipt.id}? Ini akan membuat pekerjaan baru dan mempertahankan riwayat sebelumnya.")
            .setNegativeButton("Batal", null)
            .setPositiveButton("Cetak ulang") { _, _ -> enqueueReceipt(receipt, manualRetry = true) }
            .show()
    }

    private fun postCallbackSafely(receipt: Receipt, state: String, detail: String, printerName: String?) {
        if (receipt.callbackUrl.isNullOrBlank()) {
            store.addDiagnostic(receipt.id, "CALLBACK_SKIPPED", "callback_url tidak dikonfigurasi")
            return
        }
        try {
            store.enqueueCallback(receipt, state, detail, printerName)
            CallbackRetryScheduler.enqueue(applicationContext)
        } catch (error: Exception) {
            store.addDiagnostic(receipt.id, "CALLBACK_QUEUE_ERROR", error.message ?: "Gagal menyimpan callback lokal")
        }
    }

    private fun printTest() {
        val receipt = Receipt(
            id = "TEST-${System.currentTimeMillis()}", store = "HIMAWARI PRINT BRIDGE", date = "Tes printer", cashier = "Admin",
            items = listOf(ReceiptLine("Cetak uji", "1", "1.000", "1.000")), subtotal = "1.000", discount = "0", tax = "0",
            grandTotal = "1.000", payment = "Tunai", footer = "Printer siap"
        )
        enqueueReceipt(receipt)
    }

    private fun refreshHistory() { if (::history.isInitialized) history.text = store.historyText() }

    override fun onDestroy() {
        activityReady = false
        super.onDestroy()
        worker.shutdown()
    }

    companion object { private const val REQUEST_BT_PERMISSION = 44 }
}
