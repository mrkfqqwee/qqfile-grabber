package io.github.qqfilegrabber

import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 环形运行日志：状态接口会把它带给界面；同时镜像到 logcat 与 QQ 私有目录日志文件。 */
object GrabLog {
    private const val MAX_LINES = 400
    private const val MAX_FILE_BYTES = 256 * 1024L

    private val lines = ArrayDeque<String>()
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
    @Volatile
    private var file: File? = null

    fun attachFile(f: File?) {
        file = f
    }

    @Synchronized
    fun i(msg: String) = add("I", msg)

    @Synchronized
    fun w(msg: String) = add("W", msg)

    private fun add(level: String, msg: String) {
        val line = "[${fmt.format(Date())}] $msg"
        if (lines.size >= MAX_LINES) lines.removeFirst()
        lines.addLast(line)
        runCatching {
            if (level == "W") Log.w("QQFileGrabber", msg) else Log.i("QQFileGrabber", msg)
        }
        val f = file
        if (f != null) {
            runCatching {
                if (f.exists() && f.length() > MAX_FILE_BYTES) {
                    val backup = File(f.parentFile, f.name + ".old")
                    if (backup.exists()) backup.delete()
                    f.renameTo(backup)
                }
                f.appendText(line + "\n")
            }
        }
    }

    @Synchronized
    fun snapshot(): List<String> = lines.toList()

    @Synchronized
    fun clear() {
        lines.clear()
    }
}
