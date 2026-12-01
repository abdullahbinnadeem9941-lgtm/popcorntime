package app.popcorntime.tv.ui.common

import android.view.KeyEvent
import android.view.View

/**
 * tv-material buttons and cards click when OK is released, whether or not they saw it pressed.
 * So a press that changes the screen could have its release click whatever the new screen
 * focused: Finish on the last onboarding screen also opened the first poster. This drops a
 * release of OK when:
 * - its press went to another view (the login page's WebView and the app hand over focus), or
 * - the app moved to another screen in between (see [screenChanged]), or
 * - it's a second release for the same press.
 * Only call [screenChanged] where it happens as part of the click, never later (a later signal
 * would land between the next press and its release, and drop a real press).
 */
object ConfirmKeyGate {
    private val CONFIRM = setOf(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER)

    private var screen = 0
    private var press: Press? = null

    private class Press(val downTime: Long, val screen: Int, val view: View?)

    fun screenChanged() {
        screen++
    }

    /** False for a key event that must not reach the screen. [focused] is the view with focus now. */
    fun allow(event: KeyEvent, focused: View? = null): Boolean {
        if (event.keyCode !in CONFIRM) return true
        return when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount == 0) press = Press(event.downTime, screen, focused)
                true
            }
            KeyEvent.ACTION_UP -> {
                val p = press
                press = null
                p != null && p.downTime == event.downTime && p.screen == screen && p.view === focused
            }
            else -> true
        }
    }
}
