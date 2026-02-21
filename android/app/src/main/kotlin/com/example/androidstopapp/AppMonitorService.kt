package com.example.androidstopapp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.app.AppOpsManager
import android.os.Process
import android.provider.Settings
import android.text.TextUtils

class AppMonitorService : Service() {
    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        createChannel()
        startForeground(NOTIF_ID, buildOngoingNotification())
        scheduleTick()
    }

    override fun onDestroy() {
        isRunning = false
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun scheduleTick() {
        handler.postDelayed({
            tick()
            scheduleTick()
        }, TICK_MS)
    }

    private fun tick() {
        val now = System.currentTimeMillis()
        resetIfNewDay(this, now)

        val prefs = prefs(this)
        val lastTick = prefs.getLong(KEY_LAST_TICK, 0L).let { if (it == 0L) now else it }
        var total = prefs.getLong(KEY_TOTAL, 0L)
        val pkg = getForegroundPackage() ?: ""

        if (TARGETS.contains(pkg)) {
            total += (now - lastTick)
            prefs.edit().putString(KEY_CURRENT_PKG, pkg).apply()
        } else {
            prefs.edit().remove(KEY_CURRENT_PKG).apply()
        }

        prefs.edit()
            .putLong(KEY_TOTAL, total)
            .putLong(KEY_LAST_TICK, now)
            .apply()

        // Ambil batas waktu dari penyimpanan (default 30 dan 60 menit jika kosong)
        val limitReminder = prefs.getLong(KEY_LIMIT_REMINDER, 30 * 60 * 1000L)
        val limitClose = prefs.getLong(KEY_LIMIT_CLOSE, 60 * 60 * 1000L)

        if (total >= limitReminder && !prefs.getBoolean(KEY_REMINDER_SENT, false)) {
            sendReminder()
            prefs.edit().putBoolean(KEY_REMINDER_SENT, true).apply()
        }

        if (total >= limitClose && TARGETS.contains(pkg)) {
            val lastForce = prefs.getLong(KEY_LAST_FORCE, 0L)
            if (now - lastForce > FORCE_COOLDOWN_MS) {
                SosmedAccessibilityService.requestGoHome()
                prefs.edit().putLong(KEY_LAST_FORCE, now).apply()
                sendBlocked()
            }
        }
    }

    private fun getForegroundPackage(): String? {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val end = System.currentTimeMillis()
        val begin = end - 10000
        val events = usm.queryEvents(begin, end)
        val event = UsageEvents.Event()
        var lastPkg: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                lastPkg = event.packageName
            }
        }
        return lastPkg
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Stop Sosmed",
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildOngoingNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Stop Sosmed aktif")
            .setContentText("Monitoring penggunaan sosmed")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setOngoing(true)
            .build()
    }

    private fun sendReminder() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Reminder 30 menit")
            .setContentText("Waktu sosmed sudah 30 menit. Rehat sebentar.")
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .build()
        nm.notify(NOTIF_REMINDER, notif)
    }

    private fun sendBlocked() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Waktu habis")
            .setContentText("Batas 1 jam tercapai. Keluar dari sosmed.")
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .build()
        nm.notify(NOTIF_BLOCKED, notif)
    }

    companion object {
        var isRunning = false
        private const val CHANNEL_ID = "stop_sosmed_channel"
        private const val NOTIF_ID = 1001
        private const val NOTIF_REMINDER = 1002
        private const val NOTIF_BLOCKED = 1003
        private const val TICK_MS = 5000L
        private const val KEY_LIMIT_REMINDER = "limit_reminder"
        private const val KEY_LIMIT_CLOSE = "limit_close"
        private const val FORCE_COOLDOWN_MS = 20000L

        private const val PREFS = "stop_sosmed_prefs"
        private const val KEY_TOTAL = "total_ms"
        private const val KEY_LAST_TICK = "last_tick"
        private const val KEY_CURRENT_PKG = "current_pkg"
        private const val KEY_REMINDER_SENT = "reminder_sent"
        private const val KEY_LAST_FORCE = "last_force"
        private const val KEY_LAST_DATE = "last_date"

        private val TARGETS = setOf(
            "com.instagram.android",
            "com.zhiliaoapp.musically",
            "com.facebook.katana"
        )

        fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        fun getStatus(ctx: Context): Map<String, Any> {
            val prefs = prefs(ctx)
            return mapOf(
                "totalMs" to prefs.getLong(KEY_TOTAL, 0L),
                "currentApp" to (prefs.getString(KEY_CURRENT_PKG, "-") ?: "-"),
                "isMonitoring" to isRunning,
                "isAccessibility" to checkAccessibilityPermission(ctx),
                "isUsageAccess" to checkUsageStatsPermission(ctx)
            )
        }

        // Fungsi baru untuk mendeteksi Izin Usage Access
        private fun checkUsageStatsPermission(context: Context): Boolean {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            } else {
                appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            }
            return mode == AppOpsManager.MODE_ALLOWED
        }

        // Fungsi baru untuk mendeteksi Izin Aksesibilitas
        private fun checkAccessibilityPermission(context: Context): Boolean {
            var accessibilityEnabled = 0
            val service = context.packageName + "/" + SosmedAccessibilityService::class.java.canonicalName
            try {
                accessibilityEnabled = Settings.Secure.getInt(
                    context.applicationContext.contentResolver,
                    Settings.Secure.ACCESSIBILITY_ENABLED
                )
            } catch (e: Settings.SettingNotFoundException) {
                // Abaikan jika tidak ditemukan
            }
            
            if (accessibilityEnabled == 1) {
                val settingValue = Settings.Secure.getString(
                    context.applicationContext.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                )
                if (settingValue != null) {
                    val splitter = TextUtils.SimpleStringSplitter(':')
                    splitter.setString(settingValue)
                    while (splitter.hasNext()) {
                        val accessibilityService = splitter.next()
                        if (accessibilityService.equals(service, ignoreCase = true)) {
                            return true
                        }
                    }
                }
            }
            return false
        }

        fun resetToday(ctx: Context) {
            prefs(ctx).edit()
                .putLong(KEY_TOTAL, 0L)
                .putLong(KEY_LAST_TICK, 0L)
                .putBoolean(KEY_REMINDER_SENT, false)
                .putLong(KEY_LAST_FORCE, 0L)
                .remove(KEY_CURRENT_PKG)
                .putString(KEY_LAST_DATE, today())
                .apply()
        }

        private fun resetIfNewDay(ctx: Context, now: Long) {
            val prefs = prefs(ctx)
            val lastDate = prefs.getString(KEY_LAST_DATE, "") ?: ""
            val today = today()
            if (lastDate != today) {
                resetToday(ctx)
            }
        }

        private fun today(): String {
            val sdf = SimpleDateFormat("yyyyMMdd", Locale.US)
            return sdf.format(Date())
        }
        fun setDurations(ctx: Context, reminderMin: Int, closeMin: Int) {
        prefs(ctx).edit()
            .putLong(KEY_LIMIT_REMINDER, reminderMin * 60 * 1000L)
            .putLong(KEY_LIMIT_CLOSE, closeMin * 60 * 1000L)
            .apply()
        }
    }
}
