package id.himawari.printbridge

import java.io.ByteArrayOutputStream

object EscPos {
    fun sample(): ByteArray {
        val out = ByteArrayOutputStream()
        fun bytes(vararg values: Int) = out.write(values.map { it.toByte() }.toByteArray())
        fun line(value: String) {
            out.write(value.toByteArray(Charsets.US_ASCII))
            bytes(0x0A)
        }
        bytes(0x1B, 0x40)       // Initialize
        bytes(0x1B, 0x61, 0x01) // Center
        bytes(0x1B, 0x45, 0x01) // Bold on
        line("HIMAWARI STORE")
        bytes(0x1B, 0x45, 0x00)
        line("PUTIAN POS58-01 TEST")
        bytes(0x1B, 0x61, 0x00) // Left
        line("--------------------------------")
        line("Bluetooth : RPP02N")
        line("Paper     : 58 mm")
        line("Protocol  : ESC/POS")
        line("--------------------------------")
        bytes(0x1B, 0x61, 0x01)
        line("Terima kasih")
        line("")
        line("")
        bytes(0x1D, 0x56, 0x00) // Full cut, if supported by printer
        return out.toByteArray()
    }
}
