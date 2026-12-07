package id.himawari.printbridge

import java.net.InetSocketAddress
import java.net.Socket

object LanPrinter {
    fun print(host: String, port: Int = 9100, bytes: ByteArray) {
        require(host.isNotBlank()) { "IP printer belum diisi" }
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, port), 5000)
            socket.soTimeout = 5000
            socket.getOutputStream().use { output ->
                output.write(bytes)
                output.flush()
            }
        }
    }
}
