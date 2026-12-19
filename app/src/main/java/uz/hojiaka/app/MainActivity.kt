package uz.hojiaka.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import org.json.JSONObject
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService

/** Setup in four short steps, then one big on/off button. */
class MainActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var st: TextView
    private lateinit var sModels: TextView
    private lateinit var sVoice: TextView
    private lateinit var sKey: TextView
    private lateinit var sPerm: TextView
    private lateinit var toggle: android.widget.Button
    private lateinit var keyIn: EditText
    private var enrollSvc: SpeechService? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val c = this
        val col = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(c, 16), Ui.dp(c, 16), Ui.dp(c, 16), Ui.dp(c, 32))
        }
        // header
        val head = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(ImageView(c).apply { setImageResource(R.drawable.ic_launcher) }, LinearLayout.LayoutParams(Ui.dp(c, 64), Ui.dp(c, 64)))
        val hn = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; setPadding(Ui.dp(c, 14), 0, 0, 0) }
        hn.addView(Ui.text(c, "Hojiaka", 30f, bold = true))
        st = Ui.text(c, "", 15f, Ui.MUTE); hn.addView(st)
        head.addView(hn)
        col.addView(head)

        toggle = Ui.button(c, "") { flip() }
        toggle.textSize = 18f
        col.addView(toggle, Ui.lp(c, 18).apply { height = Ui.dp(c, 58) })

        // 1. models
        col.addView(step("1. Ovoz modellari", "O‘zbekcha nutq va ovozni tanish uchun, bir marta (~62 MB, Wi-Fi tavsiya)").also { card ->
            sModels = Ui.text(c, "", 14f, Ui.MUTE); card.addView(sModels, Ui.lp(c, 6))
            card.addView(Ui.button(c, "Yuklab olish") { download() }, Ui.lp(c, 10))
        }, Ui.lp(c, 14))

        // 2. voice
        col.addView(step("2. Ovozingizni tanitish", "5 marta “Hojiaka” deysiz — shundan keyin faqat sizga javob beradi").also { card ->
            sVoice = Ui.text(c, "", 14f, Ui.MUTE); card.addView(sVoice, Ui.lp(c, 6))
            card.addView(Ui.row(c,
                Ui.button(c, "Boshlash") { enroll() },
                Ui.button(c, "O‘chirish", primary = false) { Prefs.setVoice(c, null); refresh() }), Ui.lp(c, 10))
            card.addView(Ui.text(c, "Qattiqlik (baland — begonaga kamroq javob beradi)", 14f, Ui.MUTE), Ui.lp(c, 12))
            card.addView(SeekBar(c).apply {
                max = 50; progress = ((Prefs.threshold(c) - 0.3f) * 100).toInt()
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) { if (u) Prefs.setThreshold(c, 0.3f + p / 100f) }
                    override fun onStartTrackingTouch(s: SeekBar?) {}
                    override fun onStopTrackingTouch(s: SeekBar?) {}
                })
            }, Ui.lp(c, 4))
        }, Ui.lp(c, 12))

        // 3. key
        col.addView(step("3. Sun’iy intellekt kaliti", "Claude (sk-ant-…) yoki Gemini (AIza…) kalitini qo‘ying").also { card ->
            sKey = Ui.text(c, "", 14f, Ui.MUTE); card.addView(sKey, Ui.lp(c, 6))
            keyIn = EditText(c).apply {
                hint = "Kalitni shu yerga qo‘ying"; textSize = 16f
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                isSingleLine = true
                typeface = android.graphics.Typeface.DEFAULT
            }
            card.addView(keyIn, Ui.lp(c, 6))
            card.addView(Ui.button(c, "Saqlash") {
                val v = keyIn.text.toString().trim()
                if (v.length > 10) { Prefs.setKey(c, v); keyIn.setText("") }
                refresh()
            }, Ui.lp(c, 8))
        }, Ui.lp(c, 12))

        // 4. permissions
        col.addView(step("4. Ruxsatlar", "Mikrofon, bildirishnoma, qulf ekranida chiqish va batareya").also { card ->
            sPerm = Ui.text(c, "", 14f, Ui.MUTE); card.addView(sPerm, Ui.lp(c, 6))
            card.addView(Ui.button(c, "Ruxsat berish") { permissions() }, Ui.lp(c, 10))
        }, Ui.lp(c, 12))

        col.addView(Ui.row(c,
            Ui.button(c, "Sinab ko‘rish", primary = false) {
                WakeService.pause(c)
                startActivity(Intent(c, AnswerActivity::class.java).putExtra("q", ""))
            },
            Ui.button(c, "Xotirani tozalash", primary = false) { Prefs.clearMemory(c); refresh() }), Ui.lp(c, 16))

        setContentView(ScrollView(c).apply { setBackgroundColor(Ui.BG); addView(col) })
    }

    private fun step(title: String, sub: String) = Ui.card(this).apply {
        addView(Ui.text(this@MainActivity, title, 18f, bold = true))
        addView(Ui.text(this@MainActivity, sub, 14f, Ui.MUTE), Ui.lp(this@MainActivity, 2))
    }

    override fun onResume() { super.onResume(); refresh() }

    private fun has(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    private fun permsOk(): Boolean {
        val pm = getSystemService(PowerManager::class.java)
        return has(Manifest.permission.RECORD_AUDIO) &&
            (Build.VERSION.SDK_INT < 33 || has(Manifest.permission.POST_NOTIFICATIONS)) &&
            Settings.canDrawOverlays(this) && pm.isIgnoringBatteryOptimizations(packageName)
    }

    private fun refresh() {
        val ok = "✓ "
        sModels.text = if (Models.ready(this)) ok + "Yuklangan" else "Hali yuklanmagan"
        sVoice.text = if (Prefs.voice(this) != null) ok + "Ovozingiz tanitilgan" else "Tanitilmagan — hozircha har kimga javob beradi"
        sKey.text = Prefs.key(this).let { k ->
            if (k.isEmpty()) "Kalit yo‘q" else ok + (if (k.startsWith("sk-ant")) "Claude" else "Gemini") + " kaliti saqlangan (…${k.takeLast(4)})"
        }
        val pm = getSystemService(PowerManager::class.java)
        sPerm.text = listOf(
            "Mikrofon" to has(Manifest.permission.RECORD_AUDIO),
            "Bildirishnoma" to (Build.VERSION.SDK_INT < 33 || has(Manifest.permission.POST_NOTIFICATIONS)),
            "Qulf ekranida chiqish" to Settings.canDrawOverlays(this),
            "Batareya cheklovisiz" to pm.isIgnoringBatteryOptimizations(packageName)
        ).joinToString("\n") { (n, g) -> (if (g) "✓ " else "✗ ") + n }
        val on = WakeService.running
        toggle.text = if (on) "Hojiakani o‘chirish" else "Hojiakani yoqish"
        toggle.background = Ui.round(if (on) Ui.RED else Ui.BLUE, 16, this)
        st.text = if (on) WakeService.status else "O‘chiq"
        if (on) main.postDelayed({ if (!isFinishing) st.text = WakeService.status }, 1500)
    }

    private fun flip() {
        if (WakeService.running) { Prefs.setOn(this, false); WakeService.stop(this); main.postDelayed({ refresh() }, 300); return }
        when {
            !Models.ready(this) -> toast("Avval 1-qadam: ovoz modellarini yuklab oling")
            !has(Manifest.permission.RECORD_AUDIO) -> { toast("Avval mikrofonga ruxsat bering"); permissions() }
            else -> { Prefs.setOn(this, true); WakeService.start(this); main.postDelayed({ refresh() }, 600) }
        }
    }

    private fun toast(s: String) = android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_LONG).show()

    private fun permissions() {
        val need = mutableListOf<String>()
        if (!has(Manifest.permission.RECORD_AUDIO)) need += Manifest.permission.RECORD_AUDIO
        if (Build.VERSION.SDK_INT >= 33 && !has(Manifest.permission.POST_NOTIFICATIONS)) need += Manifest.permission.POST_NOTIFICATIONS
        if (need.isNotEmpty()) { requestPermissions(need.toTypedArray(), 1); return }
        if (!Settings.canDrawOverlays(this)) {
            toast("“Hojiaka”ni topib, ruxsatni yoqing")
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))); return
        }
        val pm = getSystemService(PowerManager::class.java)
        if (!pm.isIgnoringBatteryOptimizations(packageName)) {
            try {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
            } catch (_: Exception) { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            return
        }
        if (Build.VERSION.SDK_INT >= 34) {
            val nm = getSystemService(android.app.NotificationManager::class.java)
            if (!nm.canUseFullScreenIntent()) {
                try { startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$packageName"))) } catch (_: Exception) {}
                return
            }
        }
        toast("Hamma ruxsatlar berilgan")
        refresh()
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        refresh()
        if (has(Manifest.permission.RECORD_AUDIO)) main.postDelayed({ permissions() }, 300)
    }

    private fun download() {
        if (Models.ready(this)) { refresh(); return }
        sModels.text = "Boshlanmoqda…"
        Thread {
            try {
                Models.download(this) { p -> main.post { sModels.text = p } }
                main.post { refresh() }
            } catch (e: Exception) {
                main.post { sModels.text = "Yuklab bo‘lmadi: internetni tekshirib, qayta bosing" }
            }
        }.start()
    }

    private fun enroll() {
        if (!Models.ready(this)) { toast("Avval ovoz modellarini yuklab oling"); return }
        if (!has(Manifest.permission.RECORD_AUDIO)) { permissions(); return }
        if (enrollSvc != null) return
        WakeService.pause(this)
        sVoice.text = "Tayyorlanmoqda…"
        Thread {
            try {
                Models.load(this)
                main.postDelayed({ startEnroll() }, 600)
            } catch (e: Exception) { main.post { sVoice.text = "Model ochilmadi" } }
        }.start()
    }

    private fun startEnroll() {
        val samples = mutableListOf<FloatArray>()
        val want = 5
        sVoice.text = "“Hojiaka” deng — 1/$want"
        try {
            val rec = Recognizer(Models.model, 16000f, Models.spk)
            enrollSvc = SpeechService(rec, 16000f).also { svc ->
                svc.startListening(object : RecognitionListener {
                    override fun onPartialResult(h: String?) {}
                    override fun onResult(h: String?) = take(h)
                    override fun onFinalResult(h: String?) = take(h)
                    override fun onError(e: Exception?) { finish("Xato: qayta urinib ko‘ring") }
                    override fun onTimeout() { finish("Vaqt tugadi") }
                    fun take(h: String?) {
                        val j = try { JSONObject(h ?: return) } catch (e: Exception) { return }
                        if (j.optString("text").isBlank() || j.optInt("spk_frames", 0) < 30) return
                        val v = Wake.vec(j.optJSONArray("spk")) ?: return
                        samples += v
                        if (samples.size >= want) {
                            Prefs.setVoice(this@MainActivity, Wake.average(samples))
                            finish(null)
                        } else sVoice.text = "Yaxshi! Yana “Hojiaka” deng — ${samples.size + 1}/$want"
                    }
                    fun finish(err: String?) {
                        main.post {
                            enrollSvc?.let { try { it.stop(); it.shutdown() } catch (_: Exception) {} }
                            enrollSvc = null
                            WakeService.resume(this@MainActivity)
                            refresh()
                            if (err != null) sVoice.text = err
                        }
                    }
                })
            }
        } catch (e: Exception) {
            sVoice.text = "Mikrofon ochilmadi"
            WakeService.resume(this)
        }
    }

    override fun onDestroy() {
        enrollSvc?.let { try { it.stop(); it.shutdown() } catch (_: Exception) {} }
        enrollSvc = null
        super.onDestroy()
    }
}
