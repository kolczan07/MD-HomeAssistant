package pl.mdinstal.mdha

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings

/** Usługa w tle: trzyma połączenie z HA i wyciąga ekran domofonu przy dzwonku. */
class HaService : Service() {
    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(Locales.wrap(base))
    }

    private val app get() = application as App
    private val main = Handler(Looper.getMainLooper())
    private var cpuLock: PowerManager.WakeLock? = null
    private var screenLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannels()
        startForeground(SERVICE_ID, serviceNotification())
        // Monitor jest zasilany z sieci, więc może stale czuwać
        val power = getSystemService(Context.POWER_SERVICE) as PowerManager
        cpuLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mdha:ha").also { it.acquire() }
        val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        @Suppress("DEPRECATION")
        wifiLock = wifi.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "mdha:wifi")
            .also { it.acquire() }
        app.intercom.onRingStarted = { showCall() }
        app.intercom.onRingStopped = { hideCall() }
        app.reconnect()
        app.web.start()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Ponowna próba, gdyby port był wcześniej zajęty
        app.web.start()
        if (intent?.action == ACTION_TEST_RING) {
            main.postDelayed({ app.intercom.simulateRing() }, 10_000)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        app.intercom.onRingStarted = {}
        app.intercom.onRingStopped = {}
        app.web.stop()
        app.ha.stop()
        app.localPlayer.stop()
        cpuLock?.release()
        wifiLock?.release()
        screenLock?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    private fun showCall() {
        wakeScreen()
        val intent = IntercomActivity.intent(this, popup = true)
        val pending = PendingIntent.getActivity(
            this, 1, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, CHANNEL_RING)
            .setSmallIcon(R.drawable.ic_door)
            .setContentTitle("Dzwoni: ${app.intercom.caller}")
            .setContentText(Lang.tr("Dotknij, aby zobaczyć"))
            .setCategory(Notification.CATEGORY_CALL)
            .setContentIntent(pending)
            .setFullScreenIntent(pending, true)
            .setAutoCancel(true)
            .build()
        notifications().notify(RING_ID, notification)
        AppLog.add("Dzwonek: otwieram ekran (nakładka: ${Settings.canDrawOverlays(this)})")
        try {
            startActivity(intent)
        } catch (error: Exception) {
            AppLog.add("Dzwonek: system nie pozwolił otworzyć ekranu: ${error.message}")
        }
    }

    private fun hideCall() {
        notifications().cancel(RING_ID)
    }

    private fun wakeScreen() {
        val power = getSystemService(Context.POWER_SERVICE) as PowerManager
        screenLock?.let { if (it.isHeld) it.release() }
        @Suppress("DEPRECATION")
        screenLock = power.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
            "mdha:ring",
        ).also { it.acquire(30_000) }
    }

    private fun notifications() =
        getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun createChannels() {
        notifications().createNotificationChannel(
            NotificationChannel(CHANNEL_SERVICE, Lang.tr("Połączenie z HA"), NotificationManager.IMPORTANCE_LOW)
        )
        val ring = NotificationChannel(CHANNEL_RING, "Dzwonek", NotificationManager.IMPORTANCE_HIGH)
        // Dźwięk gra aplikacja, powiadomienie ma być ciche
        ring.setSound(null, null)
        notifications().createNotificationChannel(ring)
    }

    private fun serviceNotification(): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_door)
            .setContentTitle("MD Home czuwa")
            .setContentIntent(open)
            .build()
    }

    companion object {
        private const val CHANNEL_SERVICE = "service"
        private const val CHANNEL_RING = "ring"
        private const val SERVICE_ID = 1
        private const val RING_ID = 2
        private const val ACTION_TEST_RING = "pl.mdinstal.mdha.TEST_RING"

        fun start(context: Context) {
            context.startForegroundService(Intent(context, HaService::class.java))
        }

        fun testRing(context: Context) {
            context.startForegroundService(
                Intent(context, HaService::class.java).setAction(ACTION_TEST_RING)
            )
        }
    }
}
