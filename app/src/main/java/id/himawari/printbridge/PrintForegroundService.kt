package id.himawari.printbridge

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Owns the persistent print queue independently from the launcher UI.
 * A browser deep link enters through PrintEntryActivity, starts this foreground
 * service, then immediately closes the entry activity.
 */
class PrintForegroundService : Service() {
    private lateinit var store: PrintStore
    private val executor = Executors.newSingleThreadExecutor()
    private val draining = AtomicBoolean(false)
    @Volatile private var latestStartId = 0

    override fun onCreate() {
        super.onCreate()
        store = PrintStore(applicationContext)
        // Only run once when the service process is created: interrupted PRINTING
        // jobs become UNKNOWN and are never automatically reprinted.
        store.recoverInterruptedJobs()
        createNotificationChannel()
        if (!safeStartInForeground("Menyiapkan antrean cetak…")) { stopSelf(); return }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        latestStartId = startId
        if (!::store.isInitialized || !safeStartInForeground("Menyiapkan antrean cetak…")) {
            // Tanpa foreground tetap simpan struk ke antrean agar tidak hilang; dicetak saat aplikasi dibuka.
            if (::store.isInitialized) handleIntent(intent)
            stopSelfResult(startId)
            return START_NOT_STICKY
        }
        handleIntent(intent)
        drainQueue()
        return START_NOT_STICKY
    }

    private fun handleIntent(intent: Intent?) {
        when (intent?.action) {
            ACTION_ENQUEUE -> {
                val raw = intent.getStringExtra(EXTRA_RECEIPT_JSON)
                if (!raw.isNullOrBlank()) {
                    try {
                        val receipt = Receipt.fromJson(JSONObject(raw))
                        enqueueReceipt(receipt, false, null)
                    } catch (error: Exception) {
                        store.addDiagnostic("(unknown)", "INVALID_RECEIPT", error.message ?: "Data struk tidak valid")
                    }
                }
            }
            ACTION_RETRY -> {
                val raw = intent.getStringExtra(EXTRA_RECEIPT_JSON)
                val parent = intent.getStringExtra(EXTRA_PARENT_JOB_ID)
                if (!raw.isNullOrBlank()) {
                    try { enqueueReceipt(Receipt.fromJson(JSONObject(raw)), true, parent) }
                    catch (error: Exception) { store.addDiagnostic("(unknown)", "INVALID_RETRY", error.message ?: "Data retry tidak valid") }
                }
            }
            ACTION_DRAIN, null -> Unit
        }
    }

    private fun enqueueReceipt(receipt: Receipt, manualRetry: Boolean, parentJobId: String?) {
        val jobId = store.enqueue(receipt, parentJobId, manualRetry)
        if (jobId == null) {
            store.addDiagnostic(receipt.id, "DUPLICATE", "Permintaan cetak otomatis ditolak karena receipt_id sudah memiliki pekerjaan")
            queueCallback(receipt, "DUPLICATE", "Receipt ID sudah memiliki pekerjaan; cetak otomatis dicegah", null)
            return
        }
        queueCallback(receipt, "QUEUED", if (manualRetry) "Cetak ulang disetujui pengguna" else "Masuk antrean cetak", null)
    }

    private fun drainQueue() {
        if (!draining.compareAndSet(false, true)) return
        executor.execute {
            var blockedByPrinter = false
            try {
                while (true) {
                    val transport = PrinterPrefs.transport(this)
                    val bluetooth = if (transport == "BLUETOOTH") try { resolvePrinter() } catch (_: SecurityException) { null } else null
                    val usb = if (transport == "USB") resolveUsbPrinter() else null
                    if ((transport == "BLUETOOTH" && bluetooth == null) || (transport == "USB" && usb == null)) {
                        blockedByPrinter = true
                        updateNotification("Antrean tersimpan. Periksa koneksi dan izin printer $transport melalui aplikasi Himawari Print Bridge.")
                        break
                    }
                    val job = store.claimNextQueued() ?: break
                    val printerLabel = if (transport == "USB") usb!!.deviceName else try { bluetooth!!.name ?: bluetooth.address } catch (_: SecurityException) { bluetooth!!.address }
                    updateNotification("Mencetak ${job.receipt.id} melalui $printerLabel…")
                    queueCallback(job.receipt, "PRINTING", "Proses cetak dimulai melalui $transport", printerLabel)
                    try {
                        val data = EscPosEncoder.encode(job.receipt)
                        if (transport == "USB") UsbPrinter(this).send(usb!!, data) else BluetoothPrinter(this).send(bluetooth!!, data)
                        store.setStatus(job, "SUCCESS", "Data struk terkirim ke $printerLabel; keluaran kertas tidak dapat dikonfirmasi oleh $transport")
                        store.saveLastReceipt(job.receipt)
                        queueCallback(job.receipt, "SUCCESS", "Data struk terkirim melalui $transport", printerLabel)
                        updateNotification("Selesai: ${job.receipt.id}")
                    } catch (error: Exception) {
                        val state = when (error) {
                            is BluetoothPrintException -> error.printStatus
                            is UsbPrintException -> error.printStatus
                            else -> "FAILED"
                        }
                        val detail = error.message ?: "Kesalahan komunikasi printer $transport"
                        store.setStatus(job, state, detail)
                        queueCallback(job.receipt, state, detail, printerLabel)
                        updateNotification("$state: ${job.receipt.id}. Buka aplikasi untuk meninjau.")
                        // Failed/partial jobs are not automatically reprinted.
                    }
                }
            } finally {
                draining.set(false)
                if (!blockedByPrinter && store.hasQueuedJobs()) {
                    drainQueue()
                } else {
                    val id = latestStartId
                    stopForegroundCompat()
                    stopSelfResult(id)
                }
            }
        }
    }

    private fun resolveUsbPrinter(): android.hardware.usb.UsbDevice? {
        val manager = getSystemService(Context.USB_SERVICE) as android.hardware.usb.UsbManager
        val selected = PrinterPrefs.selectedUsbDevice(this)
        val selectedId = PrinterPrefs.selectedUsbId(this)
        val device = manager.deviceList.values.firstOrNull { selectedId != null && "${it.vendorId}:${it.productId}" == selectedId }
            ?: manager.deviceList.values.firstOrNull { it.deviceName == selected } ?: return null
        return if (manager.hasPermission(device)) device else null
    }

    @Suppress("DEPRECATION")
    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) stopForeground(STOP_FOREGROUND_REMOVE)
        else stopForeground(true)
    }

    private fun resolvePrinter(): BluetoothDevice? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return null
        val adapter = BluetoothAdapter.getDefaultAdapter() ?: return null
        if (!adapter.isEnabled) return null
        val paired = adapter.bondedDevices ?: return null
        if (paired.isEmpty()) return null
        val saved = PrinterPrefs.selectedAddress(this)
        // Jangan diam-diam mencetak ke perangkat lain (mis. headset) bila printer pilihan tidak ada.
        return if (saved != null) paired.firstOrNull { it.address == saved } else paired.firstOrNull()
    }

    private fun queueCallback(receipt: Receipt, state: String, detail: String, printerName: String?) {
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

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Himawari Print", NotificationManager.IMPORTANCE_LOW))
        }
    }

    private fun buildNotification(message: String): Notification {
        val open = Intent(this, MainActivity::class.java)
        val pending = PendingIntent.getActivity(this, 0, open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_save)
            .setContentTitle("Himawari Print Bridge")
            .setContentText(message)
            .setContentIntent(pending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    /** Android 14+ melempar SecurityException bila izin Bluetooth/USB belum ada; jangan sampai aplikasi crash. */
    private fun safeStartInForeground(message: String): Boolean = try {
        startInForeground(message); true
    } catch (error: Exception) {
        try { PrintStore(applicationContext).addDiagnostic("(service)", "FOREGROUND_FAILED", error.message ?: error.javaClass.simpleName) } catch (_: Exception) { }
        false
    }

    private fun startInForeground(message: String) {
        val notification = buildNotification(message)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(message: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(message))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "himawari_print_service"
        private const val NOTIFICATION_ID = 4201
        const val ACTION_ENQUEUE = "id.himawari.printbridge.action.ENQUEUE"
        const val ACTION_RETRY = "id.himawari.printbridge.action.RETRY"
        const val ACTION_DRAIN = "id.himawari.printbridge.action.DRAIN"
        const val EXTRA_RECEIPT_JSON = "receipt_json"
        const val EXTRA_PARENT_JOB_ID = "parent_job_id"

        fun enqueue(context: Context, receipt: Receipt) {
            val intent = Intent(context, PrintForegroundService::class.java)
                .setAction(ACTION_ENQUEUE)
                .putExtra(EXTRA_RECEIPT_JSON, receipt.toJson().toString())
            start(context, intent)
        }

        fun retry(context: Context, job: StoredPrintJob) {
            retry(context, job.receipt, job.jobId)
        }

        fun retry(context: Context, receipt: Receipt, parentJobId: String? = null) {
            val intent = Intent(context, PrintForegroundService::class.java)
                .setAction(ACTION_RETRY)
                .putExtra(EXTRA_RECEIPT_JSON, receipt.toJson().toString())
            if (parentJobId != null) intent.putExtra(EXTRA_PARENT_JOB_ID, parentJobId)
            start(context, intent)
        }

        fun drain(context: Context) {
            val intent = Intent(context, PrintForegroundService::class.java).setAction(ACTION_DRAIN)
            start(context, intent)
        }

        private fun start(context: Context, intent: Intent) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent)
                else context.startService(intent)
            } catch (error: Exception) {
                // Mis. ForegroundServiceStartNotAllowedException; antrean tetap tersimpan dan dilanjutkan saat aplikasi dibuka.
                try { PrintStore(context).addDiagnostic("(service)", "SERVICE_START_FAILED", error.message ?: error.javaClass.simpleName) } catch (_: Exception) { }
            }
        }
    }
}
