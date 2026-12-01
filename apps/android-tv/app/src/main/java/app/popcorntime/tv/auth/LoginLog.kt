package app.popcorntime.tv.auth

import android.util.Log
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Sign-in steps for `adb logcat -s PopcornLogin`, so a failure on a TV shows its cause.
 * URLs are logged as host, path and parameter names: codes, states and challenges are secrets.
 */
internal object LoginLog {
    private const val TAG = "PopcornLogin"

    /** Parameters whose values say what went wrong and are safe to log. */
    private val SAFE = setOf("error", "error_description", "error_hint")

    fun i(message: String) {
        runCatching { Log.i(TAG, message) } // Plain JVM tests have no Log.
    }

    fun w(message: String, error: Throwable? = null) {
        val detail = error?.let { " (${describe(it)})" }.orEmpty()
        runCatching { Log.w(TAG, message + detail) }
    }

    fun describe(error: Throwable): String = when (error) {
        is OAuthException -> listOfNotNull(error.error, error.message?.takeIf { it != error.error }).joinToString(": ")
        else -> error::class.java.simpleName + (error.message?.let { ": $it" } ?: "")
    }

    fun redact(url: String): String {
        val parsed = url.toHttpUrlOrNull() ?: return url.substringBefore('?')
        val params = parsed.queryParameterNames.joinToString("&") { name ->
            if (name in SAFE) "$name=${parsed.queryParameter(name)}" else "$name=…"
        }
        return parsed.host + parsed.encodedPath + if (params.isEmpty()) "" else "?$params"
    }
}
