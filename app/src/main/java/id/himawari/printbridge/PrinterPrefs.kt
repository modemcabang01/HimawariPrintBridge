package id.himawari.printbridge

import android.content.Context

object PrinterPrefs {
    private const val PREFS = "printbridge"
    private const val KEY_ADDRESS = "selected_printer_address"
    private const val KEY_TRANSPORT = "selected_transport"
    private const val KEY_USB_DEVICE = "selected_usb_device"
    private const val KEY_USB_ID = "selected_usb_id"

    fun selectedAddress(context: Context): String? = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ADDRESS, null)
    fun saveSelectedAddress(context: Context, address: String) { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_ADDRESS, address).apply() }
    fun transport(context: Context): String = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_TRANSPORT, "BLUETOOTH") ?: "BLUETOOTH"
    fun selectBluetooth(context: Context, address: String) { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_TRANSPORT, "BLUETOOTH").putString(KEY_ADDRESS, address).apply() }
    fun selectUsb(context: Context, deviceName: String) { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_TRANSPORT, "USB").putString(KEY_USB_DEVICE, deviceName).apply() }
    /** Simpan VID:PID juga: deviceName (/dev/bus/usb/001/00X) berubah setiap kabel dicabut-colok. */
    fun selectUsb(context: Context, device: android.hardware.usb.UsbDevice) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_TRANSPORT, "USB").putString(KEY_USB_DEVICE, device.deviceName)
            .putString(KEY_USB_ID, "${device.vendorId}:${device.productId}").apply()
    }
    fun selectedUsbId(context: Context): String? = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_USB_ID, null)
    fun selectedUsbDevice(context: Context): String? = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_USB_DEVICE, null)
}
