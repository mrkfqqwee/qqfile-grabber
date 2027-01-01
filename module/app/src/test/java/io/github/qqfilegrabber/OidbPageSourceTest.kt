package io.github.qqfilegrabber

import io.github.qqfilegrabber.core.ListPage
import io.github.qqfilegrabber.core.ListPageResult
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * OidbPageSource 的翻页状态机测试（v1.0.7 新增）：
 * 用注入的假 fetch 模拟「第 2 页瞬时失败」，验证同页重试时仍带着原来的组合和 context，
 * 不会因为一次超时就把翻页上下文丢掉导致漏文件。
 */
class OidbPageSourceTest {

    private class Call(
        val folderId: String,
        val startIndex: Int,
        val ctx: ByteArray,
        val combos: List<Pair<Int, Int>>,
        val trustFirst: Boolean,
    )

    private fun hit(combo: Pair<Int, Int>, next: Int, ctx: ByteArray, isEnd: Boolean = false) =
        GroupFileApi.PageHit(combo, ListPage(emptyList(), isEnd, next), ctx)

    @Test
    fun retryAfterTransientFailure_keepsComboAndContext() {
        val calls = ArrayList<Call>()
        var page1Attempts = 0
        val src = OidbPageSource { folderId, startIndex, _, ctx, combos, trustFirst ->
            calls.add(Call(folderId, startIndex, ctx, combos, trustFirst))
            when {
                startIndex == 0 -> hit(3 to 3, 100, byteArrayOf(1, 2), isEnd = false)
                page1Attempts++ == 0 -> null // 第 2 页第一次失败
                else -> hit(3 to 3, 200, byteArrayOf(3), isEnd = false)
            }
        }
        assertTrue(src.listPage("/", 0, 100) is ListPageResult.Ok)
        assertTrue(src.listPage("/", 100, 100) is ListPageResult.Error)
        // 失败的那次调用：沿用组合 (3,3)、带 context [1,2]
        assertEquals(listOf(3 to 3), calls[1].combos)
        assertArrayEquals(byteArrayOf(1, 2), calls[1].ctx)
        // ScanEngine 的同页重试：仍然是 (3,3) + context [1,2]，没丢
        val retry = src.listPage("/", 100, 100)
        assertTrue(retry is ListPageResult.Ok)
        assertEquals(3, calls.size)
        assertEquals(listOf(3 to 3), calls[2].combos)
        assertArrayEquals(byteArrayOf(1, 2), calls[2].ctx)
        assertEquals(100, calls[2].startIndex)
        assertEquals(200, (retry as ListPageResult.Ok).page.nextIndex)
    }

    @Test
    fun secondConsecutiveFailure_resetsToAllCombosAndEmptyContext() {
        val calls = ArrayList<Call>()
        val src = OidbPageSource { _, startIndex, _, ctx, combos, trustFirst ->
            calls.add(Call("d", startIndex, ctx, combos, trustFirst))
            if (startIndex == 0) hit(0 to 0, 50, byteArrayOf(9))
            else null
        }
        assertTrue(src.listPage("d", 0, 100) is ListPageResult.Ok)
        assertTrue(src.listPage("d", 50, 100) is ListPageResult.Error) // 第一次失败：保留组合与 context
        assertTrue(src.listPage("d", 50, 100) is ListPageResult.Error) // 重试仍失败：清空状态
        // 之后再调用（同一页）：从头开始，hint(0,0) 排第一 + 其余全部组合，ctx 为空，trustFirst=true
        src.listPage("d", 50, 100)
        val c = calls[3]
        assertEquals(GroupFileApi.COMBOS.size, c.combos.size)
        assertEquals(0 to 0, c.combos.first())
        assertEquals(0, c.ctx.size)
        assertTrue(c.trustFirst)
    }

    @Test
    fun switchingFolder_resetsComboAndContext() {
        val calls = ArrayList<Call>()
        val src = OidbPageSource { _, startIndex, _, ctx, combos, _ ->
            calls.add(Call("?", startIndex, ctx, combos, false))
            hit(combos.first(), 100, byteArrayOf(5))
        }
        src.listPage("/", 0, 100)
        src.listPage("/", 100, 100)
        assertEquals(1, calls[1].combos.size) // 同目录第 2 页只用已选中的组合
        assertEquals(1, calls[1].ctx.size)
        src.listPage("d1", 0, 100)
        assertEquals(GroupFileApi.COMBOS.size, calls[2].combos.size) // 换目录：重新试全部组合
        assertEquals(0, calls[2].ctx.size)
    }
}
