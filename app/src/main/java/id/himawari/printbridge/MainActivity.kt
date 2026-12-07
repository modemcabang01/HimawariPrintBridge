package id.himawari.printbridge

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.*
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var spinner: Spinner
    private var paired: List<BluetoothDevice> = emptyList()
    private var bluetoothAdapter: BluetoothAdapter? = null
    private val permissionRequest = 701

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        bluetoothAdapter = (getSystemService(BLUETOOTH_SERVICE) as BluetoothManager).adapter
        createUi()
        loadDevices()
    }

    private fun createUi() {
        val pad = (20 * resources.displayMetrics.density).toInt()
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        layout.addView(TextView(this).apply {
            text = "Himawari Print Bridge"
            textSize = 24f
        })
        layout.addView(TextView(this).apply {
            text = "v0.2.1 • PUTIAN POS58-01 • RPP02N"
            textSize = 14f
        })
        layout.addView(TextView(this).apply {
            text = "Perangkat Bluetooth yang sudah dipasangkan"
            textSize = 16f
        })
        spinner = Spinner(this)
        layout.addView(spinner)
        layout.addView(Button(this).apply {
            text = "MUAT ULANG PERANGKAT"
            setOnClickListener { loadDevices() }
        })
        layout.addView(Button(this).apply {
            text = "TEST PRINT BLUETOOTH"
            setOnClickListener { testPrint() }
        })
        status = TextView(this).apply {
            text = "Status: siap"
            textSize = 14f
        }
        layout.addView(status)
        layout.addView(TextView(this).apply {
            text = "Pasangkan RPP02N melalui Pengaturan Bluetooth Android sebelum test print."
            textSize = 13f
        })
        setContentView(ScrollView(this).apply { addView(layout) })
    }

    private fun hasConnectPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED

    private fun loadDevices() {
        if (!hasConnectPermission()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ActivityCompat.requestPermissions(
                    this, arrayOf(Manifest.permission.BLUETOOTH_CONNECT), permissionRequest
                )
            }
            status.text = "Status: menunggu izin Bluetooth"
            return
        }
        try {
            val bt = bluetoothAdapter
            if (bt == null) {
                status.text = "Bluetooth tidak tersedia"
                return
            }
            if (!bt.isEnabled) {
                status.text = "Aktifkan Bluetooth HP"
                return
            }
            paired = bt.bondedDevices.sortedBy { it.name ?: it.address }
            val labels = if (paired.isEmpty()) listOf("Belum ada perangkat paired")
                else paired.map { "${it.name ?: "Tanpa nama"} • ${it.address}" }
            spinner.adapter = ArrayAdapter(
                this, android.R.layout.simple_spinner_dropdown_item, labels
            )
            val target = paired.indexOfFirst { (it.name ?: "").contains("RPP02N", true) }
            if (target >= 0) spinner.setSelection(target)
            status.text = "Status: ${paired.size} perangkat paired ditemukan"
        } catch (e: SecurityException) {
            status.text = "Izin Bluetooth belum diberikan"
        }
    }

    private fun testPrint() {
        if (!hasConnectPermission()) {
            loadDevices()
            return
        }
        if (paired.isEmpty() || spinner.selectedItemPosition !in paired.indices) {
            status.text = "Pairing RPP02N terlebih dahulu"
            return
        }
        val device = paired[spinner.selectedItemPosition]
        status.text = "Menghubungkan ke ${device.name ?: device.address}..."
        thread {
            try {
                BluetoothPrinter.print(device, EscPos.sample())
                runOnUiThread { status.text = "Data ESC/POS berhasil dikirim" }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Gagal: ${e.message ?: "koneksi Bluetooth"}" }
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == permissionRequest) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                loadDevices()
            } else {
                status.text = "Izin Bluetooth ditolak"
            }
        }
    }
}
