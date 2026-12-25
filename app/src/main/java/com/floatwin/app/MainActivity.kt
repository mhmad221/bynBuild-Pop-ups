package com.floatwin.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Process
import android.os.UserManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*

class MainActivity : Activity() {
    private class App(val pkg: String, val name: String, val icon: Drawable)

    private var all = listOf<App>()
    private var shown = listOf<App>()
    private var query = ""
    private val adapter = Apps()

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            fitsSystemWindows = true
            setPadding(dp(16), dp(12), dp(16), 0)
        }
        fun button(text: String, action: () -> Unit) {
            root.addView(Button(this).apply {
                this.text = text
                setOnClickListener { action() }
            })
        }
        button("▶ تشغيل الشريط الجانبي") { startBar() }
        button("■ إيقاف الشريط") {
            getSharedPreferences("p", 0).edit().putBoolean("on", false).apply()
            stopService(Intent(this, OverlayService::class.java))
        }
        button("🎨 تخصيص الزر") { startActivity(Intent(this, SettingsActivity::class.java)) }
        button("⚙ خيارات المطور (فعّل النوافذ الحرة)") {
            runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }
                .onFailure { startActivity(Intent(Settings.ACTION_SETTINGS)) }
        }
        button("🔐 أذونات التطبيق (النوافذ المنبثقة)") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
        root.addView(TextView(this).apply {
            text = "اضغط لفتح التطبيق عائمًا • ☆ لإضافته إلى الشريط"
            setPadding(0, dp(8), 0, dp(4))
        })
        root.addView(EditText(this).apply {
            hint = "بحث…"
            isSingleLine = true
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) { query = s.toString().trim(); filter() }
            })
        })
        root.addView(ListView(this).apply { adapter = this@MainActivity.adapter },
            LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        load()
    }

    private fun load() = Thread {
        val apps = getSystemService(LauncherApps::class.java)
        val list = getSystemService(UserManager::class.java).userProfiles
            .flatMap { user -> runCatching { apps.getActivityList(null, user) }.getOrDefault(emptyList()) }
            .filter { it.componentName.packageName != packageName }
            .map {
                val copy = if (it.user == Process.myUserHandle()) "" else " (نسخة ثانية)"
                App(Launcher.key(this, it), it.label.toString() + copy, it.getBadgedIcon(0))
            }
            .distinctBy { it.pkg }
            .sortedBy { it.name.lowercase() }
        runOnUiThread { all = list; filter() }
    }.start()

    private fun filter() {
        shown = all.filter { it.name.contains(query, true) }
        adapter.notifyDataSetChanged()
    }

    private fun startBar() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "امنح إذن الظهور فوق التطبيقات ثم اضغط تشغيل", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        getSharedPreferences("p", 0).edit().putBoolean("on", true).apply()
        startForegroundService(Intent(this, OverlayService::class.java))
    }

    private inner class Apps : BaseAdapter() {
        override fun getCount() = shown.size
        override fun getItem(i: Int) = shown[i]
        override fun getItemId(i: Int) = i.toLong()
        override fun getView(i: Int, v: View?, parent: ViewGroup): View {
            val app = shown[i]
            val c = this@MainActivity
            return LinearLayout(c).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(8), 0, dp(8))
                addView(ImageView(c).apply { setImageDrawable(app.icon) }, LinearLayout.LayoutParams(dp(44), dp(44)))
                addView(TextView(c).apply {
                    text = app.name
                    textSize = 17f
                    setPadding(dp(14), 0, dp(14), 0)
                }, LinearLayout.LayoutParams(0, -2, 1f))
                addView(TextView(c).apply {
                    text = if (app.pkg in Launcher.favorites(c)) "★" else "☆"
                    textSize = 28f
                    setPadding(dp(12), 0, dp(12), 0)
                    setOnClickListener { Launcher.toggleFavorite(c, app.pkg); notifyDataSetChanged() }
                })
                setOnClickListener { Launcher.open(c, app.pkg) }
            }
        }
    }
}
