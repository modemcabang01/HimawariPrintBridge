package id.himawari.printbridge

import java.io.ByteArrayOutputStream

object EscPos {
    private val INIT = byteArrayOf(0x1B, 0x40)
    private val CENTER = byteArrayOf(0x1B, 0x61, 0x01)
    private val LEFT = byteArrayOf(0x1B, 0x61, 0x00)
    private val BOLD_ON = byteArrayOf(0x1B, 0x45, 0x01)
    private val BOLD_OFF = byteArrayOf(0x1B, 0x45, 0x00)
    private val CUT = byteArrayOf(0x1D, 0x56, 0x00)

    fun sample(): ByteArray {
        val cols = 32 // Profil awal 58 mm; dapat disesuaikan setelah tes hasil cetak.
        val out = ByteArrayOutputStream()
        fun raw(b: ByteArray) = out.write(b)
        fun line(s: String) {
            out.write(s.toByteArray(Charsets.US_ASCII))
            out.write(byteArrayOf(0x0A))
        }
        raw(INIT)
        raw(CENTER); raw(BOLD_ON); line("HIMAWARI STORE"); raw(BOLD_OFF)
        line("PUTIAN POS58-01 TEST")
        raw(LEFT)
        line("-".repeat(cols))
        line("Bluetooth: RPP02N")
        line("Connection: SPP")
        line("Paper: 58 mm")
        line("-".repeat(cols))
        raw(CENTER); line("Terima kasih")
        line(""); line("")
        raw(CUT)
        return out.toByteArray()
    }
}
