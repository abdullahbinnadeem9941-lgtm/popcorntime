package app.popcorntime.tv.ui.login

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebChromeClient
import android.webkit.WebStorage
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import app.popcorntime.tv.BuildConfig
import app.popcorntime.tv.R
import app.popcorntime.tv.auth.LoginLog
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject

/**
 * Full-screen login page for Authorization Code with PKCE. The redirect to
 * http://127.0.0.1:8085/callback is caught here and never loaded.
 *
 * The page is made for a mouse, so `login_tv.js` is added to each page it loads: the D-pad
 * moves focus between its controls, focus shows, and the Google and Apple buttons are hidden.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebLoginView(
    url: String,
    isCallback: (String) -> Boolean,
    onCallback: (String) -> Unit,
    onLeftSignIn: () -> Unit = {},
    modifier: Modifier = Modifier.fillMaxSize(),
    /** The WebView once it exists, and null when it's gone, to fill in what the phone sends. */
    onWebView: (WebView?) -> Unit = {},
) {
    val context = LocalContext.current
    val tvScript = remember { context.assets.open(TV_SCRIPT).bufferedReader().use { it.readText() } }
    // Text the script shows on the page, in the app's language. %1$s stays for the script to fill.
    val codeResent = stringResource(R.string.login_code_resent, "%1\$s")
    val pageText = JSONObject().put("codeResent", codeResent).toString()
    AndroidView(
        modifier = modifier,
        factory = { context ->
            // Debug builds: inspect the login page from a computer (chrome://inspect over adb).
            WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
            WebView(context).apply {
                if (BuildConfig.DEBUG) {
                    webChromeClient = object : WebChromeClient() {
                        override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                            LoginLog.i("console: ${message.message()}")
                            return true
                        }
                    }
                }
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                isFocusable = true
                isFocusableInTouchMode = true
                webViewClient = object : WebViewClient() {
                    private var handled = false

                    // Hydra's login challenge, from the redirect to the login page. The page
                    // drops it from its own URL and from its Signup link, so the script adds it
                    // back there: sign-up then comes back to the app instead of the website.
                    private var loginChallenge: String? = null

                    private fun seen(target: String) {
                        if (!isLoginSite(target)) return
                        target.toHttpUrlOrNull()?.queryParameter("login_challenge")?.let { loginChallenge = it }
                        if (leftSignIn(target) && !handled) {
                            LoginLog.w("login page left sign-in: ${LoginLog.redact(target)}")
                            handled = true
                            onLeftSignIn()
                        }
                    }

                    /** Values the script reads, quoted as JavaScript strings. */
                    private fun scriptFor(): String = buildString {
                        loginChallenge?.let { append("window.__popcornTvLoginChallenge = ${JSONObject.quote(it)};\n") }
                        append("window.__popcornTvText = $pageText;\n")
                        append(tvScript)
                    }

                    private fun intercept(target: String): Boolean {
                        if (!isCallback(target)) return false
                        if (!handled) {
                            handled = true
                            onCallback(target)
                        }
                        return true
                    }

                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        val target = request.url.toString()
                        if (intercept(target)) return true
                        if (request.isForMainFrame) seen(target)
                        return false
                    }

                    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                        // Safety net for redirects that skip shouldOverrideUrlLoading.
                        if (intercept(url)) {
                            view.stopLoading()
                            return
                        }
                        LoginLog.i("login page: ${LoginLog.redact(url)}")
                        seen(url)
                        super.onPageStarted(view, url, favicon)
                    }

                    // The site moves between its steps without loading a page.
                    override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                        super.doUpdateVisitedHistory(view, url, isReload)
                        if (!intercept(url)) seen(url)
                    }

                    override fun onPageFinished(view: WebView, url: String) {
                        super.onPageFinished(view, url)
                        if (isLoginSite(url)) view.evaluateJavascript(scriptFor(), null)
                    }

                    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                        super.onReceivedError(view, request, error)
                        if (request.isForMainFrame) {
                            LoginLog.w("login page error ${error.errorCode} ${error.description}: ${LoginLog.redact(request.url.toString())}")
                        }
                    }

                    override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                        super.onReceivedHttpError(view, request, response)
                        if (request.isForMainFrame) {
                            LoginLog.w("login page HTTP ${response.statusCode}: ${LoginLog.redact(request.url.toString())}")
                        }
                    }
                }
                // A clean session for each sign-in. One left by an earlier try (like sign-up)
                // makes the site ask to "verify it's you", with a button that sends a code at once.
                WebStorage.getInstance().deleteAllData()
                CookieManager.getInstance().removeAllCookies { loadUrl(url) }
                requestFocus()
                onWebView(this)
            }
        },
        onRelease = {
            onWebView(null)
            it.destroy()
        },
    )
}

private const val TV_SCRIPT = "login_tv.js"

/** The accounts and login pages, which get the TV script; any other site is left alone. */
internal fun isLoginSite(url: String): Boolean {
    val host = runCatching { java.net.URI(url).host }.getOrNull()?.lowercase() ?: return false
    return url.startsWith("https://") && (host == "popcorntime.app" || host.endsWith(".popcorntime.app"))
}

/**
 * True when the page has gone on to the website's home page, where sign-up without a login
 * challenge used to end. Only the home page: every sign-in step lives somewhere else (consent,
 * for one, is at /auth/consent), and taking one of those for "left" restarts a working sign-in.
 */
internal fun leftSignIn(url: String): Boolean {
    val parsed = url.toHttpUrlOrNull() ?: return false
    if (!isLoginSite(url) || parsed.host.startsWith("accounts.")) return false
    return parsed.encodedPath.trimEnd('/').isEmpty()
}
