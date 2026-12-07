package id.himawari.printbridge

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import java.util.UUID

object BluetoothPrinter {
    private val SPP_UUID: UUID =
        UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    fun print(device: BluetoothDevice, data: ByteArray) {
        var socket: BluetoothSocket? = null
        try {
            socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
            socket.connect()
            socket.outputStream.use { output ->
                output.write(data)
                output.flush()
            }
        } finally {
            try { socket?.close() } catch (_: Exception) { }
        }
    }
}
