package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 本次扫描和上一次成功扫描的差别（v1.3.4）：
 * - added：上次没有、这次新命中的文件
 * - removed：上次有、这次没命中的文件
 * - changed：两次都命中、但大小变了的文件（含变化前后）
 * 身份优先用 fileId；老数据没有 fileId 时退回「群号 + 目录 + 文件名」。
 * 列表顺序：added / changed 按本次命中顺序，removed 按上次命中顺序。
 */
data class ScanDelta(
    val added: List<MatchEntry> = emptyList(),
    val removed: List<MatchEntry> = emptyList(),
    val changed: List<Changed> = emptyList(),
) {
    data class Changed(val before: MatchEntry, val after: MatchEntry)

    fun hasChanges(): Boolean = added.isNotEmpty() || removed.isNotEmpty() || changed.isNotEmpty()

    fun summary(): String = "较上次扫描：新增 ${added.size} · 消失 ${removed.size} · 大小变化 ${changed.size}"

    companion object {
        /** v1.4.2「只抓较上次扫描新增」：只保留本次相比上次新增的命中，顺序按本次命中顺序（身份规则同 [compare]）。 */
        fun keepAdded(previous: List<MatchEntry>, current: List<MatchEntry>): List<MatchEntry> =
            compare(previous, current).added

        private fun idOf(m: MatchEntry): String =
            if (m.fileId.isNotBlank()) {
                "id:" + m.fileId.trim()
            } else {
                // v1.3.5 修复：路径 / 文件名带竖线时原来的 `群号|目录|文件名` 会拼出相同 key，
                // 用长度前缀把三段隔开；小写也固定用 Locale.ROOT，避免系统语言影响 key。
                val n = m.name.lowercase(Locale.ROOT)
                "k:${m.groupCode}|${m.folderPath.length}:${m.folderPath}|${n.length}:$n"
            }

        fun compare(previous: List<MatchEntry>, current: List<MatchEntry>): ScanDelta {
            val prevMap = LinkedHashMap<String, MatchEntry>()
            for (m in previous) prevMap.putIfAbsent(idOf(m), m)
            val curMap = LinkedHashMap<String, MatchEntry>()
            for (m in current) curMap.putIfAbsent(idOf(m), m)

            val added = ArrayList<MatchEntry>()
            val changed = ArrayList<Changed>()
            for (m in current) {
                val key = idOf(m)
                val old = prevMap[key]
                if (old == null) {
                    if (curMap[key] === m) added.add(m)
                } else if (old.size != m.size) {
                    if (curMap[key] === m) changed.add(Changed(old, m))
                }
            }
            val removed = ArrayList<MatchEntry>()
            for (m in previous) {
                val key = idOf(m)
                if (prevMap[key] === m && !curMap.containsKey(key)) removed.add(m)
            }
            return ScanDelta(added = added, removed = removed, changed = changed)
        }
    }
}
