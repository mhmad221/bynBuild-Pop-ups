package com.floatwin.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val p = c.getSharedPreferences("p", 0)
        if (p.getBoolean("on", false) && p.getBoolean("boot", true) && Settings.canDrawOverlays(c))
            runCatching { c.startForegroundService(Intent(c, OverlayService::class.java)) }
    }
}
