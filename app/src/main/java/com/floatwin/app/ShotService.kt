package com.floatwin.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

// تُستخدم فقط لأخذ لقطة الشاشة، ولا تقرأ محتوى الشاشة
class ShotService : AccessibilityService() {
    companion object { var instance: ShotService? = null }
    override fun onServiceConnected() { instance = this }
    override fun onUnbind(intent: Intent?): Boolean { instance = null; return false }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
}
