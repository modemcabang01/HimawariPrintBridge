package id.himawari.printbridge

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.Context
import java.util.UUID

/**
 * Bluetooth Classic SPP sender.
 *
 * Important for small thermal printers:
 * - Open one RFCOMM socket per receipt.
 * - Write and flush the complete ESC/POS byte array.
 * - Keep the socket open briefly so the printer can consume its receive buffer.
 * - Close the socket only after the settling interval.
 *
 * SUCCESS here means bytes were written/flushed to the socket, not paper-output confirmation.
 */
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
        return adapter.bondedDevices
            ?.toList()
            ?.sortedBy { it.name ?: it.address }
            ?: emptyList()
    }

    @Suppress("MissingPermission")
    fun send(device: BluetoothDevice, bytes: ByteArray) {
        require(bytes.isNotEmpty()) { "Data struk kosong" }

        var lastError: Exception? = null

        // First try the standard SPP UUID.
        try {
            sendUsingSocket(device.createRfcommSocketToServiceRecord(spp), bytes)
            return
        } catch (error: Exception) {
            lastError = error
        }

        // Fallback channel 1 is used only if the standard socket attempt failed.
        try {
            val method = device.javaClass.getMethod(
                "createRfcommSocket",
                Int::class.javaPrimitiveType
            )
            val fallback = method.invoke(device, 1) as BluetoothSocket
            sendUsingSocket(fallback, bytes)
            return
        } catch (error: Exception) {
            lastError = error
        }

        try {
            Thread.sleep(BETWEEN_ATTEMPTS_DELAY_MS)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            throw IllegalStateException("Proses Bluetooth dibatalkan")
        }

        throw lastError ?: IllegalStateException("Koneksi Bluetooth gagal")
    }

    @Suppress("MissingPermission")
    private fun sendUsingSocket(socket: BluetoothSocket, bytes: ByteArray) {
        var connected = false
        try {
            socket.connect()
            connected = true

            Thread.sleep(AFTER_CONNECT_DELAY_MS)

            val stream = socket.outputStream
            stream.write(bytes)
            stream.flush()

            // Do not close the output stream immediately; some printer buffers
            // need a short interval after flush before RFCOMM disconnect.
            Thread.sleep(AFTER_FLUSH_DELAY_MS)
        } catch (error: InterruptedException) {
            Thread.currentThread().interrupt()
            throw IllegalStateException("Pengiriman Bluetooth dibatalkan", error)
        } finally {
            try {
                if (connected || socket.isConnected) socket.close()
                else socket.close()
            } catch (_: Exception) {
            }
        }
    }
}
