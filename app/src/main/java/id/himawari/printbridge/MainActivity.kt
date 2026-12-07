package id.himawari.printbridge

import android.Manifest
import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.content.Intent
import android.content.pm.PackageManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.widget.*
import android.graphics.Typeface
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var devicesSpinner: Spinner
    private lateinit var devices: List<BluetoothDevice>
    private var adapter: BluetoothAdapter? = null
    private val requestBluetoothPermission = 701

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val manager = getSystemService(BLUETOOTH_SERVICE) as BluetoothManager
        adapter = manager.adapter
        buildUi()
        loadPairedDevicesIfAllowed()
        handlePrintIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handlePrintIntent(intent)
    }

    private fun buildUi() {
        val pad = (20 * resources.displayMetrics.density).toInt()
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        layout.addView(TextView(this).apply {
            text = "Himawari Print Bridge"
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
        })
        layout.addView(TextView(this).apply {
            text = "v0.2 • PUTIAN POS58-01 • Bluetooth SPP"
            textSize = 14f
        })
        layout.addView(label("Printer Bluetooth yang sudah dipasangkan"))
        devicesSpinner = Spinner(this)
        layout.addView(devicesSpinner)

        layout.addView(Button(this).apply {
            text = "MUAT ULANG PERANGKAT"
            setOnClickListener { loadPairedDevicesIfAllowed() }
        })
        layout.addView(Button(this).apply {
            text = "TEST PRINT BLUETOOTH"
            setOnClickListener { testBluetooth() }
        })
        layout.addView(TextView(this).apply {
            text = "Petunjuk: pasangkan printer dari Pengaturan Bluetooth Android terlebih dahulu. " +
                "Nama perangkat target pada printer Anda adalah RPP02N."
            textSize = 14f
            setPadding(0, 16, 0, 8)
        })
        status = TextView(this).apply {
            text = "Status: siap"
            textSize = 14f
        }
        layout.addView(status)
        setContentView(ScrollView(this).apply { addView(layout) })
    }

    private fun label(value: String) = TextView(this).apply {
        text = value
        textSize = 16f
        setPadding(0, 18, 0, 4)
    }

    private fun hasBluetoothPermission(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(
                this, Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
    }

    private fun loadPairedDevicesIfAllowed() {
        if (!hasBluetoothPermission()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.BLUETOOTH_CONNECT),
                    requestBluetoothPermission
                )
            }
            status.text = "Status: izin Bluetooth diperlukan"
            return
        }
        try {
            val bt = adapter
            if (bt == null) {
                status.text = "Bluetooth tidak tersedia pada perangkat Android ini"
                return
            }
            if (!bt.isEnabled) {
                status.text = "Aktifkan Bluetooth Android terlebih dahulu"
                return
            }
            devices = BluetoothPrinter.pairedDevices(bt)
            val labels = if (devices.isEmpty()) listOf("Belum ada printer paired")
                else devices.map { "${it.name ?: "Tanpa nama"} • ${it.address}" }
            devicesSpinner.adapter = ArrayAdapter(
                this, android.R.layout.simple_spinner_dropdown_item, labels
            )
            val targetIndex = devices.indexOfFirst {
                (it.name ?: "").contains("RPP02N", ignoreCase = true)
            }
            if (targetIndex >= 0) devicesSpinner.setSelection(targetIndex)
            status.text = "Status: ${devices.size} perangkat paired ditemukan"
        } catch (e: SecurityException) {
            status.text = "Izin Bluetooth belum diberikan"
        }
    }

    private fun testBluetooth() {
        if (!hasBluetoothPermission()) {
            loadPairedDevicesIfAllowed()
            return
        }
        if (!::devicesSpinner.isInitialized || !::devices.isInitialized ||
            devices.isEmpty() || devicesSpinner.selectedItemPosition !in devices.indices) {
            status.text = "Pasangkan RPP02N terlebih dahulu di pengaturan Bluetooth Android"
            return
        }
        val device = devices[devicesSpinner.selectedItemPosition]
        status.text = "Status: menghubungkan ke ${device.name ?: device.address}..."
        thread {
            try {
                BluetoothPrinter.print(device, EscPos.sample())
                runOnUiThread { status.text = "Status: data ESC/POS berhasil dikirim" }
            } catch (e: Exception) {
                runOnUiThread {
                    status.text = "Gagal: ${e.message ?: "koneksi Bluetooth"}"
                }
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == requestBluetoothPermission) {
            if (grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                loadPairedDevicesIfAllowed()
            } else {
                status.text = "Izin Bluetooth ditolak"
            }
        }
    }

    private fun handlePrintIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme != "himawariprint" || uri.host != "print") return
        val encoded = uri.getQueryParameter("data") ?: return
        status.text = "Bridge menerima permintaan web. Renderer transaksi menyusul."
    }
}
