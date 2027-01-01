package io.github.qqfilegrabber.core

import java.util.Base64

/**
 * 筛选方案口令（v1.3.2）：把整页筛选条件（[FilterDraft]）编成一段可复制/粘贴的文本口令，
 * 发给别人或存到别的设备都能一键还原整套筛选条件。
 * 格式：`QQFG1:` + URL 安全 Base64（不带 `=` 补位）的 [FilterDraft.encode] 文本；解析时忽略空白/换行。
 * 纯 Kotlin 逻辑（java.util.Base64 在 Android API 26+ 可用，本模块 minSdk 29）。
 */
object FilterCodec {
    const val PREFIX = "QQFG1:"

    fun encode(draft: FilterDraft): String {
        val raw = draft.encode().toByteArray(Charsets.UTF_8)
        val body = Base64.getUrlEncoder().withoutPadding().encodeToString(raw)
        return PREFIX + body
    }

    /** 解析口令；前缀不对、Base64 坏了、解出来不是筛选草稿内容都返回 null（不抛异常）。 */
    fun decode(code: String): FilterDraft? {
        val s = code.trim()
        if (!s.startsWith(PREFIX)) return null
        val body = s.substring(PREFIX.length).filterNot { it.isWhitespace() }
        if (body.isEmpty()) return null
        return runCatching {
            val bytes = Base64.getUrlDecoder().decode(body)
            val raw = String(bytes, Charsets.UTF_8)
            // FilterDraft.encode 永远会写 types= 这一行；没有说明不是筛选口令解出来的内容
            if (!raw.contains("types=")) return null
            FilterDraft.decode(raw)
        }.getOrNull()
    }
}
