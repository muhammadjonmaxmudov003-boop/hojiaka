package uz.hojiaka.app

import android.content.Context
import org.json.JSONArray
import org.vosk.Model
import org.vosk.SpeakerModel
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream
import kotlin.math.sqrt

/** Offline Vosk models: Uzbek speech + speaker vectors. */
object Models {
    const val UZ = "vosk-model-small-uz-0.22"
    const val SPK = "vosk-model-spk-0.4"
    @Volatile var model: Model? = null
    @Volatile var spk: SpeakerModel? = null

    fun dir(c: Context) = File(c.filesDir, "models")
    fun ready(c: Context) = File(dir(c), UZ).isDirectory && File(dir(c), SPK).isDirectory

    @Synchronized
    fun load(c: Context) {
        if (model == null) model = Model(File(dir(c), UZ).absolutePath)
        if (spk == null) spk = SpeakerModel(File(dir(c), SPK).absolutePath)
    }

    /** Downloads and unpacks both models. Runs on a worker thread. */
    fun download(c: Context, progress: (String) -> Unit) {
        val d = dir(c); d.mkdirs()
        for ((name, label) in listOf(UZ to "O‘zbekcha nutq", SPK to "Ovozni tanish")) {
            if (File(d, name).isDirectory) continue
            val zip = File(c.cacheDir, "$name.zip")
            val con = URL("https://alphacephei.com/vosk/models/$name.zip").openConnection() as HttpURLConnection
            con.connectTimeout = 20000; con.readTimeout = 60000
            val total = con.contentLengthLong
            con.inputStream.use { inp ->
                FileOutputStream(zip).use { out ->
                    val buf = ByteArray(64 * 1024); var got = 0L; var last = -1
                    while (true) {
                        val n = inp.read(buf); if (n < 0) break
                        out.write(buf, 0, n); got += n
                        val pct = if (total > 0) (got * 100 / total).toInt() else -1
                        if (pct != last) { last = pct; progress("$label: ${if (pct >= 0) "$pct%" else "${got / 1048576} MB"}") }
                    }
                }
            }
            progress("$label: ochilmoqda…")
            val tmp = File(d, "$name.tmp"); tmp.deleteRecursively()
            ZipInputStream(zip.inputStream().buffered()).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    val f = File(tmp, e.name)
                    if (!f.canonicalPath.startsWith(tmp.canonicalPath)) continue
                    if (e.isDirectory) f.mkdirs() else { f.parentFile?.mkdirs(); FileOutputStream(f).use { z.copyTo(it) } }
                }
            }
            zip.delete()
            // the zip holds one top-level folder named like the model
            val inner = File(tmp, name)
            (if (inner.isDirectory) inner else tmp).renameTo(File(d, name))
            tmp.deleteRecursively()
        }
        progress("Tayyor")
    }
}

object Wake {
    private val latin = Regex("""(?:^|\s)[hx]o(?:d?j)[ia] ?aka(?=\s|$)""")
    private val cyr = Regex("""(?:^|\s)[ҳх]о(?:д?ж)[иа] ?ака(?=\s|$)""")

    /** Words after the wake word, "" if only the wake word, null if absent. */
    fun rest(text: String): String? {
        val n = text.lowercase()
            .replace(Regex("[ʻʼ'‘’`]"), "")
            .replace(Regex("[^\\p{L}\\s]"), " ")
            .replace(Regex("\\s+"), " ").trim()
        val m = latin.find(n) ?: cyr.find(n) ?: return null
        return n.substring(m.range.last + 1).trim()
    }

    fun vec(a: JSONArray?): FloatArray? {
        if (a == null || a.length() == 0) return null
        return FloatArray(a.length()) { a.getDouble(it).toFloat() }
    }

    fun cos(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size) return 0f
        var d = 0.0; var x = 0.0; var y = 0.0
        for (i in a.indices) { d += a[i] * b[i]; x += a[i] * a[i]; y += b[i] * b[i] }
        return if (x == 0.0 || y == 0.0) 0f else (d / (sqrt(x) * sqrt(y))).toFloat()
    }

    fun average(list: List<FloatArray>): FloatArray {
        val out = FloatArray(list[0].size)
        for (v in list) {
            val norm = sqrt(v.fold(0.0) { s, f -> s + f * f }).toFloat().coerceAtLeast(1e-6f)
            for (i in out.indices) out[i] += v[i] / norm
        }
        for (i in out.indices) out[i] /= list.size
        return out
    }
}
