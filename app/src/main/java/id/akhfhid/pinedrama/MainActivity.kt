package id.akhfhid.pinedrama

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.PictureInPictureParams
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Message
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import android.util.Rational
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
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.webkit.ScriptHandler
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
    private lateinit var waitView: TextView
    private lateinit var texts: AppText
    private var curtain: CurtainView? = null
    private var lightPage = false
    private var pageScript: ScriptHandler? = null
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
    /** Pengguna sedang menyetujui login di aplikasi TikTok; berisi batas waktu menunggunya. */
    private var waitUntil = 0L
    private val loginCheck = Runnable { checkLogin() }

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
    /** Tampilan PineDrama: penyesuaian halaman TikTok, lalu Beranda dan kontrol pemutar milik sendiri. */
    private val interfaceScript by lazy {
        val logo = "data:image/webp;base64," + Base64.encodeToString(assets.open("logo.webp").use { it.readBytes() }, Base64.NO_WRAP)
        val ui = asset("ui.js")
            .replace("\"%CSS%\"", JSONObject.quote(asset("ui.css")))
            .replace("\"%LOGO%\"", JSONObject.quote(logo))
        """if (window.top === window && !document.getElementById("pd-style")) {
            var s = document.createElement("style"); s.id = "pd-style"; s.textContent = ${JSONObject.quote(asset("drama.css"))};
            (document.head || document.documentElement).appendChild(s);
          }
          ${asset("drama.js")}
          $ui"""
    }
    private fun dramaScript(): String {
        val version = packageManager.getPackageInfo(packageName, 0).versionName
        return """(function boot(){
          if (!document.documentElement) { setTimeout(boot, 0); return; }
          window.__pdVersion = ${JSONObject.quote(version)}; window.__pdNight = ${night()}; window.__pdI18n = ${texts.script()};
          $interfaceScript
        })();"""
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        texts = appText()
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        buildViews()
        if (savedInstanceState == null) openCurtain()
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
        // Selama menunggu persetujuan, halaman login harus tetap bertanya ke TikTok.
        if (waitUntil == 0L) web.onPause()
        CookieManager.getInstance().flush()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        web.onResume()
        if (waitUntil != 0L) checkLogin()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        addPageScript()
        syncPage()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        waitView.visibility = if (isInPictureInPictureMode) View.VISIBLE else View.GONE
        if (!isInPictureInPictureMode) keepWebSize(false)
    }

    override fun onDestroy() {
        web.removeCallbacks(loginCheck)
        closePopup()
        root.removeView(web)
        web.destroy()
        super.onDestroy()
    }

    private fun buildViews() {
        web = WebView(this).apply { setBackgroundColor(getColor(R.color.background)) }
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
            setBackgroundColor(getColor(R.color.background))
            isClickable = true
            visibility = View.GONE
            addView(errorText)
            loginButton = addButton("signIn", pad) { load(DramaUrls.LOGIN) }
            addButton("retry", pad / 2) {
                load(web.url?.takeIf { DramaUrls.isDrama(it) && !pageGone } ?: DramaUrls.HOME)
            }
            resetButton = addButton("newSession", pad / 2) { resetSession() }
        }
        waitView = TextView(this).apply {
            text = texts["waiting"]
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(pad / 2, pad / 2, pad / 2, pad / 2)
            setTextColor(Color.WHITE)
            setBackgroundColor(getColor(R.color.background))
            visibility = View.GONE
        }
        root = FrameLayout(this).apply {
            addView(web, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(errorView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(progress, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.TOP))
            addView(waitView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }
        setContentView(root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            if (isInPictureInPictureMode) return@setOnApplyWindowInsetsListener WindowInsetsCompat.CONSUMED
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

    private fun LinearLayout.addButton(label: String, top: Int, onClick: () -> Unit): Button {
        val density = resources.displayMetrics.density
        val button = Button(context).apply {
            text = texts[label]
            isAllCaps = false
            textSize = 15f
            stateListAnimator = null
            setTextColor(getColor(if (label == "retry") R.color.on_accent else R.color.accent))
            background = GradientDrawable().apply {
                cornerRadius = 26 * density
                setColor(getColor(if (label == "retry") R.color.accent else R.color.surface))
            }
            setPadding((24 * density).toInt(), 0, (24 * density).toInt(), 0)
            setOnClickListener { homeVisits = 0; guestResets = 0; onClick() }
        }
        addView(button, LinearLayout.LayoutParams(WRAP_CONTENT, (52 * density).toInt()).apply { topMargin = top })
        return button
    }

    /* ---------- Bahasa, tema, dan pesan dari halaman ---------- */

    private val settings get() = getSharedPreferences("app", MODE_PRIVATE)

    private fun appText(): AppText {
        val locales = resources.configuration.locales
        return AppText(asset("i18n.json"), settings.getString("lang", "").orEmpty(), (0 until locales.size()).map { locales[it].toLanguageTag() })
    }

    private fun night() = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    private fun addPageScript() {
        if (!documentStart) return
        pageScript?.remove()
        pageScript = WebViewCompat.addDocumentStartJavaScript(web, dramaScript(), TIKTOK_ORIGINS)
    }

    private fun onPageMessage(message: String) {
        when {
            message == "ready" -> whenDrawn { closeCurtain() }
            message == "bars-dark" || message == "bars-light" -> {
                lightPage = message == "bars-light"
                paintBars()
            }
            message == "logout" -> resetSession()
            message.startsWith("lang:") -> {
                settings.edit().putString("lang", message.substringAfter(':')).commit()
                recreate()
            }
        }
    }

    /** Ikon jam dan baterai gelap di halaman terang; di atas tirai selalu putih. */
    private fun paintBars() = WindowInsetsControllerCompat(window, root).run {
        isAppearanceLightStatusBars = lightPage && curtain == null
        isAppearanceLightNavigationBars = lightPage && curtain == null
    }

    private fun openCurtain() {
        val view = CurtainView(this, texts["loading"])
        curtain = view
        root.addView(view, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        // Jaring pengaman kalau halaman tidak pernah melapor siap.
        view.postDelayed({ closeCurtain() }, 15_000)
    }

    /** Halaman bisa sudah siap tetapi belum tergambar; tirai yang dibuka saat itu memperlihatkan layar kosong. */
    private fun whenDrawn(then: () -> Unit) = web.postVisualStateCallback(0, object : WebView.VisualStateCallback() {
        override fun onComplete(requestId: Long) = then()
    })

    private fun closeCurtain() {
        val view = curtain ?: return
        curtain = null
        paintBars()
        window.setBackgroundDrawableResource(R.color.background)
        view.leave { root.removeView(view) }
    }

    private fun setupWebView() {
        configure(web)
        if (documentStart) {
            WebViewCompat.addDocumentStartJavaScript(web, codecScript, TIKTOK_ORIGINS)
            addPageScript()
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            WebViewCompat.addWebMessageListener(web, "pdHost", setOf("https://www.tiktok.com")) { _, message, _, mainFrame, _ ->
                if (mainFrame) message.data?.let(::onPageMessage)
            }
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
        web.loadUrl(url, mapOf("Accept-Language" to "${texts.lang},en;q=0.7"))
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
            ++homeVisits > 8 -> showError("unavailable")
            !refused -> load(DramaUrls.HOME)
            !loggedIn() && guestResets < 3 -> { guestResets++; resetSession() }
            else -> showError("unavailable")
        }
    }

    /** Keluar dari sesi TikTok. Simpanan, riwayat, dan pilihan milik PineDrama tetap ada kalau halamannya bisa ditanya. */
    private fun resetSession() {
        web.evaluateJavascript("!!(window.__pineDrama&&__pineDrama.clearStorage())") { kept ->
            web.stopLoading()
            if (kept != "true") WebStorage.getInstance().deleteAllData()
            CookieManager.getInstance().removeAllCookies {
                CookieManager.getInstance().flush()
                load(DramaUrls.HOME)
            }
        }
    }

    private fun showError(message: String) {
        closeCurtain()
        val refused = message == "unavailable"
        errorText.text = texts[message]
        loginButton.visibility = if (refused && !loggedIn()) View.VISIBLE else View.GONE
        resetButton.visibility = if (refused) View.VISIBLE else View.GONE
        errorView.visibility = View.VISIBLE
        progress.visibility = View.GONE
    }

    private fun loggedIn() = CookieManager.getInstance().getCookie(DramaUrls.HOME).orEmpty()
        .split(';').any { it.trim().startsWith("sessionid=") && it.substringAfter('=').isNotBlank() }

    private fun syncPage() {
        web.evaluateJavascript(
            "window.__pineDrama&&(__pineDrama.setInsets($insetTop,$insetBottom),__pineDrama.setLoggedIn(${loggedIn()})," +
                "__pineDrama.ui&&__pineDrama.ui.setNight(${night()}))", null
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
        Toast.makeText(this, texts["exitHint"], Toast.LENGTH_SHORT).show()
    }

    /* ---------- Login lewat aplikasi TikTok ---------- */

    /** Langsung ke aplikasi TikTok: di browser tautan ini hanya menampilkan petunjuk memindai. */
    private fun openInTikTok(url: String) {
        val app = TIKTOK_APPS.firstOrNull { tikTokIntent(url, it).resolveActivity(packageManager) != null }
        if (app == null) {
            Toast.makeText(this, texts["noTikTok"], Toast.LENGTH_LONG).show()
            return
        }
        waitUntil = SystemClock.elapsedRealtime() + LOGIN_WAIT_MS
        shrink()
        try {
            startActivity(tikTokIntent(url, app))
        } catch (_: ActivityNotFoundException) {
            waitUntil = 0
            comeBack()
            Toast.makeText(this, texts["noTikTok"], Toast.LENGTH_LONG).show()
            return
        }
        web.postDelayed(loginCheck, 1000)
    }

    private fun tikTokIntent(url: String, app: String) = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        .addCategory(Intent.CATEGORY_BROWSABLE).setPackage(app).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /**
     * Mengecilkan PineDrama jadi jendela kecil selama TikTok terbuka. Android melarang aplikasi di latar
     * belakang tampil sendiri; aplikasi yang masih terlihat boleh, dan halaman loginnya juga tetap berjalan.
     */
    private fun shrink() {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        keepWebSize(true)
        val entered = try {
            enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(4, 3)).build())
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Jendela kecil ditolak", e)
            false
        }
        if (!entered) keepWebSize(false)
    }

    /** Halaman login tidak ikut menyusut di jendela kecil, supaya TikTok tidak menyusun ulang isinya. */
    private fun keepWebSize(fixed: Boolean) {
        val params = web.layoutParams as FrameLayout.LayoutParams
        params.width = if (fixed) web.width else MATCH_PARENT
        params.height = if (fixed) web.height else MATCH_PARENT
        web.layoutParams = params
    }

    private fun checkLogin() {
        web.removeCallbacks(loginCheck)
        if (waitUntil == 0L) return
        if (loggedIn()) {
            waitUntil = 0
            CookieManager.getInstance().flush()
            comeBack()
            // Biasanya TikTok pindah sendiri ke katalog; kalau tidak, bantu.
            web.postDelayed({ if (DramaUrls.isDrama(web.url)) syncPage() else load(DramaUrls.afterLogin(web.url)) }, 2500)
        } else if (SystemClock.elapsedRealtime() > waitUntil) {
            waitUntil = 0
        } else {
            web.postDelayed(loginCheck, 1000)
        }
    }

    private fun comeBack() {
        if (!isInPictureInPictureMode && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        startActivity(Intent(this, MainActivity::class.java).addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP
        ))
    }

    private fun openExternal(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, texts["noBrowser"], Toast.LENGTH_SHORT).show()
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
            // Halaman login digeser dari bilah sistem, jadi di balik jam ada latar gelap milik aplikasi.
            if (!DramaUrls.isDrama(url)) { lightPage = false; paintBars() }
            if (!DramaUrls.isDrama(url) && !DramaUrls.isGenericHome(url)) dramaPending = false
            if (!documentStart && DramaUrls.isTikTok(url)) {
                view.evaluateJavascript(codecScript, null)
                view.evaluateJavascript(dramaScript(), null)
            }
        }

        override fun onPageCommitVisible(view: WebView, url: String?) {
            syncPage()
            // Beranda melapor sendiri kalau isinya siap; halaman lain (tautan episode, login) langsung ditampilkan.
            if (!DramaUrls.isDrama(url) || url.orEmpty().contains("/episode/")) whenDrawn { closeCurtain() }
        }

        override fun onPageFinished(view: WebView, url: String?) {
            if (!documentStart && DramaUrls.isTikTok(url)) view.evaluateJavascript(dramaScript(), null)
            syncPage()
            // Cadangan untuk balasan error tanpa isi: WebView memakai halaman bawaannya, layarnya hitam saja.
            view.evaluateJavascript("location.protocol") {
                if (it == "\"chrome-error:\"" && errorView.visibility != View.VISIBLE) showError("serverError")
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
            if (pageGone || status >= 500) showError("serverError")
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (!request.isForMainFrame) return
            pageFailed = true
            showError("offline")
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
            // Beranda dan pemutar punya tanda memuat sendiri.
            progress.visibility = if (newProgress < 100 && !DramaUrls.isDrama(view.url)) View.VISIBLE else View.GONE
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
        const val TAG = "PineDrama"
        const val LOW_CAP = 540
        const val LOGIN_WAIT_MS = 10 * 60_000L
        val TIKTOK_ORIGINS = setOf("https://tiktok.com", "https://*.tiktok.com")
        /** Asia Tenggara, global, lalu versi Lite. */
        val TIKTOK_APPS = listOf(
            "com.ss.android.ugc.trill", "com.zhiliaoapp.musically", "com.tiktok.lite.go", "com.zhiliaoapp.musically.go"
        )
        const val DESKTOP_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36"
    }
}
