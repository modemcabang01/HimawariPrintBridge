package id.himawari.printbridge

import android.content.Context

object PrinterPrefs {
    private const val PREFS = "printbridge"
    private const val KEY_ADDRESS = "selected_printer_address"

    fun selectedAddress(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ADDRESS, null)

    fun saveSelectedAddress(context: Context, address: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_ADDRESS, address).apply()
    }
}
