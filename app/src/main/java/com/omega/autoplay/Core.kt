package com.omega.autoplay

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AppLog {
    private val buf = ArrayDeque<String>()
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    @Synchronized
    fun d(msg: String) {
        Log.d("TasjeelFrame", msg)
        buf.addLast(fmt.format(Date()) + "  " + msg)
        while (buf.size > 400) buf.removeFirst()
    }

    @Synchronized
    fun dump(): String = buf.joinToString("\n")

    @Synchronized
    fun clear() {
        buf.clear()
    }
}

object Util {
    const val CHANNEL = "autoplay"

    fun ensureChannel(c: Context) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "تسجيل فريم", NotificationManager.IMPORTANCE_LOW))
        }
    }
}

object Prefs {
    private lateinit var sp: SharedPreferences

    fun init(c: Context) {
        if (!::sp.isInitialized) sp = c.applicationContext.getSharedPreferences("autoplay", Context.MODE_PRIVATE)
    }

    private fun putI(k: String, v: Int) { sp.edit().putInt(k, v).apply() }
    private fun putB(k: String, v: Boolean) { sp.edit().putBoolean(k, v).apply() }

    var shellPaired: Boolean
        get() = sp.getBoolean("shellPaired", false)
        set(v) = putB("shellPaired", v)

    var recSaveRate: Int
        get() = sp.getInt("recSaveRate", 3)
        set(v) = putI("recSaveRate", v)
    var recOvX: Int
        get() = sp.getInt("recOvX", 24)
        set(v) = putI("recOvX", v)
    var recOvY: Int
        get() = sp.getInt("recOvY", 320)
        set(v) = putI("recOvY", v)
    var recDrawTouches: Boolean
        get() = sp.getBoolean("recDrawTouches", true)
        set(v) = putB("recDrawTouches", v)

    /** JPEG quality of the saved frames (lower = smaller ZIP, easier on a slow connection). */
    var recJpegQuality: Int
        get() = sp.getInt("recJpegQuality", 80)
        set(v) = putI("recJpegQuality", v)

    /** Long side (px) of the captured frames; applies the next time the tool is started. */
    var recLongSide: Int
        get() = sp.getInt("recLongSide", 640)
        set(v) = putI("recLongSide", v)
}
