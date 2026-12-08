package id.himawari.printbridge

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class CallbackBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = PrintStore(context).hasPendingCallbacks()
        if (pending) CallbackRetryScheduler.enqueue(context.applicationContext)
    }
}
