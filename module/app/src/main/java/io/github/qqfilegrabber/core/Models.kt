package io.github.qqfilegrabber.core

/** 群信息（群号 + 群名 + 备注）。 */
data class GroupInfo(
    val code: Long,
    val name: String,
    val remark: String = "",
    val memberCount: Int = 0,
) {
    val displayName: String get() = remark.ifBlank { name }.ifBlank { code.toString() }
}

/** 群文件条目（来自 0x6d8 列表的 file_info）。 */
data class FileEntry(
    val fileId: String,
    val name: String,
    val folderId: String,
    val size: Long,
    val busId: Int,
    val uploader: String = "",
    val uploadTimeSec: Long = 0,
    val md5: String = "",
    val downloadTimes: Int = 0,
    val deadTime: Int = 0,
)

/** 扫描命中、等待下载的文件（已算好分类与所在目录路径；多群扫描时带上所属群）。 */
data class MatchEntry(
    val fileId: String,
    val name: String,
    val folderPath: String,
    val category: FileCategory,
    val size: Long,
    val busId: Int,
    val uploader: String = "",
    val uploadTimeSec: Long = 0,
    val md5: String = "",
    val groupCode: Long = 0,
    val groupName: String = "",
    // ---- v1.4.0：热门/失效/排序用 ----
    val downloadTimes: Int = 0,
    val deadTime: Int = 0,
)

/** 扫描时的一页原始条目。 */
sealed class RawItem {
    data class FileItem(val entry: FileEntry) : RawItem()
    data class FolderItem(
        val folderId: String,
        val name: String,
        val parentFolderId: String,
        val fileCount: Int = 0,
    ) : RawItem()
}

/** 一页列表结果（0x6d8 解析后的纯数据）。 */
data class ListPage(
    val items: List<RawItem>,
    val isEnd: Boolean,
    val nextIndex: Int,
    val allFileCount: Int = 0,
)

sealed class ListPageResult {
    data class Ok(val page: ListPage) : ListPageResult()
    data class Error(val message: String) : ListPageResult()
}

/** 列表页数据源：QQ 侧由 OIDB 0x6d8 实现；单元测试用假数据源。 */
interface PageSource {
    fun listPage(folderId: String, startIndex: Int, count: Int): ListPageResult
}
