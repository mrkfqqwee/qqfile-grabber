package io.github.qqfilegrabber.core

import java.io.File

/**
 * 「已下载自动跳过」的台账判定（v1.1.1 修复）。
 *
 * 背景：AndroidFileSink 在 QQ 进程里用 SharedPreferences 记「fileId → 本地路径」台账，
 * 以前只要台账里有这个 fileId 就一律当「已下载」跳过——用户把 Download 里下好的文件手删/移走腾空间后，
 * 再抓同一个群依然会被跳过，文件永远下不回来。现在直写类模式（Download 直写 / 应用外部目录）
 * 还必须确认台账里记的那个文件真的还在；MediaStore 模式只能信台账（[checkFile] 传 null）。
 *
 * 纯 Kotlin，JVM 单测直接覆盖。
 */
object LedgerPolicy {

    /**
     * 台账记过 [recordedPath] 时，是否还能当作「已下载」跳过。
     * @param recordedPath 台账里记的本地路径；null 表示没记过
     * @param checkFile 判断路径对应文件是否还在；传 null 表示不做文件存在性校验（MediaStore 模式）
     */
    fun recordedPresent(recordedPath: String?, checkFile: ((String) -> Boolean)? = null): Boolean {
        if (recordedPath == null) return false
        if (checkFile == null) return true
        if (recordedPath.isBlank()) return false
        return checkFile(recordedPath)
    }

    /**
     * v1.4.9 新增：不构造 AndroidFileSink（不探测、不在 Download 建目录/写 .write_probe）的纯读判定。
     * 台账里的路径分两种：
     * - MediaStore 模式记的是相对路径（`Download/QQ群文件抓取器/...`，不以 / 开头）：只能信台账 → 记过就算已下载；
     * - Download 直写 / 应用外部目录记的是绝对路径（以 / 开头）：和 [recordedPresent] 一样要确认文件真的还在。
     * 预览标记「已下载」、扫描汇总的已下载/未下载数量都用这个口径，只读扫描不再碰保存目录。
     */
    fun recordedPresentReadOnly(recordedPath: String?): Boolean {
        if (recordedPath.isNullOrBlank()) return false
        if (!recordedPath.startsWith("/")) return true
        return runCatching { File(recordedPath).isFile }.getOrDefault(false)
    }
}
