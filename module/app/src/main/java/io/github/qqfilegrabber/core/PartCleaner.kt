package io.github.qqfilegrabber.core

import java.io.File

/**
 * 清理残留的 `.part` 临时文件（v1.4.0）：下载到一半被杀进程/停止时留下的半成品文件。
 * 纯文件系统逻辑，方便单测；只删文件名以 `.part` 结尾的普通文件，不动其它文件与目录。
 */
object PartCleaner {
    const val PART_SUFFIX = ".part"

    data class Result(val count: Int, val bytes: Long)

    fun isPartFile(name: String): Boolean = name.endsWith(PART_SUFFIX, ignoreCase = true)

    /** 递归清理 [root] 下所有 `.part` 文件；返回删掉的数量和释放的字节数（删不掉的忽略）。 */
    fun cleanDir(root: File?): Result {
        if (root == null || !root.exists() || !root.isDirectory) return Result(0, 0)
        var count = 0
        var bytes = 0L
        fun walk(dir: File) {
            val children = try { dir.listFiles() } catch (_: Throwable) { null } ?: return
            for (f in children) {
                if (f.isDirectory) {
                    walk(f)
                } else if (f.isFile && isPartFile(f.name)) {
                    val len = f.length().coerceAtLeast(0L)
                    val ok = try { f.delete() } catch (_: Throwable) { false }
                    if (ok) {
                        count++
                        bytes += len
                    }
                }
            }
        }
        walk(root)
        return Result(count, bytes)
    }
}
