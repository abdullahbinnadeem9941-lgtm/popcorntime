package app.popcorntime.tv.ui.login

import app.popcorntime.tv.auth.LoginLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.InputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URLDecoder
import java.security.SecureRandom
import java.util.Base64

/** What the phone sent: the email to sign in with, or the one-time code from it. */
sealed interface PhoneEntry {
    data class Email(val email: String) : PhoneEntry
    data class Code(val code: String) : PhoneEntry
}

/** The words on the phone's page, in the app's language. */
data class PhonePageText(
    val title: String,
    val email: String,
    val code: String,
    val send: String,
    val sent: String,
    val failed: String,
)

/**
 * Typing on a TV is slow, so while the login page is open the TV serves a small page on the
 * local network: the QR code beside the login page opens it on a phone, where the email and
 * then the code from it are typed, and the TV fills them into the login page.
 *
 * Only someone with the QR code's link can use it: every path needs its random token. It takes
 * nothing but an email and a short code, and stops with the login page.
 */
class PhoneEntryServer(
    private val text: PhonePageText,
    private val onEntry: (PhoneEntry) -> Unit,
    random: SecureRandom = SecureRandom(),
    /** Where the phone reaches the TV. Tests use the loopback address. */
    private val address: () -> Inet4Address? = ::localAddress,
) {
    private val token = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(16).also(random::nextBytes))
    private var server: ServerSocket? = null
    private var job: Job? = null

    /** Starts serving and returns the link for the QR code, or null with no local network. */
    fun start(scope: CoroutineScope): String? {
        val address = address() ?: return null
        val socket = runCatching { ServerSocket().apply { bind(InetSocketAddress(0)); soTimeout = 500 } }.getOrElse {
            LoginLog.w("phone entry: can't listen", it)
            return null
        }
        server = socket
        job = scope.launch(Dispatchers.IO) {
            while (isActive) {
                try {
                    socket.accept().use(::answer)
                } catch (e: SocketTimeoutException) {
                    // Wake up to notice the login page closing.
                } catch (e: Exception) {
                    if (socket.isClosed) break
                    LoginLog.w("phone entry: request failed", e)
                }
            }
        }
        LoginLog.i("phone entry: serving on the local network")
        return "http://${address.hostAddress}:${socket.localPort}/$token"
    }

    fun stop() {
        job?.cancel()
        runCatching { server?.close() }
        server = null
    }

    private fun answer(socket: Socket) {
        socket.soTimeout = 5_000
        val input = BufferedInputStream(socket.getInputStream())
        val requestLine = readLine(input) ?: return
        val (method, path) = requestLine.split(" ").let { (it.getOrNull(0) ?: "") to (it.getOrNull(1) ?: "") }
        var length = 0
        while (true) {
            val header = readLine(input) ?: return
            if (header.isEmpty()) break
            if (header.startsWith("content-length:", ignoreCase = true)) {
                length = header.substringAfter(':').trim().toIntOrNull() ?: 0
            }
        }
        val out = socket.getOutputStream()
        fun respond(status: String, type: String, body: String) {
            val bytes = body.toByteArray()
            out.write(
                ("HTTP/1.1 $status\r\nContent-Type: $type; charset=utf-8\r\nContent-Length: ${bytes.size}\r\n" +
                    "Cache-Control: no-store\r\nConnection: close\r\n\r\n").toByteArray(),
            )
            out.write(bytes)
            out.flush()
        }
        val base = "/$token"
        when {
            method == "GET" && (path == base || path == "$base/") -> respond("200 OK", "text/html", page())
            method == "POST" && (path == "$base/email" || path == "$base/code") && length in 1..MAX_BODY -> {
                val value = form(readBody(input, length))["value"].orEmpty().trim()
                val entry = if (path.endsWith("/email")) {
                    value.takeIf(::isEmail)?.let { PhoneEntry.Email(it) }
                } else {
                    value.filter(Char::isDigit).takeIf { it.length in 4..10 }?.let { PhoneEntry.Code(it) }
                }
                if (entry == null) {
                    respond("400 Bad Request", "text/plain", "")
                } else {
                    LoginLog.i("phone entry: got the ${if (entry is PhoneEntry.Email) "email" else "code"}")
                    onEntry(entry)
                    respond("204 No Content", "text/plain", "")
                }
            }
            else -> respond("404 Not Found", "text/plain", "")
        }
    }

    private fun page(): String {
        fun h(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
        return """<!doctype html><html><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><title>${h(text.title)}</title>
<style>body{margin:0;font:17px/1.4 system-ui,sans-serif;background:#0F0F12;color:#EDEDEF;padding:24px}
h1{font-size:22px;margin:0 0 20px}form{margin:0 0 28px}label{display:block;margin:0 0 6px;color:#B5B5BD}
input{box-sizing:border-box;width:100%;font-size:20px;padding:12px;border-radius:8px;border:1px solid #3A3A42;background:#1A1A1F;color:#EDEDEF}
button{margin-top:10px;width:100%;font-size:18px;padding:12px;border:0;border-radius:8px;background:#E5484D;color:#fff}
p.s{min-height:1.4em;margin:8px 0 0;color:#B5B5BD}</style></head><body>
<h1>${h(text.title)}</h1>
<form data-kind="email"><label for="e">${h(text.email)}</label>
<input id="e" name="value" type="email" autocomplete="email" required><button>${h(text.send)}</button><p class="s"></p></form>
<form data-kind="code"><label for="c">${h(text.code)}</label>
<input id="c" name="value" inputmode="numeric" autocomplete="one-time-code" pattern="[0-9]*" required><button>${h(text.send)}</button><p class="s"></p></form>
<script>document.querySelectorAll('form').forEach(function(f){f.addEventListener('submit',function(e){e.preventDefault();
var s=f.querySelector('.s');fetch(location.pathname.replace(/\/$/,'')+'/'+f.dataset.kind,{method:'POST',
headers:{'Content-Type':'application/x-www-form-urlencoded'},body:'value='+encodeURIComponent(f.querySelector('input').value)})
.then(function(r){s.textContent=r.ok?${jsString(text.sent)}:${jsString(text.failed)}}).catch(function(){s.textContent=${jsString(text.failed)}})})})</script>
</body></html>"""
    }

    companion object {
        private const val MAX_BODY = 1024

        internal fun isEmail(value: String): Boolean =
            value.length in 3..254 && value.count { it == '@' } == 1 && '.' in value.substringAfter('@') && value.none(Char::isWhitespace)

        internal fun form(body: String): Map<String, String> = body.split('&').mapNotNull { pair ->
            val key = pair.substringBefore('=', "")
            if (key.isEmpty()) null else URLDecoder.decode(key, "UTF-8") to URLDecoder.decode(pair.substringAfter('='), "UTF-8")
        }.toMap()

        /** [s] as a JavaScript string literal, safe inside a script tag. */
        internal fun jsString(s: String): String = buildString {
            append('"')
            for (c in s) {
                when {
                    c == '"' || c == '\\' -> append('\\').append(c)
                    c == '<' || c == '>' || c == '&' || c < ' ' || c == '\u2028' || c == '\u2029' ->
                        append("\\u%04x".format(c.code))
                    else -> append(c)
                }
            }
            append('"')
        }

        /** The TV's address on the local network (Wi-Fi or Ethernet), for the phone to reach. */
        internal fun localAddress(): Inet4Address? = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback && !it.isVirtual }
                .sortedBy { if (it.name.startsWith("wlan") || it.name.startsWith("eth")) 0 else 1 }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .firstOrNull { it.isSiteLocalAddress }
        }.getOrNull()

        private fun readBody(input: InputStream, length: Int): String {
            val bytes = ByteArray(length)
            var read = 0
            while (read < length) {
                val n = input.read(bytes, read, length - read)
                if (n < 0) break
                read += n
            }
            return String(bytes, 0, read)
        }

        private fun readLine(input: InputStream): String? {
            val line = StringBuilder()
            while (line.length < 8_192) {
                val c = input.read()
                if (c == -1) return if (line.isEmpty()) null else line.toString()
                if (c == '\n'.code) return line.toString().trimEnd('\r')
                line.append(c.toChar())
            }
            return null
        }
    }
}
