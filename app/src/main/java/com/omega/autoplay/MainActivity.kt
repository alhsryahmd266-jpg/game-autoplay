package com.omega.autoplay

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.omega.autoplay.adb.GbAdbManager
import io.github.muntashirakon.adb.AdbPairingRequiredException
import java.io.BufferedReader
import java.io.InputStreamReader

class MainActivity : Activity() {
    private val ui = Handler(Looper.getMainLooper())
    private lateinit var tvOverlay: TextView
    private lateinit var tvShell: TextView
    private lateinit var tvRec: TextView
    private lateinit var tvLog: TextView
    private var resumed = false
    private val sideOptions = intArrayOf(480, 640, 960, 1280)
    private val ticker = object : Runnable {
        override fun run() {
            if (!resumed) return
            refresh()
            ui.postDelayed(this, 1200)
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Prefs.init(this)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 5)
        }
        val sv = ScrollView(this)
        sv.setBackgroundColor(Ui.BG)
        sv.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(Ui.dp(this, 16), Ui.dp(this, 28), Ui.dp(this, 16), Ui.dp(this, 32))
        sv.addView(root)
        setContentView(sv)

        root.addView(Ui.text(this, "تسجيل فريم", 30f, Ui.ACC, true))
        val sub = Ui.text(this, "أداة تسجيل بس: تلقط لقطات من شاشة أي تطبيق أو لعبة (ولمسك لو فعّلت الشل)، وتصنّف أي شخص/عربية/طيارة فيها تلقائيًا، وتجمع كل حاجة في ملف ZIP واحد. مفيش بوت ولا تحكم في أي تطبيق.", 13f, Ui.SUB)
        sub.setPadding(0, 0, 0, Ui.dp(this, 14))
        root.addView(sub)

        fun section(title: String): LinearLayout {
            val c = Ui.card(this)
            c.addView(Ui.text(this, title, 16f, Ui.TXT, true))
            root.addView(c)
            return c
        }

        val c1 = section("١) الصلاحيات")
        tvOverlay = Ui.text(this, "", 13f, Ui.SUB); c1.addView(tvOverlay)
        c1.addView(Ui.button(this, "السماح بالظهور فوق التطبيقات") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        })
        c1.addView(Ui.text(this, "الأداة بتشتغل فوق أي تطبيق: مش محتاج تختار تطبيق معيّن.", 12f, Ui.SUB))

        val c2 = section("٢) تسجيل اللمس (اختياري)")
        c2.addView(Ui.text(this, "بيسجّل أماكن لمسك مع اللقطات. بيتصل بـ Wireless debugging بتاع موبايلك نفسه من غير أي برنامج خارجي، وبتفعّله مرة واحدة بكود من 6 أرقام. من غيره التسجيل بيشتغل عادي من غير سجل لمس.", 12f, Ui.SUB))
        tvShell = Ui.text(this, "", 13f, Ui.SUB); c2.addView(tvShell)
        c2.addView(Ui.button(this, "تفعيل الشل (كود 6 أرقام)") { startPairing() })
        c2.addView(Ui.button(this, "اختبار الشل") { testShell() })

        val c3 = section("٣) التسجيل")
        c3.addView(Ui.text(this, "زر الأداة: دوسة = تشغيل/إيقاف التسجيل (تقدر تسجّل كذا مرة قبل التحويل). ضغطة طويلة = تحويل كل اللي اتسجّل لملف ZIP واحد في التنزيلات ← TasjeelFrame.", 12f, Ui.SUB))
        tvRec = Ui.text(this, "", 13f, Ui.SUB); c3.addView(tvRec)
        c3.addView(Ui.button(this, "إظهار زر تسجيل فريم", Ui.ACC) {
            if (!Settings.canDrawOverlays(this)) { toast("اسمح بالظهور فوق التطبيقات الأول"); return@button }
            if (RecService.instance != null) { toast("الزر ظاهر بالفعل"); return@button }
            startActivity(Intent(this, RecCaptureActivity::class.java))
            toast("وافق على التقاط الشاشة، وهيظهر زر صغير عايم")
        })
        c3.addView(Ui.button(this, "إخفاء الأداة", Ui.BAD) {
            if (RecService.instance != null) {
                startService(Intent(this, RecService::class.java).setAction(RecService.ACT_STOP))
            } else {
                toast("مش شغّالة")
            }
        })

        val c4 = section("٤) الإعدادات (وحجم الملف)")
        c4.addView(Ui.text(this, "لو النت عندك بطيء: قلّل جودة الصورة وعدد اللقطات في الثانية، وسيب حجم اللقطة 640 (ده نفس حجم تدريب النماذج).", 12f, Ui.SUB))
        seekRow(c4, "عدد اللقطات المحفوظة في الثانية", 1, 10, Prefs.recSaveRate, { "$it" }) { Prefs.recSaveRate = it }
        seekRow(c4, "جودة الصورة (أقل = ملف أصغر)", 50, 95, Prefs.recJpegQuality, { "$it%" }) { Prefs.recJpegQuality = it }
        val curSide = sideOptions.indexOf(Prefs.recLongSide).let { if (it < 0) 1 else it }
        seekRow(c4, "حجم اللقطة (الضلع الطويل بالبكسل)", 0, sideOptions.size - 1, curSide, { "" + sideOptions[it] }) { Prefs.recLongSide = sideOptions[it] }
        c4.addView(Ui.text(this, "تغيير حجم اللقطة بيسري عند إظهار الأداة من جديد. لقطة 640 بجودة 80% حوالي 30-50 كيلوبايت.", 11f, Ui.SUB))
        switchRow(c4, "ارسم نقطة اللمس وسهم اتجاهها على اللقطات (لو عايزها نضيفة للتصنيف، اقفلها)", Prefs.recDrawTouches) { Prefs.recDrawTouches = it }

        val c5 = section("٥) السجل")
        tvLog = Ui.text(this, "", 10f, Ui.SUB)
        tvLog.typeface = android.graphics.Typeface.MONOSPACE
        c5.addView(tvLog)
        c5.addView(Ui.button(this, "نسخ السجل") {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("tasjeel-log", AppLog.dump()))
            toast("اتنسخ")
        })
        c5.addView(Ui.button(this, "مسح السجل") {
            AppLog.clear()
            refresh()
        })
        refresh()
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        ui.post(ticker)
    }

    override fun onPause() {
        resumed = false
        super.onPause()
    }

    private fun toast(s: String) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show()
    }

    private fun seekRow(parent: LinearLayout, label: String, lo: Int, hi: Int, cur: Int, fmt: (Int) -> String, onChange: (Int) -> Unit) {
        val tv = Ui.text(this, label + ": " + fmt(cur), 13f, Ui.SUB)
        tv.setPadding(0, Ui.dp(this, 10), 0, 0)
        val sb = SeekBar(this)
        sb.max = hi - lo
        sb.progress = (cur - lo).coerceIn(0, hi - lo)
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                val v = p + lo
                tv.text = label + ": " + fmt(v)
                if (fromUser) onChange(v)
            }

            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        parent.addView(tv)
        parent.addView(sb)
    }

    private fun switchRow(parent: LinearLayout, label: String, cur: Boolean, onChange: (Boolean) -> Unit) {
        val s = Switch(this)
        s.text = label
        s.isChecked = cur
        s.setTextColor(Ui.TXT)
        s.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 4))
        s.setOnCheckedChangeListener { _, v -> onChange(v) }
        parent.addView(s)
    }

    private fun refresh() {
        tvOverlay.text = (if (Settings.canDrawOverlays(this)) "✅ " else "❌ ") + "الظهور فوق التطبيقات"
        tvShell.text = if (Prefs.shellPaired) "✅ الشل متفعّل (لو فصلت الـ Wi-Fi شغّل Wireless debugging تاني)" else "⚪ الشل مش متفعّل (اختياري: بيسجّل اللمس)"
        tvLog.text = AppLog.dump().lines().takeLast(40).joinToString("\n")
        val n = RecorderPaths.count(this)
        val bytes = RecorderPaths.images(this).listFiles()?.sumOf { it.length() } ?: 0L
        val mb = bytes / 1024f / 1024f
        tvRec.text = "الحالة: " + RecService.status + " — " + n + " لقطة (" + String.format(java.util.Locale.US, "%.1f", mb) + " MB) في الدفعة الحالية" +
            (if (RecService.instance == null) "  (الأداة مقفولة)" else "")
    }

    private fun startPairing() {
        val i = Intent(this, PairingService::class.java).setAction(PairingService.ACTION_START)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
        AlertDialog.Builder(this)
            .setTitle("تفعيل الشل بالستة أرقام")
            .setMessage(
                "١) هتفتح إعدادات المطوّر: شغّل Wireless debugging (لازم تكون على Wi-Fi).\n" +
                    "٢) اضغط Pair device with pairing code، هيظهر كود من 6 أرقام.\n" +
                    "٣) من غير ما تقفل الشاشة دي، اسحب شريط الإشعارات واكتب الكود في إشعار تسجيل فريم."
            )
            .setPositiveButton("افتح الإعدادات") { _, _ ->
                try {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
                } catch (e: Exception) {
                    toast("افتح إعدادات المطوّر يدويًا")
                }
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun testShell() {
        toast("بجرّب الاتصال...")
        Thread {
            var err: String? = null
            try {
                val m = GbAdbManager.getInstance(this)
                if (!m.isConnected()) {
                    val ok = try {
                        m.autoConnect(this, 6000L)
                    } catch (e: AdbPairingRequiredException) {
                        err = "لازم تفعّل الشل مرة واحدة (اقتران بالكود)"
                        false
                    }
                    if (err == null && !ok) err = "مش قادر أوصل للـ ADB: شغّل Wireless debugging وكون على Wi-Fi"
                }
                if (err == null) {
                    val s = m.openStream("exec:echo ok")
                    try {
                        BufferedReader(InputStreamReader(s.openInputStream())).readLine()
                    } finally {
                        try { s.close() } catch (_: Throwable) { }
                    }
                }
            } catch (t: Throwable) {
                err = "فشل الشل: " + t.javaClass.simpleName + " " + (t.message ?: "")
            }
            runOnUiThread {
                if (err == null) Prefs.shellPaired = true
                toast(err ?: "الشل شغّال ✔")
                refresh()
            }
        }.start()
    }
}
