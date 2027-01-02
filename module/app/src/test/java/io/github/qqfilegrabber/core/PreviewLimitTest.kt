package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Test

class PreviewLimitTest {

    @Test
    fun options_defaultAndSanitize() {
        assertEquals(listOf(100, 200, 500, 1000), PreviewLimit.OPTIONS)
        assertEquals(1000, PreviewLimit.MAX)
        assertEquals(200, PreviewLimit.DEFAULT)
        assertEquals(200, PreviewLimit.parse(null))
        assertEquals(200, PreviewLimit.parse(""))
        assertEquals(200, PreviewLimit.parse("   "))
        assertEquals(200, PreviewLimit.parse("abc"))
        assertEquals(200, PreviewLimit.parse("300"))
        assertEquals(200, PreviewLimit.parse("0"))
        assertEquals(100, PreviewLimit.parse("100"))
        assertEquals(200, PreviewLimit.parse(" 200 "))
        assertEquals(500, PreviewLimit.parse("500"))
        assertEquals(1000, PreviewLimit.parse("1000"))
        assertEquals(500, PreviewLimit.sanitize(500))
        assertEquals(200, PreviewLimit.sanitize(-100))
        assertEquals("100 条", PreviewLimit.labelOf(100))
        assertEquals("200 条", PreviewLimit.labelOf(999))
        assertEquals("1000 条", PreviewLimit.labelOf(1000))
    }
}
