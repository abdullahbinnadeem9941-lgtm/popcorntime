package app.popcorntime.tv.screens

import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onNodeWithText
import app.popcorntime.tv.R
import app.popcorntime.tv.ui.login.LoginScreen
import app.popcorntime.tv.ui.login.LoginViewModel
import app.popcorntime.tv.ui.theme.PopcornTheme
import android.app.Application
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import androidx.core.net.toUri
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf

class LoginScreenTest : ScreenTest() {
    /** Sign-in opens in a real browser only, so the TV needs one that answers for web links. */
    @Suppress("DEPRECATION")
    private fun installBrowser(pkg: String) {
        val web = Intent(Intent.ACTION_VIEW, "https://www.example.com/".toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
        val info = ResolveInfo().apply { activityInfo = ActivityInfo().apply { packageName = pkg; name = "$pkg.Main" } }
        shadowOf(context.packageManager).addResolveInfoForIntent(web, info)
    }

    @Test
    fun `without device code login, the login page button has focus`() {
        val vm = LoginViewModel(FakeGraph(signedIn = false))
        compose.setContent { PopcornTheme { LoginScreen(vm) } }
        waitForText(str(R.string.login_start))
        compose.onNodeWithText(str(R.string.login_start)).assertIsFocused()
        compose.onNodeWithText(str(R.string.login_title)).assertExists()
    }

    @Test
    fun `with a browser, sign-in opens the accounts page there, as desktop does`() {
        installBrowser("com.android.chrome")
        val vm = LoginViewModel(FakeGraph(signedIn = false, browser = true))
        compose.setContent { PopcornTheme { LoginScreen(vm) } }
        waitForText(str(R.string.login_browser_again))
        compose.onNodeWithText(str(R.string.login_browser_again)).assertIsFocused()
        compose.onNodeWithText(str(R.string.login_on_tv)).assertExists()
        val opened = shadowOf(context as Application).nextStartedActivity
        assertTrue(opened.dataString!!.startsWith("https://example.test/auth?"))
    }

    @Test
    fun `device code login shows the code and a way to sign in on the TV`() {
        val vm = LoginViewModel(FakeGraph(signedIn = false, deviceCodeLogin = true))
        compose.setContent { PopcornTheme { LoginScreen(vm) } }
        waitForText("ABCD-EFGH")
        compose.onNodeWithText(str(R.string.login_on_tv)).assertIsFocused()
    }
}
