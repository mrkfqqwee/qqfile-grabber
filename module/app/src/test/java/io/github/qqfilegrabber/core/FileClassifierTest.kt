package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FileClassifierTest {

    @Test
    fun extensionOf_handlesCommonCases() {
        assertEquals("gz", FileClassifier.extensionOf("archive.tar.gz"))
        assertEquals("png", FileClassifier.extensionOf("A.PNG"))
        assertEquals("", FileClassifier.extensionOf("noext"))
        assertEquals("", FileClassifier.extensionOf(".bashrc"))
        assertEquals("", FileClassifier.extensionOf("trailing."))
        assertEquals("pdf", FileClassifier.extensionOf("  学习 资料.pdf  "))
    }

    @Test
    fun categoryOf_mapsAllMajorTypes() {
        assertEquals(FileCategory.DOC, FileClassifier.categoryOf("报告.docx"))
        assertEquals(FileCategory.DOC, FileClassifier.categoryOf("课件.pdf"))
        assertEquals(FileCategory.IMAGE, FileClassifier.categoryOf("照片.jpg"))
        assertEquals(FileCategory.IMAGE, FileClassifier.categoryOf("a.psd"))
        assertEquals(FileCategory.VIDEO, FileClassifier.categoryOf("录屏.mp4"))
        assertEquals(FileCategory.AUDIO, FileClassifier.categoryOf("歌.flac"))
        assertEquals(FileCategory.ARCHIVE, FileClassifier.categoryOf("包.7z"))
        assertEquals(FileCategory.APK, FileClassifier.categoryOf("app.apk"))
        assertEquals(FileCategory.OTHER, FileClassifier.categoryOf("画.sai"))
        assertEquals(FileCategory.OTHER, FileClassifier.categoryOf("README"))
    }

    @Test
    fun byKey_worksForKeyAndChineseLabel() {
        assertEquals(FileCategory.DOC, FileCategory.byKey("doc"))
        assertEquals(FileCategory.IMAGE, FileCategory.byKey("图片"))
        assertEquals(FileCategory.APK, FileCategory.byKey("apk"))
        assertNull(FileCategory.byKey("nope"))
        assertNull(FileCategory.byKey(null))
    }

    @Test
    fun extensionsOf_isNonEmptyForKnownCategories() {
        for (c in listOf(FileCategory.DOC, FileCategory.IMAGE, FileCategory.VIDEO, FileCategory.AUDIO, FileCategory.ARCHIVE, FileCategory.APK)) {
            assertTrue(c.label, FileClassifier.extensionsOf(c).isNotEmpty())
        }
        assertTrue(FileClassifier.extensionsOf(FileCategory.OTHER).isEmpty())
        assertTrue(FileClassifier.extensionsOf(FileCategory.DOC).contains("pdf"))
    }

    @Test
    fun keys_returnsEnumKeys() {
        val keys = FileCategory.keys(listOf(FileCategory.DOC, FileCategory.OTHER))
        assertEquals(listOf("doc", "other"), keys)
    }
}
