package io.github.qqfilegrabber.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LedgerPolicyTest {

    @Test
    fun notRecorded_neverTreatedAsDone() {
        assertFalse(LedgerPolicy.recordedPresent(null, null))
        assertFalse(LedgerPolicy.recordedPresent(null) { true })
    }

    @Test
    fun mediastoreMode_trustsLedgerWithoutFileCheck() {
        // MediaStore 模式只能信台账：记过就算已下载
        assertTrue(LedgerPolicy.recordedPresent("Download/QQ群文件抓取器/学习群_1/文档/a.pdf", null))
    }

    @Test
    fun directMode_requiresRecordedFileStillExists() {
        val path = "/storage/emulated/0/Download/QQ群文件抓取器/学习群_1/文档/a.pdf"
        // 台账记的路径文件还在 → 跳过
        assertTrue(LedgerPolicy.recordedPresent(path) { it == path })
        // 文件已被用户手删/移走 → 不能再当已下载（要重新下回来）
        assertFalse(LedgerPolicy.recordedPresent(path) { false })
        // 台账里路径是空的（异常老数据）→ 不跳过
        assertFalse(LedgerPolicy.recordedPresent("   ") { true })
    }
}
