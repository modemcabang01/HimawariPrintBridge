package id.himawari.printbridge

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.Context
import java.util.UUID

class BluetoothPrinter(private val context: Context) {
    private val spp = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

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
        var lastError: Exception? = null

        repeat(2) { attempt ->
            try {
                val socket = device.createRfcommSocketToServiceRecord(spp)
                sendWithSocket(socket, bytes)
                return
            } catch (error: Exception) {
                lastError = error
            }

            try {
                val method = device.javaClass.getMethod(
                    "createRfcommSocket",
                    Int::class.javaPrimitiveType
                )
                val fallbackSocket = method.invoke(device, 1) as BluetoothSocket
                sendWithSocket(fallbackSocket, bytes)
                return
            } catch (error: Exception) {
                lastError = error
            }

            if (attempt == 0) {
                try {
                    Thread.sleep(350L)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw IllegalStateException("Proses Bluetooth dibatalkan")
                }
            }
        }

        throw lastError ?: IllegalStateException("Koneksi Bluetooth gagal")
    }

    private fun sendWithSocket(socket: BluetoothSocket, bytes: ByteArray) {
        try {
            socket.connect()
            socket.outputStream.use { stream ->
                stream.write(bytes)
                stream.flush()
            }
        } finally {
            try {
                socket.close()
            } catch (_: Exception) {
            }
        }
    }
}
