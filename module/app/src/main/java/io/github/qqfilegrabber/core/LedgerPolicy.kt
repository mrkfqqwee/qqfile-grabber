package io.github.qqfilegrabber.core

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
}
