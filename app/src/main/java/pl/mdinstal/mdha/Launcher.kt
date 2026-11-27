package pl.mdinstal.mdha

import android.app.Activity
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import android.provider.Settings

/**
 * Tryb ekranu startowego. Jest wyłączony, dopóki użytkownik go nie włączy, a po serii
 * awarii wyłącza się sam: na monitorze bez ADB nie byłoby jak się wydostać.
 */
object Launcher {
    private fun alias(context: Context) =
        ComponentName(context.packageName, "${context.packageName}.HomeAlias")

    private fun homeIntent() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)

    fun isEnabled(context: Context): Boolean =
        context.packageManager.getComponentEnabledSetting(alias(context)) ==
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    fun setEnabled(context: Context, enabled: Boolean) {
        context.packageManager.setComponentEnabledSetting(
            alias(context),
            if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP,
        )
        AppLog.add(if (enabled) "Ekran startowy: włączony" else "Ekran startowy: wyłączony")
    }

    /** Pakiet, który system uważa teraz za ekran startowy („android” = pyta za każdym razem). */
    fun currentHome(context: Context): String =
        context.packageManager
            .resolveActivity(homeIntent(), PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName ?: "brak"

    /** Prosi system o ustawienie nas jako ekranu startowego. */
    fun askToBeDefault(activity: Activity) {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                val roles = activity.getSystemService(RoleManager::class.java)
                if (roles.isRoleAvailable(RoleManager.ROLE_HOME) &&
                    !roles.isRoleHeld(RoleManager.ROLE_HOME)
                ) {
                    activity.startActivityForResult(
                        roles.createRequestRoleIntent(RoleManager.ROLE_HOME), 2
                    )
                    return
                }
            } catch (error: Exception) {
                AppLog.add("Ekran startowy: ${error.message}")
            }
        }
        try {
            activity.startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        } catch (error: Exception) {
            // Zostaje okno wyboru po „przyciśnięciu Home”
            AppLog.add("Ekran startowy: brak ustawień, otwieram wybór")
            activity.startActivity(homeIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    /** Inne ekrany startowe, czyli przede wszystkim fabryczny ekran monitora. */
    fun otherHomes(context: Context): List<ResolveInfo> =
        context.packageManager.queryIntentActivities(homeIntent(), 0).filter {
            it.activityInfo.packageName != context.packageName &&
                !it.activityInfo.name.contains("FallbackHome")
        }

    fun apps(context: Context): List<ResolveInfo> =
        context.packageManager
            .queryIntentActivities(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0
            )
            .filter { it.activityInfo.packageName != context.packageName }

    /** Otwiera konkretny ekran innej aplikacji. */
    fun open(context: Context, info: ResolveInfo, home: Boolean) {
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(if (home) Intent.CATEGORY_HOME else Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(info.activityInfo.packageName, info.activityInfo.name))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
