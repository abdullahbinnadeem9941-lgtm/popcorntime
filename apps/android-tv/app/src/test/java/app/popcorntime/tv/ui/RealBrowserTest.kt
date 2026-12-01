package app.popcorntime.tv.ui

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.popcorntime.tv.ui.common.realBrowser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class RealBrowserTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val pm = context.packageManager
    private val web = Intent(Intent.ACTION_VIEW, "https://www.example.com/".toUri()).addCategory(Intent.CATEGORY_BROWSABLE)

    @Suppress("DEPRECATION")
    private fun handles(pkg: String) {
        val info = ResolveInfo().apply { activityInfo = ActivityInfo().apply { packageName = pkg; name = "$pkg.Main" } }
        shadowOf(pm).addResolveInfoForIntent(web, info)
    }

    @Test
    fun `the TV stub and Downloader aren't browsers`() {
        // What a Google TV with no browser reports: Downloader by AFTVnews and the system stub.
        handles("com.esaba.downloader")
        handles("com.android.tv.frameworkpackagestubs")
        assertNull(pm.realBrowser())
    }

    @Test
    fun `a real browser counts`() {
        handles("com.esaba.downloader")
        handles("com.android.chrome")
        assertEquals("com.android.chrome", pm.realBrowser())
    }
}
