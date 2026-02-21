package com.example.androidstopapp

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

class SosmedAccessibilityService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // No-op: foreground app detection is handled by UsageStats in AppMonitorService.
    }

    override fun onInterrupt() {
    }

    override fun onServiceConnected() {
        instance = this
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    companion object {
        @Volatile private var instance: SosmedAccessibilityService? = null

        fun requestGoHome() {
            instance?.performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }
}
