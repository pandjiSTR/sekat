package id.sekat.app.browser

import android.content.MutableContextWrapper
import android.webkit.WebView
import androidx.annotation.MainThread
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

/** Android supplies the renderer. Every browser view, including secondary tabs, starts here. */
class BrowserEngine {
    val supported by lazy {
        runCatching { WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) }.getOrDefault(false)
    }

    @MainThread
    fun create(tab: Tab, context: MutableContextWrapper): WebView {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            val view = WebView(context)
            try {
                WebViewCompat.setProfile(view, tab.contextId)
                check(WebViewCompat.getProfile(view).name == tab.contextId)
                return view
            } catch (failure: Exception) {
                view.destroy()
                throw failure
            }
        }
        error("WebView profiles unavailable")
    }

    @MainThread
    fun clear(tab: Tab): Boolean {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) return false
        val store = ProfileStore.getInstance()
        return clearWebProfile(tab, supported, { it in store.allProfileNames }, store::deleteProfile)
    }
}
