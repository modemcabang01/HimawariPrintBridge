package id.himawari.printbridge

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothDevice
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

class MainActivity : Activity() {
    private lateinit var printer: BluetoothPrinter
    private lateinit var store: PrintStore
    private lateinit var status: TextView
    private lateinit var history: TextView
    private lateinit var spinner: Spinner
    private var devices: List<BluetoothDevice> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, true)
        printer = BluetoothPrinter(this)
        store = PrintStore(this)
        if (store.hasPendingCallbacks()) CallbackRetryScheduler.enqueue(this)
        buildUi()
        registerUsbPermissionReceiver()
        requestBtPermission()
        if (store.hasQueuedJobs()) PrintForegroundService.drain(this)
        handleUsbAttachIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleUsbAttachIntent(intent)
    }

    private fun handleUsbAttachIntent(intent: Intent?) {
        if (intent?.action != UsbManager.ACTION_USB_DEVICE_ATTACHED) return
        val device: UsbDevice? = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE) as? UsbDevice
        }
        if (device == null) {
            status.text = "Perangkat USB terhubung. Pilih printer melalui menu USB OTG."
            return
        }

        val manager = getSystemService(Context.USB_SERVICE) as UsbManager
        if (manager.hasPermission(device)) {
            PrinterPrefs.selectUsb(this, device)
            status.text = "Printer USB dipilih: ${device.productName ?: device.deviceName}. Transport USB aktif."
            PrintForegroundService.drain(this)
        } else {
            val permissionIntent = PendingIntent.getBroadcast(
                this, 501, Intent(usbPermissionAction).setPackage(packageName),
                usbPendingFlags()
            )
            manager.requestPermission(device, permissionIntent)
            status.text = "Meminta izin akses printer USB…"
        }
    }

    /** Dialog izin USB mengisi extra ke PendingIntent, jadi wajib MUTABLE di Android 12+ (IMMUTABLE membuat izin selalu terbaca ditolak). */
    private fun usbPendingFlags(): Int =
        PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(34), dp(18), dp(16))
        }
        // targetSdk 35 memaksa edge-to-edge: pakai inset sistem agar judul/tombol tidak tertutup status & navigation bar.
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(dp(18) + bars.left, dp(12) + bars.top, dp(18) + bars.right, dp(16) + bars.bottom)
            WindowInsetsCompat.CONSUMED
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "Himawari Print Bridge ${BuildConfig.VERSION_NAME}"
            textSize = 22f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        header.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(Button(this).apply {
            text = "Info"
            minWidth = dp(64)
            setOnClickListener { showInfo() }
        })
        root.addView(header)

        status = TextView(this).apply {
            text = "Memulihkan antrean cetak…"
            textSize = 16f
            setPadding(0, dp(8), 0, dp(8))
        }
        root.addView(status)
        spinner = Spinner(this)
        root.addView(spinner)
        root.addView(actionButton("Muat ulang printer Bluetooth") { loadDevices(); PrintForegroundService.drain(this) })
        root.addView(actionButton("Cari / gunakan printer USB OTG") { scanUsbPrinters() })
        root.addView(actionButton("Gunakan Bluetooth") {
            devices.getOrNull(spinner.selectedItemPosition)?.let { PrinterPrefs.selectBluetooth(this, it.address); status.text = "Transport aktif: Bluetooth"; PrintForegroundService.drain(this) }
        })
        root.addView(actionButton("Cetak tes") { printTest() })
        root.addView(actionButton("Cetak ulang transaksi terakhir") { confirmReprintLast() })
        root.addView(actionButton("Tinjau pekerjaan bermasalah") { reviewProblemJobs() })
        root.addView(actionButton("Perbarui riwayat") { refreshHistory() })

        history = TextView(this).apply { textSize = 12f; setPadding(0, dp(8), 0, 0) }
        root.addView(ScrollView(this).apply { addView(history) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        loadDevices()
        refreshHistory()
    }

    private fun actionButton(label: String, action: () -> Unit): Button = Button(this).apply {
        text = label
        setOnClickListener { action() }
    }

    private fun showInfo() {
        AlertDialog.Builder(this)
            .setTitle("Tentang Himawari Print Bridge")
            .setMessage("Himawari Print Bridge ${BuildConfig.VERSION_NAME}\n\nPenghubung cetak struk POS ke printer thermal. Mendukung Bluetooth dan USB OTG (beta).\n\nCopyright © Himawari-hub 2026")
            .setPositiveButton("Tutup", null)
            .show()
    }

    private fun requestBtPermission() {
        val need = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) need += Manifest.permission.BLUETOOTH_CONNECT
        // Android 13+: tanpa izin ini notifikasi status cetak tidak tampil.
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) need += Manifest.permission.POST_NOTIFICATIONS
        if (need.isNotEmpty()) requestPermissions(need.toTypedArray(), REQUEST_BT_PERMISSION)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_BT_PERMISSION) {
            val btIndex = permissions.indexOf(Manifest.permission.BLUETOOTH_CONNECT)
            val btOk = btIndex < 0 || grantResults.getOrNull(btIndex) == PackageManager.PERMISSION_GRANTED
            if (btOk) {
                loadDevices()
                if (store.hasQueuedJobs()) PrintForegroundService.drain(this)
            } else status.text = "Izin Bluetooth diperlukan untuk memilih printer dan mencetak."
        }
    }

    private fun loadDevices() {
        try {
            devices = printer.pairedDevices()
            val labels = devices.map { "${it.name ?: "Printer"} (${it.address})" }
            spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
            val saved = PrinterPrefs.selectedAddress(this)
            val index = devices.indexOfFirst { it.address == saved }.let { if (it >= 0) it else 0 }
            if (devices.isNotEmpty()) spinner.setSelection(index)
            spinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
                override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                    devices.getOrNull(position)?.let { if (PrinterPrefs.transport(this@MainActivity) == "BLUETOOTH") PrinterPrefs.saveSelectedAddress(this@MainActivity, it.address) }
                }
            }
            status.text = if (devices.isEmpty()) "Tidak ada printer ter-pair. Pair printer dari Pengaturan Android." else "Printer ditemukan: ${devices.size}"
        } catch (error: Exception) {
            status.text = "Izin Bluetooth diperlukan: ${error.message}"
        }
    }


    private val usbPermissionAction = "id.himawari.printbridge.USB_PERMISSION"
    private val usbPermissionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != usbPermissionAction) return
            val device: UsbDevice? = if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(UsbManager.EXTRA_DEVICE) as? UsbDevice
            }
            val manager = getSystemService(Context.USB_SERVICE) as UsbManager
            val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false) || (device != null && manager.hasPermission(device))
            if (device != null && granted) {
                PrinterPrefs.selectUsb(this@MainActivity, device)
                status.text = "Printer USB dipilih: ${device.deviceName}. Transport USB aktif."
                PrintForegroundService.drain(this@MainActivity)
            } else status.text = "Izin USB tidak diberikan."
        }
    }

    private fun registerUsbPermissionReceiver() {
        val filter = IntentFilter(usbPermissionAction)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(usbPermissionReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else {
            @Suppress("DEPRECATION")
            registerReceiver(usbPermissionReceiver, filter)
        }
    }

    private fun scanUsbPrinters() {
        val manager = getSystemService(Context.USB_SERVICE) as UsbManager
        val found = manager.deviceList.values.toList()
        if (found.isEmpty()) {
            status.text = "Printer USB tidak terdeteksi. Periksa adaptor OTG, kabel USB Type-B, dan daya printer."
            return
        }
        val labels = found.map { "${it.productName ?: "USB device"} (VID ${it.vendorId}, PID ${it.productId})" }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Pilih perangkat USB").setItems(labels) { _, which ->
            val device = found[which]
            if (manager.hasPermission(device)) {
                PrinterPrefs.selectUsb(this, device)
                status.text = "Printer USB dipilih: ${device.productName ?: device.deviceName}"
                PrintForegroundService.drain(this)
            } else {
                val permissionIntent = PendingIntent.getBroadcast(this, 501, Intent(usbPermissionAction).setPackage(packageName), usbPendingFlags())
                manager.requestPermission(device, permissionIntent)
                status.text = "Menunggu izin akses USB…"
            }
        }.setNegativeButton("Batal", null).show()
    }

    override fun onDestroy() {
        try { unregisterReceiver(usbPermissionReceiver) } catch (_: Exception) { }
        super.onDestroy()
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
            .setPositiveButton("Ya, cetak ulang") { _, _ -> PrintForegroundService.retry(this, job) }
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
            .setPositiveButton("Cetak ulang") { _, _ -> PrintForegroundService.retry(this, receipt, null) }
            .show()
    }

    private fun printTest() {
        val receipt = Receipt(
            id = "TEST-${System.currentTimeMillis()}", store = "HIMAWARI PRINT BRIDGE", date = "Tes printer", cashier = "Admin",
            items = listOf(ReceiptLine("Cetak uji", "1", "1.000", "1.000")), subtotal = "1.000", discount = "0", tax = "0",
            grandTotal = "1.000", payment = "Tunai", footer = "Printer siap"
        )
        PrintForegroundService.enqueue(this, receipt)
    }

    private fun refreshHistory() {
        if (::history.isInitialized) history.text = store.historyText()
        if (::status.isInitialized && !store.hasQueuedJobs()) status.text = "Antrean siap • ${devices.size} printer ditemukan"
    }

    override fun onResume() {
        super.onResume()
        if (::store.isInitialized) refreshHistory()
    }

    companion object { private const val REQUEST_BT_PERMISSION = 44 }
}
