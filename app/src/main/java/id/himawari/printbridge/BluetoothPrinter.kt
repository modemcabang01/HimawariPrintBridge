package id.himawari.printbridge

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import java.util.UUID

object BluetoothPrinter {
    // Standard Bluetooth Serial Port Profile UUID.
    private val SPP_UUID: UUID =
        UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    fun pairedDevices(adapter: BluetoothAdapter): List<BluetoothDevice> =
        adapter.bondedDevices
            .sortedBy { it.name ?: it.address }
            .toList()

    fun print(device: BluetoothDevice, bytes: ByteArray) {
        var socket: BluetoothSocket? = null
        try {
            socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
            socket.connect()
            socket.outputStream.use { output ->
                output.write(bytes)
                output.flush()
            }
        } finally {
            try { socket?.close() } catch (_: Exception) {}
        }
    }
}
