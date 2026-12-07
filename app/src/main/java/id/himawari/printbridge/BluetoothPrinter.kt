package id.himawari.printbridge

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.Context
import android.os.Build
import java.util.UUID

class BluetoothPrinter(private val context: Context) {
    private val spp = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    @Suppress("MissingPermission")
    fun pairedDevices(): List<BluetoothDevice> {
        val adapter = BluetoothAdapter.getDefaultAdapter() ?: return emptyList()
        return adapter.bondedDevices?.toList()?.sortedBy { it.name ?: it.address } ?: emptyList()
    }
    @Suppress("MissingPermission")
    fun send(device: BluetoothDevice, bytes: ByteArray) {
        var last: Exception? = null
        repeat(2) { attempt ->
            try {
                val socket = device.createRfcommSocketToServiceRecord(spp)
                socket.connect()
                socket.outputStream.use { stream ->
                    stream.write(bytes); stream.flush()
                }
                socket.close()
                return
            } catch (e: Exception) {
                last = e
                try { device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType).invoke(device, 1) as android.bluetooth.BluetoothSocket
                    .also { it.connect(); it.outputStream.use { s -> s.write(bytes); s.flush() }; it.close() }
                    return
                } catch (_: Exception) { }
                try { Thread.sleep(350L * (attempt + 1)) } catch (_: InterruptedException) { }
            }
        }
        throw last ?: IllegalStateException("Koneksi Bluetooth gagal")
    }
}
