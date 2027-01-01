package io.github.qqfilegrabber.core

import java.io.File
import java.security.MessageDigest

/** MD5 校验工具（v1.3.4）：下载到 .part 后、发布为最终文件前核对群文件自带的 MD5。 */
object Md5Util {
    private val HEX = "0123456789abcdef".toCharArray()

    fun hex(bytes: ByteArray): String {
        val md = MessageDigest.getInstance("MD5")
        val d = md.digest(bytes)
        val out = CharArray(d.size * 2)
        for (i in d.indices) {
            val v = d[i].toInt() and 0xFF
            out[i * 2] = HEX[v ushr 4]
            out[i * 2 + 1] = HEX[v and 0x0F]
        }
        return String(out)
    }

    /** 文件 MD5 十六进制小写；文件读不到返回 null。 */
    fun hexOfFile(file: File): String? = try {
        val md = MessageDigest.getInstance("MD5")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        val d = md.digest()
        val out = CharArray(d.size * 2)
        for (i in d.indices) {
            val v = d[i].toInt() and 0xFF
            out[i * 2] = HEX[v ushr 4]
            out[i * 2 + 1] = HEX[v and 0x0F]
        }
        String(out)
    } catch (_: Throwable) {
        null
    }

    /** 十六进制比较（忽略大小写和首尾空白）；expected 为空返回 false（调用方应先判空）。 */
    fun matches(actualHex: String?, expectedHex: String): Boolean {
        val a = actualHex?.trim()?.lowercase() ?: return false
        val e = expectedHex.trim().lowercase()
        return e.isNotEmpty() && a == e
    }
}
