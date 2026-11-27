package pl.mdinstal.mdha

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Uruchamia nasłuchiwanie po starcie monitora i po aktualizacji aplikacji. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return
        AppLog.add("Autostart: ${intent.action}")
        HaService.start(context)
    }
}
