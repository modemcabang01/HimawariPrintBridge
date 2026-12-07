package id.himawari.printbridge

import android.Manifest
import android.app.Activity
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
    private var busy = false
    private var pendingReceipt: Receipt? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        printer = BluetoothPrinter(this)
        store = PrintStore(this)
        buildUi()
        requestBtPermission()
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
        }

        root.addView(TextView(this).apply {
            text = "Himawari Print Bridge 0.3.1"
            textSize = 22f
        })

        status = TextView(this).apply {
            text = "Pilih printer Bluetooth"
            textSize = 16f
        }
        root.addView(status)

        spinner = Spinner(this)
        root.addView(spinner)

        root.addView(Button(this).apply {
            text = "Muat ulang printer"
            setOnClickListener { loadDevices() }
        })

        root.addView(Button(this).apply {
            text = "Cetak tes"
            setOnClickListener { printTest() }
        })

        root.addView(Button(this).apply {
            text = "Perbarui riwayat"
            setOnClickListener { history.text = store.historyText() }
        })

        history = TextView(this).apply { textSize = 12f }
        root.addView(
            ScrollView(this).apply { addView(history) },
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        setContentView(root)
        loadDevices()
        history.text = store.historyText()
    }

    private fun requestBtPermission() {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(Manifest.permission.BLUETOOTH_CONNECT),
                REQUEST_BT_PERMISSION
            )
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_BT_PERMISSION) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                loadDevices()
                pendingReceipt?.let {
                    pendingReceipt = null
                    printReceipt(it)
                }
            } else {
                status.text = "Izin Bluetooth diperlukan untuk mencetak."
            }
        }
    }

    private fun loadDevices() {
        try {
            devices = printer.pairedDevices()
            spinner.adapter = ArrayAdapter(
                this,
                android.R.layout.simple_spinner_dropdown_item,
                devices.map { "${it.name ?: "Printer"} (${it.address})" }
            )
            status.text = if (devices.isEmpty()) {
                "Tidak ada printer ter-pair. Pair printer dari Pengaturan Android."
            } else {
                "Printer ditemukan: ${devices.size}"
            }
        } catch (error: Exception) {
            status.text = "Izin Bluetooth diperlukan: ${error.message}"
        }
    }

    private fun selected(): BluetoothDevice? =
        devices.getOrNull(spinner.selectedItemPosition)

    private fun handleIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW || intent.data == null) return

        try {
            val receipt = Receipt.fromDeepLink(intent.data!!)
            if (receipt.id.isBlank()) error("ID transaksi wajib ada")

            if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
            ) {
                pendingReceipt = receipt
                requestBtPermission()
                return
            }

            if (store.alreadyPrinted(receipt.id)) {
                status.text = "Transaksi ${receipt.id} sudah pernah dicetak. Duplikasi dicegah."
                store.addHistory(receipt.id, "DUPLICATE", "Cetak otomatis dibatalkan")
                postCallbackSafely(receipt, "DUPLICATE", "Transaksi sudah pernah dicetak", null)
                history.text = store.historyText()
                return
            }

            printReceipt(receipt)
        } catch (error: Exception) {
            status.text = "Data cetak tidak valid: ${error.message}"
        }
    }

    private fun postCallbackSafely(
        receipt: Receipt,
        state: String,
        detail: String,
        printerName: String?
    ) {
        try {
            CallbackClient.post(receipt, state, detail, printerName)
        } catch (_: Exception) {
            // Callback tidak boleh menggagalkan proses cetak lokal.
        }
    }

    private fun printReceipt(receipt: Receipt) {
        if (busy) {
            status.text = "Printer sedang memproses pekerjaan lain."
            return
        }

        val device = selected()
        if (device == null) {
            status.text = "Pilih dan pair printer terlebih dahulu."
            store.addHistory(receipt.id, "FAILED", "Printer belum dipilih")
            history.text = store.historyText()
            return
        }

        busy = true
        status.text = "Menghubungkan dan mencetak ${receipt.id}..."

        worker.execute {
            postCallbackSafely(
                receipt,
                "PRINTING",
                "Proses cetak dimulai",
                device.name ?: device.address
            )

            try {
                printer.send(device, EscPosEncoder.encode(receipt))
                store.markPrinted(receipt.id)
                store.addHistory(
                    receipt.id,
                    "SUCCESS",
                    "Terkirim ke ${device.name ?: device.address}"
                )
                postCallbackSafely(
                    receipt,
                    "SUCCESS",
                    "Data struk terkirim melalui Bluetooth",
                    device.name ?: device.address
                )
                runOnUiThread {
                    busy = false
                    status.text = "Cetak berhasil: ${receipt.id}"
                    history.text = store.historyText()
                }
            } catch (error: Exception) {
                val detail = error.message ?: "Koneksi gagal"
                store.addHistory(receipt.id, "FAILED", detail)
                postCallbackSafely(
                    receipt,
                    "FAILED",
                    detail,
                    device.name ?: device.address
                )
                runOnUiThread {
                    busy = false
                    status.text = "Gagal mencetak: $detail"
                    history.text = store.historyText()
                }
            }
        }
    }

    private fun printTest() {
        val receipt = Receipt(
            id = "TEST-${System.currentTimeMillis()}",
            store = "HIMAWARI PRINT BRIDGE",
            date = "Tes printer",
            cashier = "Admin",
            items = listOf(
                ReceiptLine("Cetak uji", "1", "1.000", "1.000")
            ),
            subtotal = "1.000",
            discount = "0",
            tax = "0",
            grandTotal = "1.000",
            payment = "Tunai",
            footer = "Printer siap"
        )
        printReceipt(receipt)
    }

    override fun onDestroy() {
        super.onDestroy()
        worker.shutdown()
    }

    companion object {
        private const val REQUEST_BT_PERMISSION = 44
    }
}
