package id.akhfhid.pinedrama

import org.json.JSONObject

/** Teks aplikasi dalam satu bahasa, dari assets/i18n.json. Halaman (ui.js) memakai tabel yang sama. */
class AppText(json: String, val choice: String, phoneLanguages: List<String>) {
    private val table = JSONObject(json)
    private val all = table.keys().asSequence().toList()
    val lang: String = if (choice in all) choice else pick(phoneLanguages, all)
    private val texts = table.getJSONObject(lang)

    operator fun get(key: String): String = texts.optString(key, key)

    /** Isi window.__pdI18n. */
    fun script(): String = JSONObject()
        .put("lang", lang).put("choice", if (choice in all) choice else "")
        .put("list", org.json.JSONArray(all)).put("t", texts).toString()

    companion object {
        /** Bahasa HP pertama yang tersedia; kalau tidak ada satu pun, Inggris. Masukan: tag BCP 47. */
        fun pick(tags: List<String>, available: Collection<String>): String {
            for (tag in tags) {
                val parts = tag.split('-', '_')
                val code = when (val base = parts[0].lowercase()) {
                    "in" -> "id"
                    "tl" -> "fil"
                    "zh" -> if (parts.drop(1).any { it in setOf("Hant", "TW", "HK", "MO") } && "Hans" !in parts) "zh-TW" else "zh"
                    else -> base
                }
                if (code in available) return code
            }
            return "en"
        }
    }
}
