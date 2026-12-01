package app.popcorntime.tv.ui.login

import android.webkit.WebView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import app.popcorntime.tv.auth.LoginLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import app.popcorntime.tv.BuildConfig
import app.popcorntime.tv.R
import app.popcorntime.tv.auth.DeviceCode
import app.popcorntime.tv.ui.common.initialFocus
import app.popcorntime.tv.ui.common.openInBrowser
import app.popcorntime.tv.ui.components.QrCode
import app.popcorntime.tv.ui.theme.Safe

@Composable
fun LoginScreen(vm: LoginViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    when (val mode = state.mode) {
        is LoginMode.Page -> {
            BackHandler { vm.closePage() }
            // A new page for each sign-in: the WebView holds on to the request it started with.
            key(mode.request) { LoginPage(mode, vm) }
        }
        else -> Box(
            Modifier.fillMaxSize().padding(horizontal = Safe.horizontal, vertical = Safe.vertical),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.login_title), style = MaterialTheme.typography.displaySmall)
                Spacer(Modifier.height(32.dp))
                when (mode) {
                    is LoginMode.Browser -> BrowserPanel(mode, vm)
                    is LoginMode.DeviceCode -> DeviceCodePanel(mode.code)
                    LoginMode.PageIntro -> PageIntroPanel(onStart = vm::openPage)
                    else -> Text(stringResource(R.string.loading), style = MaterialTheme.typography.bodyLarge)
                }
                if (mode !is LoginMode.Checking && mode !is LoginMode.Exchanging) {
                    OtherMethods(state.others, onUse = vm::use, focusFirst = mode is LoginMode.DeviceCode)
                }
                state.message?.let {
                    Spacer(Modifier.height(24.dp))
                    // Debug builds add the cause, like "(invalid_grant)", for testing on a TV.
                    val detail = state.detail?.takeIf { BuildConfig.DEBUG }?.let { d -> " ($d)" }.orEmpty()
                    Text(stringResource(it) + detail, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

/** Desktop's sign-in: the browser opens the accounts page and comes back to the app by itself. */
@Composable
private fun BrowserPanel(mode: LoginMode.Browser, vm: LoginViewModel) {
    val context = LocalContext.current
    val focus = remember { FocusRequester() }
    val open = { if (!context.openInBrowser(mode.request.authorizeUrl)) vm.browserUnavailable() }
    LaunchedEffect(mode.request) { open() }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(max = 640.dp)) {
        Text(stringResource(R.string.login_browser_instructions), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Button(onClick = open, modifier = Modifier.focusRequester(focus)) { Text(stringResource(R.string.login_browser_again)) }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

@Composable
private fun DeviceCodePanel(code: DeviceCode?) {
    Row(horizontalArrangement = Arrangement.spacedBy(48.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.widthIn(max = 520.dp)) {
            if (code == null) {
                Text(stringResource(R.string.loading), style = MaterialTheme.typography.bodyLarge)
            } else {
                Text(stringResource(R.string.login_code_instructions, code.displayUri()), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(16.dp))
                Text(code.userCode, fontSize = 56.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, letterSpacing = 6.sp)
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.login_qr_instructions), style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.login_waiting), style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (code != null) {
            QrCode(content = code.verificationUriComplete ?: code.verificationUri, modifier = Modifier.size(240.dp))
        }
    }
}

@Composable
private fun PageIntroPanel(onStart: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(max = 640.dp)) {
        Text(stringResource(R.string.login_web_intro), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        // Back from the login page, its WebView had focus and lets go of it late.
        Button(onClick = onStart, modifier = initialFocus()) { Text(stringResource(R.string.login_start)) }
    }
}

/** "Instead" buttons for the other ways to sign in. The code screen has no button of its own, so the first one takes focus. */
@Composable
private fun OtherMethods(others: List<LoginMethod>, onUse: (LoginMethod) -> Unit, focusFirst: Boolean) {
    if (others.isEmpty()) return
    val focus = remember { FocusRequester() }
    Spacer(Modifier.height(24.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        others.forEachIndexed { i, method ->
            val label = when (method) {
                LoginMethod.BROWSER -> R.string.login_use_browser
                LoginMethod.DEVICE_CODE -> R.string.login_use_code
                LoginMethod.PAGE -> R.string.login_on_tv
            }
            OutlinedButton(
                onClick = { onUse(method) },
                modifier = if (i == 0) Modifier.focusRequester(focus) else Modifier,
            ) { Text(stringResource(label)) }
        }
    }
    if (focusFirst) LaunchedEffect(Unit) { focus.requestFocus() }
}

/** The login page, and beside it a QR code for typing the email and the code on a phone. */
@Composable
private fun LoginPage(mode: LoginMode.Page, vm: LoginViewModel) {
    val scope = rememberCoroutineScope()
    var webView by remember { mutableStateOf<WebView?>(null) }
    var phoneLink by remember { mutableStateOf<String?>(null) }
    val text = PhonePageText(
        title = stringResource(R.string.phone_title),
        email = stringResource(R.string.phone_email),
        code = stringResource(R.string.phone_code),
        send = stringResource(R.string.phone_send),
        sent = stringResource(R.string.phone_sent),
        failed = stringResource(R.string.phone_failed),
    )
    DisposableEffect(Unit) {
        val server = PhoneEntryServer(text, onEntry = { entry ->
            scope.launch(Dispatchers.Main) {
                val (kind, value) = when (entry) {
                    is PhoneEntry.Email -> "email" to entry.email
                    is PhoneEntry.Code -> "code" to entry.code
                }
                webView?.evaluateJavascript(
                    "window.__popcornTvFill && window.__popcornTvFill(${JSONObject.quote(kind)}, ${JSONObject.quote(value)})",
                ) { LoginLog.i("phone entry: $kind -> $it") }
            }
        })
        phoneLink = server.start(scope)
        onDispose { server.stop() }
    }
    Row(Modifier.fillMaxSize()) {
        WebLoginView(
            url = mode.request.authorizeUrl,
            isCallback = mode.request::isCallback,
            onCallback = { vm.onCallback(mode.request, it) },
            onLeftSignIn = vm::pageLeftSignIn,
            modifier = Modifier.weight(1f).fillMaxHeight(),
            onWebView = { webView = it },
        )
        phoneLink?.let { PhonePanel(it) }
    }
}

@Composable
private fun PhonePanel(link: String) {
    Column(
        Modifier.width(260.dp).fillMaxHeight().background(MaterialTheme.colorScheme.surface).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.login_phone_title), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        QrCode(content = link, modifier = Modifier.size(180.dp))
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.login_phone_hint), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    }
}
