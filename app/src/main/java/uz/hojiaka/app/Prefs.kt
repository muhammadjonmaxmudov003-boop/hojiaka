package uz.hojiaka.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object Prefs {
    private fun p(c: Context) = c.getSharedPreferences("hojiaka", Context.MODE_PRIVATE)

    fun key(c: Context): String = p(c).getString("key", "") ?: ""
    fun setKey(c: Context, v: String) = p(c).edit().putString("key", v.trim()).apply()

    fun voice(c: Context): FloatArray? {
        val s = p(c).getString("voice", null) ?: return null
        val a = s.split(",").mapNotNull { it.toFloatOrNull() }
        return if (a.isEmpty()) null else a.toFloatArray()
    }
    fun setVoice(c: Context, v: FloatArray?) =
        p(c).edit().putString("voice", v?.joinToString(",")).apply()

    fun threshold(c: Context): Float = p(c).getFloat("thr", 0.5f)
    fun setThreshold(c: Context, v: Float) = p(c).edit().putFloat("thr", v).apply()

    fun on(c: Context): Boolean = p(c).getBoolean("on", false)
    fun setOn(c: Context, v: Boolean) = p(c).edit().putBoolean("on", v).apply()

    fun history(c: Context): List<Pair<String, String>> {
        val a = JSONArray(p(c).getString("hist", "[]"))
        return (0 until a.length()).map { val o = a.getJSONObject(it); o.getString("r") to o.getString("t") }
    }
    fun addHistory(c: Context, r: String, t: String) {
        val list = history(c).toMutableList(); list.add(r to t)
        val a = JSONArray()
        list.takeLast(12).forEach { a.put(JSONObject().put("r", it.first).put("t", it.second)) }
        p(c).edit().putString("hist", a.toString()).apply()
    }

    fun memory(c: Context): List<String> {
        val a = JSONArray(p(c).getString("mem", "[]"))
        return (0 until a.length()).map { a.getString(it) }
    }
    fun remember(c: Context, fact: String) {
        val a = JSONArray(p(c).getString("mem", "[]")); a.put(fact.take(300))
        p(c).edit().putString("mem", a.toString()).apply()
    }
    fun clearMemory(c: Context) = p(c).edit().putString("mem", "[]").putString("hist", "[]").apply()
}
