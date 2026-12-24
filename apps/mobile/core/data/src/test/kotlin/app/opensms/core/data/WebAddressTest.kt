package app.opensms.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WebAddressTest {
    @Test
    fun `only complete addresses without ambiguity are valid`() {
        listOf(
            "https://example.com",
            "HTTPS://example.com/",
            "https://example.com:8443/sms?token=a%2Fb",
            "http://192.168.1.10:3000/hooks",
            "http://[fd00::1]/hooks",
        ).forEach { assertEquals(it, WebAddress.parse(it).toString()) }

        listOf(
            "",
            "example.com",
            "https://",
            "https:/example.com",
            "ftp://example.com",
            "file:///data",
            "https://user@example.com",
            "https://user:password@example.com",
            "https://example.com/#part",
            "https://example.com:99999/",
            "https://example.com:0/",
            "https://example.com/a b",
            "https://example.com\\@other.com",
            "https://example.com/sms/../admin",
            "https://example.com/sms/..",
            "https://example.com/sms/%2e%2e/admin",
            "https://example.com/sms%2Fadmin",
            "https://example.com//sms",
            "https://example.com/" + "a".repeat(WebAddress.MAX_LENGTH),
        ).forEach { assertNull(it, WebAddress.parse(it)) }
    }

    @Test
    fun `an address covers itself and what is inside it`() {
        val base = checkNotNull(WebAddress.parse("https://example.com/sms"))

        listOf(
            "https://example.com/sms",
            "https://EXAMPLE.com:443/sms/",
            "https://example.com/sms/orders/1?a=b",
            "https://example.com/sms?order=1",
        ).forEach { assertEquals(it, true, WebAddress.parse(it)?.let(base::covers)) }
        listOf(
            "http://example.com/sms",
            "https://example.com:8443/sms",
            "https://example.com/smsother",
            "https://example.com/",
            "https://example.com.other.com/sms",
            "https://sub.example.com/sms",
        ).forEach { assertEquals(it, false, WebAddress.parse(it)?.let(base::covers)) }
        assertEquals(true, WebAddress.parse("https://example.com")?.covers(base))
    }

    @Test
    fun `the parts are the ones that the connection needs`() {
        val address = checkNotNull(WebAddress.parse("http://example.com?a=%20"))

        assertEquals(listOf(false, "example.com", 80, "/?a=%20"), address.run { listOf(secure, host, port, file) })
        assertEquals(443, WebAddress.parse("https://example.com/")?.port)
    }
}
