package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadInfoTest {

    private fun info(
        ip: String = "",
        dns: String = "",
        https: String = "",
        urlHex: String = "deadbeef",
        cookie: String = "cafe",
    ) = DownloadInfo(
        retCode = 0,
        downloadIp = ip,
        downloadDns = dns,
        downloadDnsHttps = https,
        downloadUrlHex = urlHex,
        cookieHex = cookie,
    )

    @Test
    fun sources_orderIsIpHttpThenDnsHttpThenHttpsThenDnsHttps() {
        val s = info(ip = "10.0.0.1:8080", dns = "dns.example.com", https = "httpsdns.example.com").sources("fileid123")
        assertEquals(4, s.size)
        assertTrue(s[0].url.startsWith("http://10.0.0.1:8080/ftn_handler/deadbeef/?fname="))
        assertTrue(s[1].url.startsWith("http://dns.example.com/ftn_handler/deadbeef/?fname="))
        assertTrue(s[2].url.startsWith("https://httpsdns.example.com/ftn_handler/deadbeef/?fname="))
        assertTrue(s[3].url.startsWith("https://dns.example.com/ftn_handler/deadbeef/?fname="))
    }

    @Test
    fun fname_isHexOfFileIdUtf8() {
        val s = info(ip = "1.2.3.4").sources("abc")
        assertEquals("http://1.2.3.4/ftn_handler/deadbeef/?fname=${hexLower("abc")}", s[0].url)
        assertEquals("616263", hexLower("abc"))
    }

    @Test
    fun headers_containTroopFileUaAndCookie() {
        val s = info(ip = "1.2.3.4").sources("f")
        val h = s[0].headers
        assertEquals("TroopFile", h["User-Agent"])
        assertEquals("FTN5K=cafe", h["Cookie"])
        assertEquals("identity", h["Accept-Encoding"])
    }

    @Test
    fun blankUrl_returnsNoSources() {
        assertTrue(info(ip = "1.2.3.4", urlHex = "").sources("f").isEmpty())
        assertTrue(info().sources("f").isEmpty())
    }

    @Test
    fun noCookieOmitsCookieHeader() {
        val s = info(ip = "1.2.3.4", cookie = "").sources("f")
        assertTrue(!s[0].headers.containsKey("Cookie"))
    }

    @Test
    fun duplicateHosts_areDeduplicated() {
        // 同一个 host 同时作为 ip 和 dns 时：http 只保留一条、https 只保留一条
        val s = info(ip = "same.host", dns = "same.host").sources("f")
        assertEquals(2, s.size)
        assertEquals("http://same.host/ftn_handler/deadbeef/?fname=66", s[0].url)
        assertEquals("https://same.host/ftn_handler/deadbeef/?fname=66", s[1].url)
        assertEquals(s.size, s.map { it.url }.distinct().size)
    }

    @Test
    fun hexLower_handlesBytesAndSignedValues() {
        assertEquals("00ff7f80", hexLower(byteArrayOf(0x00, 0xFF.toByte(), 0x7F, 0x80.toByte())))
    }
}
