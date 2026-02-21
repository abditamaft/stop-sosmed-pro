package com.example.androidstopapp

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {
    private val channelName = "stop_sosmed/control"

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, channelName)
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "startMonitoring" -> {
                        // Tangkap angka yang dikirim dari Flutter (default 30 dan 60)
                        val reminder = call.argument<Int>("reminder") ?: 30
                        val close = call.argument<Int>("close") ?: 60
                        
                        // Simpan batas waktu tersebut ke Service
                        AppMonitorService.setDurations(this, reminder, close)
                        
                        startMonitorService()
                        result.success(true)
                    }
                    "stopMonitoring" -> {
                        stopService(Intent(this, AppMonitorService::class.java))
                        result.success(true)
                    }
                    "openAccessibilitySettings" -> {
                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        result.success(true)
                    }
                    "openUsageSettings" -> {
                        startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                        result.success(true)
                    }
                    "resetToday" -> {
                        AppMonitorService.resetToday(this)
                        result.success(true)
                    }
                    "getStatus" -> {
                        val map = AppMonitorService.getStatus(this)
                        result.success(map)
                    }
                    else -> result.notImplemented()
                }
            }
    }

    private fun startMonitorService() {
        val intent = Intent(this, AppMonitorService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }
}
