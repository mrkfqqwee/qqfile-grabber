package io.github.qqfilegrabber.core

import java.util.Locale

/** 文件大类：协议 key 用英文，界面和落盘目录用中文 label。 */
enum class FileCategory(val key: String, val label: String) {
    DOC("doc", "文档"),
    IMAGE("image", "图片"),
    VIDEO("video", "视频"),
    AUDIO("audio", "音频"),
    ARCHIVE("archive", "压缩包"),
    APK("apk", "安装包"),
    OTHER("other", "其他");

    companion object {
        fun byKey(key: String?): FileCategory? =
            values().firstOrNull { it.key == key || it.label == key }

        fun keys(types: Collection<FileCategory>): List<String> = types.map { it.key }
    }
}

/**
 * 按扩展名分类。没有扩展名、未知扩展名统一归 OTHER。
 * 注意：这里的扩展名清单是纯字符串逻辑，不依赖 Android / QQ，方便 JVM 单元测试。
 */
object FileClassifier {
    private val DOC = setOf(
        "doc", "docx", "pdf", "ppt", "pptx", "xls", "xlsx", "txt", "md", "csv",
        "rtf", "wps", "et", "dps", "epub", "mobi", "odt", "ods", "odp", "pages",
        "numbers", "key", "tex", "chm", "xmind", "one", "pptm", "xlsm", "docm", "ofd",
    )
    private val IMAGE = setOf(
        "jpg", "jpeg", "png", "gif", "bmp", "webp", "heic", "heif", "svg", "tif",
        "tiff", "psd", "raw", "ico", "avif", "jfif",
    )
    private val VIDEO = setOf(
        "mp4", "mkv", "avi", "mov", "wmv", "flv", "rmvb", "rm", "ts", "m4v",
        "3gp", "webm", "mpg", "mpeg", "vob", "mts", "m2ts", "f4v", "asf",
    )
    private val AUDIO = setOf(
        "mp3", "wav", "flac", "aac", "ogg", "m4a", "wma", "ape", "opus", "amr",
        "mid", "midi", "aiff", "dsf",
    )
    private val ARCHIVE = setOf(
        "zip", "rar", "7z", "tar", "gz", "bz2", "xz", "tgz", "iso", "cab",
        "lz", "lzma", "zst", "jar",
    )
    private val APK = setOf(
        "apk", "xapk", "apks", "apkm", "hap", "exe", "msi", "dmg", "ipa",
        "deb", "rpm",
    )

    private val MAP: Map<String, FileCategory> = buildMap {
        DOC.forEach { put(it, FileCategory.DOC) }
        IMAGE.forEach { put(it, FileCategory.IMAGE) }
        VIDEO.forEach { put(it, FileCategory.VIDEO) }
        AUDIO.forEach { put(it, FileCategory.AUDIO) }
        ARCHIVE.forEach { put(it, FileCategory.ARCHIVE) }
        APK.forEach { put(it, FileCategory.APK) }
    }

    /** 取扩展名（小写、不含点）；没有扩展名返回空串。 */
    fun extensionOf(fileName: String): String {
        val name = fileName.trim()
        val dot = name.lastIndexOf('.')
        if (dot <= 0 || dot == name.length - 1) return ""
        return name.substring(dot + 1).lowercase(Locale.ROOT)
    }

    fun categoryOf(fileName: String): FileCategory =
        MAP[extensionOf(fileName)] ?: FileCategory.OTHER

    /** 供界面展示：某分类的常见后缀提示。 */
    fun extensionsOf(category: FileCategory): List<String> = when (category) {
        FileCategory.DOC -> DOC.toList().sorted()
        FileCategory.IMAGE -> IMAGE.toList().sorted()
        FileCategory.VIDEO -> VIDEO.toList().sorted()
        FileCategory.AUDIO -> AUDIO.toList().sorted()
        FileCategory.ARCHIVE -> ARCHIVE.toList().sorted()
        FileCategory.APK -> APK.toList().sorted()
        FileCategory.OTHER -> emptyList()
    }
}
