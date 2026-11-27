package pl.mdinstal.mdha

import android.app.Activity
import android.app.AlertDialog
import android.content.DialogInterface
import kotlin.concurrent.thread

/** Okno „dostępna wersja” z pobieraniem i uruchomieniem instalatora. */
object UpdateDialog {
    @Volatile
    private var downloading = false

    fun show(activity: Activity, info: UpdateInfo, title: String = "Dostępna wersja ${info.version}") {
        val size = "Rozmiar: ${info.size / 1_000_000} MB"
        val dialog = AlertDialog.Builder(activity)
            .setTitle(title)
            .setMessage(listOf(info.notes.take(600), size).filter { it.isNotEmpty() }.joinToString("\n\n"))
            .setPositiveButton("Pobierz i zainstaluj", null)
            .setNegativeButton("Później", null)
            .setCancelable(false)
            .show()
        // Własna obsługa, żeby okno nie zamykało się po naciśnięciu
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener { button ->
            if (downloading) return@setOnClickListener
            if (!Updater.ensurePermission(activity)) {
                dialog.setMessage("Zezwól tej aplikacji na instalowanie, wróć i naciśnij ponownie.")
                return@setOnClickListener
            }
            downloading = true
            button.isEnabled = false
            dialog.getButton(DialogInterface.BUTTON_NEGATIVE).isEnabled = false
            dialog.setMessage("Pobieranie… 0%")
            val context = activity.applicationContext
            thread(name = "update") {
                val result = runCatching {
                    Updater.download(context, info) { percent ->
                        activity.runOnUiThread {
                            if (dialog.isShowing && downloading) dialog.setMessage("Pobieranie… $percent%")
                        }
                    }
                }
                activity.runOnUiThread {
                    downloading = false
                    if (activity.isDestroyed || !dialog.isShowing) return@runOnUiThread
                    button.isEnabled = true
                    dialog.getButton(DialogInterface.BUTTON_NEGATIVE).isEnabled = true
                    result.mapCatching { Updater.install(activity, it) }
                        .onSuccess {
                            dialog.setMessage("Pobrano. Potwierdź instalację w oknie Androida.")
                        }
                        .onFailure {
                            AppLog.add("Aktualizacja: ${it.message}")
                            dialog.setMessage("Nie udało się: ${it.message ?: "brak sieci"}")
                        }
                }
            }
        }
    }
}
