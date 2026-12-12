package id.himawari.printbridge

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONObject
import org.json.JSONArray
import java.util.UUID

data class PendingCallback(
    val callbackId: String,
    val receipt: Receipt,
    val status: String,
    val detail: String,
    val printer: String?,
    val attempts: Int,
    val createdAt: Long = System.currentTimeMillis()
)

data class StoredPrintJob(
    val jobId: String,
    val receipt: Receipt,
    val status: String,
    val detail: String,
    val attempts: Int,
    val parentJobId: String?
)

data class LogEvent(val receiptId: String, val status: String, val detail: String, val at: Long)

/**
 * Satu instance bersama untuk seluruh proses (service, worker, activity), agar @Synchronized
 * benar-benar saling mengunci dan tidak ada beberapa koneksi SQLite yang berebut tulis.
 * Pemanggilan lama `PrintStore(context)` tetap berfungsi lewat operator invoke di companion.
 */
class PrintStore private constructor(ctx: Context) : SQLiteOpenHelper(ctx, "himawari_print_jobs.db", null, 2) {
    companion object {
        @Volatile private var shared: PrintStore? = null
        operator fun invoke(context: Context): PrintStore =
            shared ?: synchronized(this) {
                shared ?: PrintStore(context.applicationContext).also { shared = it }
            }
        private const val KEEP_DAYS_DELIVERED = 14L
        private const val KEEP_EVENTS = 2000
    }

    private val prefs = ctx.getSharedPreferences("printbridge", Context.MODE_PRIVATE)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE print_jobs (
                job_id TEXT PRIMARY KEY,
                receipt_id TEXT NOT NULL,
                receipt_json TEXT NOT NULL,
                status TEXT NOT NULL,
                detail TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                attempts INTEGER NOT NULL DEFAULT 0,
                parent_job_id TEXT NULL
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX idx_print_jobs_status_created ON print_jobs(status, created_at)")
        db.execSQL("CREATE INDEX idx_print_jobs_receipt ON print_jobs(receipt_id, created_at)")
        db.execSQL("CREATE TABLE printed_receipts (receipt_id TEXT PRIMARY KEY, printed_at INTEGER NOT NULL)")
        // Preserve duplicate protection from v0.3.4 SharedPreferences.
        val legacyIds = JSONArray(prefs.getString("printed_ids", "[]"))
        for (i in 0 until legacyIds.length()) {
            val id = legacyIds.optString(i)
            if (id.isNotBlank()) {
                val values = ContentValues().apply { put("receipt_id", id); put("printed_at", System.currentTimeMillis()) }
                db.insertWithOnConflict("printed_receipts", null, values, SQLiteDatabase.CONFLICT_IGNORE)
            }
        }
        db.execSQL("""
            CREATE TABLE print_events (
                event_id INTEGER PRIMARY KEY AUTOINCREMENT,
                job_id TEXT NULL,
                receipt_id TEXT NOT NULL,
                status TEXT NOT NULL,
                detail TEXT NOT NULL DEFAULT '',
                at INTEGER NOT NULL
            )
        """.trimIndent())
        createCallbackOutbox(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createCallbackOutbox(db)
    }

    private fun createCallbackOutbox(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS callback_outbox (
                callback_id TEXT PRIMARY KEY,
                receipt_json TEXT NOT NULL,
                status TEXT NOT NULL,
                detail TEXT NOT NULL DEFAULT '',
                printer TEXT NULL,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                attempts INTEGER NOT NULL DEFAULT 0,
                last_error TEXT NOT NULL DEFAULT '',
                delivered_at INTEGER NULL
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_callback_outbox_pending ON callback_outbox(delivered_at, created_at)")
    }

    @Synchronized
    fun recoverInterruptedJobs() {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val now = System.currentTimeMillis()
            val c = db.rawQuery("SELECT job_id, receipt_id FROM print_jobs WHERE status='PRINTING'", null)
            val interrupted = mutableListOf<Pair<String, String>>()
            c.use { while (it.moveToNext()) interrupted += it.getString(0) to it.getString(1) }
            interrupted.forEach { (jobId, receiptId) ->
                updateStatus(db, jobId, receiptId, "UNKNOWN", "Aplikasi berhenti ketika proses cetak berlangsung; hasil fisik perlu diperiksa.", now)
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    @Synchronized
    fun enqueue(receipt: Receipt, parentJobId: String? = null, manualRetry: Boolean = false): String? {
        val db = writableDatabase
        if (manualRetry && parentJobId != null) {
            // Cegah klik ganda "cetak ulang" membuat dua pekerjaan dari induk yang sama.
            val parent = db.rawQuery("SELECT status FROM print_jobs WHERE job_id=?", arrayOf(parentJobId))
            val st = parent.use { if (it.moveToFirst()) it.getString(0) else null }
            if (st == "RETRY_QUEUED") return null
        }
        if (!manualRetry) {
            val printed = db.rawQuery("SELECT 1 FROM printed_receipts WHERE receipt_id=? LIMIT 1", arrayOf(receipt.id))
            val wasPrinted = printed.use { it.moveToFirst() }
            if (wasPrinted) return null
            val c = db.rawQuery(
                "SELECT status FROM print_jobs WHERE receipt_id=? ORDER BY created_at DESC LIMIT 1",
                arrayOf(receipt.id)
            )
            val hasJob = c.use { it.moveToFirst() }
            if (hasJob) return null
        }
        val jobId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("job_id", jobId)
            put("receipt_id", receipt.id)
            put("receipt_json", receipt.toJson().toString())
            put("status", "QUEUED")
            put("detail", if (manualRetry) "Cetak ulang disetujui pengguna" else "Masuk antrean cetak")
            put("created_at", now)
            put("updated_at", now)
            put("attempts", 0)
            if (parentJobId == null) putNull("parent_job_id") else put("parent_job_id", parentJobId)
        }
        db.beginTransaction()
        try {
            db.insertOrThrow("print_jobs", null, values)
            addEvent(db, jobId, receipt.id, "QUEUED", values.getAsString("detail") ?: "", now)
            if (manualRetry && parentJobId != null) {
                updateStatus(db, parentJobId, receipt.id, "RETRY_QUEUED", "Cetak ulang dibuat sebagai pekerjaan baru: $jobId", now)
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        return jobId
    }

    @Synchronized
    fun claimNextQueued(): StoredPrintJob? {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val c = db.rawQuery(
                "SELECT job_id, receipt_json, status, detail, attempts, parent_job_id FROM print_jobs WHERE status='QUEUED' ORDER BY created_at ASC LIMIT 1",
                null
            )
            val row = c.use {
                if (!it.moveToFirst()) null else StoredPrintJob(
                    it.getString(0), Receipt.fromJson(JSONObject(it.getString(1))),
                    it.getString(2), it.getString(3), it.getInt(4),
                    if (it.isNull(5)) null else it.getString(5)
                )
            } ?: run { db.setTransactionSuccessful(); return null }
            updateStatus(db, row.jobId, row.receipt.id, "PRINTING", "Proses cetak dimulai", System.currentTimeMillis(), row.attempts + 1)
            db.setTransactionSuccessful()
            return row.copy(status = "PRINTING", detail = "Proses cetak dimulai", attempts = row.attempts + 1)
        } finally { db.endTransaction() }
    }

    @Synchronized
    fun setStatus(job: StoredPrintJob, status: String, detail: String) {
        val db = writableDatabase
        val now = System.currentTimeMillis()
        updateStatus(db, job.jobId, job.receipt.id, status, detail, now, job.attempts)
        if (status == "SUCCESS") {
            val values = ContentValues().apply { put("receipt_id", job.receipt.id); put("printed_at", now) }
            db.insertWithOnConflict("printed_receipts", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    private fun updateStatus(db: SQLiteDatabase, jobId: String, receiptId: String, status: String, detail: String, now: Long, attempts: Int? = null) {
        val values = ContentValues().apply {
            put("status", status); put("detail", detail); put("updated_at", now)
            if (attempts != null) put("attempts", attempts)
        }
        db.update("print_jobs", values, "job_id=?", arrayOf(jobId))
        addEvent(db, jobId, receiptId, status, detail, now)
    }

    private fun addEvent(db: SQLiteDatabase, jobId: String?, receiptId: String, status: String, detail: String, at: Long) {
        val values = ContentValues().apply {
            if (jobId == null) putNull("job_id") else put("job_id", jobId)
            put("receipt_id", receiptId); put("status", status); put("detail", detail); put("at", at)
        }
        db.insert("print_events", null, values)
    }

    @Synchronized
    fun enqueueCallback(receipt: Receipt, status: String, detail: String, printer: String?): String {
        val db = writableDatabase
        val callbackId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("callback_id", callbackId)
            put("receipt_json", receipt.toJson().toString())
            put("status", status)
            put("detail", detail.take(500))
            if (printer == null) putNull("printer") else put("printer", printer)
            put("created_at", now)
            put("updated_at", now)
            put("attempts", 0)
            put("last_error", "")
        }
        db.insertOrThrow("callback_outbox", null, values)
        addEvent(db, null, receipt.id, "CALLBACK_QUEUED", "$status • callback disimpan untuk pengiriman", now)
        return callbackId
    }

    @Synchronized
    fun pendingCallbacks(limit: Int = 50): List<PendingCallback> {
        val c = readableDatabase.rawQuery(
            "SELECT callback_id, receipt_json, status, detail, printer, attempts, created_at FROM callback_outbox WHERE delivered_at IS NULL ORDER BY created_at ASC LIMIT ?",
            arrayOf(limit.toString())
        )
        return c.use { cur ->
            buildList {
                while (cur.moveToNext()) add(PendingCallback(
                    cur.getString(0), Receipt.fromJson(JSONObject(cur.getString(1))),
                    cur.getString(2), cur.getString(3),
                    if (cur.isNull(4)) null else cur.getString(4), cur.getInt(5), cur.getLong(6)
                ))
            }
        }
    }

    @Synchronized
    fun markCallbackDelivered(callback: PendingCallback) {
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("delivered_at", now)
            put("updated_at", now)
            put("last_error", "")
        }
        writableDatabase.update("callback_outbox", values, "callback_id=? AND delivered_at IS NULL", arrayOf(callback.callbackId))
        addDiagnostic(callback.receipt.id, "CALLBACK_SENT", "${callback.status} • callback diterima server (event ${callback.callbackId})")
    }

    @Synchronized
    fun markCallbackFailed(callback: PendingCallback, error: String) {
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("attempts", callback.attempts + 1)
            put("updated_at", now)
            put("last_error", error.take(500))
        }
        writableDatabase.update("callback_outbox", values, "callback_id=? AND delivered_at IS NULL", arrayOf(callback.callbackId))
        addDiagnostic(callback.receipt.id, "CALLBACK_FAILED", "${callback.status} • percobaan ${callback.attempts + 1}: ${error.take(300)}")
    }

    /** Callback yang tidak mungkin berhasil (token salah, 4xx, terlalu banyak percobaan) ditutup agar tidak mengulang selamanya. */
    @Synchronized
    fun markCallbackAbandoned(callback: PendingCallback, reason: String) {
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("delivered_at", now); put("updated_at", now)
            put("last_error", ("DITINGGALKAN: " + reason).take(500))
        }
        writableDatabase.update("callback_outbox", values, "callback_id=? AND delivered_at IS NULL", arrayOf(callback.callbackId))
        addDiagnostic(callback.receipt.id, "CALLBACK_ABANDONED", "${callback.status} • dihentikan: ${reason.take(300)}")
    }

    /** Hapus callback terkirim yang lama dan batasi tabel riwayat agar database tidak membengkak. */
    @Synchronized
    fun prune() {
        val db = writableDatabase
        val cutoff = System.currentTimeMillis() - KEEP_DAYS_DELIVERED * 24L * 3600L * 1000L
        db.delete("callback_outbox", "delivered_at IS NOT NULL AND delivered_at < ?", arrayOf(cutoff.toString()))
        db.execSQL("DELETE FROM print_events WHERE event_id <= (SELECT COALESCE(MAX(event_id),0) FROM print_events) - $KEEP_EVENTS")
    }

    @Synchronized
    fun hasQueuedJobs(): Boolean {
        val c = readableDatabase.rawQuery("SELECT 1 FROM print_jobs WHERE status='QUEUED' LIMIT 1", null)
        return c.use { it.moveToFirst() }
    }

    @Synchronized
    fun hasPendingCallbacks(): Boolean {
        val c = readableDatabase.rawQuery("SELECT 1 FROM callback_outbox WHERE delivered_at IS NULL LIMIT 1", null)
        return c.use { it.moveToFirst() }
    }

    @Synchronized
    fun callbackQueueSummary(): String {
        val c = readableDatabase.rawQuery(
            "SELECT COUNT(*), COALESCE(SUM(CASE WHEN delivered_at IS NULL THEN 1 ELSE 0 END),0) FROM callback_outbox", null
        )
        return c.use { if (it.moveToFirst()) "Callback tersimpan: ${it.getInt(1)} pending dari ${it.getInt(0)} event" else "Callback queue kosong" }
    }

    @Synchronized
    fun reviewJobs(): List<StoredPrintJob> {
        val c = readableDatabase.rawQuery(
            "SELECT job_id, receipt_json, status, detail, attempts, parent_job_id FROM print_jobs WHERE status IN ('FAILED','PARTIAL','UNKNOWN') ORDER BY updated_at DESC",
            null
        )
        return c.use { cur ->
            buildList {
                while (cur.moveToNext()) add(StoredPrintJob(
                    cur.getString(0), Receipt.fromJson(JSONObject(cur.getString(1))),
                    cur.getString(2), cur.getString(3), cur.getInt(4),
                    if (cur.isNull(5)) null else cur.getString(5)
                ))
            }
        }
    }

    @Synchronized
    fun hasSuccessfulReceipt(id: String): Boolean {
        val c = readableDatabase.rawQuery("SELECT 1 FROM print_jobs WHERE receipt_id=? AND status='SUCCESS' LIMIT 1", arrayOf(id))
        return c.use { it.moveToFirst() }
    }

    fun saveLastReceipt(receipt: Receipt) {
        prefs.edit().putString("last_receipt", receipt.toJson().toString()).apply()
    }

    fun lastReceipt(): Receipt? {
        val raw = prefs.getString("last_receipt", null) ?: return null
        return try { Receipt.fromJson(JSONObject(raw)) } catch (_: Exception) { null }
    }

    @Synchronized
    fun addDiagnostic(receiptId: String, status: String, detail: String) {
        addEvent(writableDatabase, null, receiptId, status, detail, System.currentTimeMillis())
    }

    /** Riwayat terstruktur untuk daftar kartu di layar utama (terbaru dahulu). */
    @Synchronized
    fun recentEvents(limit: Int = 100): List<LogEvent> {
        val c = readableDatabase.rawQuery("SELECT receipt_id, status, detail, at FROM print_events ORDER BY event_id DESC LIMIT ?", arrayOf(limit.toString()))
        return c.use { cur -> buildList { while (cur.moveToNext()) add(LogEvent(cur.getString(0), cur.getString(1), cur.getString(2), cur.getLong(3))) } }
    }

    /** Hapus baris riwayat aktivitas saja; pekerjaan cetak, struk, dan outbox callback tetap utuh. */
    @Synchronized
    fun clearEvents() { writableDatabase.execSQL("DELETE FROM print_events") }

    @Synchronized
    fun lastEventId(): Long {
        val c = readableDatabase.rawQuery("SELECT COALESCE(MAX(event_id), 0) FROM print_events", null)
        return c.use { if (it.moveToFirst()) it.getLong(0) else 0L }
    }

    /** (pending, total) callback outbox. */
    @Synchronized
    fun callbackCounts(): Pair<Int, Int> {
        val c = readableDatabase.rawQuery("SELECT COUNT(*), COALESCE(SUM(CASE WHEN delivered_at IS NULL THEN 1 ELSE 0 END),0) FROM callback_outbox", null)
        return c.use { if (it.moveToFirst()) it.getInt(1) to it.getInt(0) else 0 to 0 }
    }

    /** Jumlah pekerjaan FAILED/PARTIAL/UNKNOWN untuk lencana tombol Tinjau. */
    @Synchronized
    fun problemJobCount(): Int {
        val c = readableDatabase.rawQuery("SELECT COUNT(*) FROM print_jobs WHERE status IN ('FAILED','PARTIAL','UNKNOWN')", null)
        return c.use { if (it.moveToFirst()) it.getInt(0) else 0 }
    }

    fun historyText(): String {
        val c = readableDatabase.rawQuery("SELECT receipt_id, status, detail FROM print_events ORDER BY event_id DESC LIMIT 100", null)
        return c.use { cur ->
            val lines = mutableListOf<String>()
            while (cur.moveToNext()) lines += "${cur.getString(0)} • ${cur.getString(1)} • ${cur.getString(2)}"
            lines.add(0, callbackQueueSummary())
            lines.joinToString("\n")
        }
    }
}
