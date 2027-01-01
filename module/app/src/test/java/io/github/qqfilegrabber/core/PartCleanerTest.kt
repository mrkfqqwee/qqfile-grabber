package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class PartCleanerTest {

    @Test
    fun cleanDir_removesOnlyPartFilesRecursively() {
        val root = Files.createTempDirectory("partcleaner").toFile()
        try {
            val sub = File(root, "群_1/文档").apply { mkdirs() }
            val part1 = File(root, "a.pdf.part").apply { writeText("12345") }          // 5 字节
            val part2 = File(sub, "b.bin.PART").apply { writeText("1234567") }          // 7 字节（大写后缀也删）
            val keep = File(sub, "keep.pdf").apply { writeText("keep") }
            val almost = File(root, "x.part.bak").apply { writeText("bak") }
            // 目录名以 .part 结尾：不能当文件删，里面的 .part 文件照样清掉
            val dirNamedPart = File(root, "folder.part").apply { mkdirs() }
            val part3 = File(dirNamedPart, "c.tmp.part").apply { writeText("12") }      // 2 字节

            val r = PartCleaner.cleanDir(root)
            assertEquals(3, r.count)
            assertEquals(14L, r.bytes)
            assertFalse(part1.exists())
            assertFalse(part2.exists())
            assertFalse(part3.exists())
            assertTrue(keep.isFile)
            assertTrue(almost.isFile)
            assertTrue(dirNamedPart.isDirectory)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun cleanDir_missingOrEmpty_returnsZero() {
        assertEquals(PartCleaner.Result(0, 0), PartCleaner.cleanDir(null))
        val root = Files.createTempDirectory("partcleaner-empty").toFile()
        try {
            assertEquals(PartCleaner.Result(0, 0), PartCleaner.cleanDir(root))
            assertEquals(PartCleaner.Result(0, 0), PartCleaner.cleanDir(File(root, "not-exist")))
            val file = File(root, "not-a-dir.txt").apply { writeText("x") }
            assertEquals(PartCleaner.Result(0, 0), PartCleaner.cleanDir(file))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun isPartFile_caseInsensitiveSuffixOnly() {
        assertTrue(PartCleaner.isPartFile("a.part"))
        assertTrue(PartCleaner.isPartFile("A.BIN.PART"))
        assertFalse(PartCleaner.isPartFile("a.part.bak"))
        assertFalse(PartCleaner.isPartFile("part"))
        assertFalse(PartCleaner.isPartFile(""))
    }
}
