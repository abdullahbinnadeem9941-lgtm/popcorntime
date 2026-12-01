package app.popcorntime.tv.ui

import android.view.KeyEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.popcorntime.tv.ui.common.ConfirmKeyGate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ConfirmKeyGateTest {
    private fun key(action: Int, downTime: Long, code: Int = KeyEvent.KEYCODE_DPAD_CENTER) =
        KeyEvent(downTime, downTime + 50, action, code, 0)

    @Test
    fun `OK pressed and released on one screen goes through`() {
        assertTrue(ConfirmKeyGate.allow(key(KeyEvent.ACTION_DOWN, 1_000)))
        assertTrue(ConfirmKeyGate.allow(key(KeyEvent.ACTION_UP, 1_000)))
    }

    @Test
    fun `a release whose press changed the screen doesn't click the new one`() {
        assertTrue(ConfirmKeyGate.allow(key(KeyEvent.ACTION_DOWN, 2_000)))
        ConfirmKeyGate.screenChanged()
        assertFalse(ConfirmKeyGate.allow(key(KeyEvent.ACTION_UP, 2_000)))
        // The next press on the new screen works.
        assertTrue(ConfirmKeyGate.allow(key(KeyEvent.ACTION_DOWN, 3_000)))
        assertTrue(ConfirmKeyGate.allow(key(KeyEvent.ACTION_UP, 3_000)))
    }

    @Test
    fun `a release without its press is dropped, other keys aren't touched`() {
        assertFalse(ConfirmKeyGate.allow(key(KeyEvent.ACTION_UP, 4_000, KeyEvent.KEYCODE_ENTER)))
        ConfirmKeyGate.screenChanged()
        assertTrue(ConfirmKeyGate.allow(key(KeyEvent.ACTION_UP, 5_000, KeyEvent.KEYCODE_DPAD_DOWN)))
    }
}
