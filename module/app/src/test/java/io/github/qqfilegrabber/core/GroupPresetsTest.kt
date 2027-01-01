package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupPresetsTest {

    @Test
    fun serializeParse_roundTrip() {
        val list = listOf(
            GroupPreset("资料群", listOf(10001L, 10002L)),
            GroupPreset("学习小组", listOf(20001L)),
        )
        val back = GroupPresets.parse(GroupPresets.serialize(list))
        assertEquals(list, back)
        assertEquals("资料群|10001,10002\n学习小组|20001\n", GroupPresets.serialize(list))
    }

    @Test
    fun parse_toleratesBadLinesDedupesAndCaps() {
        assertTrue(GroupPresets.parse(null).isEmpty())
        assertTrue(GroupPresets.parse("").isEmpty())
        val raw = "\n|123\n没分隔符\n空群号|\n坏群号|abc,0,-5\n好群| 1, 1 ,2,abc,-1\n好群|9\n"
        assertEquals(listOf(GroupPreset("好群", listOf(1L, 2L))), GroupPresets.parse(raw))

        // 超过 MAX_COUNT 组只留前 MAX_COUNT 组
        val many = (1..15).joinToString("\n") { "组$it|${1000 + it}" }
        val parsed = GroupPresets.parse(many)
        assertEquals(GroupPresets.MAX_COUNT, parsed.size)
        assertEquals("组1", parsed.first().name)
        assertEquals("组10", parsed.last().name)
    }

    @Test
    fun upsert_overwritesMovesFrontCleansAndCaps() {
        val a = GroupPreset("A", listOf(1L))
        val b = GroupPreset("B", listOf(2L))
        var list = GroupPresets.upsert(emptyList(), a)
        list = GroupPresets.upsert(list, b)
        // 同名覆盖：移到最前，旧的不留
        list = GroupPresets.upsert(list, GroupPreset("A", listOf(3L, 3L, 4L)))
        assertEquals(listOf(GroupPreset("A", listOf(3L, 4L)), GroupPreset("B", listOf(2L))), list)
        // 空名字 / 没有有效群号：忽略
        assertEquals(list, GroupPresets.upsert(list, GroupPreset("  ", listOf(9L))))
        assertEquals(list, GroupPresets.upsert(list, GroupPreset("C", listOf(0L, -3L))))
        // 名字清洗：竖线变空格、太长截断
        val cleaned = GroupPresets.upsert(emptyList(), GroupPreset("  a|b\nc  ", listOf(7L)))
        assertEquals("a b c", cleaned.first().name)
        assertEquals(24, GroupPresets.cleanName("长".repeat(40)).length)
        // 超出上限丢最旧的
        var capped = emptyList<GroupPreset>()
        for (i in 1..12) capped = GroupPresets.upsert(capped, GroupPreset("G$i", listOf(i.toLong())))
        assertEquals(GroupPresets.MAX_COUNT, capped.size)
        assertEquals("G12", capped.first().name)
        assertNull(GroupPresets.find(capped, "G1"))
    }

    @Test
    fun removeAndFind() {
        val list = listOf(GroupPreset("A", listOf(1L)), GroupPreset("B", listOf(2L)))
        assertEquals(listOf(GroupPreset("B", listOf(2L))), GroupPresets.remove(list, " A "))
        assertEquals(list.size, GroupPresets.remove(list, "不存在").size)
        assertEquals(GroupPreset("B", listOf(2L)), GroupPresets.find(list, "B "))
        assertNull(GroupPresets.find(list, "C"))
    }
}
