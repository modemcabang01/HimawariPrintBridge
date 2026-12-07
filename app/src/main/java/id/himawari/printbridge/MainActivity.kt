package id.himawari.printbridge

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothDevice
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import android.widget.*
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var printer: BluetoothPrinter
    private lateinit var store: PrintStore
    private lateinit var status: TextView
    private lateinit var history: TextView
    private lateinit var spinner: Spinner
    private var devices: List<BluetoothDevice> = emptyList()
    private val worker = Executors.newSingleThreadExecutor()
    private var currentReceiptId: String? = null
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); printer=BluetoothPrinter(this); store=PrintStore(this); buildUi(); handleIntent(intent); requestBtPermission() }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); handleIntent(intent) }
    private fun buildUi() {
        val root = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(24,24,24,24) }
        root.addView(TextView(this).apply { text="Himawari Print Bridge 0.3.1"; textSize=22f })
        status=TextView(this).apply { text="Pilih printer Bluetooth"; textSize=16f }
        root.addView(status)
        spinner=Spinner(this); root.addView(spinner)
        root.addView(Button(this).apply { text="Muat ulang printer"; setOnClickListener { loadDevices() } })
        root.addView(Button(this).apply { text="Cetak tes"; setOnClickListener { printTest() } })
        root.addView(Button(this).apply { text="Perbarui riwayat"; setOnClickListener { history.text=store.historyText() } })
        history=TextView(this).apply { textSize=12f }
        root.addView(ScrollView(this).apply { addView(history) }, ViewGroup.LayoutParams(-1,0).also { it.height=0 })
        setContentView(root); loadDevices(); history.text=store.historyText()
    }
    private fun requestBtPermission() {
        if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)!=PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 44)
    }
    private fun loadDevices() {
        try {
            devices=printer.pairedDevices()
            spinner.adapter=ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, devices.map { "${it.name ?: "Printer"} (${it.address})" })
            status.text=if(devices.isEmpty()) "Tidak ada printer ter-pair. Pair printer dari Pengaturan Android." else "Printer ditemukan: ${devices.size}"
        } catch(e: Exception) { status.text="Izin Bluetooth diperlukan: ${e.message}" }
    }
    private fun selected(): BluetoothDevice? = devices.getOrNull(spinner.selectedItemPosition)
    private fun handleIntent(i: Intent?) {
        if (i?.action != Intent.ACTION_VIEW || i.data == null) return
        try {
            val r=Receipt.fromDeepLink(i.data!!)
            if (r.id.isBlank()) error("ID transaksi wajib ada")
            currentReceiptId=r.id
            if (store.alreadyPrinted(r.id)) {
                status.text="Transaksi ${r.id} sudah pernah dicetak. Duplikasi dicegah."
                store.addHistory(r.id,"DUPLICATE","Cetak otomatis dibatalkan")
                return
            }
            printReceipt(r)
        } catch(e: Exception) { status.text="Data cetak tidak valid: ${e.message}" }
    }
    private fun printReceipt(r: Receipt) {
        if(busy) { status.text="Printer sedang memproses pekerjaan lain."; return }
        val d=selected()
        if(d==null) { status.text="Pilih dan pair printer terlebih dahulu."; return }
        busy=true; status.text="Menghubungkan dan mencetak ${r.id}..."
        worker.execute {
            try {
                printer.send(d, EscPosEncoder.encode(r))
                store.markPrinted(r.id); store.addHistory(r.id,"SUCCESS","Terkirim ke ${d.name ?: d.address}")
                runOnUiThread { busy=false; status.text="Cetak berhasil: ${r.id}"; history.text=store.historyText() }
            } catch(e: Exception) {
                store.addHistory(r.id,"FAILED",e.message ?: "Koneksi gagal")
                runOnUiThread { busy=false; status.text="Gagal mencetak: ${e.message}. Tekan cetak tes/ulang transaksi." ; history.text=store.historyText() }
            }
        }
    }
    private fun printTest() {
        val r=Receipt("TEST-${System.currentTimeMillis()}","HIMAWARI PRINT BRIDGE","Tes printer","Admin",
            listOf(ReceiptLine("Cetak uji","1","1.000","1.000")),"1.000","0","0","1.000","Tunai","Printer siap")
        printReceipt(r)
    }
    override fun onDestroy() { super.onDestroy(); worker.shutdown() }
}
