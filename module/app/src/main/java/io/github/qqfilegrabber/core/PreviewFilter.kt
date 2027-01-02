package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 命中预览关键词筛选（v1.4.9；v1.7.5 新增排除词；v1.7.14 新增字段前缀；v1.7.16 新增高级条件）：
 * 在「只看未下载」之后继续按关键词过滤预览列表；空关键词原样返回（不复制列表）。
 * 多个关键词用空白分隔（正向词全部命中、`-` 开头的排除词任意命中即剔除；单独写 `-` 忽略）：
 * - 普通词（如 `pdf 张三`）：在「文件名 / 所在文件夹 / 上传者 / 群名 / 群号」任一处包含即可（忽略大小写）。
 * - 字段前缀（英文或中文前缀都可以，也支持全角冒号 `：`）：
 *   `name:讲义` / `文件名:` 只搜文件名；`ext:pdf` / `后缀:` 精确匹配扩展名（可写 `ext:无后缀` / `none` / `空`）；
 *   `path:资料` / `文件夹:` / `目录:` 只搜所在文件夹路径；`up:张三` / `上传者:` 只搜上传者；
 *   `group:学习` / `群:` / `群名:` / `群聊:` 只搜群名或群号；
 *   v1.7.16：`type:文档` / `类型:` / `分类:` 按大类筛（支持中英文/别名，如 文档 doc 图片 image 视频 video 音频 audio 压缩包 archive 安装包 apk 其他 other）；
 *   `size:>=10mb` / `大小:` 按文件大小比较（支持 > >= < <= =、区间 `1mb-10mb` / `1mb..10mb` / `1mb~10mb`，单位 B/KB/MB/GB/TB 不区分大小写，无单位按字节；
 *   v1.7.17 修复：区间只在右边写单位时左边沿用同一单位，如 `10-20mb` = 10MB~20MB，不再把左边 10 当 10 字节）；
 *   `dl:>=100` / `下载:` / `下载次数:` 按下载次数比较（同样支持比较符和区间，如 `dl:10-100`、`dl:<5`、`dl:0`）；
 *   v1.7.18：`len:>=4` / `len:4-10` / `文件名长度:` / `名称长度:` 按文件名长度（trim 后码点数，emoji 算 1 个字）比较，支持比较符和区间；
 *   `depth:0` / `depth:>=2` / `depth:1-3` / `深度:` / `文件夹深度:` / `目录深度:` 按所在文件夹深度（根目录 0）比较，支持比较符和区间；
 *   v1.7.19：`md5:abc123` / `哈希:` 只搜 MD5（包含匹配、忽略大小写，可只写前缀；空 MD5 不命中）；
 *   `id:123` / `fileid:` / `文件id:` 只搜文件 ID；`base:讲义` / `基名:` / `文件名主体:` 只搜去掉扩展名后的文件名主体；
 *   这三个字段同样支持 `|` 或条件、`*` / `?` 通配符和 `-` 排除；
 *   v1.7.21：`hour:8-18` / `上传小时:` 按北京时间上传小时 0~23 比较/区间（未知时间不命中）；
 *   `weekday:周一-周五` / `weekday:周末` / `星期:` 按上传星期（支持周一~周日、1~7、区间、工作日、周末）；
 *   `year:2024-2026` / `年份:` 按北京时间上传年份比较/区间；`month:6-8` / `月份:` 按上传月份 1~12 比较/区间；
 *   `folder:课件` / `文件夹名:` / `目录名:` 只搜所在文件夹的最后一级目录名（根目录没有目录名，不命中）；
 *   v1.7.23：`day:1-15` / `上传日:` / `几号:` 按北京时间上传日 1~31 比较/区间（未知时间不命中）；
 *   `quarter:1-2` / `quarter:Q2` / `上传季度:` 按上传季度 1~4 比较/区间（支持 Q1~Q4、第1季度 写法；未知时间不命中）；
 *   `pathlen:>=10` / `路径长度:` / `目录长度:` 按所在文件夹路径 trim 后码点数比较/区间（根目录 0，包含 / 分隔符）；
 *   `groupcode:123456` / `群号:` 只搜群号数字（包含/通配符/或条件；群号 <= 0 不命中）；
 *   `dup:name` / `dup:md5` / `重复:` 只看当前预览候选里同名（trim 忽略大小写）或同 MD5 出现 >=2 次的重复文件，
 *     空名字/空 MD5 不参与；支持 `-dup:name` 排除重复（只显示不重复的）；
 *   v1.7.24：`baselen:>=4` / `主体长度:` / `文件名主体长度:` 按文件名主体（去掉扩展名后 trim）码点数比较/区间；
 *   `extlen:3` / `扩展名长度:` / `后缀长度:` 按扩展名长度（无后缀 0，NFKC 不在此开关、和 ext: 同口径）比较/区间；
 *   `uplen:>=2` / `上传者长度:` / `上传者名长度:` 按上传者名字 trim 后码点数比较/区间（空上传者 0）；
 *   `foldernamelen:2-10` / `文件夹名长度:` / `目录名长度:` / `直接目录长度:` 按所在文件夹最后一级目录名码点数比较/区间（根目录 0）；
 *   v1.7.25：`digitcount:>=4` / `数字个数:` / `文件名数字数:` 按文件名（含扩展名、去首尾空白）里数字字符个数比较/区间；
 *   `lettercount:>=2` / `字母个数:` / `文件名字母数:` 按英文字母（A-Z/a-z/全角字母）个数；`cjkcount:>=1` / `汉字个数:` / `中文个数:` 按中文汉字个数；
 *   `spacecount:1` / `空格个数:` / `文件名空格数:` 按空白字符个数（去首尾空白后统计）；四个字段都支持比较符、区间与 `-` 排除；
 *   v1.7.27：`punctcount:>=2` / `标点个数:` / `标点符号个数:` 按文件名标点符号个数（Unicode 标点：中英文标点/括号/下划线/连字符等，+ = 等数学符号不算）；
 *   `fullwidthcount:1` / `全角个数:` / `全角字符数:` 按文件名全角字符个数（全角 ASCII U+FF01..FF5E、全角空格 U+3000、全角符号 U+FFE0..FFE6；中文汉字不算）；
 *   `uppercount:>=2` / `大写个数:` / `大写字母数:` 按英文字母大写个数（A-Z 与全角 Ａ-Ｚ）；`lowercount:>=1` / `小写个数:` / `小写字母数:` 按英文字母小写个数（a-z 与全角 ａ-ｚ）；
 *   四个字段都支持比较符、区间与 `-` 排除（均按文件名去首尾空白后、逐码点统计，含扩展名）；
 *   v1.7.29：`underscorecount:>=2` / `下划线个数:` / `下划线数:` 按文件名下划线个数（`_` 与全角 `＿`）；
 *   `hyphencount:1` / `dashcount:` / `连字符个数:` / `横线个数:` 按文件名连字符/横线个数（`-`、全角 `－`、`—`、`–`、`−`、`‐`~`―` 等）；
 *   `questioncount:>=1` / `问号个数:` / `问号数:` 按文件名问号个数（`?` 与全角 `？`）；
 *   `bracketcount:2` / `括号个数:` / `括号字符个数:` 按文件名括号字符个数（`()（）[]［］{}｛｝【】《》〈〉「」『』`，成对括号算 2 个）；
 *   四个字段都支持比较符、区间、`|` 或条件和 `-` 排除（均按文件名去首尾空白后、逐码点统计，含扩展名）；
 *   v1.7.31：`coloncount:>=1` / `冒号个数:` / `冒号数:` 按文件名冒号个数（`:` 与全角 `：`）；
 *   `semicoloncount:1` / `分号个数:` / `分号数:` 按文件名分号个数（`;` 与全角 `；`）；
 *   `commacount:1` / `逗号个数:` / `逗号数:` 按文件名逗号个数（`,` 与全角 `，`）；
 *   `symbolcount:>=1` / `符号个数:` / `特殊符号个数:` / `特殊符号数量:` 按文件名 Unicode 符号字符个数（数学符号 +、货币符号 $/￥、修饰符号、其他符号 ★/😀 等；标点、字母、数字不算）；
 *   四个字段都支持比较符、区间和 `-` 排除（按文件名去首尾空白后、逐码点统计，含扩展名；数字字段不按 `|` 拆）；
 *   v1.7.32 修复：数字字段的千分位逗号只接受标准分组（如 `1,234`、`12,345,678`），`1,2` / `1,5` 这类非法写法整体按忽略处理，不再删掉逗号拼成 12 / 15。
 *   v1.7.34 修复：千分位首组带前导零的 `0,123` / `01,234` / `00,500` 和末尾带点的 `1,000.` 也按非法忽略。
 *   v1.7.33：`anylettercount:` / `任意字母个数:` 按 Unicode 字母个数（Character.isLetter，含中文/扩展区字母）；
 *   `alnumcount:` / `字母数字个数:` 按 Unicode 字母或数字个数；`markcount:` / `组合记号个数:` 按 Unicode 组合记号（Mn/Mc/Me，如重音、变音符、emoji 组合记号）；
 *   `controlcount:` / `控制字符个数:` 按 Unicode 控制/格式字符（Cc/Cf，如零宽连接符、BOM、换行）；均支持比较符、区间、`-` 排除。
 *   v1.7.35：`vowelcount:` / `元音个数:` 按文件名里英文字母元音个数（A/E/I/O/U 及其小写、全角 ＡＥＩＯＵ 等）；
 *   `consonantcount:` / `辅音个数:` 按英文字母里辅音个数（A-Z/a-z/全角英文字母里除元音外的 21 个，中文/带音标字母不算）；
 *   `wordcount:` / `词段数:` / `字母数字段个数:` 按文件名里连续字母或数字段的个数（Unicode isLetterOrDigit 连续算一段，汉字算字母，标点/空白/下划线断段）；
 *   `repeatcount:` / `重复字符数:` 按文件名里重复多出来的字符个数（trim 后区分大小写统计每个码点出现次数，出现 k>1 次记 k-1；如 `aaa.pdf` = 2）；均支持比较符、区间、`-` 排除。
 *   v1.7.37：`uniquecount:` / `不同字符数:` / `不重复字符数:` 按文件名（trim 后含扩展名）里不同码点个数（区分大小写）；
 *   `maxwordlen:` / `最长词段长度:` 按连续字母或数字段里最长一段的码点数（同 wordcount 的断段规则，汉字算字母，标点/空白/下划线断段）；
 *   `asciicount:` / `ASCII字符数:` 按文件名里 ASCII 码点（U+0000~U+007F，半角英文字母/数字/符号/空格等）个数；
 *   `emojicount:` / `emoji个数:` / `补充平面字符数:` 按文件名里补充平面码点（> U+FFFF，emoji 和扩展区汉字等，每个算 1 个）个数；均支持比较符、区间、`-` 排除。
 *   `time:7d` / `日期:` / `时间:` / `上传时间:` 按上传时间筛：`7d` / `24h` = 最近 N 天/小时，`unknown` = 时间未知，
 *     `>2026-01-01` / `>=` / `<` / `<=` / `=2026-01-01`（整天）或区间 `2026-01-01..2026-12-31`（含起止当天）；
 *   `re:^第\\d+课` / `正则:` 文件名正则（忽略大小写；语法不对按忽略这个词处理，不会把列表清空）。
 * - v1.7.16：同一个词里可以用 `|`（也支持全角 `｜`）写「或」条件：`ext:pdf|docx`、`type:文档|图片`、`name:期中|期末`、
 *   普通词 `答案|解析` 任一命中即可（`re:` 的值不按 `|` 拆，保留正则自己的或语义）；
 *   文本字段支持通配符 `*` / `?`（整字段匹配，如 `name:第?课`、`name:*答案*`），不带通配符仍是包含匹配。
 * - 所有字段前缀都可用 `-` 排除，如 `-ext:pdf`、`pdf -up:张三`、`-size:<1mb`、`-re:备份`。
 * - 无法识别的 `xxx:yyy` 仍按普通词走全字段匹配。
 */
object PreviewFilter {
    private enum class Field {
        ANY, NAME, BASE, EXT, PATH, UPLOADER, GROUP, TYPE, SIZE, DOWNLOADS, NAME_LEN, FOLDER_DEPTH, TIME, REGEX, MD5, FILE_ID,
        FOLDER_NAME, HOUR, WEEKDAY, YEAR, MONTH,
        DAY, QUARTER, PATH_LEN, GROUP_CODE, DUPLICATE,
        BASE_LEN, EXT_LEN, UPLOADER_LEN, FOLDER_NAME_LEN,
        DIGIT_COUNT, LETTER_COUNT, CJK_COUNT, SPACE_COUNT,
        PUNCT_COUNT, FULLWIDTH_COUNT, UPPER_COUNT, LOWER_COUNT,
        UNDERSCORE_COUNT, HYPHEN_COUNT, QUESTION_COUNT, BRACKET_COUNT,
        COLON_COUNT, SEMICOLON_COUNT, COMMA_COUNT, SYMBOL_COUNT,
        ANY_LETTER_COUNT, ALNUM_COUNT, MARK_COUNT, CONTROL_COUNT,
        VOWEL_COUNT, CONSONANT_COUNT, WORD_COUNT, REPEAT_COUNT,
        UNIQUE_COUNT, MAX_WORD_LEN, ASCII_COUNT, EMOJI_COUNT,
        // v1.7.39
        DOT_COUNT, NON_ASCII_COUNT, MIN_WORD_LEN, UTF8_LEN,
    }

    private data class NumCmp(
        val min: Long? = null,
        val max: Long? = null,
        val minExclusive: Boolean = false,
        val maxExclusive: Boolean = false,
    ) {
        fun test(v: Long): Boolean {
            if (min != null) {
                if (minExclusive) { if (v <= min) return false } else if (v < min) return false
            }
            if (max != null) {
                if (maxExclusive) { if (v >= max) return false } else if (v > max) return false
            }
            return true
        }
    }

    private sealed class TimeCond {
        data class Within(val seconds: Long) : TimeCond()
        object Unknown : TimeCond()
        data class Ge(val sec: Long) : TimeCond()
        data class Gt(val sec: Long) : TimeCond()
        data class Le(val sec: Long) : TimeCond()
        data class Lt(val sec: Long) : TimeCond()
        data class EqDay(val start: Long, val end: Long) : TimeCond()
        data class Between(val start: Long, val end: Long) : TimeCond()

        fun test(t: Long, nowSec: Long): Boolean = when (this) {
            Unknown -> t <= 0L
            is Within -> {
                if (t <= 0L) {
                    false
                } else {
                    val cutoff = if (seconds > nowSec) Long.MIN_VALUE else nowSec - seconds
                    t >= cutoff
                }
            }
            is Ge -> t > 0L && t >= sec
            is Gt -> t > 0L && t > sec
            is Le -> t > 0L && t <= sec
            is Lt -> t > 0L && t < sec
            is EqDay -> t > 0L && t in start..end
            is Between -> t > 0L && t in start..end
        }
    }

    private sealed class Rule {
        data class Text(val field: Field, val alts: List<String>) : Rule()
        data class Number(val field: Field, val cmp: NumCmp) : Rule()
        data class Time(val cond: TimeCond) : Rule()
        data class Pattern(val regex: Regex) : Rule()
        data class Weekday(val mask: Int) : Rule()
        // v1.7.23：重复文件（按当前预览候选统计；byMd5=true 按 MD5，否则按 trim 忽略大小写的文件名）
        data class Duplicate(val byMd5: Boolean) : Rule()
    }

    private data class Term(val rule: Rule)

    private val NO_EXT_ALIASES = setOf("无后缀", "none", "空", "空后缀", "无扩展名", "(空)", "（空）")

    private fun textAlts(raw: String): List<String> =
        raw.split('|', '｜').map { it.trim() }.filter { it.isNotEmpty() }
            .map { it.lowercase(Locale.ROOT) }.distinct()

    private fun typeKeyOf(raw: String): String? {
        val t = raw.trim().lowercase(Locale.ROOT)
        if (t.isEmpty()) return null
        FileCategory.byKey(t)?.let { return it.key }
        return when (t) {
            "document", "documents", "文稿" -> FileCategory.DOC.key
            "image", "images", "img", "picture", "photo", "照片", "图像" -> FileCategory.IMAGE.key
            "video", "videos", "movie", "影片" -> FileCategory.VIDEO.key
            "audio", "music", "sound", "音乐" -> FileCategory.AUDIO.key
            "archive", "archives", "zip", "压缩" -> FileCategory.ARCHIVE.key
            "apk", "app", "installer", "应用", "安装文件" -> FileCategory.APK.key
            "others", "其它" -> FileCategory.OTHER.key
            else -> null
        }
    }

    private fun typeAlts(raw: String): List<String> =
        raw.split('|', '｜').map { typeKeyOf(it) }.filterNotNull().distinct()

    private fun parseSizeBytes(raw: String): Long? {
        val s = normalizedSizeText(raw)
        val m = Regex("^(\\d+(?:\\.\\d+)?)(b|byte|bytes|字节|k|kb|kib|千字节|m|mb|mib|兆|g|gb|gib|吉|t|tb|tib|太)?$")
            .matchEntire(s) ?: return null
        val num = m.groupValues[1].toDoubleOrNull() ?: return null
        if (num.isNaN() || num.isInfinite()) return null
        val factor = when (m.groupValues[2]) {
            "", "b", "byte", "bytes", "字节" -> 1.0
            "k", "kb", "kib", "千字节" -> 1024.0
            "m", "mb", "mib", "兆" -> 1024.0 * 1024.0
            "g", "gb", "gib", "吉" -> 1024.0 * 1024.0 * 1024.0
            "t", "tb", "tib", "太" -> 1024.0 * 1024.0 * 1024.0 * 1024.0
            else -> return null
        }
        val v = num * factor
        if (v >= Long.MAX_VALUE.toDouble()) return Long.MAX_VALUE
        return v.toLong()
    }

    /**
     * v1.7.32 修复：数字里的逗号只按标准千分位（`1,234` / `12,345,678` / `1,000.5`）接受；
     * `1,2` / `12,34` / 全半角混用等非法写法返回 null，让整个条件按非法忽略，
     * 不再把 `coloncount:1,2` / `commacount:1,2` / `size:1,5mb` 静默拼成 12 / 15MB。
     * v1.7.34 修复：首组带前导零的 `0,123` / `01,234` / `00,500` 以及 `1,000.` 也不再当合法千分位。
     */
    private fun normalizeThousandsNumber(raw: String): String? {
        val s = raw.trim()
        if (s.isEmpty()) return null
        if (!s.contains(',') && !s.contains('，')) return s
        if (s.contains(',') && s.contains('，')) return null
        val sep = if (s.contains(',')) ',' else '，'
        val dot = s.indexOf('.')
        if (dot >= 0 && s.indexOf('.', dot + 1) >= 0) return null
        val intPart = if (dot >= 0) s.substring(0, dot) else s
        val fracPart = if (dot >= 0) s.substring(dot + 1) else ""
        if (dot >= 0 && fracPart.isEmpty()) return null
        if (fracPart.any { it !in '0'..'9' }) return null
        val parts = intPart.split(sep)
        if (parts.size < 2) return null
        val head = parts[0]
        if (head.isEmpty() || head.length > 3 || head.any { it !in '0'..'9' }) return null
        if (head[0] !in '1'..'9') return null
        if (parts.drop(1).any { it.length != 3 || it.any { c -> c !in '0'..'9' } }) return null
        val grouped = parts.joinToString("")
        return if (dot >= 0) "$grouped.$fracPart" else grouped
    }

    private fun parseDl(raw: String): Long? {
        val s = normalizeThousandsNumber(raw) ?: return null
        if (s.isEmpty() || s.any { it !in '0'..'9' }) return null
        return s.toLongOrNull()
    }

    // v1.7.17：识别大小单位区间「10-20mb」的右侧单位，并把左侧纯数字（10）也按同一单位解析。
    private val SIZE_PLAIN_NUMBER = Regex("^\\d+(?:\\.\\d+)?$")
    private val SIZE_WITH_UNIT = Regex(
        "^\\d+(?:\\.\\d+)?(b|byte|bytes|字节|k|kb|kib|千字节|m|mb|mib|兆|g|gb|gib|吉|t|tb|tib|太)$",
    )

    private fun normalizedSizeText(raw: String): String {
        val s = raw.trim().lowercase(Locale.ROOT).replace(" ", "")
        // 数字部分到单位前为止；非法千分位逗号原样保留，让后面的 SIZE_* 正则直接判失败
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c in '0'..'9' || c == '.' || c == ',' || c == '，') i++ else break
        }
        if (i == 0) return s
        val num = normalizeThousandsNumber(s.substring(0, i)) ?: return s
        return num + s.substring(i)
    }

    private fun sizeUnitOf(raw: String): String? =
        SIZE_WITH_UNIT.matchEntire(normalizedSizeText(raw))?.groupValues?.get(1)

    private fun plainSizeNumber(raw: String): String? {
        val s = normalizedSizeText(raw)
        return if (SIZE_PLAIN_NUMBER.matches(s)) s else null
    }

    private fun parseNumCmp(raw: String, isSize: Boolean): NumCmp? {
        val s = raw.trim().lowercase(Locale.ROOT)
        if (s.isEmpty()) return null
        fun parseVal(x: String): Long? = if (isSize) parseSizeBytes(x) else parseDl(x)
        val hasCmp = s.startsWith(">") || s.startsWith("<") || s.startsWith("=")
        if (!hasCmp) {
            val sep = when {
                s.contains("..") -> ".."
                s.contains("~") -> "~"
                s.contains("～") -> "～"
                s.contains("-") -> "-"
                else -> null
            }
            if (sep != null) {
                val parts = s.split(sep)
                if (parts.size != 2) return null
                val leftRaw = parts[0].trim()
                val rightRaw = parts[1].trim()
                val b = parseVal(rightRaw) ?: return null
                val a = if (isSize) {
                    val rightUnit = sizeUnitOf(rightRaw)
                    val leftNum = plainSizeNumber(leftRaw)
                    if (rightUnit != null && leftNum != null) {
                        parseSizeBytes(leftNum + rightUnit) ?: return null
                    } else {
                        parseVal(leftRaw) ?: return null
                    }
                } else {
                    parseVal(leftRaw) ?: return null
                }
                if (a > b) return null
                return NumCmp(min = a, max = b)
            }
        }
        val m = Regex("^(>=|<=|==|>|<|=)?\\s*(.+)$").matchEntire(s) ?: return null
        val op = m.groupValues[1].ifEmpty { "=" }
        val n = parseVal(m.groupValues[2]) ?: return null
        return when (op) {
            ">" -> NumCmp(min = n, minExclusive = true)
            ">=" -> NumCmp(min = n)
            "<" -> NumCmp(max = n, maxExclusive = true)
            "<=" -> NumCmp(max = n)
            else -> NumCmp(min = n, max = n)
        }
    }

    private fun parseTimeCond(raw: String): TimeCond? {
        val s = raw.trim().lowercase(Locale.ROOT).replace(" ", "")
        if (s.isEmpty()) return null
        if (s == "unknown" || s == "未知" || s == "未知时间" || s == "无时间") return TimeCond.Unknown
        val rel = Regex("^(\\d+)(d|天|日|h|小时|时)$").matchEntire(s)
        if (rel != null) {
            val n = rel.groupValues[1].toLongOrNull() ?: return null
            val unit = when (rel.groupValues[2]) {
                "h", "小时", "时" -> 3600L
                else -> 86400L
            }
            val sec = if (n > Long.MAX_VALUE / unit) Long.MAX_VALUE else n * unit
            return TimeCond.Within(sec)
        }
        val sep = when {
            s.contains("..") -> ".."
            s.contains("~") -> "~"
            s.contains("～") -> "～"
            else -> null
        }
        if (sep != null) {
            val parts = s.split(sep)
            if (parts.size != 2) return null
            val start = Formats.dateStartSec(parts[0]) ?: return null
            val end = Formats.dateEndSec(parts[1]) ?: return null
            if (start > end) return null
            return TimeCond.Between(start, end)
        }
        val m = Regex("^(>=|<=|==|>|<|=)?\\s*(.+)$").matchEntire(s) ?: return null
        val op = m.groupValues[1].ifEmpty { "=" }
        val date = m.groupValues[2].trim()
        val start = Formats.dateStartSec(date) ?: return null
        val end = Formats.dateEndSec(date) ?: return null
        return when (op) {
            ">" -> TimeCond.Gt(end)
            ">=" -> TimeCond.Ge(start)
            "<" -> TimeCond.Lt(start)
            "<=" -> TimeCond.Le(end)
            else -> TimeCond.EqDay(start, end)
        }
    }

    /** v1.7.21：小时（0~23）/ 年份（1970~2100）/ 月份（1~12）的数值比较，越界按非法忽略。v1.7.23 增加日（1~31）/季度（1~4）。 */
    private fun parseBoundedNumCmp(raw: String, field: Field): NumCmp? {
        val input = if (field == Field.QUARTER) normalizeQuarterValue(raw) else raw
        val cmp = parseNumCmp(input, isSize = false) ?: return null
        val (lo, hi) = when (field) {
            Field.HOUR -> 0L to 23L
            Field.YEAR -> 1970L to 2100L
            Field.MONTH -> 1L to 12L
            Field.DAY -> 1L to 31L
            Field.QUARTER -> 1L to 4L
            else -> return cmp
        }
        if (cmp.min != null && (cmp.min < lo || cmp.min > hi || (cmp.minExclusive && cmp.min >= hi))) return null
        if (cmp.max != null && (cmp.max < lo || cmp.max > hi || (cmp.maxExclusive && cmp.max <= lo))) return null
        return cmp
    }

    /** v1.7.23：季度写法归一：Q1~Q4 / 第1季度~第4季度 → 1~4；区间两侧也可写（Q1-Q2 → 1-2）。 */
    private fun normalizeQuarterValue(raw: String): String {
        var s = raw.trim()
        // v1.7.23 修复：Q 后面的数字两侧加边界，避免 Q11 / Q12 / Q13 / Q14 被截成合法的 Q1~Q4
        s = Regex("(?i)(?<![a-z0-9])q\\s*([1-4])(?![0-9])").replace(s) { it.groupValues[1] }
        s = Regex("(?<![0-9])第?([1-4])季度(?![0-9])").replace(s) { it.groupValues[1] }
        return s
    }

    private fun parseTerm(raw: String): Term? {
        val idx = raw.indexOfAny(charArrayOf(':', '：'))
        if (idx <= 0) {
            val alts = textAlts(raw)
            return if (alts.isEmpty()) null else Term(Rule.Text(Field.ANY, alts))
        }
        val prefix = raw.substring(0, idx).trim().lowercase(Locale.ROOT)
        val value = raw.substring(idx + 1).trim()
        val field = when (prefix) {
            "name", "文件名" -> Field.NAME
            "ext", "后缀" -> Field.EXT
            "path", "dir", "文件夹", "目录" -> Field.PATH
            "up", "uploader", "上传者", "上传" -> Field.UPLOADER
            "group", "群", "群名", "群聊" -> Field.GROUP
            "type", "类型", "分类" -> Field.TYPE
            "size", "大小" -> Field.SIZE
            "dl", "download", "downloads", "下载", "下载次数" -> Field.DOWNLOADS
            "len", "namelen", "name_len", "文件名长度", "名称长度" -> Field.NAME_LEN
            "depth", "folderdepth", "folder_depth", "深度", "文件夹深度", "目录深度" -> Field.FOLDER_DEPTH
            "time", "date", "日期", "时间", "上传时间" -> Field.TIME
            "re", "regex", "正则" -> Field.REGEX
            "md5", "md5哈希", "哈希" -> Field.MD5
            "id", "fileid", "file_id", "文件id" -> Field.FILE_ID
            "base", "basename", "base_name", "基名", "文件名主体" -> Field.BASE
            "folder", "foldername", "folder_name", "文件夹名", "目录名", "直接目录" -> Field.FOLDER_NAME
            "hour", "uploadhour", "upload_hour", "上传小时", "小时" -> Field.HOUR
            "weekday", "week", "星期", "上传星期", "周" -> Field.WEEKDAY
            "year", "uploadyear", "upload_year", "年份", "上传年份" -> Field.YEAR
            "month", "uploadmonth", "upload_month", "月份", "上传月份" -> Field.MONTH
            // v1.7.23
            "day", "uploadday", "upload_day", "上传日", "上传几号", "几号" -> Field.DAY
            "quarter", "uploadquarter", "upload_quarter", "季度", "上传季度" -> Field.QUARTER
            "pathlen", "path_len", "pathlength", "路径长度", "文件夹路径长度", "目录长度" -> Field.PATH_LEN
            "groupcode", "group_code", "群号", "群代码", "群聊号" -> Field.GROUP_CODE
            "dup", "dupe", "duplicate", "重复", "重复文件" -> Field.DUPLICATE
            // v1.7.24
            "baselen", "base_len", "basename_len", "base_length", "主体长度", "文件名主体长度", "基名长度" -> Field.BASE_LEN
            "extlen", "ext_len", "extensionlen", "extension_len", "扩展名长度", "后缀长度" -> Field.EXT_LEN
            "uplen", "up_len", "uplength", "uploader_len", "uploaderlen", "上传者长度", "上传者名长度" -> Field.UPLOADER_LEN
            "foldernamelen", "folder_name_len", "folder_namelen", "foldername_len", "文件夹名长度", "目录名长度", "直接目录长度" -> Field.FOLDER_NAME_LEN
            // v1.7.25
            "digitcount", "digit_count", "digits", "数字个数", "数字数量", "数字数", "文件名数字数" -> Field.DIGIT_COUNT
            "lettercount", "letter_count", "letters", "字母个数", "字母数量", "字母数", "文件名字母数" -> Field.LETTER_COUNT
            "cjkcount", "cjk_count", "chinesecount", "chinese_count", "汉字个数", "汉字数", "中文个数", "中文字数", "文件名中文数" -> Field.CJK_COUNT
            "spacecount", "space_count", "spaces", "空格个数", "空格数", "文件名空格数" -> Field.SPACE_COUNT
            // v1.7.27
            "punctcount", "punct_count", "puncts", "punctuationcount", "punctuation_count", "标点个数", "标点数量", "标点数", "标点符号个数", "文件名标点数" -> Field.PUNCT_COUNT
            "fullwidthcount", "fullwidth_count", "fullwidths", "全角个数", "全角数量", "全角字符个数", "全角字符数", "文件名全角数" -> Field.FULLWIDTH_COUNT
            "uppercount", "upper_count", "uppercasecount", "uppercase_count", "uppercase", "upper", "大写个数", "大写数量", "大写字母个数", "大写字母数", "文件名字母大写数" -> Field.UPPER_COUNT
            "lowercount", "lower_count", "lowercasecount", "lowercase_count", "lowercase", "lower", "小写个数", "小写数量", "小写字母个数", "小写字母数", "文件名小写字母数" -> Field.LOWER_COUNT
            // v1.7.29
            "underscorecount", "underscore_count", "underscores", "下划线个数", "下划线数量", "下划线数", "文件名下划线数" -> Field.UNDERSCORE_COUNT
            "hyphencount", "hyphen_count", "hyphens", "dashcount", "dash_count", "dashes", "连字符个数", "连字符数", "横线个数", "横线数", "文件名连字符数" -> Field.HYPHEN_COUNT
            "questioncount", "question_count", "questions", "qmarkcount", "qmark_count", "问号个数", "问号数量", "问号数", "文件名问号数" -> Field.QUESTION_COUNT
            "bracketcount", "bracket_count", "brackets", "parencount", "paren_count", "括号个数", "括号数量", "括号数", "括号字符个数", "文件名括号数" -> Field.BRACKET_COUNT
            // v1.7.31
            "coloncount", "colon_count", "colons", "冒号个数", "冒号数量", "冒号数", "文件名冒号数" -> Field.COLON_COUNT
            "semicoloncount", "semicolon_count", "semicolons", "分号个数", "分号数量", "分号数", "文件名分号数" -> Field.SEMICOLON_COUNT
            "commacount", "comma_count", "commas", "逗号个数", "逗号数量", "逗号数", "文件名逗号数" -> Field.COMMA_COUNT
            "symbolcount", "symbol_count", "symbols", "符号个数", "符号数量", "符号数", "特殊符号个数", "特殊符号数量", "特殊符号数", "文件名符号数", "文件名符号数量" -> Field.SYMBOL_COUNT
            // v1.7.33
            "anylettercount", "any_letter_count", "alllettercount", "all_letter_count", "unicodelettercount", "unicode_letter_count", "任意字母个数", "任意字母数量", "任意字母数", "Unicode字母个数", "全字母个数", "文件名任意字母数" -> Field.ANY_LETTER_COUNT
            "alnumcount", "alnum_count", "alnum", "letterdigitcount", "letter_digit_count", "字母数字个数", "字母数字数量", "字母数字数", "字母和数字个数", "字母或数字个数", "文件名字母数字数" -> Field.ALNUM_COUNT
            "markcount", "mark_count", "marks", "combiningmarkcount", "combining_mark_count", "组合记号个数", "组合记号数量", "组合记号数", "组合符号个数", "变音符个数", "文件名组合记号数" -> Field.MARK_COUNT
            "controlcount", "control_count", "controls", "formatcount", "format_count", "控制字符个数", "控制字符数量", "控制字符数", "格式字符个数", "不可见字符个数", "文件名控制字符数" -> Field.CONTROL_COUNT
            // v1.7.35
            "vowelcount", "vowel_count", "vowels", "vowel", "元音个数", "元音数量", "元音数", "元音字母个数", "元音字母数量", "元音字母数", "文件名元音数" -> Field.VOWEL_COUNT
            "consonantcount", "consonant_count", "consonants", "consonant", "辅音个数", "辅音数量", "辅音数", "辅音字母个数", "辅音字母数量", "辅音字母数", "文件名辅音数" -> Field.CONSONANT_COUNT
            "wordcount", "word_count", "words", "segmentcount", "segment_count", "segments", "字母数字段个数", "字母数字段数", "词段个数", "词段数", "单词个数", "单词数", "文件名词段数", "文件名单词数" -> Field.WORD_COUNT
            "repeatcount", "repeat_count", "repeatedcount", "repeated_count", "dupcharcount", "dup_char_count", "重复字符个数", "重复字符数", "重复字符数量", "重复个数", "重复数", "文件名重复字符数" -> Field.REPEAT_COUNT
            // v1.7.37
            "uniquecount", "unique_count", "uniques", "distinctcount", "distinct_count", "distinct", "differentcount", "different_count", "不同字符数", "不同字符个数", "不重复字符数", "不重复字符个数", "去重字符数", "唯一字符数", "字符种类数", "文件名不同字符数" -> Field.UNIQUE_COUNT
            "maxwordlen", "max_word_len", "maxwordlength", "max_word_length", "longestword", "longest_word", "longestwordlen", "longest_word_len", "最长词段长度", "最长词段", "词段最长长度", "最长的词段长度", "最长字母数字段长度", "文件名最长词段长度" -> Field.MAX_WORD_LEN
            "asciicount", "ascii_count", "ascii", "asciis", "asciicharcount", "ascii_char_count", "ascii字符数", "ascii字符个数", "ascii个数", "ascii字符数量", "ASCII字符数", "ASCII字符个数", "ASCII个数", "文件名ascii字符数" -> Field.ASCII_COUNT
            "emojicount", "emoji_count", "emojis", "emoji", "astralcount", "astral_count", "supplementarycount", "supplementary_count", "emoji个数", "emoji数量", "emoji数", "表情个数", "表情符号个数", "补充平面字符数", "补充平面字符个数", "扩展区字符数", "增补字符数", "文件名emoji数" -> Field.EMOJI_COUNT
            // v1.7.39
            "dotcount", "dot_count", "dots", "periodcount", "period_count", "periods", "点号个数", "点号数", "点号数量", "句点个数", "句点数", "句点数量", "小数点个数", "文件名点号数" -> Field.DOT_COUNT
            "nonasciicount", "non_ascii_count", "nonascii", "non_ascii", "nonasciichars", "non_ascii_chars", "非ascii字符数", "非ascii字符个数", "非ascii个数", "非ascii字符数量", "文件名非ascii字符数" -> Field.NON_ASCII_COUNT
            "minwordlen", "min_word_len", "minwordlength", "min_word_length", "shortestword", "shortest_word", "shortestwordlen", "shortest_word_len", "最短词段长度", "最短词段", "词段最短长度", "最短的字母数字段长度", "最短字母数字段长度", "文件名最短词段长度" -> Field.MIN_WORD_LEN
            "utf8len", "utf8_len", "utf8length", "utf8_length", "nameutf8", "name_utf8", "nameutf8len", "name_utf8_len", "utf8bytes", "utf8_bytes", "namebytes", "name_bytes", "utf8字节数", "文件名utf8字节数", "文件名utf8长度", "utf8长度", "字节长度", "文件名字节数", "文件名字节长度" -> Field.UTF8_LEN
            else -> Field.ANY
        }
        if (field == Field.ANY) {
            // 不认识的 xxx:yyy 仍按普通词走全字段匹配（v1.7.14 行为）；同样支持 | 或条件
            val alts = textAlts(raw)
            return if (alts.isEmpty()) null else Term(Rule.Text(Field.ANY, alts))
        }
        // 认识的前缀但值是空的（如只写了 `ext:`）：忽略这个词，避免误伤成「全不命中」
        if (value.isEmpty()) return null
        return when (field) {
            Field.EXT -> {
                val alts = ArrayList<String>()
                for (part in value.split('|', '｜')) {
                    val w = part.trim().trimStart('.').lowercase(Locale.ROOT)
                    // v1.7.15：ext: 的值只有前导点（ext:. / ext:...）按空值忽略；| 分支里只有点的分支也丢掉
                    if (w.isEmpty()) continue
                    alts.add(w)
                }
                if (alts.isEmpty()) null else Term(Rule.Text(Field.EXT, alts.distinct()))
            }
            Field.TYPE -> {
                val alts = typeAlts(value)
                if (alts.isEmpty()) null else Term(Rule.Text(Field.TYPE, alts))
            }
            Field.NAME, Field.BASE, Field.PATH, Field.UPLOADER, Field.GROUP, Field.MD5, Field.FILE_ID, Field.FOLDER_NAME, Field.GROUP_CODE -> {
                val alts = textAlts(value)
                if (alts.isEmpty()) null else Term(Rule.Text(field, alts))
            }
            Field.SIZE -> parseNumCmp(value, isSize = true)?.let { Term(Rule.Number(Field.SIZE, it)) }
            Field.DOWNLOADS, Field.NAME_LEN, Field.FOLDER_DEPTH, Field.PATH_LEN,
            Field.BASE_LEN, Field.EXT_LEN, Field.UPLOADER_LEN, Field.FOLDER_NAME_LEN,
            Field.DIGIT_COUNT, Field.LETTER_COUNT, Field.CJK_COUNT, Field.SPACE_COUNT,
            Field.PUNCT_COUNT, Field.FULLWIDTH_COUNT, Field.UPPER_COUNT, Field.LOWER_COUNT,
            Field.UNDERSCORE_COUNT, Field.HYPHEN_COUNT, Field.QUESTION_COUNT, Field.BRACKET_COUNT,
            Field.COLON_COUNT, Field.SEMICOLON_COUNT, Field.COMMA_COUNT, Field.SYMBOL_COUNT,
            Field.ANY_LETTER_COUNT, Field.ALNUM_COUNT, Field.MARK_COUNT, Field.CONTROL_COUNT,
            Field.VOWEL_COUNT, Field.CONSONANT_COUNT, Field.WORD_COUNT, Field.REPEAT_COUNT,
            Field.UNIQUE_COUNT, Field.MAX_WORD_LEN, Field.ASCII_COUNT, Field.EMOJI_COUNT,
            Field.DOT_COUNT, Field.NON_ASCII_COUNT, Field.MIN_WORD_LEN, Field.UTF8_LEN ->
                parseNumCmp(value, isSize = false)?.let { Term(Rule.Number(field, it)) }
            Field.HOUR, Field.YEAR, Field.MONTH, Field.DAY, Field.QUARTER ->
                parseBoundedNumCmp(value, field)?.let { Term(Rule.Number(field, it)) }
            Field.DUPLICATE -> {
                val byMd5 = when (value.trim().lowercase(Locale.ROOT)) {
                    "md5", "hash", "哈希", "md5哈希" -> true
                    "name", "文件名", "同名", "名称" -> false
                    else -> return null
                }
                Term(Rule.Duplicate(byMd5))
            }
            Field.WEEKDAY -> {
                val mask = ScanConfig.parseWeekdayMask(value)
                if (mask == 0) null else Term(Rule.Weekday(mask))
            }
            Field.TIME -> parseTimeCond(value)?.let { Term(Rule.Time(it)) }
            Field.REGEX -> {
                val re = runCatching { Regex(value, RegexOption.IGNORE_CASE) }.getOrNull()
                if (re == null) null else Term(Rule.Pattern(re))
            }
            else -> null
        }
    }

    private fun matchText(valueLower: String, alt: String): Boolean =
        if (Wildcard.hasWildcard(alt)) Wildcard.matches(valueLower, alt) else valueLower.contains(alt)

    private fun hit(
        m: MatchEntry,
        rule: Rule,
        nowSec: Long,
        dupNames: Set<String> = emptySet(),
        dupMd5s: Set<String> = emptySet(),
    ): Boolean = when (rule) {
        is Rule.Pattern -> rule.regex.containsMatchIn(m.name)
        is Rule.Duplicate -> if (rule.byMd5) {
            val h = m.md5.trim().lowercase(Locale.ROOT)
            h.isNotEmpty() && h in dupMd5s
        } else {
            val n = m.name.trim().lowercase(Locale.ROOT)
            n.isNotEmpty() && n in dupNames
        }
        is Rule.Number -> {
            val v: Long? = when (rule.field) {
                Field.SIZE -> m.size
                Field.NAME_LEN -> {
                    val n = m.name.trim()
                    n.codePointCount(0, n.length).toLong()
                }
                Field.FOLDER_DEPTH -> ScanConfig.folderDepth(m.folderPath).toLong()
                Field.PATH_LEN -> {
                    val p = m.folderPath.trim()
                    p.codePointCount(0, p.length).toLong()
                }
                Field.BASE_LEN -> {
                    val b = ScanConfig.baseNameWithoutExt(m.name).trim()
                    b.codePointCount(0, b.length).toLong()
                }
                Field.EXT_LEN -> {
                    val e = FileClassifier.extensionOf(m.name)
                    e.codePointCount(0, e.length).toLong()
                }
                Field.UPLOADER_LEN -> {
                    val u = m.uploader.trim()
                    u.codePointCount(0, u.length).toLong()
                }
                Field.FOLDER_NAME_LEN -> {
                    val p = m.folderPath.trim().trimEnd('/', '\\')
                    val folder = p.substringAfterLast('/').substringAfterLast('\\')
                    folder.codePointCount(0, folder.length).toLong()
                }
                Field.DIGIT_COUNT -> countCodePoints(m.name.trim()) { Character.isDigit(it) }
                Field.LETTER_COUNT -> countCodePoints(m.name.trim()) { ScanConfig.isLatinLetterCodePoint(it) }
                Field.CJK_COUNT -> countCodePoints(m.name.trim()) { ScanConfig.isCjkCodePoint(it) }
                Field.SPACE_COUNT -> countCodePoints(m.name.trim()) { Character.isWhitespace(it) }
                Field.PUNCT_COUNT -> countCodePoints(m.name.trim()) { ScanConfig.isPunctuationCodePoint(it) }
                Field.FULLWIDTH_COUNT -> countCodePoints(m.name.trim()) { ScanConfig.isFullwidthCodePoint(it) }
                Field.UPPER_COUNT -> countCodePoints(m.name.trim()) {
                    it in 0x41..0x5A || it in 0xFF21..0xFF3A
                }
                Field.LOWER_COUNT -> countCodePoints(m.name.trim()) {
                    it in 0x61..0x7A || it in 0xFF41..0xFF5A
                }
                Field.UNDERSCORE_COUNT -> countCodePoints(m.name.trim()) { it == 0x5F || it == 0xFF3F }
                Field.HYPHEN_COUNT -> countCodePoints(m.name.trim()) {
                    it == 0x2D || it in 0x2010..0x2015 || it == 0x2212 || it == 0xFE63 || it == 0xFF0D
                }
                Field.QUESTION_COUNT -> countCodePoints(m.name.trim()) { it == 0x3F || it == 0xFF1F }
                Field.BRACKET_COUNT -> countCodePoints(m.name.trim()) { isBracketCodePoint(it) }
                Field.COLON_COUNT -> countCodePoints(m.name.trim()) { it == 0x3A || it == 0xFF1A }
                Field.SEMICOLON_COUNT -> countCodePoints(m.name.trim()) { it == 0x3B || it == 0xFF1B }
                Field.COMMA_COUNT -> countCodePoints(m.name.trim()) { it == 0x2C || it == 0xFF0C }
                Field.SYMBOL_COUNT -> countCodePoints(m.name.trim()) { isSymbolCodePoint(it) }
                Field.ANY_LETTER_COUNT -> countCodePoints(m.name.trim()) { Character.isLetter(it) }
                Field.ALNUM_COUNT -> countCodePoints(m.name.trim()) { Character.isLetterOrDigit(it) }
                Field.MARK_COUNT -> countCodePoints(m.name.trim()) {
                    val t = Character.getType(it)
                    t == Character.NON_SPACING_MARK.toInt() ||
                        t == Character.COMBINING_SPACING_MARK.toInt() ||
                        t == Character.ENCLOSING_MARK.toInt()
                }
                Field.CONTROL_COUNT -> countCodePoints(m.name.trim()) {
                    val t = Character.getType(it)
                    t == Character.CONTROL.toInt() || t == Character.FORMAT.toInt()
                }
                Field.VOWEL_COUNT -> countCodePoints(m.name.trim()) { isLatinVowelCodePoint(it) }
                Field.CONSONANT_COUNT -> countCodePoints(m.name.trim()) { isLatinConsonantCodePoint(it) }
                Field.WORD_COUNT -> countWordSegments(m.name.trim())
                Field.REPEAT_COUNT -> countRepeatedExcessCodePoints(m.name.trim())
                Field.UNIQUE_COUNT -> countDistinctCodePoints(m.name.trim())
                Field.MAX_WORD_LEN -> maxWordSegmentLength(m.name.trim())
                Field.ASCII_COUNT -> countAsciiCodePoints(m.name.trim())
                Field.EMOJI_COUNT -> countEmojiCodePoints(m.name.trim())
                Field.DOT_COUNT -> countDotCodePoints(m.name.trim())
                Field.NON_ASCII_COUNT -> countNonAsciiCodePoints(m.name.trim())
                Field.MIN_WORD_LEN -> minWordSegmentLength(m.name.trim())
                Field.UTF8_LEN -> m.name.trim().toByteArray(Charsets.UTF_8).size.toLong()
                Field.HOUR -> if (m.uploadTimeSec > 0L) ScanConfig.beijingHour(m.uploadTimeSec).toLong() else null
                Field.YEAR -> if (m.uploadTimeSec > 0L) ScanConfig.beijingYear(m.uploadTimeSec).toLong() else null
                Field.MONTH -> if (m.uploadTimeSec > 0L) ScanConfig.beijingMonth(m.uploadTimeSec).toLong() else null
                Field.DAY -> if (m.uploadTimeSec > 0L) ScanConfig.beijingDay(m.uploadTimeSec).toLong() else null
                Field.QUARTER -> if (m.uploadTimeSec > 0L) ScanConfig.beijingQuarter(m.uploadTimeSec).toLong() else null
                else -> m.downloadTimes.toLong()
            }
            v != null && rule.cmp.test(v)
        }
        is Rule.Time -> rule.cond.test(m.uploadTimeSec, nowSec)
        is Rule.Weekday -> {
            if (m.uploadTimeSec <= 0L) false else {
                val wd = ScanConfig.beijingWeekday(m.uploadTimeSec)
                wd in 1..7 && (rule.mask and (1 shl (wd - 1))) != 0
            }
        }
        is Rule.Text -> when (rule.field) {
            Field.ANY -> {
                val fields = listOf(
                    m.name.lowercase(Locale.ROOT),
                    m.folderPath.lowercase(Locale.ROOT),
                    m.uploader.lowercase(Locale.ROOT),
                    m.groupName.lowercase(Locale.ROOT),
                    m.groupCode.toString(),
                )
                rule.alts.any { alt -> fields.any { matchText(it, alt) } }
            }
            Field.NAME -> {
                val n = m.name.lowercase(Locale.ROOT)
                rule.alts.any { matchText(n, it) }
            }
            Field.BASE -> {
                val b = ScanConfig.baseNameWithoutExt(m.name).lowercase(Locale.ROOT)
                rule.alts.any { matchText(b, it) }
            }
            Field.MD5 -> {
                val h = m.md5.trim().lowercase(Locale.ROOT)
                h.isNotEmpty() && rule.alts.any { matchText(h, it) }
            }
            Field.FILE_ID -> {
                // v1.7.20 修复：文件 ID 为空/纯空白时不参与匹配（否则 id:* 会把没有 ID 的条目也捞出来，和 md5 栏位口径不一致）
                val id = m.fileId.trim().lowercase(Locale.ROOT)
                id.isNotEmpty() && rule.alts.any { matchText(id, it) }
            }
            Field.EXT -> {
                val ext = FileClassifier.extensionOf(m.name).lowercase(Locale.ROOT)
                rule.alts.any { want ->
                    when {
                        want in NO_EXT_ALIASES -> ext.isEmpty()
                        Wildcard.hasWildcard(want) -> Wildcard.matches(ext, want)
                        else -> ext == want
                    }
                }
            }
            Field.PATH -> {
                val p = m.folderPath.lowercase(Locale.ROOT)
                rule.alts.any { matchText(p, it) }
            }
            Field.UPLOADER -> {
                val u = m.uploader.lowercase(Locale.ROOT)
                rule.alts.any { matchText(u, it) }
            }
            Field.GROUP -> {
                val gn = m.groupName.lowercase(Locale.ROOT)
                val code = m.groupCode.toString()
                rule.alts.any { matchText(gn, it) || matchText(code, it) }
            }
            Field.GROUP_CODE -> {
                // v1.7.23：只匹配群号数字；群号 <= 0 视为无效不命中
                val code = if (m.groupCode > 0L) m.groupCode.toString() else ""
                code.isNotEmpty() && rule.alts.any { matchText(code, it) }
            }
            Field.FOLDER_NAME -> {
                val p = m.folderPath.trim().trimEnd('/', '\\')
                val folder = p.substringAfterLast('/').substringAfterLast('\\').lowercase(Locale.ROOT)
                folder.isNotEmpty() && rule.alts.any { matchText(folder, it) }
            }
            Field.TYPE -> rule.alts.any { it == m.category.key }
            else -> false
        }
    }

    private fun isBracketCodePoint(cp: Int): Boolean = when (cp) {
        0x28, 0x29, 0x5B, 0x5D, 0x7B, 0x7D,
        0xFF08, 0xFF09, 0xFF3B, 0xFF3D, 0xFF5B, 0xFF5D,
        0x3010, 0x3011, 0x300A, 0x300B, 0x3008, 0x3009, 0x300C, 0x300D, 0x300E, 0x300F -> true
        else -> false
    }

    /** v1.7.31：Unicode 符号字符（数学/货币/修饰/其他符号；标点、字母、数字、空白不算）。 */
    private fun isSymbolCodePoint(cp: Int): Boolean = when (Character.getType(cp)) {
        Character.MATH_SYMBOL.toInt(),
        Character.CURRENCY_SYMBOL.toInt(),
        Character.MODIFIER_SYMBOL.toInt(),
        Character.OTHER_SYMBOL.toInt(),
        -> true
        else -> false
    }

    /** v1.7.35：英文字母元音（A/E/I/O/U 大小写与全角 ＡＥＩＯＵ／ａｅｉｏｕ）。 */
    private fun isLatinVowelCodePoint(cp: Int): Boolean = when (cp) {
        0x41, 0x45, 0x49, 0x4F, 0x55,
        0x61, 0x65, 0x69, 0x6F, 0x75,
        0xFF21, 0xFF25, 0xFF29, 0xFF2F, 0xFF35,
        0xFF41, 0xFF45, 0xFF49, 0xFF4F, 0xFF55 -> true
        else -> false
    }

    /** v1.7.35：英文字母辅音（A-Z / a-z / 全角 Ａ-Ｚ ａ-ｚ 里去掉元音；中文、带音标字母不算）。 */
    private fun isLatinConsonantCodePoint(cp: Int): Boolean =
        (cp in 0x41..0x5A || cp in 0x61..0x7A || cp in 0xFF21..0xFF3A || cp in 0xFF41..0xFF5A) &&
            !isLatinVowelCodePoint(cp)

    /** v1.7.35：连续「Unicode 字母或数字」段数（汉字算字母；标点 / 空白 / 下划线断段）。 */
    private fun countWordSegments(s: String): Long {
        var n = 0L
        var inWord = false
        var i = 0
        while (i < s.length) {
            val cp = Character.codePointAt(s, i)
            val isWord = Character.isLetterOrDigit(cp)
            if (isWord && !inWord) n++
            inWord = isWord
            i += Character.charCount(cp)
        }
        return n
    }

    /** v1.7.35：重复多出来的字符数：区分大小写统计每个码点频次，k>1 次记 k-1，再求和。 */
    private fun countRepeatedExcessCodePoints(s: String): Long {
        val freq = HashMap<Int, Int>()
        var i = 0
        while (i < s.length) {
            val cp = Character.codePointAt(s, i)
            freq[cp] = (freq[cp] ?: 0) + 1
            i += Character.charCount(cp)
        }
        var n = 0L
        for (c in freq.values) if (c > 1) n += (c - 1)
        return n
    }

    /** v1.7.37：不同码点个数（区分大小写，trim 后含扩展名；emoji 等补充平面算 1 个码点）。 */
    private fun countDistinctCodePoints(s: String): Long {
        val seen = HashSet<Int>()
        var i = 0
        while (i < s.length) {
            val cp = Character.codePointAt(s, i)
            seen.add(cp)
            i += Character.charCount(cp)
        }
        return seen.size.toLong()
    }

    /** v1.7.37：最长连续字母或数字段的码点数（断段规则同 [countWordSegments]；空串/无字母数字为 0）。 */
    private fun maxWordSegmentLength(s: String): Long {
        var maxLen = 0L
        var curLen = 0L
        var i = 0
        while (i < s.length) {
            val cp = Character.codePointAt(s, i)
            if (Character.isLetterOrDigit(cp)) {
                curLen++
                if (curLen > maxLen) maxLen = curLen
            } else {
                curLen = 0L
            }
            i += Character.charCount(cp)
        }
        return maxLen
    }

    /** v1.7.37：ASCII 码点个数（U+0000~U+007F，含半角字母/数字/符号/内部空白；去首尾空白后统计）。 */
    private fun countAsciiCodePoints(s: String): Long = countCodePoints(s) { it in 0..0x7F }

    /** v1.7.37：补充平面码点个数（> U+FFFF，emoji 与扩展区汉字等；每个码点算 1 个，不按 UTF-16 代理对算 2）。 */
    private fun countEmojiCodePoints(s: String): Long =
        countCodePoints(s) { Character.isSupplementaryCodePoint(it) }

    /** v1.7.39：点号个数（半角点 . / 全角点 ． / 句号 。）。 */
    private fun countDotCodePoints(s: String): Long =
        countCodePoints(s) { it == 0x2E || it == 0xFF0E || it == 0x3002 }

    /** v1.7.39：非 ASCII 码点个数（U+0080 起；emoji 等补充平面算 1 个码点）。 */
    private fun countNonAsciiCodePoints(s: String): Long =
        countCodePoints(s) { it !in 0..0x7F }

    /** v1.7.39：最短连续字母或数字段的码点数（断段规则同 [countWordSegments]；没有字母数字段返回 0）。 */
    private fun minWordSegmentLength(s: String): Long {
        var minLen = Long.MAX_VALUE
        var curLen = 0L
        var i = 0
        while (i < s.length) {
            val cp = Character.codePointAt(s, i)
            if (Character.isLetterOrDigit(cp)) {
                curLen++
            } else if (curLen > 0L) {
                if (curLen < minLen) minLen = curLen
                curLen = 0L
            }
            i += Character.charCount(cp)
        }
        if (curLen > 0L && curLen < minLen) minLen = curLen
        return if (minLen == Long.MAX_VALUE) 0L else minLen
    }

    private inline fun countCodePoints(s: String, pred: (Int) -> Boolean): Long {
        var n = 0L
        var i = 0
        while (i < s.length) {
            val cp = Character.codePointAt(s, i)
            if (pred(cp)) n++
            i += Character.charCount(cp)
        }
        return n
    }

    fun filter(
        matches: List<MatchEntry>,
        query: String?,
        nowSec: Long = System.currentTimeMillis() / 1000L,
    ): List<MatchEntry> {
        val tokens = (query ?: "").trim()
            .split(' ', '\t', '\n', '\r', '\u3000')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return matches
        val positive = ArrayList<Term>()
        val negative = ArrayList<Term>()
        for (t in tokens) {
            when {
                t == "-" -> {}
                t.startsWith("-") -> parseTerm(t.substring(1))?.let { negative.add(it) }
                else -> parseTerm(t)?.let { positive.add(it) }
            }
        }
        if (positive.isEmpty() && negative.isEmpty()) return matches
        if (matches.isEmpty()) return matches
        // v1.7.23：只在查询里出现 dup: 时才统计重复键，避免普通预览筛选多扫一遍
        val allRules = positive.map { it.rule } + negative.map { it.rule }
        val needDupName = allRules.any { it is Rule.Duplicate && !it.byMd5 }
        val needDupMd5 = allRules.any { it is Rule.Duplicate && it.byMd5 }
        val dupNames: Set<String> = if (needDupName) {
            matches.asSequence()
                .map { it.name.trim().lowercase(Locale.ROOT) }
                .filter { it.isNotEmpty() }
                .groupingBy { it }.eachCount().filterValues { it >= 2 }.keys
        } else {
            emptySet()
        }
        val dupMd5s: Set<String> = if (needDupMd5) {
            matches.asSequence()
                .map { it.md5.trim().lowercase(Locale.ROOT) }
                .filter { it.isNotEmpty() }
                .groupingBy { it }.eachCount().filterValues { it >= 2 }.keys
        } else {
            emptySet()
        }
        return matches.filter { m ->
            positive.all { hit(m, it.rule, nowSec, dupNames, dupMd5s) } &&
                negative.none { hit(m, it.rule, nowSec, dupNames, dupMd5s) }
        }
    }
}
