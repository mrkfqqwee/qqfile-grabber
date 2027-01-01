package io.github.qqfilegrabber

import io.github.qqfilegrabber.core.DownloadInfo
import io.github.qqfilegrabber.core.FileEntry
import io.github.qqfilegrabber.core.ListPage
import io.github.qqfilegrabber.core.ListPageResult
import io.github.qqfilegrabber.core.PageSource
import io.github.qqfilegrabber.core.RawItem
import io.github.qqfilegrabber.core.hexLower

/**
 * QQ 群文件 OIDB 协议封装（QQ 9.x 实测协议，参考 ModernQQ 的 QqBridge 群文件实现）：
 * - 列表：OidbSvc.0x6d8_1（command 1752 / service 1），ReqBody.file_list_info_req → file_list_info_rsp
 * - 下载地址：OidbSvc.0x6d6_2（command 1750 / service 2），download_file_req → download_file_rsp
 */
class GroupFileApi(private val pb: Pb, private val oidb: OidbClient) {

    private data class ListData(
        val retCode: Int,
        val retMsg: String,
        val isEnd: Boolean,
        val nextIndex: Int,
        val allFileCount: Int,
        val role: Int,
        val items: List<Any>,
        val context: ByteArray,
    )

    /** 发一次 0x6d8 列表请求并解析 rsp 外层。失败（超时/解析失败）返回 null。 */
    private fun requestPage(
        groupCode: Long,
        folderId: String,
        startIndex: Int,
        count: Int,
        reqFrom: Int,
        filterCode: Int,
        context: ByteArray,
        fieldFlag: Int? = null,
    ): ListData? {
        val reqBody = pb.newPb("tencent.im.oidb.cmd0x6d8.oidb_0x6d8\$ReqBody") ?: run {
            GrabLog.w("list: 找不到 oidb_0x6d8 ReqBody 类")
            return null
        }
        val listReq = pb.fieldObj(reqBody, "file_list_info_req") ?: run {
            GrabLog.w("list: file_list_info_req 字段缺失")
            return null
        }
        pb.set(listReq, "uint64_group_code", groupCode)
        pb.set(listReq, "uint32_app_id", 3)
        pb.set(listReq, "str_folder_id", folderId)
        pb.set(listReq, "uint32_file_count", count.coerceIn(1, 100))
        pb.set(listReq, "uint32_start_index", startIndex)
        pb.set(listReq, "uint32_all_file_count", 0)
        pb.set(listReq, "uint32_req_from", reqFrom)
        pb.set(listReq, "uint32_filter_code", filterCode)
        pb.set(listReq, "uint32_sort_by", 1)
        pb.set(listReq, "uint32_sort_order", 0)
        pb.set(listReq, "uint32_show_onlinedoc_folder", 0)
        if (context.isNotEmpty()) pb.set(listReq, "bytes_context", pb.byteStringOf(context))
        if (fieldFlag != null) pb.set(listReq, "uint32_field_flag", fieldFlag)
        pb.setHasFlag(listReq, true)
        val body = pb.bytesOf(reqBody) ?: return null
        if (body.isEmpty()) {
            GrabLog.w("list: 请求体为 0 字节 group=$groupCode folder=$folderId")
            return null
        }
        // 单次 2.5s 超时：组合矩阵要试多组，单组等太久会白等（参考 ModernQQ 的取值）
        val rsp = oidb.send("OidbSvc.0x6d8_1", 1752, 1, body, timeoutMs = 2_500L) ?: return null
        if (rsp.result != 0) {
            return ListData(rsp.result, rsp.errorMsg, true, 0, 0, 0, emptyList(), ByteArray(0))
        }
        val rspBody = pb.parse("tencent.im.oidb.cmd0x6d8.oidb_0x6d8\$RspBody", rsp.body) ?: return null
        val listRsp = pb.fieldObj(rspBody, "file_list_info_rsp") ?: run {
            GrabLog.w("list: file_list_info_rsp 字段缺失")
            return null
        }
        return ListData(
            retCode = pb.int(listRsp, "int32_ret_code"),
            retMsg = pb.str(listRsp, "str_ret_msg"),
            isEnd = pb.bool(listRsp, "bool_is_end"),
            nextIndex = pb.int(listRsp, "uint32_next_index"),
            allFileCount = pb.int(listRsp, "uint32_all_file_count"),
            role = pb.int(listRsp, "uint32_role"),
            items = pb.repeatedMessages(listRsp, "rpt_item_list"),
            context = pb.bytes(listRsp, "bytes_context") ?: ByteArray(0),
        )
    }

    private fun normFolder(id: String): String = id.ifBlank { "/" }

    /**
     * 把一页原始 item 映射成 RawItem；如果返回的条目不属于请求目录（QQ 部分参数组合在空文件夹会
     * 返回父目录内容），整体返回 null 让调用方换一组参数重试。
     */
    private fun mapItems(data: ListData, requestedFolderId: String): List<RawItem>? {
        val want = normFolder(requestedFolderId)
        val out = ArrayList<RawItem>(data.items.size)
        for (item in data.items) {
            val type = pb.int(item, "uint32_type")
            val folderInfo = pb.fieldObj(item, "folder_info")
            val fileInfo = pb.fieldObj(item, "file_info")
            val folderId = folderInfo?.let { pb.str(it, "str_folder_id") }.orEmpty()
            val fileId = fileInfo?.let { pb.str(it, "str_file_id") }.orEmpty()
            val isFolder = type == 2 || (folderId.isNotBlank() && fileId.isBlank())
            if (isFolder) {
                folderInfo ?: continue
                val parent = pb.str(folderInfo, "str_parent_folder_id").ifBlank { requestedFolderId }
                if (normFolder(parent) != want) return null
                out.add(
                    RawItem.FolderItem(
                        folderId = folderId,
                        name = pb.str(folderInfo, "str_folder_name"),
                        parentFolderId = parent,
                        fileCount = pb.int(folderInfo, "uint32_total_file_count"),
                    ),
                )
            } else {
                fileInfo ?: continue
                val parent = pb.str(fileInfo, "str_parent_folder_id").ifBlank { requestedFolderId }
                if (normFolder(parent) != want) return null
                out.add(
                    RawItem.FileItem(
                        FileEntry(
                            fileId = fileId,
                            name = pb.str(fileInfo, "str_file_name"),
                            folderId = parent,
                            size = pb.long(fileInfo, "uint64_file_size"),
                            busId = pb.int(fileInfo, "uint32_bus_id"),
                            uploader = pb.str(fileInfo, "str_uploader_name"),
                            uploadTimeSec = pb.long(fileInfo, "uint32_upload_time"),
                            md5 = pb.bytes(fileInfo, "bytes_md5")?.let { hexLower(it) }.orEmpty(),
                            downloadTimes = pb.int(fileInfo, "uint32_download_times"),
                            deadTime = pb.int(fileInfo, "uint32_dead_time"),
                        ),
                    ),
                )
            }
        }
        return out
    }

    /** 一页结果 + 命中的参数组合 + 翻页 context。 */
    class PageHit(
        val combo: Pair<Int, Int>,
        val page: ListPage,
        val context: ByteArray,
    )

    /**
     * 直接请求一页（供 OidbPageSource 调用）。
     *
     * 关键（真机反馈修复，参考 ModernQQ 的实测结论）：**不能拿到第一个 retCode==0 就收手**——
     * QQ 有些 (filterCode, reqFrom) 组合会「成功但返回空列表」，而另一组才回真正的文件。
     * 所以把组合挨个试一遍，取「文件数最多」的一页，遇到 files>0 立即采用；
     * 全部组合都没文件时，再做两步兜底：① 空页且 isEnd=false 带 context 的分页兜底；② field_flag=0xFFFFFF 兜底。
     *
     * @param trustFirstCombo 为 true 时（第一个组合是本群已跑通过的 hintCombo），它只要正常回包
     *   （哪怕空页或只有文件夹）就直接采用，不再扫剩余组合，避免空目录白等。
     */
    internal fun fetchPage(
        groupCode: Long,
        folderId: String,
        startIndex: Int,
        count: Int,
        ctx: ByteArray,
        combos: List<Pair<Int, Int>>,
        trustFirstCombo: Boolean = false,
    ): PageHit? {
        var best: PageHit? = null
        var bestFiles = 0
        var bestSize = 0
        var lastError = "no attempt"

        for ((idx, combo) in combos.withIndex()) {
            val (filterCode, reqFrom) = combo
            val data = requestPage(groupCode, folderId, startIndex, count, reqFrom, filterCode, ctx, null)
            if (data == null) {
                lastError = "timeout/send failed"
                continue
            }
            if (data.retCode != 0) {
                lastError = "ret=${data.retCode}"
                GrabLog.w("list: ret=${data.retCode} msg=${data.retMsg.take(60)} filter=$filterCode from=$reqFrom")
                continue
            }
            val mapped = mapItems(data, folderId) ?: run {
                GrabLog.w("list: 目录归属不符 filter=$filterCode from=$reqFrom items=${data.items.size}")
                continue
            }
            val files = mapped.count { it is RawItem.FileItem }
            val folders = mapped.size - files
            GrabLog.i("list: filter=$filterCode from=$reqFrom items=${mapped.size} files=$files folders=$folders all=${data.allFileCount} isEnd=${data.isEnd} next=${data.nextIndex}")
            if (best == null || files > bestFiles || (files == bestFiles && mapped.size > bestSize)) {
                best = PageHit(
                    combo = combo,
                    page = ListPage(
                        items = mapped,
                        isEnd = data.isEnd,
                        nextIndex = data.nextIndex,
                        allFileCount = data.allFileCount,
                    ),
                    context = data.context,
                )
                bestFiles = files
                bestSize = mapped.size
            }
            if (files > 0) return best
            if (trustFirstCombo && idx == 0) {
                GrabLog.i("list: 采用本群已验证组合 filter=$filterCode from=$reqFrom（items=${mapped.size}）")
                return best
            }
        }

        val cur = best ?: run {
            GrabLog.w("list: 所有组合都失败（${combos.size} 组，last=$lastError）folder=$folderId")
            return null
        }

        // 兜底 1：整页为空、但服务端说是分页响应（isEnd=false 且带 context）→ 按 context 翻一页
        if (bestFiles == 0 && cur.page.items.isEmpty() && !cur.page.isEnd && cur.context.isNotEmpty()) {
            val paged = requestPage(groupCode, folderId, cur.page.nextIndex, count, cur.combo.second, cur.combo.first, cur.context, null)
            val mapped2 = if (paged != null && paged.retCode == 0) mapItems(paged, folderId) else null
            if (paged != null && mapped2 != null) {
                val files2 = mapped2.count { it is RawItem.FileItem }
                GrabLog.i("list: 空页翻页兜底 start=${cur.page.nextIndex} items=${mapped2.size} files=$files2 isEnd=${paged.isEnd}")
                if (files2 > bestFiles || (files2 == bestFiles && mapped2.size > bestSize)) {
                    best = PageHit(
                        combo = cur.combo,
                        page = ListPage(mapped2, paged.isEnd, paged.nextIndex, paged.allFileCount),
                        context = paged.context,
                    )
                    bestFiles = files2
                    bestSize = mapped2.size
                }
            } else {
                GrabLog.w("list: 空页翻页兜底失败")
            }
        }

        // 兜底 2：显式 field_flag=0xFFFFFF 再请求同一页一次
        if (bestFiles == 0) {
            val b = best!!
            val extra = requestPage(groupCode, folderId, startIndex, count, b.combo.second, b.combo.first, b.context, FIELD_FLAG_ALL)
            val mapped3 = if (extra != null && extra.retCode == 0) mapItems(extra, folderId) else null
            if (extra != null && mapped3 != null) {
                val files3 = mapped3.count { it is RawItem.FileItem }
                GrabLog.i("list: fieldFlag=0xFFFFFF 兜底 items=${mapped3.size} files=$files3")
                if (files3 > bestFiles || (files3 == bestFiles && mapped3.size > bestSize)) {
                    best = PageHit(
                        combo = b.combo,
                        page = ListPage(mapped3, extra.isEnd, extra.nextIndex, extra.allFileCount),
                        context = extra.context,
                    )
                }
            } else {
                GrabLog.w("list: fieldFlag 兜底无结果")
            }
        }
        return best
    }

    /**
     * OIDB 0x6d6_2：取单文件下载地址。
     * 返回 null = 发送/解析失败；DownloadInfo.retCode != 0 = 服务端拒绝。
     */
    fun downloadInfo(groupCode: Long, busId: Int, fileId: String): DownloadInfo? {
        val reqBody = pb.newPb("tencent.im.oidb.cmd0x6d6.oidb_0x6d6\$ReqBody") ?: return null
        val nested = pb.fieldObj(reqBody, "download_file_req") ?: return null
        pb.set(nested, "uint64_group_code", groupCode)
        pb.set(nested, "uint32_app_id", 3)
        pb.set(nested, "uint32_bus_id", busId)
        pb.set(nested, "str_file_id", fileId)
        pb.set(nested, "uint32_url_type", 0)
        pb.set(nested, "bool_thumbnail_req", false)
        pb.set(nested, "bool_preview_req", false)
        pb.setHasFlag(nested, true)
        val body = pb.bytesOf(reqBody) ?: return null
        val rsp = oidb.send("OidbSvc.0x6d6_2", 1750, 2, body) ?: return null
        if (rsp.result != 0) return DownloadInfo(retCode = rsp.result, retMsg = rsp.errorMsg)
        val rspBody = pb.parse("tencent.im.oidb.cmd0x6d6.oidb_0x6d6\$RspBody", rsp.body) ?: return null
        val dl = pb.fieldObj(rspBody, "download_file_rsp") ?: return null
        return DownloadInfo(
            retCode = pb.int(dl, "int32_ret_code"),
            retMsg = pb.str(dl, "str_ret_msg"),
            downloadIp = pb.str(dl, "str_download_ip"),
            downloadDns = pb.strLenient(dl, "str_download_dns"),
            downloadDnsHttps = pb.str(dl, "str_download_dns_https"),
            downloadUrlHex = pb.bytes(dl, "bytes_download_url")?.let { hexLower(it) }.orEmpty(),
            cookieHex = pb.bytes(dl, "bytes_cookie_val")?.let { hexLower(it) }.orEmpty(),
            saveFileName = pb.str(dl, "str_save_file_name"),
            md5Hex = pb.bytes(dl, "bytes_md5")?.let { hexLower(it) }.orEmpty(),
        )
    }

    companion object {
        const val FIELD_FLAG_ALL = 0xFFFFFF

        /** 参数组合顺序与 ModernQQ 一致：主参数 (3,3) 优先，其次各兼容组合。 */
        val COMBOS: List<Pair<Int, Int>> = listOf(
            3 to 3, 0 to 0, 3 to 0, 0 to 3,
            1 to 3, 1 to 0, 5 to 3, 5 to 0,
            2 to 3, 2 to 0, 4 to 3, 4 to 0,
            3 to 1, 0 to 1, 1 to 1, 5 to 1, 2 to 1, 4 to 1,
        )
    }
}

/**
 * [PageSource] 的 QQ 实现：记住当前目录选中的参数组合与翻页 context；
 * 另外记住「这个群里跑通过」的组合（hintCombo），后面换目录时优先试它，省掉前几组超时等待。
 * ScanEngine 按「目录 A 第 0 页 → 第 1 页 → … → 目录 B 第 0 页」顺序调用它。
 *
 * 翻页中途瞬时失败（超时/空回包）时：第一次失败**保留** activeCombo 和 pendingContext，
 * 这样 ScanEngine 自动做的「同页重试一次」还能带着 context 接着翻，不会丢页；
 * 重试仍失败才丢掉状态，下次调用从头试全部组合。
 */
class OidbPageSource(
    private val fetch: (
        folderId: String,
        startIndex: Int,
        count: Int,
        ctx: ByteArray,
        combos: List<Pair<Int, Int>>,
        trustFirst: Boolean,
    ) -> GroupFileApi.PageHit?,
) : PageSource {

    constructor(api: GroupFileApi, groupCode: Long) : this(
        { folderId, startIndex, count, ctx, combos, trustFirst ->
            api.fetchPage(groupCode, folderId, startIndex, count, ctx, combos, trustFirst)
        },
    )

    private var activeFolder: String? = null
    private var activeCombo: Pair<Int, Int>? = null
    private var pendingContext: ByteArray = ByteArray(0)
    private var hintCombo: Pair<Int, Int>? = null
    private var failedOnce = false

    override fun listPage(folderId: String, startIndex: Int, count: Int): ListPageResult {
        if (activeFolder != folderId) {
            activeFolder = folderId
            activeCombo = null
            pendingContext = ByteArray(0)
            failedOnce = false
        }
        val combos = activeCombo?.let { listOf(it) }
            ?: hintCombo?.let { h -> listOf(h) + GroupFileApi.COMBOS.filter { it != h } }
            ?: GroupFileApi.COMBOS
        // 非续页、且第一个组合是本群已验证的 hint：它正常回包（哪怕空页）就直接采用
        val trustFirst = activeCombo == null && hintCombo != null
        val ctx = if (activeCombo != null) pendingContext else ByteArray(0)
        val hit = fetch(folderId, startIndex, count.coerceIn(1, 100), ctx, combos, trustFirst)
        if (hit == null) {
            if (activeCombo != null && !failedOnce) {
                // 续页第一次失败：保留组合与 context，等同页重试带着 context 续翻
                failedOnce = true
                return ListPageResult.Error("0x6d8 列表请求失败（参数组合都未成功）")
            }
            // 首页失败或重试仍失败：清掉组合与 context，下次从头尝试全部组合
            failedOnce = false
            activeCombo = null
            pendingContext = ByteArray(0)
            return ListPageResult.Error("0x6d8 列表请求失败（参数组合都未成功）")
        }
        failedOnce = false
        activeCombo = hit.combo
        hintCombo = hit.combo
        pendingContext = hit.context
        return ListPageResult.Ok(hit.page)
    }
}
