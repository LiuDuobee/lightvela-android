package com.duobee.lightvela

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ImageButton
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.progressindicator.LinearProgressIndicator
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: Prefs
    private lateinit var launcher: ExternalLauncher
    private lateinit var downloads: Downloads
    private lateinit var updater: Updater

    private lateinit var webView: WebView
    private lateinit var swipe: SwipeRefreshLayout
    private lateinit var progress: LinearProgressIndicator
    private lateinit var errorView: View
    private lateinit var errorDetail: TextView
    private lateinit var toolbar: View
    private lateinit var showToolbarFab: FloatingActionButton
    private lateinit var btnBack: ImageButton
    private lateinit var btnForward: ImageButton

    private var appliedHome: HomeSite? = null
    private var appliedDesktopUa: Boolean? = null
    private var mainFrameFailed = false
    private var failedUrl: String? = null
    private var innerScrollAtTop = true
    private var lastBackPressAt = 0L
    private var webViewGone = false

    private val mainHandler = Handler(Looper.getMainLooper())
    private var lastLightVelaUrl: String? = null
    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var pendingDownload: (() -> Unit)? = null

    private val fileChooser = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val cb = filePathCallback ?: return@registerForActivityResult
        filePathCallback = null
        cb.onReceiveValue(parseChooserResult(result.resultCode, result.data))
    }

    private val storagePermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val job = pendingDownload
        pendingDownload = null
        if (granted) job?.invoke() else toast(getString(R.string.storage_denied))
    }

    private var notificationRequestInFlight = false
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationRequestInFlight = false
        if (granted) downloads.flushPendingNotifications() else warnNotificationsOff()
    }

    private var pendingMediaRequest: PermissionRequest? = null
    private val mediaPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val request = pendingMediaRequest ?: return@registerForActivityResult
        pendingMediaRequest = null
        answerMediaRequest(request)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)
        launcher = ExternalLauncher(this)
        downloads = Downloads(this)
        updater = Updater(this)

        bindViews()
        applySystemBarAppearance()
        setupWebView()
        setupToolbar()
        setupBack()

        val restored = savedInstanceState?.let { webView.restoreState(it) } != null
        appliedHome = savedInstanceState?.getString(STATE_APPLIED_HOME)
            ?.let { saved -> HomeSite.entries.firstOrNull { it.name == saved } }
            ?: prefs.homeSite
        if (!restored) webView.loadUrl(prefs.startUrl())
        if (savedInstanceState == null) updater.autoCheck()
    }

    private fun bindViews() {
        webView = findViewById(R.id.webview)
        swipe = findViewById(R.id.swipe)
        progress = findViewById(R.id.progress)
        errorView = findViewById(R.id.error_view)
        errorDetail = findViewById(R.id.error_detail)
        toolbar = findViewById(R.id.toolbar)
        showToolbarFab = findViewById(R.id.show_toolbar)
        btnBack = findViewById(R.id.btn_back)
        btnForward = findViewById(R.id.btn_forward)

        val root = findViewById<View>(R.id.root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.updatePadding(left = bars.left, top = bars.top, right = bars.right, bottom = maxOf(bars.bottom, ime.bottom))
            WindowInsetsCompat.CONSUMED
        }
        findViewById<View>(R.id.btn_retry).setOnClickListener { retry() }
    }

    private fun applySystemBarAppearance() {
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !night
            isAppearanceLightNavigationBars = !night
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        // 仅 debug 包开启 WebView 远程调试（chrome://inspect），release 关闭
        if (BuildConfig.DEBUG) WebView.setWebContentsDebuggingEnabled(true)
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(true)
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = true
            displayZoomControls = false
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            // Bot 语音回复需要自动播放
            mediaPlaybackRequiresUserGesture = false
        }
        // 深色模式以页面自身（prefers-color-scheme）为准，不做算法强制反色
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(webView.settings, false)
        }
        applyUserAgent(reload = false)

        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(webView, true)
        }

        setupBridge(webView)

        webView.webViewClient = ShellWebViewClient()
        webView.webChromeClient = ShellChromeClient()
        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            onDownload(webView, url, userAgent, contentDisposition, mimeType)
        }

        swipe.setColorSchemeColors(ContextCompat.getColor(this, R.color.brand))
        swipe.setOnChildScrollUpCallback { _, _ -> webView.scrollY > 0 || !innerScrollAtTop }
        swipe.setOnRefreshListener { if (mainFrameFailed) retry() else webView.reload() }
    }

    private fun setupBridge(target: WebView) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
        WebViewCompat.addWebMessageListener(target, WebBridge.NAME, WebBridge.ALLOWED_ORIGINS) { _, message, _, isMainFrame, _ ->
            val json = runCatching { JSONObject(message.data ?: return@addWebMessageListener) }.getOrNull()
                ?: return@addWebMessageListener
            when (json.optString("type")) {
                "scroll" -> if (isMainFrame && target === webView) innerScrollAtTop = json.optBoolean("atTop", true)
                "blob" -> saveDataUrl(json.optString("data"), json.optString("name"), json.optString("mime"))
                "blobError" -> toast(getString(R.string.download_failed))
            }
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(target, WebBridge.DOCUMENT_START_SCRIPT, WebBridge.ALLOWED_ORIGINS)
        }
    }

    private fun applyUserAgent(reload: Boolean) {
        val desktop = prefs.desktopUa
        if (appliedDesktopUa == desktop) return
        appliedDesktopUa = desktop
        webView.settings.userAgentString = if (desktop) {
            UserAgents.desktopFrom(WebSettings.getDefaultUserAgent(this))
        } else {
            null // 恢复 WebView 默认移动端 UA
        }
        if (reload) webView.reload()
    }

    private fun setupToolbar() {
        btnBack.setOnClickListener { if (webView.canGoBack()) webView.goBack() }
        btnForward.setOnClickListener { if (webView.canGoForward()) webView.goForward() }
        findViewById<View>(R.id.btn_refresh).setOnClickListener { if (mainFrameFailed) retry() else webView.reload() }
        findViewById<View>(R.id.btn_home).setOnClickListener { goHome() }
        findViewById<View>(R.id.btn_nav).setOnClickListener { showQuickNav(it) }
        findViewById<View>(R.id.btn_more).setOnClickListener { showMoreMenu(it) }
        showToolbarFab.setOnClickListener { setToolbarHidden(false) }
        setToolbarHidden(prefs.toolbarHidden)
        updateNavButtons()
    }

    private fun showQuickNav(anchor: View) {
        val menu = PopupMenu(this, anchor)
        QuickNav.Entry.entries.forEachIndexed { i, entry -> menu.menu.add(0, i, i, entry.label) }
        menu.setOnMenuItemClickListener { item ->
            val entry = QuickNav.Entry.entries[item.itemId]
            webView.loadUrl(QuickNav.build(entry, currentUrl(), prefs.homeSite.url))
            true
        }
        menu.show()
    }

    /** 只给 LightVela 自家页面授予麦克风/摄像头；缺安卓权限时先申请，拒绝则 deny 并提示。 */
    private fun onMediaPermissionRequest(request: PermissionRequest) {
        val wanted = MediaPermissions.androidPermissionsFor(request.resources)
        if (!QuickNav.isLightVelaUrl(request.origin.toString()) || wanted.isEmpty()) {
            request.deny()
            return
        }
        val missing = wanted.values.filterNot(::hasPermission).distinct()
        if (missing.isEmpty()) {
            answerMediaRequest(request)
        } else {
            pendingMediaRequest?.deny()
            pendingMediaRequest = request
            mediaPermissions.launch(missing.toTypedArray())
        }
    }

    private fun answerMediaRequest(request: PermissionRequest) {
        val grant = MediaPermissions.grantable(request.resources, ::hasPermission)
        if (grant.size < MediaPermissions.androidPermissionsFor(request.resources).size) {
            toast(getString(R.string.media_permission_denied))
        }
        if (grant.isEmpty()) request.deny() else request.grant(grant)
    }

    private fun hasPermission(permission: String) =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun showMoreMenu(anchor: View) {
        val menu = PopupMenu(this, anchor)
        menu.menuInflater.inflate(R.menu.more, menu.menu)
        menu.menu.findItem(R.id.action_desktop).isChecked = prefs.desktopUa
        menu.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_open_browser -> currentUrl()?.let { launcher.openInBrowser(it) }
                R.id.action_clear_cache -> {
                    webView.clearCache(true)
                    toast(getString(R.string.cache_cleared))
                }
                R.id.action_desktop -> {
                    prefs.desktopUa = !prefs.desktopUa
                    applyUserAgent(reload = true)
                    toast(getString(if (prefs.desktopUa) R.string.desktop_on else R.string.desktop_off))
                }
                R.id.action_hide_toolbar -> setToolbarHidden(true)
                R.id.action_settings -> startActivity(Intent(this, SettingsActivity::class.java))
            }
            true
        }
        menu.show()
    }

    private fun setToolbarHidden(hidden: Boolean) {
        prefs.toolbarHidden = hidden
        toolbar.isVisible = !hidden
        showToolbarFab.isVisible = hidden
    }

    private fun setupBack() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (hostedPopup != null) {
                    closeHostedPopup()
                    return
                }
                val now = SystemClock.elapsedRealtime()
                when (BackPolicy.decide(webView.canGoBack(), lastBackPressAt, now)) {
                    BackPolicy.Action.GO_BACK -> {
                        lastBackPressAt = 0L
                        webView.goBack()
                    }
                    BackPolicy.Action.CONFIRM_EXIT -> {
                        lastBackPressAt = now
                        toast(getString(R.string.press_again_to_exit))
                    }
                    BackPolicy.Action.EXIT -> finish()
                }
            }
        })
    }

    private fun goHome() {
        webView.loadUrl(prefs.homeUrl(currentUrl()))
    }

    private fun retry() {
        val url = failedUrl ?: webView.url ?: prefs.startUrl()
        mainFrameFailed = false
        errorView.isVisible = false
        webView.loadUrl(url)
    }

    private fun currentUrl(): String? = (failedUrl.takeIf { mainFrameFailed } ?: webView.url)
        ?.takeIf { UrlPolicy.schemeOf(it) == "http" || UrlPolicy.schemeOf(it) == "https" }

    private fun updateNavButtons() {
        btnBack.isEnabled = webView.canGoBack()
        btnBack.alpha = if (btnBack.isEnabled) 1f else 0.38f
        btnForward.isEnabled = webView.canGoForward()
        btnForward.alpha = if (btnForward.isEnabled) 1f else 0.38f
    }

    /** 统一入口：根据 [UrlPolicy] 决定 WebView 内加载还是交给外部。返回 true 表示已拦截。 */
    private fun handleNavigation(url: String, isMainFrame: Boolean): Boolean =
        when (val d = UrlPolicy.decide(url, isMainFrame)) {
            UrlPolicy.Decision.LoadInWebView -> false
            UrlPolicy.Decision.OpenInBrowser -> {
                launcher.openInBrowser(url)
                true
            }
            UrlPolicy.Decision.LaunchIntentUri -> {
                launcher.launchIntentUri(url)?.let { fallback ->
                    if (!handleNavigation(fallback, true)) webView.loadUrl(fallback)
                }
                true
            }
            is UrlPolicy.Decision.LaunchExternalApp -> {
                launcher.launchScheme(url, d.scheme)
                true
            }
            UrlPolicy.Decision.Block -> true
        }

    /** 正在承载 POST 响应的弹窗 WebView（盖在主页面上），返回键或 window.close() 关闭。 */
    private var hostedPopup: WebView? = null
    private val mainFrameMethods = MainFrameMethods()

    private fun showHostedPopup(popup: WebView) {
        if (hostedPopup === popup) return
        closeHostedPopup()
        hostedPopup = popup
        (swipe.parent as ViewGroup).addView(
            popup, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
    }

    private fun closeHostedPopup() {
        val popup = hostedPopup ?: return
        hostedPopup = null
        (popup.parent as? ViewGroup)?.removeView(popup)
        mainHandler.post { popup.destroy() }
    }

    private fun loadFromPopup(url: String) {
        if (!handleNavigation(url, true)) webView.loadUrl(url)
    }

    private inner class ShellWebViewClient : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            // 服务器跳转（如 POST 后 303 回同一地址）不会再经过 shouldInterceptRequest，在这里记下跳转后的方法
            if (request.isForMainFrame && request.isRedirect) mainFrameMethods.record(request.url.toString(), request.method)
            return handleNavigation(request.url.toString(), request.isForMainFrame)
        }

        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            if (request.isForMainFrame) mainFrameMethods.record(request.url.toString(), request.method)
            return null
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            // 主页面开始新的跳转（工具栏首页/快捷导航等）时，收起仍盖在上面的 POST 弹窗
            closeHostedPopup()
            mainFrameFailed = false
            failedUrl = null
            innerScrollAtTop = true
            errorView.isVisible = false
            progress.isVisible = true
        }

        override fun onPageFinished(view: WebView, url: String?) {
            swipe.isRefreshing = false
            progress.isVisible = false
            errorView.isVisible = mainFrameFailed
            CookieManager.getInstance().flush()
            if (url != null && UrlPolicy.isInAppUrl(url) &&
                !WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
            ) {
                view.evaluateJavascript(WebBridge.DOCUMENT_START_SCRIPT, null)
            }
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
            updateNavButtons()
            url?.takeIf(QuickNav::isLightVelaUrl)?.let { lastLightVelaUrl = it }
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (!request.isForMainFrame) return
            mainFrameFailed = true
            failedUrl = request.url.toString()
            errorDetail.text = getString(R.string.error_detail, error.description ?: "", error.errorCode, failedUrl)
            errorView.isVisible = true
            swipe.isRefreshing = false
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            // 渲染进程崩溃/被回收：丢弃旧 WebView 并重建界面，避免整个 App 崩溃
            webViewGone = true
            swipe.removeView(view)
            view.destroy()
            toast(getString(R.string.renderer_gone))
            recreate()
            return true
        }
    }

    private inner class ShellChromeClient : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) {
            progress.setProgressCompat(newProgress, true)
            progress.isVisible = newProgress < 100
        }

        override fun onPermissionRequest(request: PermissionRequest) = onMediaPermissionRequest(request)

        override fun onPermissionRequestCanceled(request: PermissionRequest) {
            if (pendingMediaRequest == request) pendingMediaRequest = null
        }

        override fun onShowFileChooser(
            view: WebView,
            callback: ValueCallback<Array<Uri>>,
            params: FileChooserParams,
        ): Boolean {
            filePathCallback?.onReceiveValue(null)
            filePathCallback = callback
            val mimes = params.acceptTypes.orEmpty()
                .flatMap { it.split(',') }
                .map { it.trim().lowercase() }
                .filter { it.isNotEmpty() }
                .mapNotNull { if (it.startsWith('.')) MimeTypeMap.getSingleton().getMimeTypeFromExtension(it.drop(1)) else it }
                .distinct()
            val pick = Intent(Intent.ACTION_GET_CONTENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = mimes.singleOrNull() ?: "*/*"
                if (mimes.size > 1) putExtra(Intent.EXTRA_MIME_TYPES, mimes.toTypedArray())
                if (params.mode == FileChooserParams.MODE_OPEN_MULTIPLE) putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
            return try {
                fileChooser.launch(Intent.createChooser(pick, getString(R.string.choose_file)))
                true
            } catch (e: ActivityNotFoundException) {
                filePathCallback = null
                toast(getString(R.string.no_file_picker))
                false
            }
        }

        /** 新窗口（window.open / target=_blank / OAuth 弹窗）：取到目标 URL 后在当前 WebView 加载。 */
        override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
            closeHostedPopup()
            val popup = WebView(this@MainActivity)
            popup.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                loadWithOverviewMode = true
                useWideViewPort = true
                allowFileAccess = false
                allowContentAccess = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                userAgentString = webView.settings.userAgentString
            }
            CookieManager.getInstance().setAcceptThirdPartyCookies(popup, true)
            var handled = false
            // 普通（GET）跳转：交回主 WebView 按统一规则处理，弹窗随即释放
            fun take(v: WebView, url: String?): Boolean {
                if (handled || url.isNullOrEmpty() || url == "about:blank") return false
                handled = true
                v.stopLoading()
                loadFromPopup(url)
                if (hostedPopup === v) closeHostedPopup()
                // 弹窗 WebView 可能从未挂到窗口上，View.post 不会执行，用主线程 Handler 释放
                else mainHandler.post { v.destroy() }
                return true
            }
            popup.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView, request: WebResourceRequest): Boolean =
                    take(v, request.url.toString()) || handled

                override fun shouldInterceptRequest(v: WebView, request: WebResourceRequest): WebResourceResponse? {
                    if (request.isForMainFrame) mainFrameMethods.record(request.url.toString(), request.method)
                    return null
                }

                // POST 表单（target=_blank / window.open 后提交）不会经过 shouldOverrideUrlLoading，
                // 这里只能拿到 URL，拿不到请求体；若转给主 WebView 只能用 GET 重发，表单字段会丢。
                // 所以这种情况不转发，直接把弹窗 WebView 盖在主页面上承载这次 POST 的响应；
                // 之后页面里的普通跳转（含 POST 后的 302）仍走 shouldOverrideUrlLoading 回到主 WebView。
                override fun onPageStarted(v: WebView, url: String?, favicon: Bitmap?) {
                    if (handled || url.isNullOrEmpty() || url == "about:blank") return
                    showHostedPopup(v)
                }

                // 弹窗的渲染进程崩溃/被回收：只丢弃弹窗，不处理的话系统会杀掉整个 App
                override fun onRenderProcessGone(v: WebView, detail: RenderProcessGoneDetail): Boolean {
                    handled = true
                    if (hostedPopup === v) hostedPopup = null
                    (v.parent as? ViewGroup)?.removeView(v)
                    v.destroy()
                    return true
                }
            }
            popup.webChromeClient = object : WebChromeClient() {
                override fun onCloseWindow(window: WebView) {
                    if (hostedPopup === window) closeHostedPopup()
                }
            }
            setupBridge(popup)
            popup.setDownloadListener { url, ua, cd, mime, _ -> onDownload(popup, url, ua, cd, mime) }
            val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
            transport.webView = popup
            resultMsg.sendToTarget()
            return true
        }
    }

    private fun parseChooserResult(resultCode: Int, data: Intent?): Array<Uri>? {
        if (resultCode != Activity.RESULT_OK || data == null) return null
        val clip = data.clipData
        val uris = if (clip != null && clip.itemCount > 0) {
            List(clip.itemCount) { clip.getItemAt(it).uri }
        } else {
            listOfNotNull(data.data)
        }
        return uris.filter(::isSafeUploadUri).toTypedArray().takeIf { it.isNotEmpty() }
    }

    /** 只接受其他应用提供的 content:// 文件，防止选择器返回 file:// 或本 App 私有文件被上传给网页。 */
    private fun isSafeUploadUri(uri: Uri): Boolean {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) return false
        val authority = uri.authority ?: return false
        // 工作资料等其他用户的 URI 形如 "10@authority"，不可能指向本用户下本 App 的私有文件
        if (authority.contains('@')) return true
        val provider = packageManager.resolveContentProvider(authority, 0) ?: return false
        return provider.packageName != packageName
    }

    /** [source] 是发起下载的 WebView：blob 只能在创建它的页面里读取。 */
    private fun onDownload(source: WebView, url: String, userAgent: String?, contentDisposition: String?, mimeType: String?) {
        val scheme = UrlPolicy.schemeOf(url)
        // http(s) 的完成通知由系统 DownloadManager 发，不需要本 App 的通知权限
        if (scheme == "blob" || scheme == "data") maybeAskNotificationPermission()
        when (scheme) {
            "blob" -> {
                val name = downloads.guessName(url, contentDisposition, mimeType)
                withStoragePermission {
                    source.evaluateJavascript(WebBridge.blobDownloadScript(url, name)) { r ->
                        if (r?.contains("nobridge") == true) toast(getString(R.string.blob_unsupported))
                    }
                }
            }
            "data" -> withStoragePermission {
                saveDataUrl(url, downloads.guessName(url, contentDisposition, mimeType), mimeType)
            }
            "http", "https" -> {
                val start = {
                    withStoragePermission {
                        runCatching { downloads.enqueue(url, userAgent, contentDisposition, mimeType) }
                            .onSuccess { toast(getString(R.string.download_started, it)) }
                            .onFailure { toast(getString(R.string.download_failed)) }
                    }
                }
                // 表单 POST 直接返回的附件：DownloadManager 只能用 GET 重新请求、带不上表单字段，先说明再让用户决定
                if (mainFrameMethods.isPost(url)) {
                    AlertDialog.Builder(this)
                        .setTitle(R.string.post_download_title)
                        .setMessage(getString(R.string.post_download_message, url))
                        .setPositiveButton(R.string.post_download_try_get) { _, _ -> start() }
                        .setNegativeButton(android.R.string.cancel, null)
                        .show()
                } else {
                    start()
                }
            }
            else -> toast(getString(R.string.download_failed))
        }
    }

    private fun saveDataUrl(dataUrl: String, name: String, mime: String?) {
        val parsed = FileNames.parseDataUrl(dataUrl)
        if (parsed == null) {
            toast(getString(R.string.download_failed))
            return
        }
        val type = mime?.takeIf { it.isNotBlank() } ?: parsed.mimeType
        runCatching { downloads.saveBytes(name, type, parsed.bytes) }
            .onSuccess {
                toast(getString(R.string.download_saved, it))
                // 权限框还开着就等它的结果（授予后补发通知）；否则说明已被拒绝，直接提示
                if (!notificationRequestInFlight) warnNotificationsOff()
            }
            .onFailure { toast(getString(R.string.download_failed)) }
    }

    /** 有完成通知因为没有通知权限发不出去：提示用户文件已保存但不会有通知。 */
    private fun warnNotificationsOff() {
        if (!downloads.hasPendingNotifications) return
        downloads.dropPendingNotifications()
        toast(getString(R.string.notification_denied))
    }

    /** API 26-28 写公共“下载”目录需要存储权限；API 29+ 不需要。 */
    private fun withStoragePermission(job: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        ) {
            job()
        } else {
            pendingDownload = job
            storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    private fun maybeAskNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationRequestInFlight = true
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
        applyUserAgent(reload = true)
        val home = prefs.homeSite
        if (appliedHome != home) {
            appliedHome = home
            webView.clearHistory()
            webView.loadUrl(prefs.homeUrl(null))
        }
    }

    override fun onPause() {
        CookieManager.getInstance().flush()
        // 「上次退出时的页面」只在离开 App 时落盘：当前页是 LightVela 就记当前页，
        // 否则（如停在 QQ 授权页）记本次会话里最后看到的 LightVela 页
        (webView.url?.takeIf(QuickNav::isLightVelaUrl) ?: lastLightVelaUrl)?.let { prefs.lastUrl = it }
        if (!webViewGone) webView.onPause()
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        appliedHome?.let { outState.putString(STATE_APPLIED_HOME, it.name) }
        if (!webViewGone) webView.saveState(outState)
    }

    override fun onDestroy() {
        updater.destroy()
        pendingMediaRequest?.deny()
        pendingMediaRequest = null
        filePathCallback?.onReceiveValue(null)
        filePathCallback = null
        closeHostedPopup()
        if (!webViewGone) {
            swipe.removeView(webView)
            webView.destroy()
        }
        super.onDestroy()
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    private companion object {
        const val STATE_APPLIED_HOME = "applied_home"
    }
}
