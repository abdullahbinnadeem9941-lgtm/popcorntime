package app.popcorntime.tv.ui.common

import android.view.KeyEvent

/**
 * tv-material buttons and cards click when OK is released, whether or not they saw it pressed.
 * So when a press changes the screen, its release could click whatever the new screen focused:
 * Finish on the last onboarding screen also opened the first poster. This drops a release of
 * OK whose press happened on an earlier screen. Screens report changes with [screenChanged].
 */
object ConfirmKeyGate {
    private val CONFIRM = setOf(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER)

    private var screen = 0
    private var pressScreen = -1
    private var pressDownTime = -1L

    fun screenChanged() {
        screen++
    }

    /** False for a key event that must not reach the screen. */
    fun allow(event: KeyEvent): Boolean {
        if (event.keyCode !in CONFIRM) return true
        return when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount == 0) {
                    pressScreen = screen
                    pressDownTime = event.downTime
                }
                true
            }
            KeyEvent.ACTION_UP -> event.downTime == pressDownTime && pressScreen == screen
            else -> true
        }
    }
}
