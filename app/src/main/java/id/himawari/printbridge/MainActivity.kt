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
import android.animation.ObjectAnimator
import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Calendar
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

class MainActivity : Activity() {
    private lateinit var printer: BluetoothPrinter
    private lateinit var store: PrintStore
    private lateinit var statusView: TextView
    private lateinit var toastView: TextView
    private lateinit var pickerTitle: TextView
    private lateinit var pickerAddress: TextView
    private lateinit var pickerBadge: TextView
    private lateinit var pickerChevron: TextView
    private lateinit var pickerPanel: LinearLayout
    private lateinit var pickerList: LinearLayout
    private lateinit var pickerCount: TextView
    private lateinit var btBtn: TextView
    private lateinit var usbBtn: TextView
    private lateinit var modeBtn: TextView
    private lateinit var errorBadge: TextView
    private lateinit var logList: LinearLayout
    private lateinit var logCount: TextView
    private lateinit var ribbon: TextView
    private lateinit var scrollView: ScrollView
    private var lastSig = ""
    private val pollHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val poller = object : Runnable { override fun run() { refreshHistory(false); pollHandler.postDelayed(this, 2000) } }
    private lateinit var chipRow: LinearLayout
    private var devices: List<BluetoothDevice> = emptyList()
    private var selectedIdx = 0
    private var activeFilter = "ALL"
    private val toastHandler = android.os.Handler(android.os.Looper.getMainLooper())

    /** Kode lama menulis `status.text = ...`; kini otomatis memperbarui baris status dan menampilkan toast bergaya tema. */
    inner class StatusProxy {
        var text: String = ""
            set(value) { field = value; if (this@MainActivity::statusView.isInitialized) statusView.text = value; showToast(value); pollHandler.postDelayed({ refreshHistory(false) }, 600) }
    }
    private val status = StatusProxy()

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
            PrinterPrefs.selectUsb(this, device); renderTransport()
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

    // ---------- Pembantu tampilan tema Sunflower ----------
    private fun label(text: String, sp: Float, color: Int = Sun.BROWN, bold: Boolean = true, mono: Boolean = false): TextView = TextView(this).apply {
        this.text = text; textSize = sp; setTextColor(color)
        typeface = if (mono) Typeface.create(Typeface.MONOSPACE, if (bold) Typeface.BOLD else Typeface.NORMAL)
                   else Typeface.create("sans-serif-medium", if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun cartoonButton(text: String, top: Int, bottom: Int = top, sp: Float = 11.5f, onClick: () -> Unit): TextView = label(text, sp).apply {
        gravity = Gravity.CENTER
        background = Sun.cartoon(this@MainActivity, top, bottom)
        setPadding(dp(10), dp(10), dp(10), dp(13))
        isClickable = true
        setOnClickListener { onClick() }
    }

    private fun lp(w: Int = ViewGroup.LayoutParams.MATCH_PARENT, h: Int = ViewGroup.LayoutParams.WRAP_CONTENT, weight: Float = 0f, top: Int = 0, start: Int = 0, end: Int = 0, bottom: Int = 0) =
        LinearLayout.LayoutParams(w, h, weight).apply { setMargins(dp(start), dp(top), dp(end), dp(bottom)) }

    private fun showToast(message: String) {
        if (!::toastView.isInitialized) return
        val now = Calendar.getInstance()
        toastView.text = "● $message   ${"%02d:%02d:%02d".format(now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), now.get(Calendar.SECOND))}"
        toastView.visibility = View.VISIBLE
        toastView.alpha = 1f
        toastHandler.removeCallbacksAndMessages(null)
        toastHandler.postDelayed({ toastView.animate().alpha(0f).setDuration(200).withEndAction { toastView.visibility = View.GONE }.start() }, 2600)
    }

    private fun buildUi() {
        val frame = FrameLayout(this).apply { setBackgroundColor(Sun.CREAM) }
        val scroll = ScrollView(this).apply { isFillViewport = false; clipChildren = false; clipToPadding = false }
        scrollView = scroll
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; clipChildren = false }
        scroll.addView(content, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        frame.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        toastView = label("", 12f, Sun.CREAM).apply {
            background = Sun.rounded(this@MainActivity, Sun.BROWN, 16f, 2f, Sun.PETAL)
            setPadding(dp(16), dp(10), dp(16), dp(10)); visibility = View.GONE
        }
        frame.addView(toastView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM).apply { setMargins(dp(16), 0, dp(16), dp(64)) })

        // targetSdk 35 memaksa edge-to-edge: pakai inset sistem agar konten tidak tertutup status & navigation bar.
        ViewCompat.setOnApplyWindowInsetsListener(frame) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }
        WindowCompat.getInsetsController(window, window.decorView).apply { isAppearanceLightStatusBars = true; isAppearanceLightNavigationBars = true }

        content.setPadding(dp(16), dp(10), dp(16), dp(76))   // ruang untuk pita callback yang melayang di dasar layar

        // ---- Header: maskot, judul, versi, tombol INFO ----
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val mascot = ImageView(this).apply { setImageResource(R.drawable.ic_sunflower_mascot) }
        header.addView(mascot, LinearLayout.LayoutParams(dp(52), dp(52)))
        ObjectAnimator.ofFloat(mascot, View.ROTATION, -3f, 3f).apply {
            duration = 2000; repeatCount = ObjectAnimator.INFINITE; repeatMode = ObjectAnimator.REVERSE; interpolator = android.view.animation.AccelerateDecelerateInterpolator(); start()
        }
        val titleCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleCol.addView(label("Himawari Print Bridge", 19f).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
        val verRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        verRow.addView(label("v${BuildConfig.VERSION_NAME}", 11f, mono = true).apply {
            background = Sun.rounded(this@MainActivity, Color.parseColor("#80FFD23F"), 12f, 1f, Color.parseColor("#665C3A21")); setPadding(dp(8), dp(1), dp(8), dp(1))
        })
        verRow.addView(label("POS Thermal", 11.5f, Sun.BROWN_LIGHT), lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, start = 6))
        titleCol.addView(verRow, lp(top = 3))
        header.addView(titleCol, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f, start = 10, end = 8))
        header.addView(cartoonButton("ⓘ INFO", Color.parseColor("#FFE066"), Sun.GOLD, 12f) { showInfo() }.apply { setPadding(dp(14), dp(8), dp(14), dp(11)) })
        content.addView(header)

        // ---- Baris status antrean ----
        val statusRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        statusRow.addView(View(this).apply { background = Sun.oval(this@MainActivity, Sun.LEAF, 2f) }, LinearLayout.LayoutParams(dp(13), dp(13)))
        statusView = label("Memulihkan antrean cetak…", 12.5f)
        statusRow.addView(statusView, lp(start = 8))
        content.addView(statusRow, lp(top = 12, start = 4, bottom = 10))

        // ---- Kartu koneksi & printer ----
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; clipChildren = false
            background = Sun.rounded(this@MainActivity, Sun.TAN, 24f, 2f); setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        val inner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Sun.rounded(this@MainActivity, Color.parseColor("#99FDF5E2"), 18f, 2f, Color.parseColor("#735C3A21"), 6f)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        outer.addView(inner)

        val trigger = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; isClickable = true
            background = Sun.cartoon(this@MainActivity, Sun.CARD, Sun.CARD, 16f, 2f)
            setPadding(dp(12), dp(10), dp(12), dp(12))
            setOnClickListener { onPickerTapped() }
        }
        trigger.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_flower_mini); setPadding(dp(5), dp(5), dp(5), dp(5))
            background = Sun.rounded(this@MainActivity, Sun.PALE_YELLOW, 10f, 2f)
        }, LinearLayout.LayoutParams(dp(32), dp(32)))
        val pickCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        pickerTitle = label("Belum ada printer", 16f).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
        pickerAddress = label("", 11.5f, Sun.BROWN_LIGHT, mono = true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
        pickCol.addView(pickerTitle); pickCol.addView(pickerAddress)
        trigger.addView(pickCol, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f, start = 10, end = 6))
        pickerBadge = label("BT", 9.5f, mono = true).apply {
            background = Sun.rounded(this@MainActivity, Sun.LEAF_SOFT, 10f, 1f, Color.parseColor("#805C3A21")); setPadding(dp(8), dp(1), dp(8), dp(1))
        }
        trigger.addView(pickerBadge, lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, end = 6))
        pickerChevron = label("▾", 14f).apply {
            gravity = Gravity.CENTER; background = Sun.rounded(this@MainActivity, Sun.PALE_YELLOW, 8f, 1.5f, Color.parseColor("#995C3A21"))
        }
        trigger.addView(pickerChevron, LinearLayout.LayoutParams(dp(26), dp(26)))
        inner.addView(trigger)

        pickerPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; visibility = View.GONE
            background = Sun.rounded(this@MainActivity, Color.parseColor("#FFFBEA"), 16f, 2f); setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        val panelHead = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        panelHead.addView(label("Pilih Printer Bluetooth", 11.5f), lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        pickerCount = label("0 perangkat", 10f, mono = true).apply {
            background = Sun.rounded(this@MainActivity, Color.parseColor("#99FFD23F"), 10f, 1f, Color.parseColor("#665C3A21")); setPadding(dp(8), dp(1), dp(8), dp(1))
        }
        panelHead.addView(pickerCount)
        pickerPanel.addView(panelHead)
        pickerList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        pickerPanel.addView(pickerList, lp(top = 8))
        inner.addView(pickerPanel, lp(top = 8))

        val twoCols = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btBtn = cartoonButton("⟳  MUAT ULANG BLUETOOTH", Sun.CARD, Sun.CARD, 11f) { loadDevices(); PrintForegroundService.drain(this) }
        usbBtn = cartoonButton("⚯  CARI / GUNAKAN USB OTG", Sun.CARD, Sun.CARD, 11f) { scanUsbPrinters() }
        twoCols.addView(btBtn, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f, end = 4))
        twoCols.addView(usbBtn, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f, start = 4))
        inner.addView(twoCols, lp(top = 10))
        modeBtn = cartoonButton("GUNAKAN BLUETOOTH", Color.parseColor("#FFF6DF"), Color.parseColor("#FFF6DF"), 12f) {
            devices.getOrNull(selectedIdx)?.let { PrinterPrefs.selectBluetooth(this, it.address); status.text = "Transport aktif: Bluetooth"; renderTransport(); PrintForegroundService.drain(this) }
                ?: run { status.text = "Pilih printer Bluetooth terlebih dahulu." }
        }
        inner.addView(modeBtn, lp(top = 10))
        content.addView(outer, lp(bottom = 14))

        // ---- Aksi cepat ----
        content.addView(cartoonButton("✿  CETAK TES", Color.parseColor("#FFE066"), Sun.GOLD, 16f) { printTest() }.apply { setPadding(dp(14), dp(14), dp(14), dp(18)) })
        val actionRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; clipChildren = false }
        actionRow.addView(cartoonButton("↻  CETAK ULANG TERAKHIR", Sun.LEAF_SOFT, Sun.LEAF_SOFT, 11.5f) { confirmReprintLast() }, lp(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f, end = 5))
        val reviewWrap = FrameLayout(this).apply { clipChildren = false; clipToPadding = false }
        reviewWrap.addView(cartoonButton("⚠  TINJAU PEKERJAAN BERMASALAH", Sun.WARM_YELLOW, Sun.WARM_YELLOW, 11.5f) { reviewProblemJobs() }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        errorBadge = label("0", 10f, mono = true).apply {
            gravity = Gravity.CENTER; background = Sun.rounded(this@MainActivity, Sun.LEAF_SOFT, 12f, 2f); setPadding(dp(6), dp(1), dp(6), dp(1)); minWidth = dp(22)
        }
        reviewWrap.addView(errorBadge, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END).apply { setMargins(0, -dp(8), -dp(4), 0) })
        actionRow.addView(reviewWrap, lp(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f, start = 5))
        content.addView(actionRow, lp(top = 12))
        content.addView(cartoonButton("↻  PERBARUI RIWAYAT", Sun.LEAF_SOFT, Sun.LEAF_SOFT, 12f) { refreshHistory(); status.text = "Riwayat aktivitas diperbarui" }, lp(top = 12))

        // ---- Riwayat aktivitas & callback ----
        val logHead = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        logHead.addView(ImageView(this).apply { setImageResource(R.drawable.ic_flower_mini) }, LinearLayout.LayoutParams(dp(20), dp(20)))
        logHead.addView(label("Riwayat Aktivitas & Callback", 14f), lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f, start = 6, end = 6))
        logHead.addView(cartoonButton("🗑 Bersihkan", Sun.RED_SOFT, Sun.RED_SOFT, 10f) { confirmClearHistory() }.apply { setPadding(dp(8), dp(3), dp(8), dp(5)); background = Sun.cartoon(this@MainActivity, Sun.RED_SOFT, Sun.RED_SOFT, 10f, 2f, 1.5f) }, lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, end = 8))
        logCount = label("0 log", 10.5f, Sun.BROWN_LIGHT, mono = true)
        logHead.addView(logCount)
        content.addView(logHead, lp(top = 22, start = 2))

        chipRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        content.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(chipRow) }, lp(top = 10))
        logList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(logList, lp(top = 10))
        ribbon = label("", 11f).apply {
            gravity = Gravity.CENTER
            background = Sun.rounded(this@MainActivity, Color.parseColor("#FFF6DF"), 12f, 2f, Sun.BROWN_LIGHT); setPadding(dp(16), dp(7), dp(16), dp(7))
        }
        // Pita callback melayang di dasar layar (tidak ikut ter-scroll), seperti mockup.
        frame.addView(ribbon, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { setMargins(dp(16), 0, dp(16), dp(14)) })

        setContentView(frame)
        loadDevices()
        refreshHistory()
    }

    // ---------- Pemilih printer ----------
    private fun onPickerTapped() {
        if (PrinterPrefs.transport(this) == "USB") { scanUsbPrinters(); return }
        if (devices.isEmpty()) { status.text = "Tidak ada printer ter-pair. Pair printer dari Pengaturan Android."; return }
        val open = pickerPanel.visibility != View.VISIBLE
        pickerPanel.visibility = if (open) View.VISIBLE else View.GONE
        pickerChevron.text = if (open) "▴" else "▾"
        pickerChevron.background = Sun.rounded(this, if (open) Sun.PETAL else Sun.PALE_YELLOW, 8f, 1.5f, Color.parseColor("#995C3A21"))
    }

    private fun renderPicker() {
        if (!::pickerList.isInitialized) return
        val usb = PrinterPrefs.transport(this) == "USB"
        pickerList.removeAllViews()
        pickerCount.text = "${devices.size} perangkat"
        devices.forEachIndexed { index, device ->
            val active = index == selectedIdx
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; isClickable = true
                background = if (active) Sun.cartoon(this@MainActivity, Color.parseColor("#FFF5CC"), Color.parseColor("#FFE48A"), 14f, 2f)
                             else Sun.cartoon(this@MainActivity, Sun.CARD, Sun.CARD, 14f, 2f)
                setPadding(dp(10), dp(8), dp(10), dp(10))
                setOnClickListener {
                    selectedIdx = index
                    if (PrinterPrefs.transport(this@MainActivity) == "BLUETOOTH") PrinterPrefs.saveSelectedAddress(this@MainActivity, device.address)
                    pickerPanel.visibility = View.GONE; pickerChevron.text = "▾"
                    pickerChevron.background = Sun.rounded(this@MainActivity, Sun.PALE_YELLOW, 8f, 1.5f, Color.parseColor("#995C3A21"))
                    status.text = "Printer dipilih: ${deviceName(device)}"
                    renderPicker()
                }
            }
            row.addView(ImageView(this).apply {
                setImageResource(R.drawable.ic_flower_mini); setPadding(dp(5), dp(5), dp(5), dp(5))
                background = Sun.rounded(this@MainActivity, if (active) Sun.PETAL else Color.parseColor("#FFF9E6"), 9f, 1.8f)
            }, LinearLayout.LayoutParams(dp(30), dp(30)))
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            col.addView(label(deviceName(device), 14f).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
            col.addView(label(device.address, 11f, Sun.BROWN_LIGHT, mono = true))
            row.addView(col, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f, start = 10, end = 6))
            row.addView(label(if (active) "✓ Aktif" else "○ Pilih", 10f).apply {
                background = Sun.rounded(this@MainActivity, if (active) Sun.LEAF_SOFT else Sun.CARD, 12f, 1.8f); setPadding(dp(8), dp(3), dp(8), dp(3))
            })
            pickerList.addView(row, lp(top = if (index == 0) 0 else 6))
        }
        if (usb) {
            pickerTitle.text = "Printer USB OTG"
            pickerAddress.text = PrinterPrefs.selectedUsbId(this)?.let { "VID:PID $it" } ?: (PrinterPrefs.selectedUsbDevice(this) ?: "ketuk untuk memilih")
            pickerBadge.text = "OTG"
        } else {
            val d = devices.getOrNull(selectedIdx)
            pickerTitle.text = d?.let { deviceName(it) } ?: "Belum ada printer"
            pickerAddress.text = d?.address ?: "Pair printer dari Pengaturan Android"
            pickerBadge.text = "BT"
        }
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun deviceName(d: BluetoothDevice): String = try { d.name ?: "Printer" } catch (_: SecurityException) { "Printer" }

    /** Tombol transport aktif berwarna kuning (seperti mockup); lainnya putih. */
    private fun renderTransport() {
        if (!::btBtn.isInitialized) return
        val usb = PrinterPrefs.transport(this) == "USB"
        val pad = { v: TextView -> v.setPadding(dp(10), dp(10), dp(10), dp(13)) }
        btBtn.background = if (usb) Sun.cartoon(this, Sun.CARD) else Sun.cartoon(this, Sun.PETAL_LIGHT, Sun.PETAL)
        usbBtn.background = if (usb) Sun.cartoon(this, Sun.PETAL_LIGHT, Sun.PETAL) else Sun.cartoon(this, Sun.CARD)
        pad(btBtn); pad(usbBtn)
        modeBtn.text = if (usb) "GUNAKAN BLUETOOTH" else "✓ BLUETOOTH AKTIF"
        modeBtn.setPadding(dp(10), dp(10), dp(10), dp(13))
        renderPicker()
    }

    // ---------- Riwayat ----------
    private val monthsId = arrayOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")
    private fun formatTime(ms: Long): String {
        val c = Calendar.getInstance().apply { timeInMillis = ms }
        return "%02d %s %d • %02d:%02d:%02d".format(c.get(Calendar.DAY_OF_MONTH), monthsId[c.get(Calendar.MONTH)], c.get(Calendar.YEAR), c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), c.get(Calendar.SECOND))
    }

    private fun groupOf(status: String): String = when (status) {
        "SUCCESS", "CALLBACK_SENT" -> "SUCCESS"
        "QUEUED", "PRINTING", "RETRY_QUEUED", "CALLBACK_QUEUED" -> "PRINTING"
        "CALLBACK_SKIPPED" -> "SKIPPED"
        else -> "FAILED"   // FAILED, PARTIAL, UNKNOWN, CALLBACK_FAILED, CALLBACK_ABANDONED, CALLBACK_QUEUE_ERROR
    }

    private fun badgeColors(status: String): Triple<Int, Int, Int> = when (groupOf(status)) {   // latar, teks, garis
        "SUCCESS" -> Triple(Color.parseColor("#DCFCE7"), Color.parseColor("#166534"), Sun.LEAF)
        "PRINTING" -> Triple(Color.parseColor("#FEF3C7"), Color.parseColor("#92400E"), Color.parseColor("#F59E0B"))
        "SKIPPED" -> Triple(Color.parseColor("#FFEDD5"), Color.parseColor("#9A3412"), Color.parseColor("#FB923C"))
        else -> Triple(Sun.RED_SOFT, Sun.RED_DARK, Color.parseColor("#F87171"))
    }

    private fun renderChips() {
        chipRow.removeAllViews()
        listOf("ALL" to "Semua", "SUCCESS" to "Success", "PRINTING" to "Printing", "SKIPPED" to "Skipped", "FAILED" to "Gagal").forEach { (key, name) ->
            val on = key == activeFilter
            chipRow.addView(label(name, 11f, bold = on).apply {
                background = if (on) Sun.cartoon(this@MainActivity, Sun.PETAL, Sun.PETAL, 20f, 2f)
                             else Sun.rounded(this@MainActivity, Sun.CARD, 20f, 2f, Color.parseColor("#595C3A21"))
                setPadding(dp(14), dp(5), dp(14), dp(if (on) 8 else 5)); isClickable = true
                setOnClickListener { activeFilter = key; renderLogs() }
            }, lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, end = 6, bottom = 2))
        }
    }

    private fun renderLogs() {
        if (!::logList.isInitialized) return
        renderChips()
        val all = store.recentEvents(100)
        val shown = if (activeFilter == "ALL") all else all.filter { groupOf(it.status) == activeFilter }
        logCount.text = "${shown.size} log"
        logList.removeAllViews()
        if (shown.isEmpty()) {
            logList.addView(label("Belum ada riwayat pada kategori ini.", 12f, Sun.BROWN_LIGHT, bold = false).apply {
                gravity = Gravity.CENTER
                background = Sun.rounded(this@MainActivity, Sun.CARD, 16f, 1.5f, Color.parseColor("#4D5C3A21"), 6f); setPadding(dp(16), dp(22), dp(16), dp(22))
            })
        }
        shown.forEachIndexed { i, e ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = Sun.rounded(this@MainActivity, Sun.CARD, 16f, 1.8f, Color.parseColor("#735C3A21")); setPadding(dp(12), dp(10), dp(12), dp(10))
            }
            val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            left.addView(idChip(e.receiptId, 11f), lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            left.addView(label(formatTime(e.at), 10f, Sun.BROWN_LIGHT, bold = false, mono = true), lp(top = 2))
            top.addView(left, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f, end = 8))
            val (bg, fg, line) = badgeColors(e.status)
            top.addView(label(e.status, 10f, fg, mono = true).apply {
                background = Sun.rounded(this@MainActivity, bg, 14f, 1.5f, line); setPadding(dp(9), dp(2), dp(9), dp(2))
            })
            card.addView(top)
            card.addView(View(this).apply { setBackgroundColor(Color.parseColor("#335C3A21")) }, lp(ViewGroup.LayoutParams.MATCH_PARENT, 1, top = 7))
            card.addView(label(e.detail, 11f, Color.parseColor("#E65C3A21"), bold = false), lp(top = 6))
            logList.addView(card, lp(top = if (i == 0) 0 else 8))
        }
        val c = store.callbackCounts()
        ribbon.text = "✔ Callback tersimpan: ${c.first} pending dari ${c.second} event"
    }

    /** Kerangka dialog bertema: kotak berbingkai cokelat, pita judul yang rata dengan sisi dalam bingkai, lalu isi (build). */
    private fun themedDialog(heading: String, headerColor: Int = Sun.WARM_YELLOW, build: (LinearLayout, Dialog) -> Unit): Dialog {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Sun.rounded(this@MainActivity, Sun.CREAM, 24f, 2.5f)
            setPadding(dp(3), dp(3), dp(3), dp(3))   // isi (termasuk pita judul) berada di dalam bingkai, bukan menimpanya
        }
        val r = dp(21).toFloat()
        box.addView(label(heading, 14f).apply {
            background = GradientDrawable().apply { setColor(headerColor); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f) }
            setPadding(dp(18), dp(13), dp(18), dp(13))
        })
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(17), dp(14), dp(17), dp(16)) }
        build(body, dialog)
        box.addView(body)
        dialog.setContentView(box)
        dialog.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setLayout((resources.displayMetrics.widthPixels * 0.92f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
        dialog.show()
        return dialog
    }

    /** Blok warna untuk ID struk (dipakai di dialog dan kartu riwayat). */
    private fun idChip(id: String, sp: Float = 12.5f): TextView = label(id, sp, mono = true).apply {
        background = Sun.rounded(this@MainActivity, Color.parseColor("#FFE9A8"), 8f, 1.2f, Color.parseColor("#80F9B816"))
        setPadding(dp(8), dp(3), dp(8), dp(3)); maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
    }

    private fun cuteDialog(heading: String, title: String, message: String, button: String, headerColor: Int = Sun.TAN) {
        themedDialog(heading) { body, dialog ->
            body.addView(label(title, 14f).apply { gravity = Gravity.CENTER })
            body.addView(label(message, 12.5f, Color.parseColor("#CC5C3A21"), bold = false).apply { gravity = Gravity.CENTER }, lp(top = 8))
            body.addView(cartoonButton(button, headerColor, headerColor, 12.5f) { dialog.dismiss() }, lp(top = 14))
        }
    }

    /** Konfirmasi bergaya tema: pertanyaan, ID struk berblok warna, catatan, lalu tombol Batal dan aksi. */
    private fun confirmDialog(heading: String, question: String, id: String, note: String, okLabel: String, onOk: () -> Unit) {
        themedDialog(heading) { body, dialog ->
            body.addView(label(question, 14f, bold = false).apply { gravity = Gravity.CENTER })
            body.addView(idChip(id, 13.5f), lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, top = 8).apply { gravity = Gravity.CENTER_HORIZONTAL })
            body.addView(label(note, 12f, Color.parseColor("#999999"), bold = false).apply { gravity = Gravity.CENTER }, lp(top = 10))
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(cartoonButton("Batal", Sun.CARD, Sun.CARD, 12.5f) { dialog.dismiss() }, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f, end = 5))
            row.addView(cartoonButton(okLabel, Color.parseColor("#FFE066"), Sun.GOLD, 12.5f) { dialog.dismiss(); onOk() }, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f, start = 5))
            body.addView(row, lp(top = 16))
        }
    }

    private fun showInfo() {
        val usb = PrinterPrefs.transport(this) == "USB"
        val c = store.callbackCounts()
        cuteDialog(
            "Himawari Print Bridge v${BuildConfig.VERSION_NAME}",
            "Penghubung cetak struk POS ke printer thermal",
            "Transport aktif: ${if (usb) "USB OTG" else "Bluetooth"}\nPrinter Bluetooth ter-pair: ${devices.size}\nCallback: ${c.first} pending dari ${c.second} event\n\nMendukung Bluetooth dan USB OTG (beta).\nCopyright © Himawari-hub 2026",
            "Oke, Mengerti!", Sun.PETAL
        )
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
            val saved = PrinterPrefs.selectedAddress(this)
            selectedIdx = devices.indexOfFirst { it.address == saved }.let { if (it >= 0) it else 0 }
            status.text = if (devices.isEmpty()) "Tidak ada printer ter-pair. Pair printer dari Pengaturan Android." else "Printer ditemukan: ${devices.size}"
        } catch (error: Exception) {
            devices = emptyList()
            status.text = "Izin Bluetooth diperlukan: ${error.message}"
        }
        renderPicker()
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
                PrinterPrefs.selectUsb(this@MainActivity, device); renderTransport()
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
                PrinterPrefs.selectUsb(this, device); renderTransport()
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
            cuteDialog("Tinjau Pekerjaan Bermasalah", "Semua Antrean Lancar!", "Tidak ditemukan pekerjaan cetak yang gagal (0 error), sebagian, atau tidak diketahui.", "Tutup", Sun.LEAF_SOFT)
            return
        }
        themedDialog("Pilih pekerjaan untuk ditinjau") { body, dialog ->
            val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = Sun.rounded(this@MainActivity, Sun.CARD, 14f, 1.5f, Color.parseColor("#735C3A21")); clipToOutline = true }
            jobs.forEachIndexed { i, job ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL; isClickable = true
                    setBackgroundColor(if (i % 2 == 0) Sun.CARD else Color.parseColor("#F6EBD2"))   // baris selang-seling
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                    setOnClickListener { dialog.dismiss(); confirmRetry(job) }
                }
                val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                top.addView(idChip(job.receipt.id, 15f), lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f, end = 8))
                val (bg, fg, line) = badgeColors(job.status)
                top.addView(label(job.status, 10f, fg, mono = true).apply {
                    background = Sun.rounded(this@MainActivity, bg, 14f, 1.5f, line); setPadding(dp(9), dp(2), dp(9), dp(2))
                })
                row.addView(top)
                row.addView(label(job.detail, 13f, Color.parseColor("#999999"), bold = false), lp(top = 5))
                list.addView(row)
            }
            val scroll = ScrollView(this).apply { addView(list) }
            val h = if (jobs.size > 4) (resources.displayMetrics.heightPixels * 0.5f).toInt() else ViewGroup.LayoutParams.WRAP_CONTENT
            body.addView(scroll, lp(ViewGroup.LayoutParams.MATCH_PARENT, h))
            body.addView(cartoonButton("Tutup", Sun.CARD, Sun.CARD, 12.5f) { dialog.dismiss() }, lp(top = 14))
        }
    }

    private fun confirmRetry(job: StoredPrintJob) {
        confirmDialog("Konfirmasi cetak ulang", "Cetak ulang struk ini?", job.receipt.id,
            "Pastikan printer sudah tersambung dan periksa apakah struk sebelumnya sudah tercetak. Percobaan baru dibuat tanpa menghapus riwayat lama.",
            "Ya, cetak ulang") { PrintForegroundService.retry(this, job) }
    }

    private fun confirmReprintLast() {
        val receipt = store.lastReceipt()
        if (receipt == null) {
            status.text = "Belum ada transaksi berhasil untuk dicetak ulang."
            return
        }
        confirmDialog("Cetak ulang transaksi?", "Cetak ulang transaksi ini?", receipt.id,
            "Ini membuat pekerjaan baru dan mempertahankan riwayat sebelumnya.", "Cetak ulang") { PrintForegroundService.retry(this, receipt, null) }
    }

    private fun confirmClearHistory() {
        themedDialog("Bersihkan riwayat?", Sun.RED_SOFT) { body, dialog ->
            body.addView(label("Semua baris riwayat aktivitas akan dihapus dari layar ini.", 13.5f, bold = false).apply { gravity = Gravity.CENTER })
            body.addView(label("Pekerjaan cetak, antrean, dan callback yang belum terkirim tidak ikut terhapus.", 12f, Color.parseColor("#999999"), bold = false).apply { gravity = Gravity.CENTER }, lp(top = 8))
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(cartoonButton("Batal", Sun.CARD, Sun.CARD, 12.5f) { dialog.dismiss() }, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f, end = 5))
            row.addView(cartoonButton("Ya, bersihkan", Color.parseColor("#FCA5A5"), Color.parseColor("#F87171"), 12.5f) {
                dialog.dismiss(); store.clearEvents(); refreshHistory(true); status.text = "Riwayat dibersihkan"
            }, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f, start = 5))
            body.addView(row, lp(top = 16))
        }
    }

    private fun printTest() {
        val receipt = Receipt(
            id = "TEST-${System.currentTimeMillis()}", store = "HIMAWARI PRINT BRIDGE", date = "Tes printer", cashier = "Admin",
            items = listOf(ReceiptLine("Cetak uji", "1", "1.000", "1.000")), subtotal = "1.000", discount = "0", tax = "0",
            grandTotal = "1.000", payment = "Tunai", footer = "Printer siap"
        )
        PrintForegroundService.enqueue(this, receipt)
    }

    /** Segarkan daftar. force=false (polling) hanya menggambar ulang bila isi antrean/riwayat berubah, dan posisi scroll dijaga. */
    private fun refreshHistory(force: Boolean = true) {
        if (!::logList.isInitialized) return
        val c = store.callbackCounts()
        val sig = "${store.lastEventId()}|${c.first}|${c.second}|${store.problemJobCount()}|${store.hasQueuedJobs()}"
        if (!force && sig == lastSig) return
        lastSig = sig
        if (!store.hasQueuedJobs()) statusView.text = "Antrean siap • ${devices.size} printer ditemukan"
        errorBadge.text = store.problemJobCount().toString()
        val y = scrollView.scrollY
        renderTransport()
        renderLogs()
        scrollView.post { scrollView.scrollTo(0, y) }
    }

    override fun onResume() {
        super.onResume()
        if (::store.isInitialized) { refreshHistory(); pollHandler.removeCallbacks(poller); pollHandler.postDelayed(poller, 2000) }
    }

    override fun onPause() {
        pollHandler.removeCallbacks(poller)
        super.onPause()
    }

    companion object { private const val REQUEST_BT_PERMISSION = 44 }
}
