package app.popcorntime.tv.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.popcorntime.tv.auth.LoginLog
import app.popcorntime.tv.ui.login.isLoginSite
import app.popcorntime.tv.ui.login.leftSignIn
import org.junit.Assert.assertEquals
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
    fun `only the website's home page means sign-in was left`() {
        assertTrue(leftSignIn("https://watch.popcorntime.app/"))
        assertTrue(leftSignIn("https://watch.popcorntime.app"))
        // Consent comes right before the app gets its code (seen on the LCD).
        assertFalse(leftSignIn("https://watch.popcorntime.app/auth/consent?consent_challenge=x"))
        assertFalse(leftSignIn("https://watch.popcorntime.app/movies/123"))
        assertFalse(leftSignIn("https://watch.popcorntime.app/login/email?flow=x"))
        assertFalse(leftSignIn("https://watch.popcorntime.app/signup?login_challenge=x"))
        assertFalse(leftSignIn("https://watch.popcorntime.app/verification?flow=x"))
        assertFalse(leftSignIn("https://watch.popcorntime.app/consent?consent_challenge=x"))
        assertFalse(leftSignIn("https://accounts.popcorntime.app/oauth2/auth?x=1"))
        assertFalse(leftSignIn("https://accounts.popcorntime.app/"))
    }

    @Test
    fun `logged URLs keep error codes and hide everything else`() {
        assertEquals(
            "127.0.0.1/callback?code=…&state=…",
            LoginLog.redact("http://127.0.0.1:8085/callback?code=secret&state=s3cret"),
        )
        assertEquals(
            "127.0.0.1/callback?error=invalid_scope&state=…",
            LoginLog.redact("http://127.0.0.1:8085/callback?error=invalid_scope&state=s3cret"),
        )
    }

    @Test
    fun `the script ships with the app and handles the D-pad`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val script = context.assets.open("login_tv.js").bufferedReader().use { it.readText() }
        assertTrue("ArrowDown" in script)
        assertTrue("""button[name="provider"]""" in script)
    }
}
