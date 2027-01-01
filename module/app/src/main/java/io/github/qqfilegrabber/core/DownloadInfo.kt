package io.github.qqfilegrabber.core

import java.util.Locale

/** 一个可尝试的下载地址（URL + 请求头）。 */
data class DownloadSource(val url: String, val headers: Map<String, String>)

/**
 * OIDB 0x6d6_2 返回的下载信息（纯数据）。
 * URL 拼法与 QQ TroopFileDownloadWorker 一致：
 *   http(s)://<ip|dns>/ftn_handler/<hex(bytes_download_url)>/?fname=<hex(fileId)>
 *   Header: User-Agent: TroopFile, Cookie: FTN5K=<hex(bytes_cookie_val)>
 */
data class DownloadInfo(
    val retCode: Int,
    val retMsg: String = "",
    val downloadIp: String = "",
    val downloadDns: String = "",
    val downloadDnsHttps: String = "",
    val downloadUrlHex: String = "",
    val cookieHex: String = "",
    val saveFileName: String = "",
    val md5Hex: String = "",
) {
    /** 按「ip http → dns http → dnsHttps → dns https」的顺序给出候选地址。 */
    fun sources(fileId: String): List<DownloadSource> {
        if (downloadUrlHex.isBlank()) return emptyList()
        val fname = hexLower(fileId)
        val headers = LinkedHashMap<String, String>()
        headers["User-Agent"] = "TroopFile"
        headers["Accept-Encoding"] = "identity"
        if (cookieHex.isNotBlank()) headers["Cookie"] = "FTN5K=$cookieHex"
        val out = ArrayList<DownloadSource>()
        fun add(scheme: String, host: String) {
            val h = host.trim()
            if (h.isEmpty()) return
            out.add(DownloadSource("$scheme://$h/ftn_handler/$downloadUrlHex/?fname=$fname", headers))
        }
        add("http", downloadIp)
        add("http", downloadDns)
        add("https", downloadDnsHttps)
        add("https", downloadDns)
        return out.distinctBy { it.url }
    }
}

/** 字节数组 → 小写十六进制。 */
fun hexLower(bytes: ByteArray): String {
    val sb = StringBuilder(bytes.size * 2)
    for (b in bytes) sb.append(String.format(Locale.US, "%02x", b.toInt() and 0xFF))
    return sb.toString()
}

/** 字符串（UTF-8）→ 小写十六进制。 */
fun hexLower(text: String): String = hexLower(text.toByteArray(Charsets.UTF_8))
