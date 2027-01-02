package io.github.qqfilegrabber.core

/**
 * 常用关键词（「自定义名称/搜索关键词」的快捷词）的纯逻辑：存取、增删、去重。
 * 存储格式：一行一个关键词（`\n` 分隔），由界面层写进 App 自己的 SharedPreferences。
 */
object KeywordFavorites {
    /** 最多存这么多个常用关键词（超出时挤掉最旧的）。 */
    const val MAX_COUNT = 30

    /** App 侧 SharedPreferences 文件名与 key（与 QQ 侧台账无关）。 */
    const val PREFS_NAME = "qqfilegrab_prefs"
    const val PREFS_KEY = "fav_keywords"

    /** 解析存储串：按行切分、去空白、去空行、去重（忽略大小写，保留先出现的写法）、限个数。 */
    fun parse(raw: String?): List<String> = ChipList.parse(raw, MAX_COUNT)

    /** 序列化为存储串（一行一个）。 */
    fun serialize(items: List<String>): String = ChipList.serialize(items)

    /** 是否已存在（忽略大小写与首尾空白）。 */
    fun contains(items: List<String>, keyword: String): Boolean = ChipList.contains(items, keyword)

    /** 添加一个常用关键词：去首尾空白；已存在（忽略大小写）则挪到最前面（用新写法）；超出 [MAX_COUNT] 丢最旧的。 */
    fun add(items: List<String>, keyword: String): List<String> = ChipList.add(items, keyword, MAX_COUNT)

    /** 删除一个常用关键词（忽略大小写与首尾空白）。 */
    fun remove(items: List<String>, keyword: String): List<String> = ChipList.remove(items, keyword)
}

/**
 * 常用后缀快捷词（v1.1.0）：和常用关键词一样的用法，但作用于「自定义后缀」输入框——
 * 把常用的后缀组合（如 `sai, blend` 或 `无后缀`）存起来，点一下直接填进后缀框，长按删除。
 * 单独存一个 key（[PREFS_KEY]），最多 [MAX_COUNT] 个。
 */
object ExtFavorites {
    const val MAX_COUNT = 20
    const val PREFS_KEY = "fav_exts"

    fun parse(raw: String?): List<String> = ChipList.parse(raw, MAX_COUNT)

    fun serialize(items: List<String>): String = ChipList.serialize(items)

    fun contains(items: List<String>, ext: String): Boolean = ChipList.contains(items, ext)

    fun add(items: List<String>, ext: String): List<String> = ChipList.add(items, ext, MAX_COUNT)

    fun remove(items: List<String>, ext: String): List<String> = ChipList.remove(items, ext)
}

/**
 * 常用排除词（v1.3.2）：和常用关键词一样的存取逻辑，作用于「排除词」输入框——
 * 把常用的排除词（如 `_tmp`, `预览`, `旧版`）存起来，点一下直接填进排除词框，长按删除。
 * 单独存一个 key（[PREFS_KEY]），最多 [MAX_COUNT] 个；和常用关键词互不影响。
 */
object ExcludeFavorites {
    const val MAX_COUNT = 30
    const val PREFS_KEY = "fav_exclude_keywords"

    fun parse(raw: String?): List<String> = ChipList.parse(raw, MAX_COUNT)

    fun serialize(items: List<String>): String = ChipList.serialize(items)

    fun contains(items: List<String>, keyword: String): Boolean = ChipList.contains(items, keyword)

    fun add(items: List<String>, keyword: String): List<String> = ChipList.add(items, keyword, MAX_COUNT)

    fun remove(items: List<String>, keyword: String): List<String> = ChipList.remove(items, keyword)
}

/**
 * 常用上传者（v1.4.0）：和常用关键词一样的存取逻辑，作用于「上传者关键词」输入框——
 * 把常跟踪的上传人名字存起来，点一下直接填进上传者框，长按删除。
 * 单独存一个 key（[PREFS_KEY]），最多 [MAX_COUNT] 个；和常用关键词 / 常用排除词互不影响。
 */
object UploaderFavorites {
    const val MAX_COUNT = 30
    const val PREFS_KEY = "fav_uploaders"

    fun parse(raw: String?): List<String> = ChipList.parse(raw, MAX_COUNT)

    fun serialize(items: List<String>): String = ChipList.serialize(items)

    fun contains(items: List<String>, uploader: String): Boolean = ChipList.contains(items, uploader)

    fun add(items: List<String>, uploader: String): List<String> = ChipList.add(items, uploader, MAX_COUNT)

    fun remove(items: List<String>, uploader: String): List<String> = ChipList.remove(items, uploader)
}

/**
 * 常用路径关键词（v1.4.4）：和常用关键词一样的存取逻辑，作用于「路径关键词」输入框——
 * 把常用的文件夹路径词（如 `资料`, `2024/高数`, `课件`）存起来，点一下直接填进路径关键词框，长按删除。
 * 单独存一个 key（[PREFS_KEY]），最多 [MAX_COUNT] 个；和常用关键词 / 常用排除词 / 常用上传者互不影响。
 */
object PathFavorites {
    const val MAX_COUNT = 30
    const val PREFS_KEY = "fav_path_keywords"

    fun parse(raw: String?): List<String> = ChipList.parse(raw, MAX_COUNT)

    fun serialize(items: List<String>): String = ChipList.serialize(items)

    fun contains(items: List<String>, path: String): Boolean = ChipList.contains(items, path)

    fun add(items: List<String>, path: String): List<String> = ChipList.add(items, path, MAX_COUNT)

    fun remove(items: List<String>, path: String): List<String> = ChipList.remove(items, path)
}

/**
 * 常用排除后缀（v1.4.6）：作用于「排除后缀」输入框——把常用的排除后缀组合（如 `png, jpg`、`_tmp`）
 * 存起来，点一下直接填进排除后缀框，长按删除。单独 key（[PREFS_KEY]），最多 [MAX_COUNT] 个。
 */
object ExcludeExtFavorites {
    const val MAX_COUNT = 20
    const val PREFS_KEY = "fav_exclude_exts"

    fun parse(raw: String?): List<String> = ChipList.parse(raw, MAX_COUNT)

    fun serialize(items: List<String>): String = ChipList.serialize(items)

    fun contains(items: List<String>, ext: String): Boolean = ChipList.contains(items, ext)

    fun add(items: List<String>, ext: String): List<String> = ChipList.add(items, ext, MAX_COUNT)

    fun remove(items: List<String>, ext: String): List<String> = ChipList.remove(items, ext)
}

/**
 * 常用排除路径（v1.4.6）：作用于「排除路径」输入框——把常排除的目录词（如 `旧版`, `备份/2024`）
 * 存起来，点一下直接填进排除路径框，长按删除。单独 key（[PREFS_KEY]），最多 [MAX_COUNT] 个。
 */
object ExcludePathFavorites {
    const val MAX_COUNT = 30
    const val PREFS_KEY = "fav_exclude_paths"

    fun parse(raw: String?): List<String> = ChipList.parse(raw, MAX_COUNT)

    fun serialize(items: List<String>): String = ChipList.serialize(items)

    fun contains(items: List<String>, path: String): Boolean = ChipList.contains(items, path)

    fun add(items: List<String>, path: String): List<String> = ChipList.add(items, path, MAX_COUNT)

    fun remove(items: List<String>, path: String): List<String> = ChipList.remove(items, path)
}

/**
 * 常用排除上传者（v1.4.6）：作用于「排除上传者」输入框——把常排除的上传人名字（如 `广告号`, `搬运`）
 * 存起来，点一下直接填进排除上传者框，长按删除。单独 key（[PREFS_KEY]），最多 [MAX_COUNT] 个。
 */
object ExcludeUploaderFavorites {
    const val MAX_COUNT = 30
    const val PREFS_KEY = "fav_exclude_uploaders"

    fun parse(raw: String?): List<String> = ChipList.parse(raw, MAX_COUNT)

    fun serialize(items: List<String>): String = ChipList.serialize(items)

    fun contains(items: List<String>, uploader: String): Boolean = ChipList.contains(items, uploader)

    fun add(items: List<String>, uploader: String): List<String> = ChipList.add(items, uploader, MAX_COUNT)

    fun remove(items: List<String>, uploader: String): List<String> = ChipList.remove(items, uploader)
}

/**
 * 常用目录剪枝词（v1.4.8）：作用于「剪枝关键词」输入框——把常剪枝的目录词（如 `旧版`, `回收站`）
 * 存起来，点一下直接填进剪枝框，长按删除。单独 key（[PREFS_KEY]），最多 [MAX_COUNT] 个。
 */
object PruneFavorites {
    const val MAX_COUNT = 30
    const val PREFS_KEY = "fav_prune_keywords"

    fun parse(raw: String?): List<String> = ChipList.parse(raw, MAX_COUNT)

    fun serialize(items: List<String>): String = ChipList.serialize(items)

    fun contains(items: List<String>, word: String): Boolean = ChipList.contains(items, word)

    fun add(items: List<String>, word: String): List<String> = ChipList.add(items, word, MAX_COUNT)

    fun remove(items: List<String>, word: String): List<String> = ChipList.remove(items, word)
}

/**
 * 常用文件名模板（v1.4.8）：作用于「保存文件名模板」输入框——把常用的命名模板
 * （如 `{index}_{name}`、`{group}_{name}`）存起来，点一下直接填进模板框，长按删除。
 * 单独 key（[PREFS_KEY]），最多 [MAX_COUNT] 个。
 */
object FileNameTemplateFavorites {
    const val MAX_COUNT = 20
    const val PREFS_KEY = "fav_file_name_templates"

    fun parse(raw: String?): List<String> = ChipList.parse(raw, MAX_COUNT)

    fun serialize(items: List<String>): String = ChipList.serialize(items)

    fun contains(items: List<String>, template: String): Boolean = ChipList.contains(items, template)

    fun add(items: List<String>, template: String): List<String> = ChipList.add(items, template, MAX_COUNT)

    fun remove(items: List<String>, template: String): List<String> = ChipList.remove(items, template)
}

/** 常用文件名前缀（v1.4.9：作用于「保存文件名前缀」输入框；单独 key，最多 20 个）。 */
object FilePrefixFavorites {
    const val MAX_COUNT = 20
    const val PREFS_KEY = "fav_file_prefixes"

    fun parse(raw: String?): List<String> = ChipList.parse(raw, MAX_COUNT)

    fun serialize(items: List<String>): String = ChipList.serialize(items)

    fun contains(items: List<String>, prefix: String): Boolean = ChipList.contains(items, prefix)

    fun add(items: List<String>, prefix: String): List<String> = ChipList.add(items, prefix, MAX_COUNT)

    fun remove(items: List<String>, prefix: String): List<String> = ChipList.remove(items, prefix)
}

/** 常用保存目录模板（v1.4.9：作用于「自定义目录模板」输入框；单独 key，最多 20 个）。 */
object DirTemplateFavorites {
    const val MAX_COUNT = 20
    const val PREFS_KEY = "fav_dir_templates"

    fun parse(raw: String?): List<String> = ChipList.parse(raw, MAX_COUNT)

    fun serialize(items: List<String>): String = ChipList.serialize(items)

    fun contains(items: List<String>, template: String): Boolean = ChipList.contains(items, template)

    fun add(items: List<String>, template: String): List<String> = ChipList.add(items, template, MAX_COUNT)

    fun remove(items: List<String>, template: String): List<String> = ChipList.remove(items, template)
}

/** 常用词条（一行一个）的通用逻辑：常用关键词 / 常用后缀 / 常用排除词 / 常用上传者 / 常用路径 / 常用剪枝词 / 常用文件名模板 / 常用排除后缀/路径/上传者共用。 */
internal object ChipList {
    fun parse(raw: String?, max: Int): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        val out = ArrayList<String>()
        for (line in raw.split('\n', '\r')) {
            val kw = line.trim()
            if (kw.isEmpty()) continue
            if (out.any { it.equals(kw, ignoreCase = true) }) continue
            out.add(kw)
            if (out.size >= max) break
        }
        return out
    }

    fun serialize(items: List<String>): String = items.joinToString("\n")

    fun contains(items: List<String>, keyword: String): Boolean {
        val kw = keyword.trim()
        if (kw.isEmpty()) return false
        return items.any { it.equals(kw, ignoreCase = true) }
    }

    fun add(items: List<String>, keyword: String, max: Int): List<String> {
        val kw = keyword.trim()
        if (kw.isEmpty()) return items
        val rest = items.filter { !it.equals(kw, ignoreCase = true) }
        return (listOf(kw) + rest).take(max)
    }

    fun remove(items: List<String>, keyword: String): List<String> {
        val kw = keyword.trim()
        if (kw.isEmpty()) return items
        return items.filter { !it.equals(kw, ignoreCase = true) }
    }
}
