package io.github.qqfilegrabber.core

/** 一组命名保存的常用群（v1.3.0）：名字 + 群号列表。 */
data class GroupPreset(val name: String, val codes: List<Long>)

/**
 * 「常用群组」：把当前勾选的一批群起名存下来，下次点一下一键勾上那些群（长按删除）。
 * 存 App 自己的 SharedPreferences（[PREFS_KEY]），文本格式：一行一个 `名字|群号,群号,...`。
 * 名字里的 `|` / 换行会被清洗成空格；群号只保留正整数、去重、保序。
 */
object GroupPresets {
    const val MAX_COUNT = 10
    const val PREFS_KEY = "group_presets"
    private const val NAME_MAX = 24
    private const val SEP = "|"

    /** 预设名清洗：换行和 `|` 变空格、去首尾空白、最长 24 字。 */
    fun cleanName(raw: String): String =
        raw.replace('\n', ' ').replace('\r', ' ').replace('|', ' ').trim().take(NAME_MAX)

    private fun cleanCodes(codes: List<Long>): List<Long> = codes.filter { it > 0L }.distinct()

    fun serialize(list: List<GroupPreset>): String = buildString {
        for (p in list) {
            val n = cleanName(p.name)
            val cs = cleanCodes(p.codes)
            if (n.isEmpty() || cs.isEmpty()) continue
            append(n).append(SEP).append(cs.joinToString(",")).append('\n')
        }
    }

    /** 容错解析：空串/null 返回空列表；坏行（没分隔符 / 名字空 / 没群号）直接忽略；最多 [MAX_COUNT] 组。 */
    fun parse(raw: String?): List<GroupPreset> {
        if (raw.isNullOrBlank()) return emptyList()
        val out = ArrayList<GroupPreset>()
        for (line in raw.split('\n', '\r')) {
            val idx = line.indexOf(SEP)
            if (idx <= 0) continue
            val name = cleanName(line.substring(0, idx))
            if (name.isEmpty()) continue
            val codes = line.substring(idx + SEP.length)
                .split(',', '，', ' ', '\t')
                .mapNotNull { it.trim().toLongOrNull() }
                .filter { it > 0L }
                .distinct()
            if (codes.isEmpty()) continue
            if (out.any { it.name == name }) continue
            out.add(GroupPreset(name, codes))
            if (out.size >= MAX_COUNT) break
        }
        return out
    }

    /** 新增或同名覆盖（覆盖时移到最前）；空名字或没有群号则原样返回；最多 [MAX_COUNT] 组，超了丢最旧的。 */
    fun upsert(list: List<GroupPreset>, preset: GroupPreset): List<GroupPreset> {
        val n = cleanName(preset.name)
        val cs = cleanCodes(preset.codes)
        if (n.isEmpty() || cs.isEmpty()) return list
        val out = ArrayList<GroupPreset>()
        out.add(GroupPreset(n, cs))
        for (p in list) if (cleanName(p.name) != n) out.add(p)
        return out.take(MAX_COUNT)
    }

    fun remove(list: List<GroupPreset>, name: String): List<GroupPreset> =
        list.filter { cleanName(it.name) != cleanName(name) }

    fun find(list: List<GroupPreset>, name: String): GroupPreset? =
        list.firstOrNull { cleanName(it.name) == cleanName(name) }
}
