package uz.hojiaka.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import org.json.JSONObject
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService

/** Always-on listener: hears "Hojiaka", checks it is the owner's voice, answers "Hov, labbay!". */
class WakeService : Service(), RecognitionListener {
    companion object {
        const val ACT_RESUME = "resume"
        const val ACT_STOP = "stop"
        const val ACT_PAUSE = "pause"
        const val CH_LISTEN = "listen"
        const val CH_CALL = "call"
        const val N_LISTEN = 1
        const val N_CALL = 2
        @Volatile var running = false
        @Volatile var status = "O‘chiq"

        fun start(c: Context) = ContextCompat.startForegroundService(c, Intent(c, WakeService::class.java))
        fun stop(c: Context) { c.stopService(Intent(c, WakeService::class.java)) }
        fun pause(c: Context) {
            if (running) c.startService(Intent(c, WakeService::class.java).setAction(ACT_PAUSE))
        }
        fun resume(c: Context) {
            if (running) c.startService(Intent(c, WakeService::class.java).setAction(ACT_RESUME))
        }
    }

    private val main = Handler(Looper.getMainLooper())
    private var speech: SpeechService? = null
    private var busy = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        channels()
        val n = notif("Ishga tushmoqda…")
        if (Build.VERSION.SDK_INT >= 29) startForeground(N_LISTEN, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        else startForeground(N_LISTEN, n)
        Thread {
            try {
                Models.load(this)
                main.post { listen() }
            } catch (e: Exception) {
                main.post { update("Ovoz modellari topilmadi — ilovani ochib yuklab oling") }
            }
        }.start()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACT_STOP -> { stopSelf(); return START_NOT_STICKY }
            ACT_RESUME -> { busy = false; main.postDelayed({ listen() }, 400) }
            ACT_PAUSE -> { busy = true; halt(); update("Pauza") }
        }
        return START_STICKY
    }

    private fun listen() {
        if (speech != null || busy) return
        val m = Models.model ?: return
        try {
            val rec = if (Models.spk != null) Recognizer(m, 16000f, Models.spk) else Recognizer(m, 16000f)
            speech = SpeechService(rec, 16000f).also { it.startListening(this) }
            update("Eshitib turibman — “Hojiaka” deng")
        } catch (e: Exception) {
            speech = null
            update("Mikrofon band, keyinroq qayta urinaman")
            main.postDelayed({ listen() }, 5000)
        }
    }

    private fun halt() {
        val s = speech ?: return
        speech = null
        try { s.stop() } catch (_: Exception) {}
        try { s.shutdown() } catch (_: Exception) {}
    }

    override fun onPartialResult(hypothesis: String?) {}
    override fun onResult(hypothesis: String?) = check(hypothesis)
    override fun onFinalResult(hypothesis: String?) = check(hypothesis)
    override fun onError(exception: Exception?) { halt(); main.postDelayed({ listen() }, 2000) }
    override fun onTimeout() { halt(); main.post { listen() } }

    private fun check(h: String?) {
        if (h == null || busy) return
        val j = try { JSONObject(h) } catch (e: Exception) { return }
        val rest = Wake.rest(j.optString("text")) ?: return
        val mine = Prefs.voice(this)
        if (mine != null) {
            val v = Wake.vec(j.optJSONArray("spk")) ?: return
            if (Wake.cos(v, mine) < Prefs.threshold(this)) return
        }
        busy = true
        main.post {
            halt()
            labbay()
            openAnswer(rest)
        }
    }

    private fun labbay() {
        try {
            MediaPlayer.create(this, R.raw.labbay)?.apply { setOnCompletionListener { it.release() }; start() }
        } catch (_: Exception) {}
    }

    private fun openAnswer(rest: String) {
        val i = Intent(this, AnswerActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("q", rest)
        val pi = PendingIntent.getActivity(this, 7, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        // Full-screen notification: shows Hojiaka even on the lock screen.
        val n = NotificationCompat.Builder(this, CH_CALL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Hov, labbay!")
            .setContentText("Gapiring, eshitaman")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .setAutoCancel(true)
            .setTimeoutAfter(20000)
            .build()
        try { getSystemService(NotificationManager::class.java).notify(N_CALL, n) } catch (_: Exception) {}
        if (Build.VERSION.SDK_INT < 29 || Settings.canDrawOverlays(this)) {
            try { startActivity(i) } catch (_: Exception) {}
        }
        // If nothing opened within 20 s, go back to listening.
        main.postDelayed({ if (busy && !AnswerActivity.open) { busy = false; listen() } }, 20000)
    }

    private fun channels() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_LISTEN, "Eshitib turish", NotificationManager.IMPORTANCE_MIN))
        nm.createNotificationChannel(NotificationChannel(CH_CALL, "Hojiaka javobi", NotificationManager.IMPORTANCE_HIGH))
    }

    private fun notif(text: String): Notification {
        val open = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CH_LISTEN)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Hojiaka")
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(open)
            .build()
    }

    private fun update(text: String) {
        status = text
        try { getSystemService(NotificationManager::class.java).notify(N_LISTEN, notif(text)) } catch (_: Exception) {}
    }

    override fun onDestroy() {
        running = false
        status = "O‘chiq"
        halt()
        super.onDestroy()
    }
}
