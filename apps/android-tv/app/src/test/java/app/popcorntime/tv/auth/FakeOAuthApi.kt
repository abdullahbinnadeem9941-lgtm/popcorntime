package app.popcorntime.tv.auth

import java.util.concurrent.atomic.AtomicInteger

class FakeOAuthApi(
    var deviceCode: DeviceCode = DeviceCode("dev", "ABCD-EFGH", "https://example.test/device", null, expiresIn = 600, interval = 5),
    private val polls: MutableList<PollResult> = mutableListOf(),
    var refreshResult: RefreshResult = RefreshResult.Rejected,
) : OAuthApi {
    val pollCount = AtomicInteger()
    val refreshCount = AtomicInteger()
    var refreshDelay: suspend () -> Unit = {}

    override suspend fun config() = OidcConfig("https://example.test/auth", "https://example.test/token", "https://example.test/device")
    override suspend fun requestDeviceCode() = deviceCode
    override suspend fun pollDeviceToken(deviceCode: String): PollResult {
        pollCount.incrementAndGet()
        return if (polls.isEmpty()) PollResult.Pending else polls.removeAt(0)
    }
    /** The verifiers codes were exchanged with, in order. */
    val exchangedVerifiers = mutableListOf<String>()
    var exchangeError: Exception? = null
    override suspend fun exchangeCode(code: String, codeVerifier: String, redirectUri: String): Tokens {
        exchangedVerifiers += codeVerifier
        exchangeError?.let { throw it }
        return Tokens("a", "r")
    }
    override suspend fun refresh(refreshToken: String): RefreshResult {
        refreshCount.incrementAndGet()
        refreshDelay()
        return refreshResult
    }
}
