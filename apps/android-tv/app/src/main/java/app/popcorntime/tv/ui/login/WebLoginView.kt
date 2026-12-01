package app.popcorntime.tv.ui.login

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Full-screen login page for Authorization Code with PKCE. The redirect to
 * http://127.0.0.1:8085/callback is caught here and never loaded.
 *
 * The page is made for a mouse, so `login_tv.js` is added to each page it loads: the D-pad
 * moves focus between its controls, focus shows, and the Google and Apple buttons are hidden.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebLoginView(url: String, email: String?, isCallback: (String) -> Boolean, onCallback: (String) -> Unit) {
    val context = LocalContext.current
    val tvScript = remember(email) {
        val script = context.assets.open(TV_SCRIPT).bufferedReader().use { it.readText() }
        // The script fills in this email for the person; quoted as a JavaScript string.
        email?.let { "window.__popcornTvEmail = ${org.json.JSONObject.quote(it)};\n$script" } ?: script
    }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                isFocusable = true
                isFocusableInTouchMode = true
                webViewClient = object : WebViewClient() {
                    private var handled = false

                    private fun intercept(target: String): Boolean {
                        if (!isCallback(target)) return false
                        if (!handled) {
                            handled = true
                            onCallback(target)
                        }
                        return true
                    }

                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                        intercept(request.url.toString())

                    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                        // Safety net for redirects that skip shouldOverrideUrlLoading.
                        if (intercept(url)) view.stopLoading() else super.onPageStarted(view, url, favicon)
                    }

                    override fun onPageFinished(view: WebView, url: String) {
                        super.onPageFinished(view, url)
                        if (isLoginSite(url)) view.evaluateJavascript(tvScript, null)
                    }
                }
                loadUrl(url)
                requestFocus()
            }
        },
        onRelease = { it.destroy() },
    )
}

private const val TV_SCRIPT = "login_tv.js"

/** The accounts and login pages, which get the TV script; any other site is left alone. */
internal fun isLoginSite(url: String): Boolean {
    val host = runCatching { java.net.URI(url).host }.getOrNull()?.lowercase() ?: return false
    return url.startsWith("https://") && (host == "popcorntime.app" || host.endsWith(".popcorntime.app"))
}
