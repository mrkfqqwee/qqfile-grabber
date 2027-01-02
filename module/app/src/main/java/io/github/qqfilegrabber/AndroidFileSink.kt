package io.github.qqfilegrabber

import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import io.github.qqfilegrabber.core.DownloadTask
import io.github.qqfilegrabber.core.FileSink
import io.github.qqfilegrabber.core.Formats
import io.github.qqfilegrabber.core.LedgerPolicy
import io.github.qqfilegrabber.core.PartCleaner
import java.io.File

/**
 * 落盘策略（三级）：
 * 1. DIRECT：直接写 /storage/emulated/0/Download/QQ群文件抓取器/...（QQ 有存储权限时最快，支持 .part 续传）
 * 2. MEDIASTORE：先下到 QQ 私有缓存目录，下完通过 MediaStore 发布到 Download/QQ群文件抓取器/...
 * 3. APP_EXTERNAL：写 QQ 的 Android/data/com.tencent.mobileqq/files/QQ群文件抓取器/...（无任何权限也一定能写）
 *
 * 已下载记录（fileId → 本地路径）存在 QQ 进程私有 SharedPreferences 里，用于「跳过已下载」。
 */
class AndroidFileSink(private val ctx: Context) : FileSink {

    enum class Mode(val label: String) { DIRECT("Download 直写"), MEDIASTORE("MediaStore"), APP_EXTERNAL("应用外部目录") }

    val mode: Mode = detectMode()

    private val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val directRoot: File
        get() = when (mode) {
            Mode.APP_EXTERNAL -> ctx.getExternalFilesDir(null)?.let { File(it, "QQ群文件抓取器") }
                ?: File(ctx.filesDir, "QQ群文件抓取器")
            else -> HostEnv.saveRoot()
        }

    val rootDisplay: String
        get() = when (mode) {
            Mode.DIRECT -> HostEnv.saveRoot().absolutePath
            Mode.MEDIASTORE -> "/storage/emulated/0/Download/QQ群文件抓取器（MediaStore）"
            Mode.APP_EXTERNAL -> directRoot.absolutePath
        }

    private fun detectMode(): Mode {
        val root = HostEnv.saveRoot()
        val ok = runCatching {
            if (!root.isDirectory && !root.mkdirs() && !root.isDirectory) return@runCatching false
            val probe = File(root, ".write_probe")
            probe.writeText("ok")
            val read = probe.readText() == "ok"
            probe.delete()
            read
        }.getOrDefault(false)
        return if (ok) Mode.DIRECT else Mode.MEDIASTORE
    }

    private fun partDir(): File = File(ctx.cacheDir, "qqgrab_parts").apply { mkdirs() }

    private fun safePartName(fileId: String): String =
        fileId.replace(Regex("[^A-Za-z0-9_.-]"), "_").take(80) + ".part"

    private fun directFinal(task: DownloadTask): File = File(directRoot, task.relDir + "/" + task.fileName)

    private fun directPart(task: DownloadTask): File = File(directRoot, task.relDir + "/" + task.fileName + ".part")

    override fun exists(task: DownloadTask): Boolean {
        val recorded = prefs.getString(key(task.match.fileId), null)
        if (recorded != null) {
            // v1.4.9：统一走台账纯读判定——MediaStore 记的相对路径信台账；绝对路径（直写/应用外部目录，
            // 或以前直写留下、后来切到 MediaStore 的旧记录）确认文件真的还在
            if (LedgerPolicy.recordedPresentReadOnly(recorded)) return true
            if (mode == Mode.MEDIASTORE) return false
            // v1.1.1：直写/应用外部目录模式下还要确认台账里记的文件真的还在；
            // 用户手删/移走下载目录里的文件后不能再误判「已下载」跳过，要重新下回来
            if (LedgerPolicy.recordedPresent(recorded) { p -> File(p).isFile }) return true
        }
        return when (mode) {
            Mode.MEDIASTORE -> false
            else -> {
                val f = directFinal(task)
                f.isFile && (task.match.size <= 0L || f.length() == task.match.size)
            }
        }
    }

    override fun partFile(task: DownloadTask): File? = try {
        when (mode) {
            Mode.MEDIASTORE -> File(partDir(), safePartName(task.match.fileId))
            else -> directPart(task).also { it.parentFile?.mkdirs() }
        }
    } catch (t: Throwable) {
        GrabLog.w("sink: 无法创建临时文件 ${task.match.name}: ${t.message}")
        null
    }

    override fun finalize(task: DownloadTask): Boolean {
        val part = partFile(task) ?: return false
        if (!part.isFile) return false
        return when (mode) {
            Mode.MEDIASTORE -> publishViaMediaStore(task, part)
            else -> {
                val fin = directFinal(task)
                runCatching {
                    fin.parentFile?.mkdirs()
                    if (fin.exists()) fin.delete()
                    val renamed = part.renameTo(fin)
                    if (!renamed) {
                        part.copyTo(fin, overwrite = true)
                        part.delete()
                    }
                    fin.isFile
                }.getOrElse {
                    GrabLog.w("sink: 落盘失败 ${task.fileName}: ${it.message}")
                    false
                }.also { ok -> if (ok) recordDone(task, fin.absolutePath) }
            }
        }
    }

    private fun publishViaMediaStore(task: DownloadTask, part: File): Boolean {
        var uri: android.net.Uri? = null
        return try {
            val resolver = ctx.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, task.fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeOf(task.fileName))
                // v1.4.3 修复：RELATIVE_PATH 必须以 / 结尾（之前多级目录缺结尾斜杠）
                put(MediaStore.MediaColumns.RELATIVE_PATH, Formats.mediaStoreRelativePath(task.relDir))
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
            val out = resolver.openOutputStream(uri!!) ?: run {
                // 打不开输出流：把刚插入的 IS_PENDING 占位行删掉，别留残行
                runCatching { ctx.contentResolver.delete(uri!!, null, null) }
                uri = null
                return false
            }
            out.use { o -> part.inputStream().use { it.copyTo(o) } }
            val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            resolver.update(uri!!, done, null, null)
            part.delete()
            recordDone(task, "Download/QQ群文件抓取器/" + task.relDir + "/" + task.fileName)
            true
        } catch (t: Throwable) {
            GrabLog.w("sink: MediaStore 发布失败 ${task.fileName}: ${t.javaClass.simpleName} ${t.message}")
            if (uri != null) runCatching { ctx.contentResolver.delete(uri!!, null, null) }
            false
        }
    }

    private fun mimeOf(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "apk", "xapk", "apks", "apkm" -> "application/vnd.android.package-archive"
            "zip" -> "application/zip"
            "rar" -> "application/vnd.rar"
            "7z" -> "application/x-7z-compressed"
            "pdf" -> "application/pdf"
            "txt", "md", "csv", "log", "json", "xml" -> "text/plain"
            // v1.4.3：网页文件按 text/html 发布，MediaStore 里点开能直接用浏览器打开（之前落到 octet-stream）
            "html", "htm" -> "text/html"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "mp4" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "mp3" -> "audio/mpeg"
            "flac" -> "audio/flac"
            "wav" -> "audio/wav"
            "doc", "docx" -> "application/msword"
            "xls", "xlsx" -> "application/vnd.ms-excel"
            "ppt", "pptx" -> "application/vnd.ms-powerpoint"
            else -> "application/octet-stream"
        }
    }

    override fun finalPath(task: DownloadTask): String = when (mode) {
        Mode.MEDIASTORE -> "Download/QQ群文件抓取器/" + task.relDir + "/" + task.fileName
        else -> directFinal(task).absolutePath
    }

    // ---------- 台账（已下载记录） ----------

    private fun key(fileId: String) = "done_$fileId"

    private fun recordDone(task: DownloadTask, path: String) {
        runCatching {
            prefs.edit().putString(key(task.match.fileId), path).apply()
        }
    }

    fun donePath(fileId: String): String? = prefs.getString(key(fileId), null)

    /**
     * 预览里的「已下载」判定（v1.2.1）：和 [exists] 同一套口径——
     * 直写 / 应用外部目录模式下还要确认台账记的那个文件真的还在；用户手删之后不再算已下载
     * （之前只看台账，预览挂着〔已下载〕，实际抓取却会重新下回来）。
     */
    fun isDownloaded(fileId: String): Boolean {
        val recorded = donePath(fileId) ?: return false
        // v1.4.9：和只读判定/ exists 同一口径（相对路径信台账，绝对路径确认文件还在）
        return LedgerPolicy.recordedPresentReadOnly(recorded)
    }

    /**
     * 清理残留的 .part 临时文件（v1.4.0）：直写/外部目录模式清保存根目录下的；
     * MediaStore 模式清私有缓存里的 qqgrab_parts 目录。返回删掉的数量与释放的字节数。
     */
    fun cleanParts(): PartCleaner.Result {
        // 两种位置都清：缓存里的 qqgrab_parts（MediaStore 半成品）＋ 直写/外部目录保存根（.part 半成品）
        val cache = PartCleaner.cleanDir(File(ctx.cacheDir, "qqgrab_parts"))
        if (mode == Mode.MEDIASTORE) return cache
        val direct = PartCleaner.cleanDir(directRoot)
        return PartCleaner.Result(cache.count + direct.count, cache.bytes + direct.bytes)
    }

    fun ledgerSize(): Int = prefs.all.size

    fun clearLedger() {
        prefs.edit().clear().apply()
    }

    // ---------- 写清单 CSV ----------

    /** 把文本写到保存根目录（按落盘模式选择写入方式）；返回最终位置，失败返回 null。 */
    fun writeText(relPath: String, content: String): String? {
        return when (mode) {
            Mode.MEDIASTORE -> try {
                val resolver = ctx.contentResolver
                val name = relPath.substringAfterLast('/')
                // v1.4.3 修复：nested 路径也保证 RELATIVE_PATH 以 / 结尾，返回给人看的路径不要双斜杠
                val relDir = Formats.mediaStoreRelativePath(relPath.substringBeforeLast('/', ""))
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                    // v1.1.1：按扩展名给 MIME——清单 .csv → text/csv，导出日志 .txt → text/plain（之前固定 text/csv）
                    put(MediaStore.MediaColumns.MIME_TYPE, Formats.textMimeOf(name))
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relDir)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
                try {
                    // v1.0.9：openOutputStream 返回 null 或写失败时删掉 IS_PENDING 占位行并报失败（之前会假装写成功）
                    val out = resolver.openOutputStream(uri)
                        ?: run { runCatching { resolver.delete(uri, null, null) }; return null }
                    out.use { it.write(content.toByteArray(Charsets.UTF_8)) }
                    val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                    resolver.update(uri, done, null, null)
                    relDir + name
                } catch (t: Throwable) {
                    runCatching { resolver.delete(uri, null, null) }
                    GrabLog.w("sink: 写清单失败 $relPath: ${t.javaClass.simpleName} ${t.message}")
                    null
                }
            } catch (t: Throwable) {
                GrabLog.w("sink: 写清单失败 $relPath: ${t.message}")
                null
            }
            else -> try {
                val f = File(directRoot, relPath)
                f.parentFile?.mkdirs()
                f.writeText(content, Charsets.UTF_8)
                f.absolutePath
            } catch (t: Throwable) {
                GrabLog.w("sink: 写清单失败 $relPath: ${t.message}")
                null
            }
        }
    }

    companion object {
        const val PREFS_NAME = "qqfilegrab_ledger"

        /**
         * v1.4.9：只读查台账，不构造 AndroidFileSink（不 detectMode、不在 Download 建目录、不写 .write_probe）。
         * 预览列表的〔已下载〕标记、扫描汇总的已下载/未下载数量都用它——只扫描不该碰保存目录。
         */
        fun isDownloadedReadOnly(ctx: Context, fileId: String): Boolean {
            val recorded = runCatching {
                ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString("done_$fileId", null)
            }.getOrNull()
            return LedgerPolicy.recordedPresentReadOnly(recorded)
        }
    }
}
