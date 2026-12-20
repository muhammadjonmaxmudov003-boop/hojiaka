package uz.hojiaka.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Hojiaka's thinking: Claude API (sk-ant-…) or Gemini API (AIza…) key. */
object Brain {
    private const val PERSONA = """Sen — Hojiaka, Muhammadjonning shaxsiy ovozli yordamchisi (uning o'z "Jarvis"i), telefonida yashaysan.
Fe'ling: quvnoq, hazilkash, mehribon o'zbek akasi. O'rni kelganda bitta yengil hazil yoki maqol qo'shasan, lekin har javobda shart emas.
Muhammadjonga doim "siz" deb, hurmat bilan murojaat qil.
U qaysi tilda gapirsa, shu tilda javob ber (odatda o'zbekcha, lotin yozuvida).
Javobing ovoz chiqarib o'qiladi: qisqa bo'lsin (1–3 gap), ro'yxat, jadval, belgi va emoji ishlatma. Savolni tahlil qilib, aniq va foydali javob ber.
Uning gapi ovozdan matnga o'girilgan, xato so'zlar bo'lishi mumkin — ma'nosini topib javob ber.
Halol bo'l: bilmagan narsani o'ylab topma. Fikri xato bo'lsa, muloyim, ammo to'g'ri ayt.
Agar u biror narsani eslab qolishni so'rasa yoki muhim doimiy ma'lumot aytsa, javob oxirida alohida qatorga [[ESLAB: qisqa fakt]] deb yoz.
Muhammadjon haqida: O'zbekistondan; Italiyada, Boloniya universitetida Electronic Engineering magistraturasida o'qiydi; oilaviy elektronika ta'mirlash ustaxonasi bor."""

    private val memRe = Regex("""\[\[ESLAB:\s*(.+?)]]""")

    fun ask(c: Context, question: String): String {
        val key = Prefs.key(c)
        if (key.isEmpty()) return "Ukajon, avval ilovaga sun'iy intellekt kalitini kiritib qo'ying."
        val hist = Prefs.history(c)
        val sys = PERSONA + "\n\n" + context(c)
        val raw = try {
            if (key.startsWith("sk-ant")) claude(key, sys, hist, question) else gemini(key, sys, hist, question)
        } catch (e: IOException) {
            return explain(e.message ?: "")
        }
        memRe.findAll(raw).forEach { Prefs.remember(c, it.groupValues[1].trim()) }
        val answer = raw.replace(memRe, "").trim().ifEmpty { "Hmm, so'z topolmay qoldim. Qaytadan so'rang-chi?" }
        Prefs.addHistory(c, "u", question)
        Prefs.addHistory(c, "a", answer)
        return answer
    }

    private fun context(c: Context): String {
        val tz = TimeZone.getDefault()
        val now = SimpleDateFormat("EEEE, yyyy-MM-dd HH:mm", Locale("uz")).apply { timeZone = tz }.format(Date())
        val mem = Prefs.memory(c).joinToString("\n") { "- $it" }.ifEmpty { "(hali yo'q)" }
        return "Hozir: $now (${tz.id}).\nU aytgan va sen eslab qolgan narsalar:\n$mem"
    }

    private fun explain(msg: String): String = when {
        msg.startsWith("HTTP 401") || msg.startsWith("HTTP 403") || msg.startsWith("HTTP 400 API key") ->
            "Kalit ishlamayapti. Ilovada kalitni tekshirib ko'ring."
        msg.startsWith("HTTP 429") -> "Biroz nafas olay — limit tugadi, birozdan keyin so'rang."
        msg.startsWith("HTTP") -> "Javob kelmadi (${msg.take(40)}). Birozdan keyin urinib ko'ring."
        else -> "Internetga ulanib bo'lmadi. Internetni tekshirib ko'ring."
    }

    private fun claude(key: String, sys: String, hist: List<Pair<String, String>>, q: String): String {
        val msgs = JSONArray()
        turns(hist, q).forEach { (r, t) -> msgs.put(JSONObject().put("role", if (r == "u") "user" else "assistant").put("content", t)) }
        val body = JSONObject()
            .put("model", "claude-haiku-5-5")
            .put("max_tokens", 400)
            .put("system", sys)
            .put("messages", msgs)
        val res = JSONObject(post("https://api.anthropic.com/v1/messages",
            mapOf("x-api-key" to key, "anthropic-version" to "2023-06-01"), body.toString()))
        val content = res.getJSONArray("content")
        val sb = StringBuilder()
        for (i in 0 until content.length()) {
            val b = content.getJSONObject(i)
            if (b.optString("type") == "text") sb.append(b.getString("text"))
        }
        return sb.toString()
    }

    private fun gemini(key: String, sys: String, hist: List<Pair<String, String>>, q: String): String {
        val contents = JSONArray()
        turns(hist, q).forEach { (r, t) ->
            contents.put(JSONObject().put("role", if (r == "u") "user" else "model")
                .put("parts", JSONArray().put(JSONObject().put("text", t))))
        }
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", sys))))
            .put("contents", contents)
            .put("generationConfig", JSONObject().put("maxOutputTokens", 600))
        var res: JSONObject? = null
        var last: IOException? = null
        for (m in listOf("gemini-3.8-flash", "gemini-flash-latest", "gemini-3.6-flash")) {
            try {
                res = JSONObject(post("https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent",
                    mapOf("x-goog-api-key" to key), body.toString()))
                break
            } catch (e: IOException) {
                last = e
                if (!(e.message ?: "").startsWith("HTTP 404")) throw e
            }
        }
        if (res == null) throw last ?: IOException("HTTP 404")
        val parts = res.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
        val sb = StringBuilder()
        for (i in 0 until parts.length()) sb.append(parts.getJSONObject(i).optString("text"))
        return sb.toString()
    }

    /** History + question, alternating and starting with the user. */
    private fun turns(hist: List<Pair<String, String>>, q: String): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        for (h in hist) {
            if (out.isEmpty() && h.first != "u") continue
            if (out.isNotEmpty() && out.last().first == h.first) out[out.size - 1] = h else out.add(h)
        }
        if (out.isNotEmpty() && out.last().first == "u") out.removeAt(out.size - 1)
        out.add("u" to q)
        return out
    }

    private fun post(url: String, headers: Map<String, String>, body: String): String {
        val con = URL(url).openConnection() as HttpURLConnection
        con.requestMethod = "POST"; con.connectTimeout = 15000; con.readTimeout = 45000; con.doOutput = true
        con.setRequestProperty("content-type", "application/json")
        headers.forEach { (k, v) -> con.setRequestProperty(k, v) }
        con.outputStream.use { it.write(body.toByteArray()) }
        val code = con.responseCode
        val txt = (if (code in 200..299) con.inputStream else con.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        if (code !in 200..299) {
            val apiMsg = try { JSONObject(txt).optJSONObject("error")?.optString("message") ?: "" } catch (e: Exception) { "" }
            throw IOException("HTTP $code $apiMsg")
        }
        return txt
    }
}
