package id.akhfhid.pinedrama

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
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
    private var fullscreenView: View? = null
    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null

    private var insetTop = 0
    private var insetBottom = 0
    private var lastBack = 0L
    private var homeRedirects = 0
    private var firstRedirectAt = 0L
    private var pageFailed = false

    private val codecScript by lazy { asset("codec.js") }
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
            addView(Button(context).apply {
                setText(R.string.retry)
                setOnClickListener { homeRedirects = 0; load(web.url?.takeIf(DramaUrls::isDrama) ?: DramaUrls.HOME) }
            }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = pad })
        }
        root = FrameLayout(this).apply {
            addView(web, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(errorView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(progress, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.TOP))
        }
        setContentView(root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            val density = resources.displayMetrics.density
            insetTop = (bars.top / density).toInt()
            insetBottom = (bars.bottom / density).toInt()
            (progress.layoutParams as FrameLayout.LayoutParams).topMargin = bars.top
            // Keyboard (komentar, login) mendorong halaman ke atas.
            root.setPadding(bars.left, 0, bars.right, ime)
            syncPage()
            WindowInsetsCompat.CONSUMED
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        web.settings.apply {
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
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)
        if (documentStart) {
            val origins = setOf("https://tiktok.com", "https://*.tiktok.com")
            WebViewCompat.addDocumentStartJavaScript(web, codecScript, origins)
            WebViewCompat.addDocumentStartJavaScript(web, dramaScript, origins)
        }
        web.webViewClient = Client()
        web.webChromeClient = Chrome()
    }

    private val documentStart get() = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)

    private fun load(url: String) {
        pageFailed = false
        web.loadUrl(url, mapOf("Accept-Language" to "id-ID,id;q=0.9,en;q=0.7"))
    }

    /** TikTok kadang mengalihkan ke beranda umum; kembalikan ke drama, tapi jangan berputar terus. */
    private fun redirectHome() {
        val now = SystemClock.elapsedRealtime()
        if (now - firstRedirectAt > 30_000) { firstRedirectAt = now; homeRedirects = 0 }
        if (++homeRedirects > 3) { showError(R.string.unavailable); return }
        load(DramaUrls.HOME)
    }

    private fun showError(message: Int) {
        errorText.setText(message)
        errorView.visibility = View.VISIBLE
        progress.visibility = View.GONE
    }

    private fun syncPage() {
        val loggedIn = CookieManager.getInstance().getCookie(DramaUrls.HOME).orEmpty()
            .split(';').any { it.trim().startsWith("sessionid=") && it.substringAfter('=').isNotBlank() }
        web.evaluateJavascript(
            "window.__pineDrama&&(__pineDrama.setInsets($insetTop,$insetBottom),__pineDrama.setLoggedIn($loggedIn))", null
        )
    }

    private fun goBack() {
        if (fullscreenView != null) { hideFullscreen(); return }
        web.evaluateJavascript("!!(window.__pineDrama&&__pineDrama.back())") { handled ->
            val url = web.url
            when {
                handled == "true" -> Unit
                DramaUrls.isDrama(url) && !url.orEmpty().contains("/episode/") || errorView.visibility == View.VISIBLE -> confirmExit()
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

    private fun dramaLink(intent: Intent?): String? = intent?.dataString?.takeIf(DramaUrls::isDrama)

    private fun asset(name: String) = assets.open(name).bufferedReader().use { it.readText() }

    private inner class Client : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            if (!request.isForMainFrame) return false
            val url = request.url.toString()
            when (DramaUrls.decide(url)) {
                DramaUrls.Action.LOAD -> return false
                DramaUrls.Action.HOME -> redirectHome()
                DramaUrls.Action.EXTERNAL -> if (request.hasGesture()) openExternal(url)
                DramaUrls.Action.BLOCK -> Unit
            }
            return true
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            pageFailed = false
            if (!documentStart && DramaUrls.isTikTok(url)) {
                view.evaluateJavascript(codecScript, null)
                view.evaluateJavascript(dramaScript, null)
            }
        }

        override fun onPageCommitVisible(view: WebView, url: String?) = syncPage()

        override fun onPageFinished(view: WebView, url: String?) {
            if (!documentStart && DramaUrls.isTikTok(url)) view.evaluateJavascript(dramaScript, null)
            if (!pageFailed && !DramaUrls.isGenericHome(url)) errorView.visibility = View.GONE
            syncPage()
        }

        // Juga terpanggil saat TikTok pindah halaman lewat history API.
        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
            view.keepScreenOn = DramaUrls.isDrama(url) && url.orEmpty().contains("/episode/")
            if (DramaUrls.isGenericHome(url)) view.post { redirectHome() }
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

    private inner class Chrome : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) {
            progress.progress = newProgress
            progress.visibility = if (newProgress < 100) View.VISIBLE else View.GONE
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
        const val DESKTOP_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36"
    }
}
