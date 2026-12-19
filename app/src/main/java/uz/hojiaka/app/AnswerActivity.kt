package uz.hojiaka.app

import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import java.util.Locale

/** The small card that appears (also over the lock screen) after "Hov, labbay!". */
class AnswerActivity : Activity() {
    companion object { @Volatile var open = false }

    private val main = Handler(Looper.getMainLooper())
    private var rec: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var useLang = true
    private lateinit var status: android.widget.TextView
    private lateinit var asked: android.widget.TextView
    private lateinit var reply: android.widget.TextView
    private val closeLater = Runnable { finish() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        open = true
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else @Suppress("DEPRECATION") window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        try { getSystemService(NotificationManager::class.java).cancel(WakeService.N_CALL) } catch (_: Exception) {}
        build()
        tts = TextToSpeech(this) { st ->
            if (st == TextToSpeech.SUCCESS) {
                val t = tts ?: return@TextToSpeech
                listOf(Locale("uz", "UZ"), Locale("tr", "TR")).firstOrNull {
                    t.isLanguageAvailable(it) >= TextToSpeech.LANG_AVAILABLE
                }?.let { t.language = it }
                t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) { main.postDelayed(closeLater, 7000) }
                    @Deprecated("") override fun onError(id: String?) { main.postDelayed(closeLater, 7000) }
                })
                ttsReady = true
            }
        }
        handle(intent)
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }

    private fun handle(i: Intent?) {
        main.removeCallbacks(closeLater)
        val q = i?.getStringExtra("q").orEmpty().trim()
        if (q.split(" ").size >= 2) ask(q)
        else { status.text = "Hov, labbay! Gapiring…"; main.postDelayed({ listen() }, 1100) }
    }

    private fun build() {
        val c = this
        val root = FrameLayout(c)
        root.setOnClickListener { finish() }
        val card = Ui.card(c).apply {
            isClickable = true
            background = Ui.round(android.graphics.Color.WHITE, 26, c)
            setPadding(Ui.dp(c, 20), Ui.dp(c, 18), Ui.dp(c, 20), Ui.dp(c, 20))
        }
        val head = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(ImageView(c).apply { setImageResource(R.drawable.ic_launcher) }, LinearLayout.LayoutParams(Ui.dp(c, 48), Ui.dp(c, 48)))
        val names = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; setPadding(Ui.dp(c, 12), 0, 0, 0) }
        names.addView(Ui.text(c, "Hojiaka", 20f, bold = true))
        status = Ui.text(c, "", 14f, Ui.MUTE); names.addView(status)
        head.addView(names)
        card.addView(head)
        asked = Ui.text(c, "", 16f, Ui.BLUE, bold = true)
        card.addView(asked, Ui.lp(c, 14))
        reply = Ui.text(c, "", 18f)
        val scroll = ScrollView(c).apply { addView(reply) }
        card.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = Ui.dp(c, 8) })
        card.addView(Ui.row(c,
            Ui.button(c, "Yana so‘rash") { main.removeCallbacks(closeLater); tts?.stop(); listen() },
            Ui.button(c, "Yopish", primary = false) { finish() }), Ui.lp(c, 16))
        root.addView(card, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM).apply {
            val m = Ui.dp(c, 12); setMargins(m, m, m, m + Ui.dp(c, 8))
        })
        setContentView(root)
    }

    private fun listen() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status.text = "Telefonda nutqni tanish xizmati yo‘q (Google ilovasini yoqing)"; return
        }
        rec?.destroy()
        rec = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(p: Bundle?) { status.text = "Gapiring…" }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(v: Float) {}
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() { status.text = "Tushunyapman…" }
                override fun onEvent(t: Int, p: Bundle?) {}
                override fun onPartialResults(p: Bundle?) {
                    p?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { asked.text = it }
                }
                override fun onResults(p: Bundle?) {
                    val t = p?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (t.isBlank()) { status.text = "Eshitmadim. “Yana so‘rash”ni bosing"; main.postDelayed(closeLater, 8000) }
                    else ask(t)
                }
                override fun onError(e: Int) {
                    if (useLang && (e == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED || e == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE)) {
                        useLang = false; listen(); return
                    }
                    status.text = when (e) {
                        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Eshitmadim. “Yana so‘rash”ni bosing"
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Internet yo‘q"
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Mikrofonga ruxsat kerak"
                        else -> "Tinglab bo‘lmadi ($e)"
                    }
                    main.postDelayed(closeLater, 8000)
                }
            })
        }
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        if (useLang) i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "uz-UZ")
        asked.text = ""
        try { rec?.startListening(i) } catch (e: Exception) { status.text = "Tinglab bo‘lmadi" }
    }

    private fun ask(q: String) {
        asked.text = q
        reply.text = ""
        status.text = "O‘ylayapman…"
        Thread {
            val a = Brain.ask(applicationContext, q)
            main.post {
                if (isFinishing) return@post
                status.text = "Hojiaka"
                reply.text = a
                speak(a)
            }
        }.start()
    }

    private fun speak(a: String) {
        val t = tts
        if (t != null && ttsReady) t.speak(a, TextToSpeech.QUEUE_FLUSH, null, "ans")
        else main.postDelayed(closeLater, 12000)
    }

    override fun onDestroy() {
        open = false
        main.removeCallbacksAndMessages(null)
        rec?.destroy(); rec = null
        tts?.shutdown(); tts = null
        WakeService.resume(this)
        super.onDestroy()
    }
}
