package io.github.qqfilegrabber.core

/** 一套命名保存的筛选条件预设（v1.0.8）。 */
data class FilterPreset(val name: String, val draft: FilterDraft)

/**
 * 「常用筛选预设」：把整页筛选条件起名存下来，下次一键套用。
 * 存 App 自己的 SharedPreferences（[PREFS_KEY]），文本格式：每条预设 = 一行 `P 名字` + 一段 [FilterDraft.encode] 内容。
 */
object FilterPresets {
    const val MAX_COUNT = 10
    const val PREFS_KEY = "filter_presets"
    private const val HEADER = "P "
    private const val NAME_MAX = 24

    /** 预设名清洗：换行变空格、去首尾空白、最长 24 字。 */
    fun cleanName(raw: String): String = raw.replace('\n', ' ').replace('\r', ' ').trim().take(NAME_MAX)

    fun serialize(list: List<FilterPreset>): String = buildString {
        for (p in list) {
            append(HEADER).append(cleanName(p.name)).append('\n')
            append(p.draft.encode())
        }
    }

    /** 容错解析：空串/null 返回空列表；第一条 `P ` 之前的内容、空名字的预设、坏草稿行都会被忽略/回退默认值。 */
    fun parse(raw: String?): List<FilterPreset> {
        if (raw.isNullOrBlank()) return emptyList()
        val out = ArrayList<FilterPreset>()
        var name: String? = null
        val buf = StringBuilder()
        fun flush() {
            val n = name ?: return
            if (n.isNotBlank()) out.add(FilterPreset(n, FilterDraft.decode(buf.toString())))
            buf.setLength(0)
        }
        for (ln in raw.split('\n')) {
            val line = ln.trimEnd('\r')
            if (line.startsWith(HEADER)) {
                flush()
                name = cleanName(line.substring(HEADER.length))
            } else if (name != null) {
                buf.append(line).append('\n')
            }
        }
        flush()
        return out.take(MAX_COUNT)
    }

    /** 新增或同名覆盖（覆盖时移到最前）；最多 [MAX_COUNT] 套，超了丢最旧的；空名字忽略。 */
    fun upsert(list: List<FilterPreset>, preset: FilterPreset): List<FilterPreset> {
        val n = cleanName(preset.name)
        if (n.isEmpty()) return list
        val out = ArrayList<FilterPreset>()
        out.add(FilterPreset(n, preset.draft))
        for (p in list) if (p.name != n) out.add(p)
        return out.take(MAX_COUNT)
    }

    fun remove(list: List<FilterPreset>, name: String): List<FilterPreset> = list.filter { it.name != cleanName(name) }

    fun find(list: List<FilterPreset>, name: String): FilterPreset? = list.firstOrNull { it.name == cleanName(name) }
}
