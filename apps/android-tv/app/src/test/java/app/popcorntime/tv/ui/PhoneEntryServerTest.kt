package app.popcorntime.tv.ui

import app.popcorntime.tv.ui.login.PhoneEntry
import app.popcorntime.tv.ui.login.PhoneEntryServer
import app.popcorntime.tv.ui.login.PhonePageText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.Proxy
import java.net.URL
import java.util.concurrent.CopyOnWriteArrayList

class PhoneEntryServerTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val entries = CopyOnWriteArrayList<PhoneEntry>()
    private val server = PhoneEntryServer(
        PhonePageText("Sign in on your TV", "Your email", "Code", "Send", "Sent", "Failed"),
        onEntry = { entries += it },
        address = { InetAddress.getByName("127.0.0.1") as Inet4Address },
    )

    @After fun stop() {
        server.stop()
        scope.cancel()
    }

    private fun request(url: String, body: String? = null): Pair<Int, String> {
        val c = URL(url).openConnection(Proxy.NO_PROXY) as HttpURLConnection
        if (body != null) {
            c.requestMethod = "POST"
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            c.outputStream.use { it.write(body.toByteArray()) }
        }
        val code = c.responseCode
        val text = (if (code < 400) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
        return code to text
    }

    @Test
    fun `the phone page sends the email and the code to the TV`() {
        val link = server.start(scope)
        assumeTrue("no local network here", link != null)
        val (status, page) = request(link!!)
        assertEquals(200, status)
        assertTrue("Sign in on your TV" in page)

        assertEquals(204, request("$link/email", "value=someone%40gmail.com").first)
        assertEquals(204, request("$link/code", "value=123+456").first)
        assertEquals(listOf(PhoneEntry.Email("someone@gmail.com"), PhoneEntry.Code("123456")), entries.toList())
    }

    @Test
    fun `without the QR code's token, or with junk, nothing reaches the TV`() {
        val link = server.start(scope)
        assumeTrue("no local network here", link != null)
        val root = link!!.substringBeforeLast('/')
        assertEquals(404, request(root).first)
        assertEquals(404, request("$root/email", "value=someone%40gmail.com").first)
        assertEquals(400, request("$link/email", "value=not-an-email").first)
        assertEquals(400, request("$link/code", "value=12").first)
        assertTrue(entries.isEmpty())
    }

    @Test
    fun `emails are checked loosely`() {
        assertTrue(PhoneEntryServer.isEmail("a@b.co"))
        assertFalse(PhoneEntryServer.isEmail("a b@c.de"))
        assertFalse(PhoneEntryServer.isEmail("a@b"))
        assertFalse(PhoneEntryServer.isEmail("a@@b.c"))
    }
}
