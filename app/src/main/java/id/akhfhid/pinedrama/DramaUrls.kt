package id.akhfhid.pinedrama

import java.net.URI
import java.net.URLDecoder

/** Aturan URL aplikasi: apa yang dimuat di dalam, dialihkan, diblokir, atau dibuka di luar. */
object DramaUrls {
    const val HOME = "https://www.tiktok.com/shortdrama"
    const val LOGIN = "https://www.tiktok.com/login?redirect_url=https%3A%2F%2Fwww.tiktok.com%2Fshortdrama"

    enum class Action { LOAD, HOME, BLOCK, EXTERNAL }

    private val LOGIN_HOSTS = listOf("accounts.google.com", "appleid.apple.com", "facebook.com", "line.me", "kakao.com")
    private val HOME_PATHS = setOf("", "/", "/foryou", "/explore")

    fun isTikTok(url: String?): Boolean = hostOf(url).let { it == "tiktok.com" || it.endsWith(".tiktok.com") }

    fun isDrama(url: String?): Boolean =
        isTikTok(url) && pathOf(url).let { it == "/shortdrama" || it.startsWith("/shortdrama/") }

    /** Beranda umum TikTok, tujuan bawaan setelah login atau saat dialihkan. */
    fun isGenericHome(url: String?): Boolean = isTikTok(url) && pathOf(url).trimEnd('/') in HOME_PATHS

    /** Tautan pendek TikTok; dipakai QR login dan hanya berguna di aplikasi TikTok. */
    fun isAppLink(url: String?): Boolean =
        url.orEmpty().startsWith("https://") && hostOf(url) == "www.tiktok.com" && pathOf(url).startsWith("/t/")

    /** Tujuan dari alamat halaman login: drama yang tadi dipilih, atau katalog. */
    fun afterLogin(loginUrl: String?): String {
        val target = loginUrl.orEmpty().substringAfter('?', "").split('&')
            .firstOrNull { it.startsWith("redirect_url=") }?.substringAfter('=').orEmpty()
        return runCatching { URLDecoder.decode(target, "UTF-8") }.getOrNull()?.takeIf(::isDrama) ?: HOME
    }

    fun decide(url: String): Action {
        val scheme = url.substringBefore(':', "").lowercase()
        if (scheme != "http" && scheme != "https") return Action.BLOCK
        if (isGenericHome(url)) return Action.HOME
        if (isTikTok(url)) {
            return if (pathOf(url).startsWith("/download")) Action.BLOCK else Action.LOAD
        }
        val host = hostOf(url)
        return if (LOGIN_HOSTS.any { host == it || host.endsWith(".$it") }) Action.LOAD else Action.EXTERNAL
    }

    private fun parse(url: String?): URI? = url?.let {
        // Query TikTok kadang memuat karakter yang ditolak URI; hanya host dan path yang dipakai.
        runCatching { URI(it.substringBefore('#').substringBefore('?')) }.getOrNull()
    }

    private fun hostOf(url: String?): String = parse(url)?.host?.lowercase().orEmpty()
    private fun pathOf(url: String?): String = parse(url)?.path?.lowercase().orEmpty()
}
