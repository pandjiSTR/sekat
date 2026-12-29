package id.sekat.app.browser

import id.sekat.app.tr
import android.annotation.SuppressLint
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The tab owns the WebView. Compose hosts can change without navigating or copying history. */
class WebPage(
    val tab: Tab,
    val opener: Tab?,
    val session: WebView,
    private val context: MutableContextWrapper,
    private val requests: SiteRequests,
    private val foreground: (WebPage) -> Boolean,
    private val openLink: (WebPage, String) -> Unit,
    private val closeWindow: (WebPage, Boolean) -> Unit,
    private val invalidateFrame: (Tab) -> Unit,
    private val invalidateProfileFrames: (String) -> Unit,
    private val notify: (String) -> Unit,
) {
    var site by mutableStateOf<String?>(null)
        private set
    var back by mutableStateOf(false)
        private set
    var forward by mutableStateOf(false)
        private set
    var loading by mutableStateOf(true)
        private set
    var failed by mutableStateOf(false)
        private set
    var securityError by mutableStateOf(false)
        private set
    var painted by mutableStateOf(false)
        private set
    var captureAllowed by mutableStateOf(true)
        private set
    var document = 0L
        private set
    var paintEpoch = 0L
        private set
    private val popup = PopupRequest()
    private var closed = false

    fun attach(host: ViewGroup, interactive: Boolean) {
        if (closed) return
        (session.parent as? ViewGroup)?.removeView(session)
        context.baseContext = host.context
        session.isFocusable = interactive
        session.isFocusableInTouchMode = interactive
        session.importantForAccessibility = if (interactive) View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
            else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        host.addView(session, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }

    fun detach(host: ViewGroup) {
        if (closed || session.parent !== host) return
        host.removeView(session)
        context.baseContext = host.context.applicationContext
    }

    fun close() {
        if (closed) return
        closed = true
        popup.cancel()
        requests.cancel(this)
        (session.parent as? ViewGroup)?.removeView(session)
        context.baseContext = context.applicationContext
        session.destroy()
    }

    fun activate() {
        if (!closed) session.onResume()
    }

    fun deactivate() {
        if (closed) return
        popup.cancel()
        paintEpoch++
        session.clearFocus()
        session.onPause()
    }

    private fun active() = !closed && foreground(this) && !failed &&
        site != null && origin(session.url) == site

    private fun invalidateDocument() {
        document++
        popup.cancel()
        painted = false
        site = null
        requests.cancel(this)
        invalidateFrame(tab)
    }

    // A sibling tab can sign the entire profile out while this document is in standby.
    fun suppressCapture() {
        captureAllowed = false
        paintEpoch++
    }

    private fun fail(security: Boolean) {
        if (closed) return
        invalidateDocument()
        loading = false
        failed = true
        securityError = securityError || security
    }

    private fun history() {
        if (closed) return
        back = session.canGoBack()
        forward = session.canGoForward()
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun open(address: String) {
        require(origin(address) != null)
        session.isSaveEnabled = false
        session.isSaveFromParentEnabled = false
        session.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        session.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(true)
            setGeolocationEnabled(true)
        }
        session.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (closed) return true
                val url = request.url.toString()
                if (origin(url) != null) return false
                if (!request.isForMainFrame && (url == "about:blank" || url == "about:srcdoc")) return false
                if (request.isForMainFrame && foreground(this@WebPage)) notify(tr("Hanya tautan HTTPS yang dapat dibuka.", "Only HTTPS links are supported."))
                return true
            }

            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                if (closed) return
                invalidateDocument()
                captureAllowed = !isLogoutNavigation(url)
                if (!captureAllowed) invalidateProfileFrames(tab.profileId)
                failed = false
                securityError = false
                loading = true
                if (origin(url) == null) {
                    view.stopLoading()
                    fail(true)
                }
            }

            override fun onPageCommitVisible(view: WebView, url: String) {
                if (closed || failed) return
                val committed = origin(url) ?: return
                if (origin(view.url) != committed) return
                site = committed
                painted = true
                history()
            }

            override fun onPageFinished(view: WebView, url: String) {
                if (closed || origin(url) != origin(view.url)) return
                loading = false
                history()
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                if (closed) return
                if (isLogoutNavigation(url)) {
                    invalidateProfileFrames(tab.profileId)
                }
                if (site != null && site != origin(url)) invalidateDocument()
                history()
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) fail(error.errorCode == ERROR_FAILED_SSL_HANDSHAKE)
            }

            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                if (!closed && request.isForMainFrame && response.statusCode == 401) {
                    invalidateProfileFrames(tab.profileId)
                }
            }

            override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                handler.cancel()
                if (!closed && (loading || origin(error.url) == site)) fail(true)
            }

            override fun onFormResubmission(view: WebView, dontResend: Message, resend: Message) {
                dontResend.sendToTarget()
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                if (!closed) closeWindow(this@WebPage, true)
                return true
            }
        }

        session.webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
                if (!active() || !isUserGesture) return false
                // Android cannot identify the initiating frame. Reject the actual popup. Offer
                // an independent HTTPS link only when the user tapped a concrete anchor.
                val hit = view.hitTestResult
                val link = hit?.extra
                if (hit?.type != WebView.HitTestResult.SRC_ANCHOR_TYPE || link == null ||
                    !popup.allow(site, view.url, link, isUserGesture)) {
                    notify(tr("Popup diblokir. Gunakan tautan langsung atau login email jika tersedia.", "Popup blocked. Use a direct link or email sign-in if available."))
                    return false
                }
                requests.confirm(this@WebPage, tr("Buka ${origin(link)} di tab baru pada profil ini?", "Open ${origin(link)} in a new tab in this profile?")) { yes ->
                    if (popup.consume(link) && yes && active()) openLink(this@WebPage, link)
                }
                return false
            }

            override fun onCloseWindow(window: WebView) {
                if (!closed && !tab.main) closeWindow(this@WebPage, false)
            }

            override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
                if (!active() || params.mode !in listOf(FileChooserParams.MODE_OPEN, FileChooserParams.MODE_OPEN_MULTIPLE)) {
                    callback.onReceiveValue(null)
                } else requests.upload(this@WebPage, params.mode == FileChooserParams.MODE_OPEN_MULTIPLE, callback)
                return true
            }

            override fun onGeolocationPermissionsShowPrompt(requestOrigin: String, callback: GeolocationPermissions.Callback) {
                if (!active() || origin(requestOrigin) != site) callback.invoke(requestOrigin, false, false)
                else requests.location(this@WebPage) { allowed -> callback.invoke(requestOrigin, allowed, false) }
            }

            override fun onGeolocationPermissionsHidePrompt() {
                requests.cancelLocation(this@WebPage)
            }

            override fun onPermissionRequest(request: PermissionRequest) = request.deny()

            override fun onJsAlert(view: WebView, url: String, message: String, result: JsResult): Boolean =
                confirmJs(url, message, result)

            override fun onJsConfirm(view: WebView, url: String, message: String, result: JsResult): Boolean =
                confirmJs(url, message, result)

            override fun onJsPrompt(view: WebView, url: String, message: String, defaultValue: String?, result: JsPromptResult): Boolean {
                result.cancel()
                return true
            }

            override fun onConsoleMessage(consoleMessage: ConsoleMessage) = true
        }

        session.setDownloadListener { url, _, _, _, _ ->
            if (active()) requests.download(this, url)
        }
        session.loadUrl(address)
    }

    private fun confirmJs(url: String, message: String, result: JsResult): Boolean {
        if (!active() || origin(url) != site) result.cancel()
        else requests.confirm(this, message.take(500)) { if (it) result.confirm() else result.cancel() }
        return true
    }
}
