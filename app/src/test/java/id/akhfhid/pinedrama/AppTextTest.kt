package id.akhfhid.pinedrama

import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private fun names(o: JSONObject) = o.keys().asSequence().toSet()

class AppTextTest {
    private val json = File("src/main/assets/i18n.json").readText()
    private val table = JSONObject(json)
    private val languages = names(table)

    private fun pick(vararg tags: String) = AppText.pick(tags.toList(), languages)

    @Test fun mengikutiBahasaHp() {
        assertEquals("id", pick("id-ID"))
        assertEquals("id", pick("in-ID"))
        assertEquals("fil", pick("tl-PH"))
        assertEquals("pt", pick("pt-BR"))
        assertEquals("zh", pick("zh-CN"))
        assertEquals("zh", pick("zh-Hans-HK"))
        assertEquals("zh-TW", pick("zh-TW"))
        assertEquals("zh-TW", pick("zh-Hant-HK"))
    }

    @Test fun bahasaKeduaHpLaluInggris() {
        assertEquals("id", pick("sv-SE", "id-ID"))
        assertEquals("en", pick("sv-SE"))
        assertEquals("en", pick())
    }

    @Test fun pilihanDiAkunMengalahkanBahasaHp() {
        assertEquals("ja", AppText(json, "ja", listOf("id-ID")).lang)
        assertEquals("id", AppText(json, "xx", listOf("id-ID")).lang)
        assertEquals("ja", JSONObject(AppText(json, "ja", emptyList()).script()).getString("choice"))
    }

    @Test fun semuaBahasaLengkap() {
        val english = table.getJSONObject("en")
        for (lang in languages) {
            val texts = table.getJSONObject(lang)
            assertEquals(lang, names(english), names(texts))
            for (key in names(english)) {
                assertTrue("$lang.$key kosong", texts.getString(key).isNotBlank())
                val holes = { s: String -> Regex("\\{\\w}").findAll(s).map { it.value }.toSet() }
                assertEquals("$lang.$key", holes(english.getString(key)), holes(texts.getString(key)))
            }
        }
    }
}
