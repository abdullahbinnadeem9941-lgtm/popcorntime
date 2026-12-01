package app.popcorntime.tv.ui.common

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.net.toUri
import android.net.Uri

/**
 * Opens [url] in whatever app handles it: a provider's app, YouTube, or a browser.
 * Returns false when nothing on the TV can open it, which is common on TVs with no browser.
 */
fun Context.openUrl(url: String): Boolean = try {
    startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (e: ActivityNotFoundException) {
    false
}

/**
 * Apps that answer for web links on TVs but aren't browsers that can sign in with Google:
 * the TV's own placeholder, and sideloading helpers whose "browser" is a WebView, where Google
 * refuses to sign in.
 */
private val NOT_BROWSERS = setOf(
    "com.android.tv.frameworkpackagestubs",
    "com.esaba.downloader", // Downloader by AFTVnews
)

/** The package of a real web browser on this TV, the default one first, or null if there's none. */
fun PackageManager.realBrowser(): String? {
    val intent = Intent(Intent.ACTION_VIEW, "https://www.example.com/".toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
    val default = resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
    val all = queryIntentActivities(intent, 0).map { it.activityInfo.packageName }
    return (listOfNotNull(default) + all).firstOrNull { it != "android" && it !in NOT_BROWSERS }
}

/** Opens [url] in a real browser, never a WebView stand-in. Returns false when there's none. */
fun Context.openInBrowser(url: String): Boolean {
    val browser = packageManager.realBrowser() ?: return false
    return try {
        startActivity(
            Intent(Intent.ACTION_VIEW, url.toUri())
                .addCategory(Intent.CATEGORY_BROWSABLE)
                .setPackage(browser)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        true
    } catch (e: ActivityNotFoundException) {
        false
    }
}

/** Opens Google Play on a search for [appName], so the person can install the provider's app. */
fun Context.openPlayStoreSearch(appName: String): Boolean =
    openUrl("market://search?q=${Uri.encode(appName)}&c=apps")
