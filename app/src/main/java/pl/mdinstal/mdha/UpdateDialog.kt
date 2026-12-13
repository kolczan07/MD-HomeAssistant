package pl.mdinstal.mdha

import android.app.Activity
import android.app.AlertDialog
import android.content.DialogInterface
import kotlin.concurrent.thread

/** Okno „dostępna wersja” z pobieraniem i uruchomieniem instalatora. */
object UpdateDialog {
    @Volatile
    private var downloading = false

    fun show(activity: Activity, info: UpdateInfo, title: String = Lang.tr("Dostępna wersja %s", info.version)) {
        val size = Lang.tr("Rozmiar: %d MB", info.size / 1_000_000)
        val dialog = AlertDialog.Builder(activity)
            .setTitle(title)
            .setMessage(listOf(info.notes.take(600), size).filter { it.isNotEmpty() }.joinToString("\n\n"))
            .setPositiveButton(Lang.tr("Pobierz i zainstaluj"), null)
            .setNegativeButton(Lang.tr("Później"), null)
            .setCancelable(false)
            .show()
        // Własna obsługa, żeby okno nie zamykało się po naciśnięciu
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener { button ->
            if (downloading) return@setOnClickListener
            if (!Updater.ensurePermission(activity)) {
                dialog.setMessage(Lang.tr("Zezwól tej aplikacji na instalowanie, wróć i naciśnij ponownie."))
                return@setOnClickListener
            }
            downloading = true
            button.isEnabled = false
            dialog.getButton(DialogInterface.BUTTON_NEGATIVE).isEnabled = false
            dialog.setMessage(Lang.tr("Pobieranie… 0%"))
            val context = activity.applicationContext
            thread(name = "update") {
                val result = runCatching {
                    Updater.download(context, info) { percent ->
                        activity.runOnUiThread {
                            if (dialog.isShowing && downloading) dialog.setMessage(Lang.tr("Pobieranie… %d%%", percent))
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
                            dialog.setMessage(Lang.tr("Pobrano. Potwierdź instalację w oknie Androida."))
                        }
                        .onFailure {
                            AppLog.add("Aktualizacja: ${it.message}")
                            dialog.setMessage(Lang.tr("Nie udało się: %s", it.message ?: Lang.tr("brak sieci")))
                        }
                }
            }
        }
    }
}
