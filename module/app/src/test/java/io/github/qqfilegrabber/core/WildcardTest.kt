package io.github.qqfilegrabber.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WildcardTest {

    @Test
    fun hasWildcard_detectsStarAndQuestionOnly() {
        assertTrue(Wildcard.hasWildcard("*答案*"))
        assertTrue(Wildcard.hasWildcard("第?课"))
        assertFalse(Wildcard.hasWildcard("答案"))
        assertFalse(Wildcard.hasWildcard(""))
    }

    @Test
    fun plainToken_behavesAsContains() {
        assertTrue(Wildcard.matches("高数讲义.pdf", "讲义"))
        assertFalse(Wildcard.matches("高数讲义.pdf", "英语"))
        assertFalse(Wildcard.matches("任意", ""))
    }

    @Test
    fun star_matchesAnyRunOfChars_wholeNameAnchored() {
        assertTrue(Wildcard.matches("2024高数答案.pdf", "*答案*"))
        assertTrue(Wildcard.matches("答案.pdf", "*答案*"))
        assertTrue(Wildcard.matches("abc.pdf", "*.pdf"))
        assertFalse(Wildcard.matches("abc.pdf", "*.docx"))
        assertTrue(Wildcard.matches("abc", "*"))
        // 不带通配符的词仍按「包含」匹配，不会因为开了通配符就变成整名相等
        assertTrue(Wildcard.matches("abc.pdf", "abc"))
        assertFalse(Wildcard.matches("xyz.pdf", "abc"))
    }

    @Test
    fun question_matchesExactlyOneChar() {
        assertTrue(Wildcard.matches("第1课.pdf", "第?课*"))
        assertTrue(Wildcard.matches("第a课", "第?课"))
        assertFalse(Wildcard.matches("第10课.pdf", "第?课*"))
    }

    @Test
    fun regexSpecialChars_areTreatedLiterally() {
        // 文件名里的 . ( ) [ ] + 等都按字面量，不是正则语法
        assertTrue(Wildcard.matches("a(1)+b.pdf", "a(1)+b.pdf"))
        assertTrue(Wildcard.matches("a(1)+b.pdf", "a(1)+*"))
        assertFalse(Wildcard.matches("a1b.pdf", "a(1)+b.pdf"))
        assertTrue(Wildcard.matches("x.y.txt", "x.y.*"))
        assertFalse(Wildcard.matches("xzy.txt", "x.y.*"))
    }

    @Test
    fun toRegex_anchorsWholeName() {
        val re = Wildcard.toRegex("*答案*")
        assertTrue(re.matches("高数答案.pdf"))
        assertFalse(re.matches("高数.pdf"))
    }

    @Test
    fun v173_matches_ignoreCaseToggle() {
        // 默认忽略大小写保持旧行为
        assertTrue(Wildcard.matches("A.PDF", "*.pdf"))
        assertTrue(Wildcard.matches("Report.PDF", "report"))
        // ignoreCase = false：普通包含和通配符都区分大小写
        assertTrue(Wildcard.matches("A.PDF", "*.PDF", ignoreCase = false))
        assertFalse(Wildcard.matches("A.PDF", "*.pdf", ignoreCase = false))
        assertFalse(Wildcard.matches("Report.PDF", "report", ignoreCase = false))
        assertTrue(Wildcard.matches("Report.PDF", "Report", ignoreCase = false))
        // 空词永远不命中
        assertFalse(Wildcard.matches("a.pdf", "", ignoreCase = false))
    }


}
