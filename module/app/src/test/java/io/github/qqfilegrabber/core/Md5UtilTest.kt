package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class Md5UtilTest {

    @Test
    fun hex_knownVectors() {
        assertEquals("d41d8cd98f00b204e9800998ecf8427e", Md5Util.hex(ByteArray(0)))
        assertEquals("5d41402abc4b2a76b9719d911017c592", Md5Util.hex("hello".toByteArray()))
        assertEquals("900150983cd24fb0d6963f7d28e17f72", Md5Util.hex("abc".toByteArray()))
    }

    @Test
    fun hexOfFile_hashesOnDiskContent_andMissingFileReturnsNull() {
        val f = Files.createTempFile("qqgrab-md5", ".bin").toFile()
        try {
            f.writeBytes("hello".toByteArray())
            assertEquals("5d41402abc4b2a76b9719d911017c592", Md5Util.hexOfFile(f))
        } finally {
            f.delete()
        }
        assertNull(Md5Util.hexOfFile(File(f.parentFile, "no-such-file-${System.nanoTime()}")))
    }

    @Test
    fun matches_isCaseInsensitiveAndRejectsBlankExpected() {
        assertTrue(Md5Util.matches("5D41402ABC4B2A76B9719D911017C592", "5d41402abc4b2a76b9719d911017c592"))
        assertTrue(Md5Util.matches("  5d41402abc4b2a76b9719d911017c592 ", " 5D41402ABC4B2A76B9719D911017C592 "))
        assertFalse(Md5Util.matches("5d41402abc4b2a76b9719d911017c592", "00000000000000000000000000000000"))
        assertFalse(Md5Util.matches(null, "5d41402abc4b2a76b9719d911017c592"))
        assertFalse(Md5Util.matches("5d41402abc4b2a76b9719d911017c592", "  "))
    }
}
