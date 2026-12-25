package com.floatwin.app

import android.app.ActivityOptions
import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.graphics.Rect
import android.os.Process
import android.os.UserManager
import android.widget.Toast
import org.lsposed.hiddenapibypass.HiddenApiBypass

object Launcher {
    fun favorites(c: Context): Set<String> =
        c.getSharedPreferences("p", 0).getStringSet("fav", emptySet())!!.toSet()

    fun toggleFavorite(c: Context, pkg: String) {
        val f = favorites(c).toMutableSet()
        if (!f.remove(pkg)) f.add(pkg)
        c.getSharedPreferences("p", 0).edit().putStringSet("fav", f).apply()
    }

    // مفتاح كل نسخة: اسم الحزمة، ويضاف رقم المستخدم للنسخة الثانية
    fun key(c: Context, info: LauncherActivityInfo): String {
        val pkg = info.componentName.packageName
        if (info.user == Process.myUserHandle()) return pkg
        return "$pkg#" + c.getSystemService(UserManager::class.java).getSerialNumberForUser(info.user)
    }

    fun find(c: Context, key: String): LauncherActivityInfo? = runCatching {
        val user = if ('#' in key) c.getSystemService(UserManager::class.java)
            .getUserForSerialNumber(key.substringAfter('#').toLong())!! else Process.myUserHandle()
        c.getSystemService(LauncherApps::class.java).getActivityList(key.substringBefore('#'), user).firstOrNull()
    }.getOrNull()

    fun open(c: Context, key: String) {
        val info = find(c, key) ?: return toast(c, "تعذر فتح التطبيق")
        runCatching { HiddenApiBypass.addHiddenApiExemptions("") }
        try {
            val options = miuiOptions(c, info.componentName.packageName) ?: freeform(c)
            // يفتح النسخة المحددة مباشرة دون نافذة الاختيار
            c.getSystemService(LauncherApps::class.java)
                .startMainActivity(info.componentName, info.user, null, options.toBundle())
        } catch (e: Exception) {
            toast(c, "الهاتف رفض النافذة العائمة: ${e.javaClass.simpleName}")
        }
    }

    // خيارات النافذة الصغيرة الخاصة بـ MIUI / HyperOS إن وُجدت
    private fun miuiOptions(c: Context, pkg: String): ActivityOptions? = runCatching {
        val method = Class.forName("android.util.MiuiMultiWindowUtils").declaredMethods.first {
            val p = it.parameterTypes
            it.name == "getActivityOptions" && p.size >= 2 &&
                p[0] == Context::class.java && p[1] == String::class.java &&
                p.drop(2).all { t -> t == Boolean::class.javaPrimitiveType }
        }
        method.isAccessible = true
        val extra = Array<Any>(method.parameterTypes.size - 2) { it == 0 }
        method.invoke(null, c, pkg, *extra) as ActivityOptions?
    }.getOrNull()

    // وضع Freeform القياسي في أندرويد (رقمه 5)
    private fun freeform(c: Context): ActivityOptions {
        val o = ActivityOptions.makeBasic()
        runCatching {
            ActivityOptions::class.java
                .getMethod("setLaunchWindowingMode", Int::class.javaPrimitiveType)
                .invoke(o, 5)
        }
        val m = c.resources.displayMetrics
        val w = m.widthPixels
        val h = m.heightPixels
        o.launchBounds = Rect(w / 8, h / 6, w * 7 / 8, h * 3 / 4)
        return o
    }

    private fun toast(c: Context, s: String) = Toast.makeText(c, s, Toast.LENGTH_LONG).show()
}
