package ir.voxly.app.data

import java.io.File
import org.json.JSONArray
import org.json.JSONObject

data class Entry(val time: Long, val text: String, val pinned: Boolean = false)

/** Past transcripts, newest first, in one private JSON file. */
// ponytail: rewrites the whole file on each change; move to a database if histories grow past a few hundred entries
class History(private val file: File) {

    fun load(): List<Entry> = runCatching {
        val array = JSONArray(file.readText())
        List(array.length()) {
            val o = array.getJSONObject(it)
            Entry(o.getLong("time"), o.getString("text"), o.optBoolean("pinned"))
        }
    }.getOrDefault(emptyList())

    fun save(entries: List<Entry>) {
        val array = JSONArray()
        for (e in entries) array.put(JSONObject().put("time", e.time).put("text", e.text).put("pinned", e.pinned))
        val tmp = File(file.path + ".tmp")
        tmp.writeText(array.toString())
        tmp.renameTo(file)
    }
}
