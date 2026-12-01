package app.popcorntime.tv.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.delay

/**
 * Focus for the control a screen starts on. On a TV the screen before can take focus back as
 * it leaves (the manifesto's Skip button did, so Finish showed no focus), so this asks again
 * for a moment until the control has it. Use the returned modifier on that control.
 */
@Composable
fun initialFocus(): Modifier {
    val requester = remember { FocusRequester() }
    val view = LocalView.current
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(requester) {
        repeat(ATTEMPTS) {
            if (focused) return@LaunchedEffect
            // After a WebView (the login page) goes, no Android view may have focus, and then
            // nothing in the app can show it. Take it back for the app first.
            if (!view.hasFocus()) view.requestFocus()
            runCatching { requester.requestFocus() }
            delay(STEP_MILLIS)
        }
    }
    return Modifier.focusRequester(requester).onFocusChanged { focused = it.isFocused }
}

private const val ATTEMPTS = 8
private const val STEP_MILLIS = 60L
