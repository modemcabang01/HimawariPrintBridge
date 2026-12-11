package id.himawari.printbridge

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.Context
import java.util.UUID

class BluetoothPrintException(val printStatus: String, message: String, cause: Throwable? = null) : Exception(message, cause)

/** SUCCESS means bytes were written/flushed to RFCOMM, not paper-output confirmation. */
class BluetoothPrinter(@Suppress("UNUSED_PARAMETER") context: Context) {
    private val spp = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    companion object {
        private const val AFTER_CONNECT_DELAY_MS = 250L
        private const val AFTER_FLUSH_DELAY_MS = 1400L
        private const val BETWEEN_ATTEMPTS_DELAY_MS = 700L
    }

    @Suppress("MissingPermission")
    fun pairedDevices(): List<BluetoothDevice> {
        val adapter = BluetoothAdapter.getDefaultAdapter() ?: return emptyList()
        return adapter.bondedDevices?.toList()?.sortedBy { it.name ?: it.address } ?: emptyList()
    }

    @Suppress("MissingPermission")
    fun send(device: BluetoothDevice, bytes: ByteArray) {
        require(bytes.isNotEmpty()) { "Data struk kosong" }
        // Pencarian perangkat yang sedang berjalan memperlambat/menggagalkan connect().
        try { BluetoothAdapter.getDefaultAdapter()?.cancelDiscovery() } catch (_: Exception) { }
        try {
            sendUsingSocket(device.createRfcommSocketToServiceRecord(spp), bytes)
            return
        } catch (error: BluetoothPrintException) {
            if (error.printStatus != "FAILED") throw error
        } catch (_: Exception) {
            // Standard SPP connection could not be established; try fallback channel.
        }

        try {
            val method = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
            val fallback = method.invoke(device, 1) as BluetoothSocket
            sendUsingSocket(fallback, bytes)
        } catch (error: BluetoothPrintException) {
            throw error
        } catch (error: Exception) {
            try { Thread.sleep(BETWEEN_ATTEMPTS_DELAY_MS) } catch (_: InterruptedException) { Thread.currentThread().interrupt() }
            throw BluetoothPrintException("FAILED", error.message ?: "Koneksi Bluetooth gagal", error)
        }
    }

    @Suppress("MissingPermission")
    private fun sendUsingSocket(socket: BluetoothSocket, bytes: ByteArray) {
        var writeStarted = false
        try {
            socket.connect()
            Thread.sleep(AFTER_CONNECT_DELAY_MS)
            writeStarted = true
            val stream = socket.outputStream
            stream.write(bytes)
            stream.flush()
            // Keep RFCOMM open briefly after flush; close only the socket below.
            Thread.sleep(AFTER_FLUSH_DELAY_MS)
        } catch (error: InterruptedException) {
            Thread.currentThread().interrupt()
            throw BluetoothPrintException(if (writeStarted) "UNKNOWN" else "FAILED", "Pengiriman Bluetooth terhenti: ${error.message}", error)
        } catch (error: Exception) {
            throw BluetoothPrintException(if (writeStarted) "PARTIAL" else "FAILED", error.message ?: "Koneksi Bluetooth gagal", error)
        } finally {
            try { socket.close() } catch (_: Exception) { }
        }
    }
}
