package id.akhfhid.pinedrama

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Message
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONObject

class MainActivity : ComponentActivity() {

    private lateinit var root: FrameLayout
    private lateinit var web: WebView
    private lateinit var progress: ProgressBar
    private lateinit var errorView: LinearLayout
    private lateinit var errorText: TextView
    private lateinit var loginButton: Button
    private lateinit var resetButton: Button
    private var popup: WebView? = null
    private var fullscreenView: View? = null
    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null

    private var bars = Insets.NONE
    private var insetTop = 0
    private var insetBottom = 0
    private var lastBack = 0L
    /** Halaman drama sudah diminta tetapi belum tampil; dialihkan saat ini berarti TikTok menolaknya. */
    private var dramaPending = false
    private var guestResets = 0
    private var homeVisits = 0
    private var firstHomeVisitAt = 0L
    private var pageFailed = false
    /** Alamatnya sudah tidak ada (404/410): "Coba lagi" kembali ke katalog, bukan ke alamat yang sama. */
    private var pageGone = false

    private val codecScript by lazy {
        // Batas resolusi: hasil pemulihan video beku (drama.js), atau 540p di HP ber-RAM kecil.
        """(function(){
          var cap = 0;
          try { cap = Number(localStorage.getItem("pd-cap")) || 0; } catch (e) {}
          cap = cap || ${if (lowMemory()) LOW_CAP else 0};
          if (cap) window.__tiktokPcQualityCap = cap;
        })();
        ${asset("codec.js")}"""
    }
    private val dramaScript by lazy {
        val css = JSONObject.quote(asset("drama.css"))
        """(function boot(){
          if (!document.documentElement) { setTimeout(boot, 0); return; }
          if (window.top === window && !document.getElementById("pd-style")) {
            var s = document.createElement("style"); s.id = "pd-style"; s.textContent = $css;
            (document.head || document.documentElement).appendChild(s);
          }
          ${asset("drama.js")}
        })();"""
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        buildViews()
        setupWebView()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = goBack()
        })
        load(dramaLink(intent) ?: DramaUrls.HOME)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        dramaLink(intent)?.let(::load)
    }

    override fun onPause() {
        web.onPause()
        CookieManager.getInstance().flush()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        web.onResume()
    }

    override fun onDestroy() {
        closePopup()
        root.removeView(web)
        web.destroy()
        super.onDestroy()
    }

    private fun buildViews() {
        web = WebView(this).apply { setBackgroundColor(Color.BLACK) }
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        errorText = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 16f
            gravity = Gravity.CENTER
        }
        val pad = (24 * resources.displayMetrics.density).toInt()
        errorView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(pad, pad, pad, pad)
            setBackgroundColor(Color.BLACK)
            isClickable = true
            visibility = View.GONE
            addView(errorText)
            loginButton = addButton(R.string.login, pad) { load(DramaUrls.LOGIN) }
            addButton(R.string.retry, pad / 2) {
                load(web.url?.takeIf { DramaUrls.isDrama(it) && !pageGone } ?: DramaUrls.HOME)
            }
            resetButton = addButton(R.string.new_session, pad / 2) { resetSession() }
        }
        root = FrameLayout(this).apply {
            addView(web, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(errorView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(progress, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.TOP))
        }
        setContentView(root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            val density = resources.displayMetrics.density
            insetTop = (bars.top / density).toInt()
            insetBottom = (bars.bottom / density).toInt()
            (progress.layoutParams as FrameLayout.LayoutParams).topMargin = bars.top
            // Keyboard (komentar, login) mendorong halaman ke atas.
            root.setPadding(bars.left, 0, bars.right, ime)
            fitWebView(web.url)
            syncPage()
            WindowInsetsCompat.CONSUMED
        }
    }

    /** Halaman drama memakai layar penuh (CSS mengurus jaraknya); halaman lain digeser dari bilah sistem. */
    private fun fitWebView(url: String?) {
        val full = url == null || url == "about:blank" || DramaUrls.isDrama(url)
        val params = web.layoutParams as FrameLayout.LayoutParams
        val top = if (full) 0 else bars.top
        val bottom = if (full) 0 else bars.bottom
        if (params.topMargin == top && params.bottomMargin == bottom) return
        params.topMargin = top
        params.bottomMargin = bottom
        web.layoutParams = params
    }

    private fun LinearLayout.addButton(label: Int, top: Int, onClick: () -> Unit): Button {
        val button = Button(context).apply {
            setText(label)
            setOnClickListener { homeVisits = 0; guestResets = 0; onClick() }
        }
        addView(button, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = top })
        return button
    }

    private fun setupWebView() {
        configure(web)
        if (documentStart) {
            val origins = setOf("https://tiktok.com", "https://*.tiktok.com")
            WebViewCompat.addDocumentStartJavaScript(web, codecScript, origins)
            WebViewCompat.addDocumentStartJavaScript(web, dramaScript, origins)
        }
        web.webViewClient = Client()
        web.webChromeClient = Chrome()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configure(view: WebView) {
        view.settings.apply {
            userAgentString = DESKTOP_UA
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            // Lebar halaman = lebar layar HP, bukan 980px ala desktop.
            useWideViewPort = false
            loadWithOverviewMode = false
            textZoom = 100
            allowFileAccess = false
            allowContentAccess = false
            // Login Facebook/LINE/Kakao memakai jendela popup yang melapor balik ke halaman asal.
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = true
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(view, true)
    }

    private fun lowMemory(): Boolean {
        val manager = getSystemService(ActivityManager::class.java)
        val info = ActivityManager.MemoryInfo().also(manager::getMemoryInfo)
        return manager.isLowRamDevice || info.totalMem <= 4_608L * 1024 * 1024
    }

    private val documentStart get() = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)

    private fun load(url: String) {
        pageFailed = false
        pageGone = false
        errorView.visibility = View.GONE
        dramaPending = DramaUrls.isDrama(url)
        web.loadUrl(url, mapOf("Accept-Language" to "id-ID,id;q=0.9,en;q=0.7"))
    }

    /**
     * Tiba di beranda umum TikTok. Setelah login itu wajar: lanjutkan ke drama.
     *
     * Bila terjadi saat membuka drama, TikTok menandai sesi ini tanpa akses Short Drama. Tandanya
     * melekat di cookie, jadi memuat ulang saja selalu gagal; sesi tamu perlu dimulai dari awal.
     */
    private fun onGenericHome() {
        val now = SystemClock.elapsedRealtime()
        if (now - firstHomeVisitAt > 60_000) { firstHomeVisitAt = now; homeVisits = 0 }
        val refused = dramaPending
        dramaPending = false
        when {
            ++homeVisits > 8 -> showError(R.string.unavailable)
            !refused -> load(DramaUrls.HOME)
            !loggedIn() && guestResets < 3 -> { guestResets++; resetSession() }
            else -> showError(R.string.unavailable)
        }
    }

    private fun resetSession() {
        web.stopLoading()
        WebStorage.getInstance().deleteAllData()
        CookieManager.getInstance().removeAllCookies {
            CookieManager.getInstance().flush()
            load(DramaUrls.HOME)
        }
    }

    private fun showError(message: Int) {
        val refused = message == R.string.unavailable
        errorText.setText(message)
        loginButton.visibility = if (refused && !loggedIn()) View.VISIBLE else View.GONE
        resetButton.visibility = if (refused) View.VISIBLE else View.GONE
        errorView.visibility = View.VISIBLE
        progress.visibility = View.GONE
    }

    private fun loggedIn() = CookieManager.getInstance().getCookie(DramaUrls.HOME).orEmpty()
        .split(';').any { it.trim().startsWith("sessionid=") && it.substringAfter('=').isNotBlank() }

    private fun syncPage() {
        web.evaluateJavascript(
            "window.__pineDrama&&(__pineDrama.setInsets($insetTop,$insetBottom),__pineDrama.setLoggedIn(${loggedIn()}))", null
        )
    }

    private fun goBack() {
        if (fullscreenView != null) { hideFullscreen(); return }
        popup?.let { if (it.canGoBack()) it.goBack() else closePopup(); return }
        if (errorView.visibility == View.VISIBLE) { confirmExit(); return }
        web.evaluateJavascript("!!(window.__pineDrama&&__pineDrama.back())") { handled ->
            val url = web.url
            when {
                handled == "true" -> Unit
                DramaUrls.isDrama(url) && !url.orEmpty().contains("/episode/") -> confirmExit()
                web.canGoBack() -> web.goBack()
                else -> load(DramaUrls.HOME)
            }
        }
    }

    private fun confirmExit() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastBack < 2000) { finish(); return }
        lastBack = now
        Toast.makeText(this, R.string.exit_hint, Toast.LENGTH_SHORT).show()
    }

    /** Langsung ke aplikasi TikTok: di browser tautan ini hanya menampilkan petunjuk memindai. */
    private fun openInTikTok(url: String) {
        for (app in TIKTOK_APPS) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE).setPackage(app))
                return
            } catch (_: ActivityNotFoundException) {
                // Coba varian berikutnya.
            }
        }
        Toast.makeText(this, R.string.no_tiktok, Toast.LENGTH_LONG).show()
    }

    private fun openExternal(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.no_browser, Toast.LENGTH_SHORT).show()
        }
    }

    private fun hideFullscreen() {
        fullscreenView?.let(root::removeView)
        fullscreenView = null
        fullscreenCallback?.onCustomViewHidden()
        fullscreenCallback = null
    }

    private fun closePopup() {
        val view = popup ?: return
        popup = null
        root.removeView(view)
        view.destroy()
    }

    private fun dramaLink(intent: Intent?): String? = intent?.dataString?.takeIf(DramaUrls::isDrama)

    private fun asset(name: String) = assets.open(name).bufferedReader().use { it.readText() }

    private inner class Client : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            if (!request.isForMainFrame) return false
            val url = request.url.toString()
            if (DramaUrls.isAppLink(url)) {
                if (request.hasGesture()) openInTikTok(url)
                return true
            }
            when (DramaUrls.decide(url)) {
                DramaUrls.Action.LOAD -> return false
                DramaUrls.Action.HOME -> view.post { onGenericHome() }
                DramaUrls.Action.EXTERNAL -> if (request.hasGesture()) openExternal(url)
                DramaUrls.Action.BLOCK -> Unit
            }
            return true
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            pageFailed = false
            if (!DramaUrls.isDrama(url) && !DramaUrls.isGenericHome(url)) dramaPending = false
            if (!documentStart && DramaUrls.isTikTok(url)) {
                view.evaluateJavascript(codecScript, null)
                view.evaluateJavascript(dramaScript, null)
            }
        }

        override fun onPageCommitVisible(view: WebView, url: String?) = syncPage()

        override fun onPageFinished(view: WebView, url: String?) {
            if (!documentStart && DramaUrls.isTikTok(url)) view.evaluateJavascript(dramaScript, null)
            syncPage()
            // Cadangan untuk balasan error tanpa isi: WebView memakai halaman bawaannya, layarnya hitam saja.
            view.evaluateJavascript("location.protocol") {
                if (it == "\"chrome-error:\"" && errorView.visibility != View.VISIBLE) showError(R.string.server_error)
            }
        }

        // Juga terpanggil saat TikTok pindah halaman lewat history API.
        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
            fitWebView(url)
            view.keepScreenOn = DramaUrls.isDrama(url) && url.orEmpty().contains("/episode/")
            if (DramaUrls.isDrama(url)) { dramaPending = false; guestResets = 0 }
            if (DramaUrls.isGenericHome(url)) view.post { onGenericHome() }
            syncPage()
        }

        // 4xx lain dibiarkan: TikTok bisa memakainya untuk halaman verifikasi yang harus tetap terlihat.
        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
            if (!request.isForMainFrame || !DramaUrls.isTikTok(request.url.toString())) return
            val status = response.statusCode
            pageGone = status == 404 || status == 410
            if (pageGone || status >= 500) showError(R.string.server_error)
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (!request.isForMainFrame) return
            pageFailed = true
            showError(R.string.offline)
        }

        // Tanpa ini aplikasi ikut mati saat proses WebView kehabisan memori.
        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            recreate()
            return true
        }
    }

    /** Popup login tetap di dalam; tautan lain dikembalikan ke jendela utama atau browser. */
    private inner class PopupClient : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            if (!request.isForMainFrame) return false
            val url = request.url.toString()
            val action = DramaUrls.decide(url)
            if (action == DramaUrls.Action.LOAD && !DramaUrls.isDrama(url)) return false
            view.post {
                closePopup()
                when (action) {
                    DramaUrls.Action.LOAD -> load(url)
                    DramaUrls.Action.HOME -> load(DramaUrls.HOME)
                    DramaUrls.Action.EXTERNAL -> openExternal(url)
                    DramaUrls.Action.BLOCK -> Unit
                }
            }
            return true
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            if (url != null && url != "about:blank") view.visibility = View.VISIBLE
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            closePopup()
            return true
        }
    }

    private inner class Chrome : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) {
            progress.progress = newProgress
            progress.visibility = if (newProgress < 100) View.VISIBLE else View.GONE
        }

        override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
            if (!isUserGesture) return false
            closePopup()
            val window = WebView(this@MainActivity).also(::configure)
            window.webViewClient = PopupClient()
            window.webChromeClient = object : WebChromeClient() {
                override fun onCloseWindow(window: WebView) = closePopup()
            }
            // Baru ditampilkan setelah jelas isinya halaman login, bukan tautan keluar.
            window.visibility = View.INVISIBLE
            popup = window
            root.addView(window, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT).apply {
                topMargin = bars.top
                bottomMargin = bars.bottom
            })
            (resultMsg.obj as WebView.WebViewTransport).webView = window
            resultMsg.sendToTarget()
            return true
        }

        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            if (fullscreenView != null) { callback.onCustomViewHidden(); return }
            fullscreenView = view
            fullscreenCallback = callback
            root.addView(view, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }

        override fun onHideCustomView() = hideFullscreen()
    }

    private companion object {
        const val LOW_CAP = 540
        /** Asia Tenggara, global, lalu versi Lite. */
        val TIKTOK_APPS = listOf(
            "com.ss.android.ugc.trill", "com.zhiliaoapp.musically", "com.tiktok.lite.go", "com.zhiliaoapp.musically.go"
        )
        const val DESKTOP_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36"
    }
}
