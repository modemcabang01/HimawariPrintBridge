package id.himawari.printbridge

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothDevice
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import android.widget.*
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var printer: BluetoothPrinter
    private lateinit var store: PrintStore
    private lateinit var status: TextView
    private lateinit var history: TextView
    private lateinit var spinner: Spinner
    private var devices: List<BluetoothDevice> = emptyList()
    private var pendingReceipt: Receipt? = null
    private var busy = false
    private val worker = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        printer = BluetoothPrinter(this)
        store = PrintStore(this)
        buildUi()
        if (hasBluetoothPermission()) {
            loadDevices()
            handleIntent(intent)
        } else {
            requestBluetoothPermission()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun hasBluetoothPermission(): Boolean =
        Build.VERSION.SDK_INT < 31 ||
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    private fun requestBluetoothPermission() {
        if (Build.VERSION.SDK_INT >= 31 && !hasBluetoothPermission()) {
            requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 44)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 44) {
            if (hasBluetoothPermission()) {
                loadDevices()
                pendingReceipt?.let { r -> pendingReceipt = null; processReceipt(r) }
            } else {
                status.text = "Izin Bluetooth ditolak. Aktifkan izin Nearby devices untuk mencetak."
            }
        }
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
        }
        root.addView(TextView(this).apply {
            text = "Himawari Print Bridge 0.3.2"
            textSize = 22f
        })
        status = TextView(this).apply {
            text = "Memuat printer..."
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
        root.addView(ScrollView(this).apply { addView(history) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        history.text = store.historyText()
    }

    private fun loadDevices() {
        try {
            devices = printer.pairedDevices()
            val labels = devices.map { "${it.name ?: "Printer"} (${it.address})" }
            spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
            val saved = store.selectedPrinter()
            val selectedIndex = devices.indexOfFirst { it.address == saved }
            if (selectedIndex >= 0) spinner.setSelection(selectedIndex)
            spinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
                override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                    devices.getOrNull(position)?.let { store.savePrinter(it.address) }
                }
            }
            status.text = if (devices.isEmpty()) {
                "Tidak ada printer ter-pair. Pair RPP02N dari Pengaturan Android."
            } else {
                "Printer ditemukan: ${devices.size}. Printer pilihan disimpan."
            }
        } catch (e: Exception) {
            status.text = "Tidak dapat membaca printer: ${e.message}"
        }
    }

    private fun handleIntent(i: Intent?) {
        if (i?.action != Intent.ACTION_VIEW || i.data == null) return
        try {
            val receipt = Receipt.fromDeepLink(i.data!!)
            pendingReceipt = receipt
            if (!hasBluetoothPermission()) {
                requestBluetoothPermission()
                status.text = "Meminta izin Bluetooth sebelum mencetak..."
                return
            }
            pendingReceipt = null
            processReceipt(receipt)
        } catch (e: Exception) {
            status.text = "Data cetak tidak valid: ${e.message}"
        }
    }

    private fun processReceipt(receipt: Receipt) {
        if (store.alreadyPrinted(receipt.id)) {
            val detail = "Cetak otomatis ditolak: ID sudah sukses dicetak"
            store.addHistory(receipt.id, "DUPLICATE", detail, receipt.requestId)
            status.text = "Transaksi ${receipt.id} sudah pernah dicetak."
            sendCallback(receipt, "DUPLICATE", detail, null)
            return
        }
        enqueuePrint(receipt)
    }

    private fun enqueuePrint(receipt: Receipt) {
        if (busy) {
            val detail = "Bridge sedang memproses pekerjaan lain"
            store.addHistory(receipt.id, "REJECTED", detail, receipt.requestId)
            status.text = detail
            sendCallback(receipt, "REJECTED", detail, null)
            return
        }
        val device = devices.firstOrNull { it.address == store.selectedPrinter() } ?: devices.firstOrNull()
        if (device == null) {
            val detail = "Printer belum dipasangkan atau dipilih"
            store.addHistory(receipt.id, "FAILED", detail, receipt.requestId)
            status.text = detail
            sendCallback(receipt, "FAILED", detail, null)
            return
        }
        busy = true
        status.text = "Mencetak ${receipt.id}..."
        worker.execute {
            sendCallback(receipt, "PRINTING", "Pekerjaan diterima bridge", device.name ?: device.address)
            try {
                printer.send(device, EscPos.encode(receipt))
                store.markPrinted(receipt.id)
                store.addHistory(receipt.id, "SUCCESS", "Data terkirim ke ${device.name ?: device.address}", receipt.requestId)
                sendCallback(receipt, "SUCCESS", "Data berhasil dikirim melalui Bluetooth", device.name ?: device.address)
                runOnUiThread {
                    busy = false
                    status.text = "Data struk berhasil dikirim: ${receipt.id}"
                    history.text = store.historyText()
                }
            } catch (e: Exception) {
                val detail = e.message ?: "Koneksi atau pengiriman Bluetooth gagal"
                store.addHistory(receipt.id, "FAILED", detail, receipt.requestId)
                sendCallback(receipt, "FAILED", detail, device.name ?: device.address)
                runOnUiThread {
                    busy = false
                    status.text = "Gagal mencetak ${receipt.id}: $detail"
                    history.text = store.historyText()
                }
            }
        }
    }

    private fun sendCallback(receipt: Receipt, state: String, detail: String, device: String?) {
        if (receipt.callbackUrl == null) return
        try {
            val result = CallbackClient.post(receipt, state, detail, device)
            if (state == "SUCCESS" || state == "FAILED" || state == "DUPLICATE" || state == "REJECTED") {
                store.addHistory(receipt.id, "CALLBACK_OK", result, receipt.requestId)
            }
        } catch (e: Exception) {
            store.addHistory(receipt.id, "CALLBACK_FAILED", e.message ?: "Callback gagal", receipt.requestId)
        }
    }

    private fun printTest() {
        val receipt = Receipt(
            id = "TEST-${System.currentTimeMillis()}",
            store = "HIMAWARI PRINT BRIDGE",
            date = "Tes printer",
            cashier = "Admin",
            items = listOf(ReceiptLine("Cetak uji", "1", "1.000", "1.000")),
            subtotal = "1.000",
            discount = "0",
            tax = "0",
            grandTotal = "1.000",
            payment = "Tunai",
            footer = "Printer siap",
            callbackUrl = null,
            callbackToken = null,
            requestId = java.util.UUID.randomUUID().toString()
        )
        enqueuePrint(receipt)
    }

    override fun onDestroy() {
        super.onDestroy()
        worker.shutdown()
    }
}
