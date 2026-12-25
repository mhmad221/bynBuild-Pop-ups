package com.floatwin.app

import android.accessibilityservice.AccessibilityService
import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.*
import android.widget.*
import kotlin.math.abs

class OverlayService : Service() {
    private lateinit var wm: WindowManager
    private var handle: View? = null
    private var panel: View? = null

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun round(color: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(18).toFloat() }
    private fun params(w: Int, h: Int, flags: Int) = WindowManager.LayoutParams(
        w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or flags, PixelFormat.TRANSLUCENT
    )

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("bar", "الشريط الجانبي", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, "bar")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("الشريط الجانبي يعمل")
            .setContentIntent(open)
            .build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(1, n)
        wm = getSystemService(WindowManager::class.java)
        if (!android.provider.Settings.canDrawOverlays(this)) { stopSelf(); return }
    }

    // يُعاد رسم الزر عند كل تشغيل أو تغيير في الإعدادات
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        redraw()
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        redraw()
    }

    private fun redraw() {
        if (!android.provider.Settings.canDrawOverlays(this)) return stopSelf()
        closePanel()
        handle?.let { wm.removeView(it) }
        handle = null
        addHandle()
    }

    private fun addHandle() {
        val pr = getSharedPreferences("p", 0)
        val left = pr.getBoolean("left", false)
        val shape = pr.getInt("shape", 0)
        val action = pr.getInt("action", 0) // 0 ضغطة، 1 سحب، 2 ضغط مطوّل، 3 ضغطة أو سحب
        val w = dp(pr.getInt("w", 6))
        val h = if (shape == 3) w else dp(pr.getInt("h", 90))
        // مساحة اللمس مستقلة عن الشكل، والنافذة بحجم الأكبر منهما
        val boxW = maxOf(w, dp(pr.getInt("tw", 16)))
        val boxH = maxOf(h, dp(pr.getInt("th", 90)))
        val screen = resources.displayMetrics.heightPixels
        val bg = GradientDrawable().apply {
            setColor(pr.getInt("color", 0xFF3D7BFF.toInt()))
            val r = minOf(w, h).toFloat()
            when (shape) {
                0 -> cornerRadius = r / 2
                2 -> cornerRadii = if (left) floatArrayOf(0f, 0f, r, r, r, r, 0f, 0f)
                    else floatArrayOf(r, r, 0f, 0f, 0f, 0f, r, r)
                3 -> setShape(GradientDrawable.OVAL)
            }
        }
        val side = if (left) Gravity.LEFT else Gravity.RIGHT
        val shapeView = View(this).apply { background = bg; alpha = pr.getInt("alpha", 70) / 100f }
        val v = FrameLayout(this).apply {
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            addView(shapeView, FrameLayout.LayoutParams(w, h, side or Gravity.CENTER_VERTICAL))
        }
        val p = params(boxW, boxH, 0).apply {
            gravity = Gravity.TOP or (if (left) Gravity.LEFT else Gravity.RIGHT)
            y = (screen - boxH) * pr.getInt("y", 30) / 100
        }
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false
        var done = false
        fun open() {
            done = true
            if (pr.getBoolean("vibrate", true)) v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            togglePanel()
        }
        val longPress = Runnable { if (!moved) open() }
        v.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    startY = p.y; touchX = e.rawX; touchY = e.rawY; moved = false; done = false
                    if (action == 2) v.postDelayed(longPress, 450)
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = if (left) e.rawX - touchX else touchX - e.rawX
                    val dy = e.rawY - touchY
                    if ((action == 1 || action == 3) && !done && !moved && dx > dp(24) && dx > abs(dy)) open()
                    if (!done && abs(dy) > dp(10)) {
                        moved = true
                        v.removeCallbacks(longPress)
                        if (!pr.getBoolean("lock", false)) {
                            p.y = (startY + dy.toInt()).coerceIn(0, maxOf(0, screen - boxH))
                            wm.updateViewLayout(v, p)
                        }
                    }
                }
                MotionEvent.ACTION_UP -> {
                    v.removeCallbacks(longPress)
                    if (moved) {
                        if (screen > boxH) pr.edit().putInt("y", p.y * 100 / (screen - boxH)).apply()
                    } else if (!done && (action == 0 || action == 3)) open()
                }
                MotionEvent.ACTION_CANCEL -> v.removeCallbacks(longPress)
            }
            true
        }
        wm.addView(v, p)
        // يمنع إيماءة الرجوع من اعتراض السحب على الزر
        v.post { v.systemGestureExclusionRects = listOf(Rect(0, 0, v.width, v.height)) }
        handle = v
    }

    private fun closePanel() {
        panel?.let { wm.removeView(it) }
        panel = null
    }

    private fun togglePanel() {
        if (panel != null) return closePanel()
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        for (pkg in Launcher.favorites(this)) {
            val icon = Launcher.find(this, pkg)?.getBadgedIcon(0) ?: continue
            list.addView(ImageView(this).apply {
                setImageDrawable(icon)
                setPadding(0, dp(7), 0, dp(7))
                setOnClickListener { closePanel(); Launcher.open(this@OverlayService, pkg) }
            }, LinearLayout.LayoutParams(dp(48), dp(62)))
        }
        list.addView(TextView(this).apply {
            text = "📷"
            textSize = 24f
            gravity = Gravity.CENTER
            setOnClickListener { screenshot() }
        }, LinearLayout.LayoutParams(dp(48), dp(62)))
        list.addView(TextView(this).apply {
            text = "＋"
            textSize = 30f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setOnClickListener {
                closePanel()
                startActivity(Intent(this@OverlayService, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }, LinearLayout.LayoutParams(dp(48), dp(54)))
        val scroll = ScrollView(this).apply {
            background = round(0xEE202430.toInt())
            addView(list)
            setOnTouchListener { _, e -> if (e.action == MotionEvent.ACTION_OUTSIDE) { closePanel(); true } else false }
        }
        val count = list.childCount
        val height = minOf(dp(count * 62 + 20), resources.displayMetrics.heightPixels * 2 / 3)
        val p = params(dp(70), height, WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH).apply {
            val left = getSharedPreferences("p", 0).getBoolean("left", false)
            gravity = Gravity.CENTER_VERTICAL or (if (left) Gravity.LEFT else Gravity.RIGHT)
            x = dp(getSharedPreferences("p", 0).let { maxOf(it.getInt("w", 6), it.getInt("tw", 16)) } + 4)
        }
        wm.addView(scroll, p)
        panel = scroll
    }

    private fun screenshot() {
        closePanel()
        val service = ShotService.instance
        if (service == null) {
            Toast.makeText(this, "فعّل خدمة لقطة الشاشة للتطبيق من إمكانية الوصول", Toast.LENGTH_LONG).show()
            startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        // إخفاء الزر حتى لا يظهر في اللقطة
        val button = handle ?: return
        button.visibility = View.INVISIBLE
        button.postDelayed({
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT)
            button.postDelayed({ button.visibility = View.VISIBLE }, 800)
        }, 400)
    }

    override fun onDestroy() {
        closePanel()
        handle?.let { wm.removeView(it) }
        super.onDestroy()
    }
}
