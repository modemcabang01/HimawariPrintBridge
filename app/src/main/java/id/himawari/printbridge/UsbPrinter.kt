package id.himawari.printbridge

import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager

class UsbPrintException(val printStatus: String, message: String, cause: Throwable? = null) : Exception(message, cause)

/** Basic USB host transport for USB printer interfaces exposing a bulk OUT endpoint. */
class UsbPrinter(private val context: Context) {
    fun devices(): List<UsbDevice> {
        val manager = context.getSystemService(Context.USB_SERVICE) as UsbManager
        return manager.deviceList.values.sortedBy { it.deviceName }
    }

    fun send(device: UsbDevice, bytes: ByteArray) {
        require(bytes.isNotEmpty()) { "Data struk kosong" }
        val manager = context.getSystemService(Context.USB_SERVICE) as UsbManager
        if (!manager.hasPermission(device)) throw UsbPrintException("FAILED", "Izin USB belum diberikan. Buka aplikasi dan pilih printer USB.")
        var connection: android.hardware.usb.UsbDeviceConnection? = null
        var claimed: android.hardware.usb.UsbInterface? = null
        var writeStarted = false
        try {
            val target = findBulkOut(device) ?: throw UsbPrintException("FAILED", "Printer USB tidak menyediakan endpoint Bulk OUT yang didukung.")
            claimed = target.first
            connection = manager.openDevice(device) ?: throw UsbPrintException("FAILED", "Tidak dapat membuka perangkat USB.")
            if (!connection.claimInterface(target.first, true)) throw UsbPrintException("FAILED", "Gagal menguasai interface USB printer.")
            writeStarted = true
            var offset = 0
            while (offset < bytes.size) {
                val count = minOf(16 * 1024, bytes.size - offset)
                val sent = connection.bulkTransfer(target.second, bytes, offset, count, 10_000)
                if (sent <= 0) throw UsbPrintException(if (offset > 0) "PARTIAL" else "FAILED", "Pengiriman data USB gagal pada byte $offset.")
                offset += sent
            }
            // USB bulk transfer confirms host-side transfer only, not physical paper output.
        } catch (e: UsbPrintException) {
            throw e
        } catch (e: Exception) {
            throw UsbPrintException(if (writeStarted) "PARTIAL" else "FAILED", e.message ?: "Kesalahan koneksi USB", e)
        } finally {
            try { claimed?.let { connection?.releaseInterface(it) } } catch (_: Exception) { }
            try { connection?.close() } catch (_: Exception) { }
        }
    }

    private fun findBulkOut(device: UsbDevice): Pair<android.hardware.usb.UsbInterface, android.hardware.usb.UsbEndpoint>? {
        for (i in 0 until device.interfaceCount) {
            val intf = device.getInterface(i)
            for (e in 0 until intf.endpointCount) {
                val endpoint = intf.getEndpoint(e)
                if (endpoint.type == UsbConstants.USB_ENDPOINT_XFER_BULK && endpoint.direction == UsbConstants.USB_DIR_OUT) return intf to endpoint
            }
        }
        return null
    }
}
