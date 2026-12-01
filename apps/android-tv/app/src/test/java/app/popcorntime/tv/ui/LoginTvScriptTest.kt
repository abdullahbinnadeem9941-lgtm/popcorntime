package app.popcorntime.tv.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.popcorntime.tv.ui.login.isLoginSite
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LoginTvScriptTest {
    @Test
    fun `the remote script goes only to Popcorn Time's own pages`() {
        assertTrue(isLoginSite("https://watch.popcorntime.app/login?flow=abc"))
        assertTrue(isLoginSite("https://accounts.popcorntime.app/oauth2/auth?x=1"))
        assertFalse(isLoginSite("https://accounts.google.com/o/oauth2/auth"))
        assertFalse(isLoginSite("https://popcorntime.app.evil.example/login"))
        assertFalse(isLoginSite("http://watch.popcorntime.app/login"))
    }

    @Test
    fun `the script ships with the app and handles the D-pad`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val script = context.assets.open("login_tv.js").bufferedReader().use { it.readText() }
        assertTrue("ArrowDown" in script)
        assertTrue("""button[name="provider"]""" in script)
    }
}
