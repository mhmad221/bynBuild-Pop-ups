package com.floatwin.app

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.*

class SettingsActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("p", 0) }
    private lateinit var root: LinearLayout

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(18), dp(18), dp(18), dp(18))
        }
        val colors = listOf(
            "أزرق" to 0xFF3D7BFF, "أحمر" to 0xFFE53935, "أخضر" to 0xFF43A047, "برتقالي" to 0xFFFB8C00,
            "بنفسجي" to 0xFF8E24AA, "وردي" to 0xFFEC407A, "أبيض" to 0xFFFFFFFF, "أسود" to 0xFF000000
        ).map { it.first to it.second.toInt() }
        choice("طريقة إظهار التطبيقات", listOf("ضغطة", "سحب نحو الداخل", "ضغط مطوّل", "ضغطة أو سحب"), prefs.getInt("action", 0)) { save { putInt("action", it) } }
        choice("اللون", colors.map { it.first },
            colors.indexOfFirst { it.second == prefs.getInt("color", colors[0].second) }) { save { putInt("color", colors[it].second) } }
        choice("الشكل", listOf("كبسولة", "مستطيل", "نصف دائرة", "دائرة"), prefs.getInt("shape", 0)) { save { putInt("shape", it) } }
        choice("الجهة", listOf("يمين", "يسار"), if (prefs.getBoolean("left", false)) 1 else 0) { save { putBoolean("left", it == 1) } }
        slider("عرض الشكل الظاهر", "w", 2, 60, 6)
        slider("طول الشكل الظاهر", "h", 20, 200, 90)
        slider("عرض مساحة اللمس", "tw", 8, 48, 16)
        slider("طول مساحة اللمس", "th", 30, 200, 90)
        slider("الموضع من الأعلى %", "y", 0, 100, 30)
        slider("الوضوح %", "alpha", 10, 100, 70)
        toggle("اهتزاز عند الفتح", "vibrate", true)
        toggle("قفل مكان الزر", "lock", false)
        toggle("التشغيل بعد إقلاع الهاتف", "boot", true)
        button("🔋 استثناء من توفير البطارية") {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
        }
        button("🚀 التشغيل التلقائي (شاومي)") {
            startActivity(Intent().setComponent(ComponentName(
                "com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")))
        }
        setContentView(ScrollView(this).apply { fitsSystemWindows = true; addView(root) })
    }

    private fun save(change: android.content.SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(change).apply()
        if (prefs.getBoolean("on", false) && Settings.canDrawOverlays(this))
            startForegroundService(Intent(this, OverlayService::class.java))
    }

    private fun label(t: String) = TextView(this).apply { text = t; textSize = 16f; setPadding(0, dp(12), 0, dp(4)) }
        .also { root.addView(it) }

    private fun choice(title: String, items: List<String>, selected: Int, onPick: (Int) -> Unit) {
        label(title)
        var current = selected.coerceAtLeast(0)
        root.addView(Spinner(this).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, items)
            setSelection(current)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, i: Int, id: Long) {
                    if (i != current) { current = i; onPick(i) }
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        })
    }

    private fun slider(title: String, key: String, min: Int, max: Int, def: Int) {
        val text = label("$title: ${prefs.getInt(key, def)}")
        root.addView(SeekBar(this).apply {
            this.min = min
            this.max = max
            progress = prefs.getInt(key, def)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, v: Int, user: Boolean) {
                    text.text = "$title: $v"
                    if (user) save { putInt(key, v) }
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        })
    }

    private fun toggle(title: String, key: String, def: Boolean) {
        root.addView(Switch(this).apply {
            text = title
            isChecked = prefs.getBoolean(key, def)
            setPadding(0, dp(12), 0, 0)
            setOnCheckedChangeListener { _, on -> save { putBoolean(key, on) } }
        })
    }

    private fun button(title: String, action: () -> Unit) {
        root.addView(Button(this).apply {
            text = title
            setOnClickListener {
                runCatching(action).onFailure {
                    Toast.makeText(context, "غير متاح على هذا الهاتف، افتحه من إعدادات التطبيق", Toast.LENGTH_LONG).show()
                }
            }
        })
    }
}
