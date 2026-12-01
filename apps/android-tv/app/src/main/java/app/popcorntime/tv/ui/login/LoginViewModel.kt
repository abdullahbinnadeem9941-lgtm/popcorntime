package app.popcorntime.tv.ui.login

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.popcorntime.tv.AppGraph
import app.popcorntime.tv.R
import app.popcorntime.tv.auth.DeviceLoginState
import app.popcorntime.tv.auth.LoginLog
import app.popcorntime.tv.auth.PkceRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Ways to sign in, best first. Each one that fails falls back to the next. */
enum class LoginMethod {
    /** Desktop's method: the system browser, back to 127.0.0.1:8085. Allows Google sign-in. */
    BROWSER,

    /** A code approved on a phone (RFC 8628), once the server supports it. */
    DEVICE_CODE,

    /** Email and password in a login page inside the app. Always available. */
    PAGE,
}

sealed interface LoginMode {
    data object Checking : LoginMode
    data class Browser(val request: PkceRequest) : LoginMode
    data class DeviceCode(val code: app.popcorntime.tv.auth.DeviceCode?) : LoginMode
    data object PageIntro : LoginMode
    data class Page(val request: PkceRequest) : LoginMode
    data object Exchanging : LoginMode
}

data class LoginUiState(
    val mode: LoginMode = LoginMode.Checking,
    /** The methods to offer as "instead" buttons, the current one left out. */
    val others: List<LoginMethod> = emptyList(),
    @StringRes val message: Int? = null,
    /** Why the last sign-in failed, like `invalid_grant`. Debug builds show it after the message. */
    val detail: String? = null,
)

class LoginViewModel(private val graph: AppGraph) : ViewModel() {
    private val api = graph.oauthApi
    private val session = graph.sessionManager

    private val _state = MutableStateFlow(LoginUiState())
    val state: StateFlow<LoginUiState> = _state

    private var methods: List<LoginMethod> = listOf(LoginMethod.PAGE)

    /**
     * Every sign-in started on this screen, by state. A code can come back for an earlier one,
     * like after a detour through sign-up, and only that request's verifier can redeem it.
     */
    private val requests = mutableMapOf<String, PkceRequest>()
    private var restarts = 0
    private var current: LoginMethod = LoginMethod.PAGE
    private var job: Job? = null

    init {
        viewModelScope.launch {
            val deviceCode = graph.deviceCodeLogin &&
                runCatching { api.config().deviceAuthorizationEndpoint != null }.getOrDefault(false)
            methods = listOfNotNull(
                LoginMethod.BROWSER.takeIf { graph.hasBrowser() },
                LoginMethod.DEVICE_CODE.takeIf { deviceCode },
                LoginMethod.PAGE,
            )
            use(methods.first())
        }
    }

    fun use(method: LoginMethod, @StringRes message: Int? = null) {
        job?.cancel()
        current = method
        val others = methods - method
        when (method) {
            LoginMethod.BROWSER -> startBrowser(others, message)
            LoginMethod.DEVICE_CODE -> startDeviceCode(others, message)
            LoginMethod.PAGE -> _state.value = LoginUiState(LoginMode.PageIntro, others, message)
        }
    }

    /** The current method failed: say so and move to the next one. */
    private fun fallBack(@StringRes message: Int, detail: String? = null) {
        val next = methods.getOrNull(methods.indexOf(current) + 1)
        if (next == null) {
            _state.update { it.copy(mode = LoginMode.PageIntro, message = message, detail = detail) }
        } else {
            use(next, message)
            _state.update { it.copy(detail = detail) }
        }
    }

    private fun startBrowser(others: List<LoginMethod>, @StringRes message: Int?) {
        job = viewModelScope.launch {
            val request = pkceRequest() ?: return@launch
            _state.value = LoginUiState(LoginMode.Browser(request), others, message)
            try {
                val callback = graph.loopback.awaitCallback(BROWSER_TIMEOUT_MILLIS)
                onCallback(request, callback)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Port busy, or nobody came back in time.
                fallBack(R.string.login_browser_failed)
            }
        }
    }

    /** The UI couldn't open a browser after all. */
    fun browserUnavailable() {
        if (current == LoginMethod.BROWSER) {
            methods = methods - LoginMethod.BROWSER
            current = methods.first()
            use(current, R.string.login_browser_failed)
        }
    }

    private fun startDeviceCode(others: List<LoginMethod>, @StringRes message: Int?) {
        _state.value = LoginUiState(LoginMode.DeviceCode(null), others, message)
        job = viewModelScope.launch {
            graph.deviceCodeFlow().run().collect { step ->
                when (step) {
                    DeviceLoginState.Requesting -> Unit
                    is DeviceLoginState.ShowCode -> _state.update { it.copy(mode = LoginMode.DeviceCode(step.code)) }
                    is DeviceLoginState.Success -> session.signIn(step.tokens)
                    DeviceLoginState.Expired -> {
                        // Codes are short-lived. Get a new one without asking.
                        _state.update { it.copy(message = R.string.login_code_expired) }
                        delay(1_000)
                        use(LoginMethod.DEVICE_CODE)
                    }
                    DeviceLoginState.Denied -> _state.update { it.copy(message = R.string.login_denied) }
                    is DeviceLoginState.Failed -> fallBack(R.string.login_failed)
                }
            }
        }
    }

    /** Opens the in-app login page from its intro. */
    fun openPage() {
        restarts = 0
        startPage()
    }

    private fun startPage() {
        job?.cancel()
        job = viewModelScope.launch {
            val request = pkceRequest() ?: return@launch
            LoginLog.i("login page: started")
            _state.update { it.copy(mode = LoginMode.Page(request), message = null, detail = null) }
        }
    }

    /**
     * The login page left sign-in for the website, as sign-up without a login challenge does.
     * Start sign-in again: the page then has the new account's session.
     */
    fun pageLeftSignIn() {
        if (_state.value.mode !is LoginMode.Page) return
        if (restarts >= MAX_RESTARTS) {
            LoginLog.w("login page: left sign-in again, giving up")
            _state.update { it.copy(mode = LoginMode.PageIntro, message = R.string.login_failed, detail = "left_sign_in") }
            return
        }
        restarts++
        LoginLog.i("login page: left sign-in, starting again")
        startPage()
    }

    /** Back from the login page returns to its intro. */
    fun closePage() = _state.update { it.copy(mode = LoginMode.PageIntro) }

    /** The browser or the login page reached the redirect URI. */
    fun onCallback(request: PkceRequest, url: String) {
        // The request this code belongs to, which may be an earlier one than the page's.
        val state = url.toHttpUrlOrNull()?.queryParameter("state")
        val owner = state?.let { requests[it] } ?: request
        LoginLog.i("callback: ${LoginLog.redact(url)}, " + if (owner === request) "current request" else "earlier request")
        when (val result = owner.parseCallback(url)) {
            is PkceRequest.CallbackResult.Error -> {
                LoginLog.w("callback: ${result.error}")
                if (result.error == "access_denied") {
                    _state.update { it.copy(mode = LoginMode.PageIntro, message = R.string.login_denied) }
                } else {
                    fallBack(R.string.login_failed, result.error)
                }
            }
            is PkceRequest.CallbackResult.Code -> {
                _state.update { it.copy(mode = LoginMode.Exchanging, message = null, detail = null) }
                viewModelScope.launch {
                    runCatching { api.exchangeCode(result.code, owner.codeVerifier, PkceRequest.REDIRECT_URI) }
                        .onSuccess {
                            LoginLog.i("token exchange: signed in")
                            session.signIn(it)
                        }
                        .onFailure {
                            LoginLog.w("token exchange failed", it)
                            fallBack(R.string.login_failed, LoginLog.describe(it))
                        }
                }
            }
        }
    }

    private suspend fun pkceRequest(): PkceRequest? {
        val config = runCatching { api.config() }.getOrElse { error ->
            LoginLog.w("sign-in setup failed", error)
            _state.update { it.copy(mode = LoginMode.PageIntro, message = R.string.login_failed, detail = LoginLog.describe(error)) }
            return null
        }
        return PkceRequest.create(config.authorizationEndpoint, graph.clientId).also { requests[it.state] = it }
    }

    private companion object {
        const val BROWSER_TIMEOUT_MILLIS = 5 * 60 * 1000L // As long as desktop waits.
        const val MAX_RESTARTS = 2
    }
}

/** Text shown on screen as the place to enter the code. */
internal fun app.popcorntime.tv.auth.DeviceCode.displayUri(): String =
    verificationUri.removePrefix("https://").removePrefix("http://")
