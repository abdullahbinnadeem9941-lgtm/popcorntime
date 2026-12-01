package app.popcorntime.tv.data

import app.popcorntime.tv.data.api.Images
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ImagesTest {
    @Test
    fun `takes the ID out of the API's image path`() {
        // What the API returns for poster, backdrop and logo.
        assertEquals("https://img.popcorntime.app/o/gzhirD3FHmsg52OGuO6y@300.webp", Images.card("/gzhirD3FHmsg52OGuO6y.jpg"))
        assertEquals("https://img.popcorntime.app/o/ePYotl3S69cVzeh3mHkQ@960.webp", Images.backdrop("/ePYotl3S69cVzeh3mHkQ.jpg"))
        assertEquals("https://img.popcorntime.app/o/abc123.webp", Images.logo("/abc123.png"))
    }

    @Test
    fun `accepts a bare ID`() {
        assertEquals("https://img.popcorntime.app/o/abc123@300.webp", Images.card("abc123"))
    }

    @Test
    fun `no image gives no URL`() {
        assertNull(Images.card(null))
        assertNull(Images.card(""))
        assertNull(Images.card("/"))
    }
}
