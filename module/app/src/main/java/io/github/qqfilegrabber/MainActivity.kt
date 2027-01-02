package io.github.qqfilegrabber

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.qqfilegrabber.core.BodyCharRules
import io.github.qqfilegrabber.core.DedupeKeep
import io.github.qqfilegrabber.core.DirLayout
import io.github.qqfilegrabber.core.DirTemplateFavorites
import io.github.qqfilegrabber.core.ExcludeExtFavorites
import io.github.qqfilegrabber.core.ExcludeFavorites
import io.github.qqfilegrabber.core.ExcludePathFavorites
import io.github.qqfilegrabber.core.ExcludeUploaderFavorites
import io.github.qqfilegrabber.core.ExtFavorites
import io.github.qqfilegrabber.core.FailureCsv
import io.github.qqfilegrabber.core.FavoriteGroups
import io.github.qqfilegrabber.core.FileCategory
import io.github.qqfilegrabber.core.FilePrefixFavorites
import io.github.qqfilegrabber.core.FilterCodec
import io.github.qqfilegrabber.core.FilterDraft
import io.github.qqfilegrabber.core.FilterPreset
import io.github.qqfilegrabber.core.FilterPresets
import io.github.qqfilegrabber.core.FileNameTemplateFavorites
import io.github.qqfilegrabber.core.Formats
import io.github.qqfilegrabber.core.GroupFilterItem
import io.github.qqfilegrabber.core.GroupInput
import io.github.qqfilegrabber.core.GroupListFilter
import io.github.qqfilegrabber.core.GroupPreset
import io.github.qqfilegrabber.core.GroupPresets
import io.github.qqfilegrabber.core.JobHistory
import io.github.qqfilegrabber.core.JobHistoryCsv
import io.github.qqfilegrabber.core.JobRecord
import io.github.qqfilegrabber.core.KeywordFavorites
import io.github.qqfilegrabber.core.NameMatchMode
import io.github.qqfilegrabber.core.PathFavorites
import io.github.qqfilegrabber.core.PreviewLimit
import io.github.qqfilegrabber.core.PreviewSort
import io.github.qqfilegrabber.core.PruneFavorites
import io.github.qqfilegrabber.core.QuickFilters
import io.github.qqfilegrabber.core.ScanConfig
import io.github.qqfilegrabber.core.SortMode
import io.github.qqfilegrabber.core.UploaderFavorites
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

/**
 * 模块 App 界面：通过本机 127.0.0.1:38471 控制端口与 QQ 进程里的模块通信。
 * 功能：选群（全部群列表 + 搜索 + 手动群号）、选类型/关键词/大小/时间、扫描、抓取、停止、导出清单。
 */
class MainActivity : Activity() {

    private companion object {
        const val KEY_CHECKED_GROUPS = "checked_groups"
        const val KEY_VIBRATE_DONE = "vibrate_done"
        const val KEY_PREVIEW_UNDONE = "preview_only_undone"
        const val KEY_PREVIEW_DOWNLOADED = "preview_only_downloaded"
        const val KEY_PREVIEW_SORT = "preview_sort_key"
        const val KEY_PREVIEW_LIMIT = "preview_limit"
        const val KEY_GROUP_SORT = "group_sort_mode"
    }

    private data class GroupItem(val code: Long, val name: String, val remark: String) {
        val display: String get() = remark.ifBlank { name }.ifBlank { code.toString() }
    }

    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    // v1.1.1：状态轮询、批量查群名各用独立线程——之前都挤在 io 一条线程上，
    // 批量查群名（几十个群号可能跑几十秒）或刷新群列表（最长 12 秒）会把状态轮询/按钮响应全堵在后面，界面看着像死机
    private val pollIo = Executors.newSingleThreadExecutor()
    private val resolveIo = Executors.newSingleThreadExecutor()
    private var destroyed = false
    private var connected = false
    private var busy = false
    private var lastState = ""
    // v1.3.5：没有可用扫描结果时「直接抓取上次扫描结果」按钮置灰；之前一来就亮着，点了才被服务端拒
    private var lastScanReady = false

    private val groupsAll = ArrayList<GroupItem>()
    private val groupsShown = ArrayList<GroupItem>()
    private val groupChecked = LinkedHashSet<Long>()
    private var favGroups: MutableList<Long> = ArrayList()
    // v1.3.0：常用群组（命名保存一批群号）
    private var groupPresets: MutableList<GroupPreset> = ArrayList()
    private lateinit var groupPresetRow: LinearLayout
    private var previewGroupsTotal = 1
    private var previewKey = ""
    // v1.3.3：预览基础 key（任务号 + 扫描统计）与当前任务号；下载结束/切换「只看还没下载」都靠它重新拉预览
    private var previewBaseKey = ""
    private var currentJobId = 0L
    private var speedLastBytes = 0L
    private var speedLastAt = 0L
    private var speedBps = 0L
    // v1.3.0：最近一次下载失败明细（导出失败清单用）
    private var lastDlErrors: List<String> = emptyList()

    private lateinit var tvConn: TextView
    private lateinit var tvHint: TextView
    private lateinit var etSearch: EditText
    // v1.3.2：群列表只看已勾选 / 只看星标
    private lateinit var cbGroupOnlyChecked: CheckBox
    private lateinit var cbGroupOnlyFav: CheckBox
    // v1.7.3：群列表只看未勾选 / 排序
    private lateinit var cbGroupOnlyUnchecked: CheckBox
    private lateinit var btnGroupSort: Button
    private var groupSortMode: String = GroupListFilter.SortMode.DEFAULT.key
    private lateinit var groupScroll: ScrollView
    private lateinit var groupListBox: LinearLayout
    private lateinit var btnSelectAll: Button
    private lateinit var etManual: EditText
    private lateinit var tvSelected: TextView
    private val typeChecks = LinkedHashMap<FileCategory, CheckBox>()
    private lateinit var etCustomExt: EditText
    private lateinit var cbNoExt: CheckBox
    private lateinit var etExcludeExt: EditText
    private lateinit var extFavRow: LinearLayout
    private var favExts: MutableList<String> = ArrayList()
    private lateinit var etKeyword: EditText
    private lateinit var cbWildcard: CheckBox
    private lateinit var cbKeywordAll: CheckBox
    private lateinit var etPathKeyword: EditText
    private lateinit var etUploader: EditText
    private lateinit var etExcludeUploader: EditText
    private lateinit var etExcludePath: EditText
    private lateinit var etMaxResults: EditText
    private lateinit var etMaxTotalMb: EditText
    private lateinit var cbDedupe: CheckBox
    private lateinit var cbForceRedownload: CheckBox
    // v1.2.0 新增控件
    private lateinit var etPrune: EditText
    private lateinit var cbSkipEmpty: CheckBox
    private lateinit var cbOnlyNew: CheckBox
    private lateinit var etAutoRetry: EditText
    private lateinit var etSpeedLimit: EditText
    // v1.3.0 新增控件
    private lateinit var etMaxDepth: EditText
    private lateinit var etMaxScanSec: EditText
    private lateinit var cbVibrateDone: CheckBox
    // v1.3.2 新增控件
    private lateinit var etFilePrefix: EditText
    private lateinit var cbAutoExportFailures: CheckBox
    private lateinit var cbPreviewUndone: CheckBox
    // v1.3.4 新增控件
    private lateinit var etDirTemplate: EditText
    private lateinit var etPerGroupLimit: EditText
    private lateinit var cbVerifyMd5: CheckBox
    private lateinit var etAfterDate: EditText
    private lateinit var etBeforeDate: EditText
    private lateinit var btnGrabLast: Button
    // v1.4.0 新增控件
    private lateinit var uploaderFavRow: LinearLayout
    private var favUploaders: MutableList<String> = ArrayList()
    private lateinit var etMinDownloadTimes: EditText
    private lateinit var cbSkipDead: CheckBox
    private lateinit var cbNfkc: CheckBox
    private lateinit var etPerGroupMaxMb: EditText
    private lateinit var cbWifiOnly: CheckBox
    private lateinit var cbChargeOnly: CheckBox
    private lateinit var etFileNameTemplate: EditText
    // ---- v1.4.2 新增控件 ----
    private lateinit var cbExcludeNoExt: CheckBox
    private lateinit var etMaxDownloadTimes: EditText
    private lateinit var etRecentHours: EditText
    private lateinit var etMinNameLen: EditText
    private lateinit var etMaxNameLen: EditText
    private lateinit var cbOnlyAdded: CheckBox
    private lateinit var cbDedupeByName: CheckBox
    private lateinit var cbAutoCleanParts: CheckBox
    // ---- v1.4.4 新增控件 ----
    private lateinit var cbDuplicatesOnly: CheckBox
    private lateinit var cbDuplicatesByMd5: CheckBox
    private lateinit var cbRequireMd5: CheckBox
    private lateinit var cbNameHasDigit: CheckBox
    private lateinit var cbNameHasCjk: CheckBox
    private lateinit var cbSkipRootFiles: CheckBox
    private lateinit var cbSkipUnknownTime: CheckBox
    private lateinit var pathFavRow: LinearLayout
    private var favPaths: MutableList<String> = ArrayList()
    // ---- v1.4.6 新增控件 ----
    private lateinit var cbNameHasLetter: CheckBox
    private lateinit var cbExcludeNameCjk: CheckBox
    private lateinit var cbExcludeNameDigit: CheckBox
    private lateinit var excludeExtFavRow: LinearLayout
    private var favExcludeExts: MutableList<String> = ArrayList()
    private lateinit var excludeUploaderFavRow: LinearLayout
    private var favExcludeUploaders: MutableList<String> = ArrayList()
    private lateinit var excludePathFavRow: LinearLayout
    private var favExcludePaths: MutableList<String> = ArrayList()
    // ---- v1.4.8 新增控件 ----
    private lateinit var etNameRegex: EditText
    private lateinit var cbKeywordBaseNameOnly: CheckBox
    private lateinit var etUploadHourStart: EditText
    private lateinit var etUploadHourEnd: EditText
    private lateinit var etMinFolderDepth: EditText
    private lateinit var etMaxFolderDepth: EditText
    private lateinit var pruneFavRow: LinearLayout
    private var favPrunes: MutableList<String> = ArrayList()
    private lateinit var fileNameTemplateFavRow: LinearLayout
    private var favFileNameTemplates: MutableList<String> = ArrayList()
    // ---- v1.4.9 新增控件 ----
    private lateinit var etExcludeNameRegex: EditText
    private lateinit var etUploadWeekdays: EditText
    private lateinit var etPreviewQuery: EditText
    // ---- v1.5.0 新增控件 ----
    private lateinit var etPathRegex: EditText
    private lateinit var etExcludeUploaderRegex: EditText
    private lateinit var etUploadYears: EditText
    private var previewSort: String = PreviewSort.DEFAULT
    private val previewSortButtons = LinkedHashMap<String, Button>()
    // ---- v1.6.0 新增控件 ----
    private lateinit var etExcludePathRegex: EditText
    private lateinit var etUploaderRegex: EditText
    private lateinit var etUploadMonths: EditText
    private lateinit var cbOnlyUnknownTime: CheckBox
    private lateinit var cbAutoExportSummary: CheckBox
    // ---- v1.7.0 新增控件 ----
    private lateinit var etExcludeYears: EditText
    private lateinit var etExcludeMonths: EditText
    private lateinit var etExcludeWeekdays: EditText
    private lateinit var cbExcludeNameLetter: CheckBox
    private lateinit var cbAutoExportHtmlReport: CheckBox
    private lateinit var cbPreviewDone: CheckBox
    // ---- v1.7.1 新增控件 ----
    private lateinit var etExcludeAfterDate: EditText
    private lateinit var etExcludeBeforeDate: EditText
    private lateinit var etExcludeHourStart: EditText
    private lateinit var etExcludeHourEnd: EditText
    private lateinit var etExcludeMinNameLen: EditText
    private lateinit var etExcludeMaxNameLen: EditText
    // ---- v1.7.3 新增控件 ----
    private lateinit var cbStrictExtMatch: CheckBox
    private lateinit var cbKeywordCaseSensitive: CheckBox
    private lateinit var cbExcludeKeywordAll: CheckBox
    // ---- v1.7.5 新增控件 ----
    private lateinit var cbOnlyEmpty: CheckBox
    private lateinit var cbSkipHidden: CheckBox
    private lateinit var cbNameStartsWithDigit: CheckBox
    private lateinit var cbPathUploaderAll: CheckBox
    // ---- v1.7.7 新增控件 ----
    private lateinit var cbNameEndsWithDigit: CheckBox
    private lateinit var cbNameHasSpace: CheckBox
    private lateinit var cbExcludeNameSpace: CheckBox
    private lateinit var etExcludeMinMb: EditText
    private lateinit var etExcludeMaxMb: EditText
    // ---- v1.7.8 新增控件 ----
    private lateinit var cbNameEndsWithLetter: CheckBox
    private lateinit var cbExcludeNameEndsWithLetter: CheckBox
    private lateinit var cbExcludeNameStartsWithDigit: CheckBox
    private lateinit var cbNameEndsWithCjk: CheckBox
    // ---- v1.7.10 新增控件 ----
    private lateinit var cbNameStartsWithLetter: CheckBox
    private lateinit var cbExcludeNameStartsWithLetter: CheckBox
    private lateinit var cbExcludeNameEndsWithCjk: CheckBox
    private lateinit var cbExcludeNameEndsWithDigit: CheckBox
    // ---- v1.7.12 新增控件 ----
    private lateinit var cbExtAll: CheckBox
    private lateinit var etKeywordMinHits: EditText
    private lateinit var etExcludeKeywordMinHits: EditText
    private lateinit var etExcludeMinFolderDepth: EditText
    private lateinit var etExcludeMaxFolderDepth: EditText
    // ---- v1.7.14 新增控件 ----
    private lateinit var cbNameStartsWithCjk: CheckBox
    private lateinit var cbExcludeNameStartsWithCjk: CheckBox
    private lateinit var cbOnlyRootFiles: CheckBox
    // ---- v1.7.18 新增控件 ----
    private lateinit var etExtMinHits: EditText
    private lateinit var etExcludeExtMinHits: EditText
    private lateinit var cbNameContainsUploader: CheckBox
    private lateinit var cbExcludeNameContainsUploader: CheckBox
    // ---- v1.7.19 新增控件 ----
    private lateinit var cbNameContainsGroup: CheckBox
    private lateinit var cbExcludeNameContainsGroup: CheckBox
    private lateinit var cbNameContainsGroupCode: CheckBox
    private lateinit var cbExcludeNameContainsGroupCode: CheckBox
    private lateinit var cbRequireUploader: CheckBox
    private lateinit var etMinBaseNameLen: EditText
    private lateinit var etMaxBaseNameLen: EditText
    // ---- v1.7.23 新增控件 ----
    private lateinit var cbNameBaseAllDigits: CheckBox
    private lateinit var cbExcludeNameBaseAllDigits: CheckBox
    // ---- v1.7.24 新增控件 ----
    private lateinit var cbNameBaseAllCjk: CheckBox
    private lateinit var cbExcludeNameBaseAllCjk: CheckBox
    private lateinit var cbNameBaseAllLetter: CheckBox
    private lateinit var cbExcludeNameBaseAllLetter: CheckBox
    // ---- v1.7.25 新增控件 ----
    private lateinit var cbNameBaseAllAlnum: CheckBox
    private lateinit var cbExcludeNameBaseAllAlnum: CheckBox
    private lateinit var cbNameBaseAllCjkLetter: CheckBox
    private lateinit var cbExcludeNameBaseAllCjkLetter: CheckBox
    // ---- v1.7.27 新增控件 ----
    private lateinit var etMinExtLen: EditText
    private lateinit var etMaxExtLen: EditText
    private lateinit var cbNameHasFullwidth: CheckBox
    private lateinit var cbExcludeNameHasFullwidth: CheckBox
    private var previewLimit: Int = PreviewLimit.DEFAULT
    private val previewLimitButtons = LinkedHashMap<Int, Button>()
    private lateinit var filePrefixFavRow: LinearLayout
    private var favFilePrefixes: MutableList<String> = ArrayList()
    private lateinit var dirTemplateFavRow: LinearLayout
    private var favDirTemplates: MutableList<String> = ArrayList()
    private var keywordMode: String = NameMatchMode.CONTAINS.key
    private val keywordModeButtons = LinkedHashMap<String, Button>()
    private var dedupeKeep: String = DedupeKeep.FIRST.key
    private val dedupeKeepButtons = LinkedHashMap<String, Button>()
    private var sortMode: String = ""
    private val sortButtons = LinkedHashMap<String, Button>()
    private var dirLayout: String = DirLayout.CATEGORY.key
    private val dirLayoutButtons = LinkedHashMap<String, Button>()
    private var concurrency: Int = 2
    private val concurrencyButtons = LinkedHashMap<Int, Button>()
    // v1.4.7：批量回填草稿/预设时暂停互斥监听，避免「先把勾打上又被旧状态的反向监听取消」
    private var applyingDraft = false
    private lateinit var presetRow: LinearLayout
    private var presets: MutableList<FilterPreset> = ArrayList()
    private lateinit var tvJobHistory: TextView
    private var jobHistory: MutableList<JobRecord> = ArrayList()
    private var lastRecordedJobId = -1L
    private lateinit var favRow: LinearLayout
    private var favKeywords: MutableList<String> = ArrayList()
    private lateinit var etExclude: EditText
    // v1.3.2：常用排除词
    private lateinit var excludeFavRow: LinearLayout
    private var favExcludeKeywords: MutableList<String> = ArrayList()
    private lateinit var etMinMb: EditText
    private lateinit var etMaxMb: EditText
    private lateinit var etDays: EditText
    private lateinit var etOlderDays: EditText
    private lateinit var cbRecursive: CheckBox
    private lateinit var btnScan: Button
    private lateinit var btnGrab: Button
    private lateinit var btnStop: Button
    private lateinit var tvScanSummary: TextView
    private lateinit var tvPreview: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var tvDl: TextView
    private lateinit var tvLog: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        main.post(pollRunnable)
    }

    override fun onResume() {
        super.onResume()
        main.removeCallbacks(pollRunnable)
        main.post(pollRunnable)
    }

    override fun onPause() {
        super.onPause()
        main.removeCallbacks(pollRunnable)
    }

    override fun onDestroy() {
        destroyed = true
        main.removeCallbacks(pollRunnable)
        io.shutdownNow()
        pollIo.shutdownNow()
        resolveIo.shutdownNow()
        super.onDestroy()
    }

    // ============================== UI 搭建 ==============================

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun buildUi() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(getColor(R.color.page_bg))
            isFillViewport = true
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(28))
        }
        scroll.addView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // ---- 顶部标题 ----
        val title = TextView(this).apply {
            text = "QQ群文件抓取器"
            textSize = 22f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(getColor(R.color.text_primary))
        }
        root.addView(title)
        val sub = TextView(this).apply {
            text = "LSPosed 模块 · v${GrabServer.VERSION} · 作用域只勾 QQ"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(2), 0, dp(8))
        }
        root.addView(sub)
        tvConn = TextView(this).apply {
            text = "● 正在连接 QQ 进程…"
            textSize = 13.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(getColor(R.color.warn_orange))
            setPadding(0, 0, 0, dp(4))
        }
        root.addView(tvConn)
        tvHint = TextView(this).apply {
            text = "使用前：在 LSPosed 里启用本模块并只勾选「QQ」，然后强行停止 QQ 再重新打开。"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, 0, 0, dp(10))
        }
        root.addView(tvHint)

        // ---- 1. 选群（可多选） ----
        val c1 = card(root, "1. 选择群（可多选：勾几个就抓几个，或「全选」一键全选）")
        etSearch = edit(c1, "搜索群名 / 群号（过滤下面列表；空格分隔多词全部命中，词前加 - 表示排除，如 学习 -家长 -2024；v1.7.16 支持 code:群号 / name:群名 只搜对应字段，如 code:1002 -name:家长）", InputType.TYPE_CLASS_TEXT)
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) = applyGroupFilter()
        })
        // v1.3.2：群很多时只看已勾选 / 只看星标（多选/核对更方便）；v1.7.3 新增「只看未勾选」和排序
        val rowGroupView = row(c1)
        cbGroupOnlyChecked = CheckBox(this).apply {
            text = "只看已勾选"
            textSize = 13f
            setTextColor(getColor(R.color.text_primary))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        cbGroupOnlyUnchecked = CheckBox(this).apply {
            text = "只看未勾选"
            textSize = 13f
            setTextColor(getColor(R.color.text_primary))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        cbGroupOnlyFav = CheckBox(this).apply {
            text = "只看星标"
            textSize = 13f
            setTextColor(getColor(R.color.text_primary))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        cbGroupOnlyChecked.setOnCheckedChangeListener { _, checked ->
            if (checked && cbGroupOnlyUnchecked.isChecked) cbGroupOnlyUnchecked.isChecked = false
            applyGroupFilter()
        }
        cbGroupOnlyUnchecked.setOnCheckedChangeListener { _, checked ->
            if (checked && cbGroupOnlyChecked.isChecked) cbGroupOnlyChecked.isChecked = false
            applyGroupFilter()
        }
        cbGroupOnlyFav.setOnCheckedChangeListener { _, _ -> applyGroupFilter() }
        rowGroupView.addView(cbGroupOnlyChecked)
        rowGroupView.addView(cbGroupOnlyUnchecked)
        rowGroupView.addView(cbGroupOnlyFav)
        val rowRefresh = row(c1)
        btnSelectAll = button(rowRefresh, "全选", primary = false)
        btnSelectAll.setOnClickListener { selectAllShownGroups() }
        val btnInvert = button(rowRefresh, "反选", primary = false)
        btnInvert.setOnClickListener { invertGroupSelection() }
        val btnSelectNone = button(rowRefresh, "全不选", primary = false)
        btnSelectNone.setOnClickListener { clearGroupSelection() }
        // v1.7.8：只取消当前筛选列表里显示的群（搜索 / 只看已勾选 / 只看星标过滤后剩下的），其他已勾选群不动
        val rowGroupUnselect = row(c1)
        val btnUnselectShown = button(rowGroupUnselect, "取消勾选当前列表（只取消上面显示出来的群）", primary = false)
        btnUnselectShown.setOnClickListener { unselectShownGroups() }
        // v1.7.10：只勾选当前列表（先清掉当前列表之外的勾选，再把当前列表全部勾上）
        val rowGroupSelectOnly = row(c1)
        val btnSelectOnlyShown = button(rowGroupSelectOnly, "只勾选当前列表（清掉其他勾选）", primary = false)
        btnSelectOnlyShown.setOnClickListener { selectOnlyShownGroups() }
        // v1.7.12：只保留当前列表里已勾选的群（清掉列表外的勾选，不新勾）
        val rowGroupKeep = row(c1)
        val btnRetainOnlyShown = button(rowGroupKeep, "清掉当前列表外的勾选（只保留列表里已勾的群）", primary = false)
        btnRetainOnlyShown.setOnClickListener { retainOnlyShownGroups() }
        // v1.7.12：一键勾选全部星标群（保留已勾选）
        val rowGroupAllFav = row(c1)
        val btnSelectAllFav = button(rowGroupAllFav, "勾选全部星标群（保留已勾选）", primary = false)
        btnSelectAllFav.setOnClickListener { selectAllFavGroups() }
        val rowRefresh2 = row(c1)
        val btnRefresh = button(rowRefresh2, "刷新群列表", primary = false)
        btnRefresh.setOnClickListener { loadGroups() }
        // v1.7.3：群列表排序（默认顺序 → 按群名 → 按群名长度 → 按群号 → 默认顺序，点了记住）
        groupSortMode = GroupListFilter.SortMode.fromKey(appPrefs().getString(KEY_GROUP_SORT, "")).key
        btnGroupSort = button(rowRefresh2, groupSortButtonText(), primary = false)
        btnGroupSort.setOnClickListener {
            val next = GroupListFilter.SortMode.next(groupSortMode)
            groupSortMode = next.key
            appPrefs().edit().putString(KEY_GROUP_SORT, groupSortMode).apply()
            btnGroupSort.text = groupSortButtonText()
            applyGroupFilter()
            toast("群列表排序已设为：${next.label}")
        }
        // v1.7.5：复制当前已勾选的群号（逗号分隔，可直接粘贴回上面的群号输入框）
        val rowGroupCopy = row(c1)
        val btnCopyGroupCodes = button(rowGroupCopy, "复制已选群号", primary = false)
        btnCopyGroupCodes.setOnClickListener {
            val text = GroupInput.formatCodes(groupChecked)
            if (text.isEmpty()) {
                toast("还没有勾选群：先在上面列表勾一个或多个群，或手动输入群号添加")
                return@setOnClickListener
            }
            val clipboard = getSystemService(ClipboardManager::class.java)
            if (clipboard == null) {
                toast("复制失败：系统剪贴板不可用")
                return@setOnClickListener
            }
            clipboard.setPrimaryClip(ClipData.newPlainText("已选群号", text))
            toast("已复制 ${text.split(',').size} 个群号，可直接粘贴到群号输入框")
        }

        groupScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)).apply { topMargin = dp(4) }
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(getColor(R.color.card_bg))
                setStroke(dp(1), getColor(R.color.divider))
            }
        }
        groupListBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(6), dp(2), dp(6), dp(2))
        }
        groupScroll.addView(groupListBox)
        c1.addView(groupScroll)
        groupListBox.addView(TextView(this).apply {
            text = "（群列表还没加载：稍等，或点「刷新群列表」）"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(dp(4), dp(8), 0, dp(8))
        })

        val rowManual = row(c1)
        etManual = EditText(this).apply {
            hint = "群列表里没有？输入群号（可一次多个：空格/逗号/顿号隔开）"
            inputType = InputType.TYPE_CLASS_TEXT
            textSize = 13f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        rowManual.addView(etManual)
        val btnUseCode = button(rowManual, "添加并勾选", primary = false)
        btnUseCode.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { leftMargin = dp(6) }
        btnUseCode.setOnClickListener { useManualCode() }
        tvSelected = TextView(this).apply {
            text = "还没勾选群：在上面列表勾一个或多个，或手动输入群号添加"
            textSize = 13f
            setTextColor(getColor(R.color.brand_primary))
            setPadding(0, dp(4), 0, 0)
        }
        c1.addView(tvSelected)

        // v1.3.0：常用群组（把当前勾选的一批群存成一组，点一下一键勾上，长按删除）
        c1.addView(TextView(this).apply {
            text = "常用群组（最多 ${GroupPresets.MAX_COUNT} 组：把当前勾选的群存成一组，点一下一键勾上那些群，长按删除；同名覆盖）"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(6), 0, dp(2))
        })
        val rowGroupPresetOps = row(c1)
        val btnSaveGroupPreset = button(rowGroupPresetOps, "＋ 把当前勾选的群存为常用群组", primary = false)
        btnSaveGroupPreset.setOnClickListener { askSaveGroupPreset() }
        val groupPresetScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        groupPresetRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        groupPresetScroll.addView(groupPresetRow)
        c1.addView(groupPresetScroll)
        loadGroupPresets()
        rebuildGroupPresetChips()

        // ---- 2. 文件类型 ----
        val c2 = card(root, "2. 选择要抓的文件类型")
        val rowTypes1 = row(c2)
        val rowTypes2 = row(c2)
        val cats = FileCategory.values()
        for ((i, cat) in cats.withIndex()) {
            val cb = CheckBox(this).apply {
                text = cat.label
                textSize = 13.5f
                isChecked = true
                setTextColor(getColor(R.color.text_primary))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            typeChecks[cat] = cb
            (if (i < 4) rowTypes1 else rowTypes2).addView(cb)
        }
        val rowTypeOps = row(c2)
        val btnAll = button(rowTypeOps, "全选", primary = false)
        btnAll.setOnClickListener { typeChecks.values.forEach { it.isChecked = true } }
        val btnNone = button(rowTypeOps, "全不选", primary = false)
        btnNone.setOnClickListener { typeChecks.values.forEach { it.isChecked = false } }
        // v1.0.8 类型快捷组合：一键只看文档 / 只看音视频
        val btnOnlyDoc = button(rowTypeOps, "仅文档", primary = false)
        btnOnlyDoc.setOnClickListener { for ((cat, cb) in typeChecks) cb.isChecked = cat == FileCategory.DOC }
        val btnOnlyMedia = button(rowTypeOps, "仅音视频", primary = false)
        btnOnlyMedia.setOnClickListener { for ((cat, cb) in typeChecks) cb.isChecked = cat == FileCategory.VIDEO || cat == FileCategory.AUDIO }
        // v1.2.0 类型快捷按钮扩充：仅图片 / 仅视频 / 仅压缩包 / 仅安装包
        val rowTypeOps2 = row(c2)
        fun onlyCats(cats: Set<FileCategory>) {
            for ((cat, cb) in typeChecks) cb.isChecked = cat in cats
        }
        val btnOnlyImg = button(rowTypeOps2, "仅图片", primary = false)
        btnOnlyImg.setOnClickListener { onlyCats(setOf(FileCategory.IMAGE)) }
        val btnOnlyVideo = button(rowTypeOps2, "仅视频", primary = false)
        btnOnlyVideo.setOnClickListener { onlyCats(setOf(FileCategory.VIDEO)) }
        val btnOnlyZip = button(rowTypeOps2, "仅压缩包", primary = false)
        btnOnlyZip.setOnClickListener { onlyCats(setOf(FileCategory.ARCHIVE)) }
        val btnOnlyApk = button(rowTypeOps2, "仅安装包", primary = false)
        btnOnlyApk.setOnClickListener { onlyCats(setOf(FileCategory.APK)) }
        c2.addView(TextView(this).apply {
            text = "自定义后缀（逗号分隔，如 sai, blend, _v2, .psd）：文件名结尾 / 去掉扩展名后的名字结尾 / 扩展名，命中任意一个就算通过（不分大小写）。想搜没有后缀的文件：勾下面的「空白后缀」，或直接在后缀框里写「无后缀」"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(6), 0, dp(2))
        })
        etCustomExt = edit(c2, "例如：sai, blend, _v2；填「无后缀」= 搜空白后缀", InputType.TYPE_CLASS_TEXT)
        cbNoExt = CheckBox(this).apply {
            text = "空白后缀：文件没有后缀（如 README、没扩展名的文件）也搜出来"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c2.addView(cbNoExt)
        // v1.4.2：排除空白后缀（只要带扩展名的文件）
        cbExcludeNoExt = CheckBox(this).apply {
            text = "排除空白后缀：没有扩展名的文件一律不要（只要带扩展名的文件；和「空白后缀」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c2.addView(cbExcludeNoExt)
        // v1.4.3 修复：「空白后缀」和「排除空白后缀」同时勾选会自相矛盾（排除优先，空白后缀永远搜不到），
        // 改成互斥：勾一个自动取消另一个；恢复老草稿时如果两个都是 true，以后设置的「排除空白后缀」为准。
        cbNoExt.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbExcludeNoExt.isChecked) cbExcludeNoExt.isChecked = false
        }
        cbExcludeNoExt.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbNoExt.isChecked) cbNoExt.isChecked = false
        }
        // v1.7.3：后缀严格模式（自定义后缀 / 排除后缀只用「扩展名完全相等」匹配，不再按文件名/基名结尾泛匹配）
        cbStrictExtMatch = CheckBox(this).apply {
            text = "后缀严格模式：自定义后缀 / 排除后缀只按扩展名完全相等匹配（如只填 pdf 就只命中 .pdf，不再匹配 mypdf.txt / 名字以 pdf 结尾；空白后缀仍由上面两项单独控制）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c2.addView(cbStrictExtMatch)
        // v1.7.12：自定义后缀全部命中（列出的每个后缀都要各自命中）
        cbExtAll = CheckBox(this).apply {
            text = "自定义后缀全部命中（勾上后列出的每个后缀都要各自命中才抓；只填一个后缀时没区别；和「后缀严格模式」同开且填多个不同后缀会一个都抓不到）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c2.addView(cbExtAll)
        // v1.7.18：自定义后缀 / 排除后缀至少命中 N 个（按去重词条计数）
        val rowExtMinHits = row(c2)
        etExtMinHits = edit(rowExtMinHits, "自定义后缀至少命中 N 个（空/0 = 按任意/全部规则）", InputType.TYPE_CLASS_NUMBER, weight = 1f)
        etExcludeExtMinHits = edit(rowExtMinHits, "排除后缀至少命中 N 个才排除（空/0 = 任意命中就排除）", InputType.TYPE_CLASS_NUMBER, weight = 1f)
        c2.addView(TextView(this).apply {
            text = "v1.7.18：按逗号/空格隔开的去重后缀词条计数。比如自定义后缀填「pdf zip rar」，至少命中填 2 = 文件名/扩展名至少命中其中 2 个后缀才抓（填了 N 个后「自定义后缀全部命中」不再生效；N 大于词条数会一个都抓不到，空白后缀仍按「空白后缀」单独算）。排除后缀同理：至少命中填 2 = 至少命中其中 2 个排除后缀才排除，否则不排除；留空或 0 保持原规则。"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(2), 0, dp(2))
        })
        // 常用后缀快捷词（v1.1.0）：和常用关键词一样，点一下直接填进上面的自定义后缀框，长按删除
        c2.addView(TextView(this).apply {
            text = "常用后缀（点一下直接填进上面的自定义后缀框；长按某个删除；最多 ${ExtFavorites.MAX_COUNT} 个）"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(4), 0, dp(2))
        })
        val rowExtFavOps = row(c2)
        val btnSaveExtFav = button(rowExtFavOps, "＋ 把后缀框里的内容存为常用后缀", primary = false)
        btnSaveExtFav.setOnClickListener { saveCurrentExtAsFav() }
        val extFavScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        extFavRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        extFavScroll.addView(extFavRow)
        c2.addView(extFavScroll)
        loadFavExts()
        rebuildFavExtChips()
        c2.addView(TextView(this).apply {
            text = "排除后缀（逗号分隔，如 png, jpg, _tmp, .zip）：文件名后缀 / 去掉扩展名后的名字结尾 / 扩展名命中任意一个就不要（不分大小写）"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(6), 0, dp(2))
        })
        etExcludeExt = edit(c2, "排除后缀：例如 png, jpg, zip（空 = 不排除）", InputType.TYPE_CLASS_TEXT)
        // v1.4.6：常用排除后缀（作用于上面的排除后缀框）
        c2.addView(TextView(this).apply {
            text = "常用排除后缀（点一下直接填进上面的排除后缀框；长按某个删除；最多 ${ExcludeExtFavorites.MAX_COUNT} 个）"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(4), 0, dp(2))
        })
        val rowExcludeExtFavOps = row(c2)
        val btnSaveExcludeExtFav = button(rowExcludeExtFavOps, "＋ 把排除后缀框里的内容存为常用排除后缀", primary = false)
        btnSaveExcludeExtFav.setOnClickListener { saveCurrentExcludeExtAsFav() }
        val excludeExtFavScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        excludeExtFavRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        excludeExtFavScroll.addView(excludeExtFavRow)
        c2.addView(excludeExtFavScroll)
        loadFavExcludeExts()
        rebuildFavExcludeExtChips()

        // ---- 3. 自定义名称 / 过滤条件 ----
        val c3 = card(root, "3. 自定义名称（搜索关键词）/ 过滤条件（都可留空）")
        etKeyword = edit(c3, "自定义名称：文件名包含这些词就命中（空格或逗号隔开多个，命中任意一个即可，不分大小写；带空格的整段词用英文/中文双引号包起来，如 \"期末 试卷\"）", InputType.TYPE_CLASS_TEXT)
        // v1.4.8：关键词/排除词只匹配文件名主体（去掉扩展名再搜）
        cbKeywordBaseNameOnly = CheckBox(this).apply {
            text = "关键词/排除词只匹配文件名主体（去掉扩展名再搜，如搜 pdf 不会把所有 pdf 文件的扩展名都算命中）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbKeywordBaseNameOnly)
        // 关键词规则开关（v1.1.0）：通配符 * / ?；全部命中（AND）
        val rowKwRules = row(c3)
        cbWildcard = CheckBox(this).apply {
            text = "通配符 * ?"
            textSize = 13f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        cbKeywordAll = CheckBox(this).apply {
            text = "多个词要全部命中"
            textSize = 13f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        rowKwRules.addView(cbWildcard)
        rowKwRules.addView(cbKeywordAll)
        // v1.7.3：关键词大小写敏感 / 排除词全部命中才排除
        val rowKwRules2 = row(c3)
        cbKeywordCaseSensitive = CheckBox(this).apply {
            text = "关键词大小写敏感"
            textSize = 13f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        cbExcludeKeywordAll = CheckBox(this).apply {
            text = "排除词全部命中才排除"
            textSize = 13f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        rowKwRules2.addView(cbKeywordCaseSensitive)
        rowKwRules2.addView(cbExcludeKeywordAll)
        c3.addView(rowKwRules2)
        // v1.7.12：关键词至少命中 N 个 / 排除词至少命中 N 个才排除
        val rowKwMinHits = row(c3)
        etKeywordMinHits = edit(rowKwMinHits, "关键词至少命中 N 个（空/0 = 按任意/全部规则）", InputType.TYPE_CLASS_NUMBER, weight = 1f)
        etExcludeKeywordMinHits = edit(rowKwMinHits, "排除词至少命中 N 个才排除（空/0 = 按上面规则）", InputType.TYPE_CLASS_NUMBER, weight = 1f)
        c3.addView(TextView(this).apply {
            text = "v1.7.12：按空格/逗号隔开的去重词条计数。比如关键词填「数学 讲义 期末」，至少命中填 2 = 文件名至少同时含其中 2 个词才抓（填了 N 个后以上面的「多个词要全部命中」不再生效；N 大于词条数会一个都抓不到）。排除词同理：至少命中填 2 = 至少含其中 2 个排除词才排除，也优先于「排除词全部命中才排除」；留空或 0 保持原规则。"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(2), 0, dp(2))
        })
        c3.addView(TextView(this).apply {
            text = "v1.7.3：大小写敏感对「自定义名称」和「排除词」都生效（通配符也按原大小写匹配，默认关 = 忽略大小写）；「排除词全部命中才排除」开启后，多个排除词要同时命中才排除（比如填 旧版 备份 = 同时含旧版和备份才排除），默认关 = 任意一个排除词命中就排除。"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(2), 0, dp(2))
        })
        c3.addView(TextView(this).apply {
            text = "通配符：勾上后，带 * 或 ? 的词按整个文件名匹配（* = 任意多个字符，? = 单个字符，例：*答案*、第?课*、*.pdf）；不带 * ? 的词仍按包含匹配。「全部命中」只作用于自定义名称；排除词不勾也支持通配符。"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(2), 0, dp(2))
        })
        c3.addView(TextView(this).apply {
            text = "v1.7.16：关键词 / 排除词等支持双引号短语——用英文 \"\" 或中文 “” 把带空格 / 逗号的整段词包成一个词（外层引号不参与匹配），如 \"期末 试卷\" 只命中文件名连着出现「期末 试卷」的文件；引号没闭合时后面整段算一个词；空引号不算词。"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(2), 0, dp(2))
        })
        // v1.3.4：名称匹配方式（包含 / 开头 / 结尾 / 完全相等），对自定义名称和排除词都生效
        c3.addView(TextView(this).apply {
            text = "名称匹配方式（对「自定义名称」和「排除词」都生效；勾了「通配符」时按通配符规则，不受这里影响）"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(4), 0, dp(2))
        })
        for (chunk in NameMatchMode.values().toList().chunked(2)) {
            val r = row(c3)
            for (m in chunk) {
                val b = button(r, m.label, primary = false)
                keywordModeButtons[m.key] = b
                b.setOnClickListener {
                    keywordMode = m.key
                    refreshKeywordModeButtons()
                    toast("名称匹配方式已设为：${m.label}${if (cbWildcard.isChecked) "（当前勾了通配符，通配符优先）" else ""}")
                }
            }
            for (i in chunk.size until 2) r.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        }
        refreshKeywordModeButtons()
        // v1.4.0：全半角归一化（默认关，行为与旧版一致）
        cbNfkc = CheckBox(this).apply {
            text = "全半角归一化：匹配时把全角字母/数字/符号当半角看（如 ＡＢＣ、１２３ 等同于 ABC、123；默认关）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbNfkc)
        // v1.4.8：文件名正则（进阶可选，对完整文件名忽略大小写匹配；不合法会被拦下）
        etNameRegex = edit(c3, "文件名正则（可选，对完整文件名忽略大小写匹配，如 ^第[0-9]+课.*\\.pdf$；空 = 不用）", InputType.TYPE_CLASS_TEXT)
        // v1.4.9：排除文件名正则（和上面的文件名正则相反：命中就排除；不合法会被拦下）
        etExcludeNameRegex = edit(c3, "排除文件名正则（可选，命中就排除，如 ^临时|备份$；空 = 不用）", InputType.TYPE_CLASS_TEXT)
        // 常用关键词：和搜索关键词同一个板块；点一下填进上面的搜索框，长按删除
        c3.addView(TextView(this).apply {
            text = "常用关键词（点一下直接填进上面的搜索框；长按某个词删除）"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(4), 0, dp(2))
        })
        val rowFavOps = row(c3)
        val btnSaveFav = button(rowFavOps, "＋ 把搜索框里的词存为常用", primary = false)
        btnSaveFav.setOnClickListener { saveCurrentKeywordAsFav() }
        val favScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        favRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        favScroll.addView(favRow)
        c3.addView(favScroll)
        loadFavKeywords()
        rebuildFavChips()
        // 常用筛选预设（v1.0.8）：把当前整页筛选条件起名存下来，点一下一键套用，长按删除
        c3.addView(TextView(this).apply {
            text = "常用筛选预设（最多 ${FilterPresets.MAX_COUNT} 套：把当前整页筛选条件存一套，点一下套用，长按删除；同名覆盖）"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(6), 0, dp(2))
        })
        val rowPresetOps = row(c3)
        val btnSavePreset = button(rowPresetOps, "＋ 把当前筛选条件存为预设", primary = false)
        btnSavePreset.setOnClickListener { askSavePreset() }
        // v1.3.0：一键重置筛选条件
        val btnResetFilter = button(rowPresetOps, "重置为默认筛选", primary = false)
        btnResetFilter.setOnClickListener { resetFilterToDefault() }
        val presetScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        presetRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        presetScroll.addView(presetRow)
        c3.addView(presetScroll)
        loadPresets()
        rebuildPresetChips()
        // v1.3.2：筛选口令（把当前整页筛选条件编成一段文本口令，可复制 / 粘贴导入）
        val rowShareOps = row(c3)
        val btnCopyFilterCode = button(rowShareOps, "复制筛选口令", primary = false)
        btnCopyFilterCode.setOnClickListener { copyFilterCode() }
        val btnImportFilterCode = button(rowShareOps, "导入筛选口令", primary = false)
        btnImportFilterCode.setOnClickListener { askImportFilterCode() }
        etExclude = edit(c3, "排除词：文件名包含这些词就不要（同样可写多个）", InputType.TYPE_CLASS_TEXT)
        // v1.3.2：常用排除词（和常用关键词一样的用法，作用于排除词框）
        c3.addView(TextView(this).apply {
            text = "常用排除词（点一下直接填进上面的排除词框；长按某个删除；最多 ${ExcludeFavorites.MAX_COUNT} 个）"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(4), 0, dp(2))
        })
        val rowExcludeFavOps = row(c3)
        val btnSaveExcludeFav = button(rowExcludeFavOps, "＋ 把排除词框里的词存为常用排除词", primary = false)
        btnSaveExcludeFav.setOnClickListener { saveCurrentExcludeAsFav() }
        val excludeFavScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        excludeFavRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        excludeFavScroll.addView(excludeFavRow)
        c3.addView(excludeFavScroll)
        loadFavExcludeKeywords()
        rebuildFavExcludeChips()
        etPathKeyword = edit(c3, "路径关键词：只抓所在文件夹路径包含这些词的（如 资料 2024；多个词命中任意一个；空 = 不限）", InputType.TYPE_CLASS_TEXT)
        // v1.4.4：常用路径关键词（作用于上面的路径关键词框）
        c3.addView(TextView(this).apply {
            text = "常用路径（点一下直接填进上面的路径关键词框；长按某个删除；最多 ${PathFavorites.MAX_COUNT} 个）"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(4), 0, dp(2))
        })
        val rowPathFavOps = row(c3)
        val btnSavePathFav = button(rowPathFavOps, "＋ 把路径框里的词存为常用路径", primary = false)
        btnSavePathFav.setOnClickListener { saveCurrentPathAsFav() }
        val pathFavScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        pathFavRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        pathFavScroll.addView(pathFavRow)
        c3.addView(pathFavScroll)
        loadFavPaths()
        rebuildFavPathChips()
        // v1.5.0：路径正则（对所在文件夹完整路径匹配，忽略大小写，空 = 不限）
        etPathRegex = edit(c3, "路径正则：所在文件夹完整路径匹配这个正则才抓（忽略大小写，空 = 不限；如 2024|资料）", InputType.TYPE_CLASS_TEXT)
        // v1.6.0：排除路径正则（路径命中就排除）
        etExcludePathRegex = edit(c3, "排除路径正则：所在文件夹完整路径匹配这个正则就不要（忽略大小写，空 = 不排除；如 旧版|备份）", InputType.TYPE_CLASS_TEXT)
        etUploader = edit(c3, "上传者关键词：只抓上传人名字包含这些词的（空 = 不限）", InputType.TYPE_CLASS_TEXT)
        // v1.7.19：只抓带上传者名字的文件（上传者为空/纯空白的跳过）
        cbRequireUploader = CheckBox(this).apply {
            text = "只抓带上传者名字的文件（上传者为空或全是空白的群文件跳过；可配合下面的上传者关键词 / 上传者名字筛选）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbRequireUploader)
        // v1.7.5：路径 / 上传者关键词多词全部命中（默认任意一个命中即可）
        cbPathUploaderAll = CheckBox(this).apply {
            text = "路径 / 上传者关键词：多个词全部命中才保留（不勾 = 任意一个词命中即可；同时作用于上面的路径关键词和上传者关键词）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbPathUploaderAll)
        // v1.7.18：只抓 / 排除「文件名包含上传者名字」（互斥；上传者名字为空的文件在只抓模式下不命中、排除模式下不排除）
        cbNameContainsUploader = CheckBox(this).apply {
            text = "只抓文件名包含上传者名字的（文件名含扩展名，忽略大小写；如上传者「张三」时只抓文件名里带「张三」的文件；上传者名字为空的文件不算命中；和下面「排除文件名包含上传者名字」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbNameContainsUploader)
        cbExcludeNameContainsUploader = CheckBox(this).apply {
            text = "排除文件名包含上传者名字的（文件名含扩展名，忽略大小写；文件名里带上传者名字就不要；上传者名字为空的文件不排除；和上面「只抓文件名包含上传者名字」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbExcludeNameContainsUploader)
        cbNameContainsUploader.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbExcludeNameContainsUploader.isChecked) cbExcludeNameContainsUploader.isChecked = false
        }
        cbExcludeNameContainsUploader.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbNameContainsUploader.isChecked) cbNameContainsUploader.isChecked = false
        }
        // v1.7.19：只抓 / 排除「文件名包含群名」（互斥；群名为空时只抓不命中、排除不排除；多群扫描按各自群名判断）
        cbNameContainsGroup = CheckBox(this).apply {
            text = "只抓文件名包含群名的（文件名含扩展名，忽略大小写；如群名「学习群」时只抓文件名里带「学习群」的文件；群名为空时不算命中；和下面「排除文件名包含群名」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbNameContainsGroup)
        cbExcludeNameContainsGroup = CheckBox(this).apply {
            text = "排除文件名包含群名的（文件名含扩展名，忽略大小写；文件名里带群名就不要；群名为空时不排除；和上面「只抓文件名包含群名」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbExcludeNameContainsGroup)
        cbNameContainsGroup.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbExcludeNameContainsGroup.isChecked) cbExcludeNameContainsGroup.isChecked = false
        }
        cbExcludeNameContainsGroup.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbNameContainsGroup.isChecked) cbNameContainsGroup.isChecked = false
        }
        // v1.7.21：只抓 / 排除「文件名包含群号」（互斥；群号 <= 0 时只抓不命中、排除不排除；多群扫描按各自群号判断）
        cbNameContainsGroupCode = CheckBox(this).apply {
            text = "只抓文件名包含群号的（文件名含扩展名；如群号 123456789 时只抓文件名里带「123456789」的文件；群号无效时不算命中；和下面「排除文件名包含群号」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbNameContainsGroupCode)
        cbExcludeNameContainsGroupCode = CheckBox(this).apply {
            text = "排除文件名包含群号的（文件名含扩展名；文件名里带当前群号数字就不要；群号无效时不排除；和上面「只抓文件名包含群号」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbExcludeNameContainsGroupCode)
        cbNameContainsGroupCode.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbExcludeNameContainsGroupCode.isChecked) cbExcludeNameContainsGroupCode.isChecked = false
        }
        cbExcludeNameContainsGroupCode.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbNameContainsGroupCode.isChecked) cbNameContainsGroupCode.isChecked = false
        }
        // v1.7.23：只抓 / 排除「文件名主体为纯数字」（互斥；去掉扩展名并忽略首尾空白后全是数字；空主体只抓不命中、排除不排除）
        cbNameBaseAllDigits = CheckBox(this).apply {
            text = "只抓文件名主体为纯数字的（去掉扩展名并忽略首尾空白后全部是数字，如 20260101.pdf、123；空主体不算命中；和下面「排除文件名主体为纯数字」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbNameBaseAllDigits)
        cbExcludeNameBaseAllDigits = CheckBox(this).apply {
            text = "排除文件名主体为纯数字的（去掉扩展名并忽略首尾空白后全部是数字的文件不要；空主体不排除；和上面「只抓文件名主体为纯数字」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbExcludeNameBaseAllDigits)
        cbNameBaseAllDigits.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbExcludeNameBaseAllDigits.isChecked) cbExcludeNameBaseAllDigits.isChecked = false
        }
        cbExcludeNameBaseAllDigits.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbNameBaseAllDigits.isChecked) cbNameBaseAllDigits.isChecked = false
        }
        // v1.7.24：只抓 / 排除「文件名主体为纯中文汉字」（互斥；去掉扩展名并忽略首尾空白后每个字都是中文汉字）
        cbNameBaseAllCjk = CheckBox(this).apply {
            text = "只抓文件名主体为纯中文汉字的（去掉扩展名并忽略首尾空白后每个字都是中文汉字，如 会议纪要.pdf；含标点/字母/数字或空主体不算命中；和下面「排除文件名主体为纯中文汉字」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbNameBaseAllCjk)
        cbExcludeNameBaseAllCjk = CheckBox(this).apply {
            text = "排除文件名主体为纯中文汉字的（去掉扩展名并忽略首尾空白后每个字都是中文汉字的文件不要；空主体不排除；和上面「只抓文件名主体为纯中文汉字」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbExcludeNameBaseAllCjk)
        cbNameBaseAllCjk.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbExcludeNameBaseAllCjk.isChecked) cbExcludeNameBaseAllCjk.isChecked = false
        }
        cbExcludeNameBaseAllCjk.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbNameBaseAllCjk.isChecked) cbNameBaseAllCjk.isChecked = false
        }
        // v1.7.24：只抓 / 排除「文件名主体为纯英文字母」（互斥；A-Z/a-z 或全角字母，不含空格/数字/标点/中文）
        cbNameBaseAllLetter = CheckBox(this).apply {
            text = "只抓文件名主体为纯英文字母的（去掉扩展名并忽略首尾空白后全部是 A-Z/a-z 或全角字母，如 Notes.pdf；含数字/空格/标点/中文或空主体不算命中；和下面「排除文件名主体为纯英文字母」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbNameBaseAllLetter)
        cbExcludeNameBaseAllLetter = CheckBox(this).apply {
            text = "排除文件名主体为纯英文字母的（去掉扩展名并忽略首尾空白后全部是 A-Z/a-z 或全角字母的文件不要；空主体不排除；和上面「只抓文件名主体为纯英文字母」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbExcludeNameBaseAllLetter)
        cbNameBaseAllLetter.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbExcludeNameBaseAllLetter.isChecked) cbExcludeNameBaseAllLetter.isChecked = false
        }
        cbExcludeNameBaseAllLetter.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbNameBaseAllLetter.isChecked) cbNameBaseAllLetter.isChecked = false
        }
        // v1.7.25：只抓 / 排除「文件名主体只由英文字母和数字组成」（可混合；空主体只抓不命中、排除不排除）
        cbNameBaseAllAlnum = CheckBox(this).apply {
            text = "只抓文件名主体为英文字母数字的（去掉扩展名并忽略首尾空白后只含 A-Z/a-z、全角字母或数字，可混合，如 Report2026、abc123；含空格/标点/中文或空主体不算命中；和下面「排除文件名主体为英文字母数字」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbNameBaseAllAlnum)
        cbExcludeNameBaseAllAlnum = CheckBox(this).apply {
            text = "排除文件名主体为英文字母数字的（去掉扩展名并忽略首尾空白后只含英文字母和数字的文件不要；空主体不排除；和上面「只抓文件名主体为英文字母数字」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbExcludeNameBaseAllAlnum)
        cbNameBaseAllAlnum.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbExcludeNameBaseAllAlnum.isChecked) cbExcludeNameBaseAllAlnum.isChecked = false
        }
        cbExcludeNameBaseAllAlnum.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbNameBaseAllAlnum.isChecked) cbNameBaseAllAlnum.isChecked = false
        }
        // v1.7.25：只抓 / 排除「文件名主体只由中文汉字和英文字母组成」（可混合；空主体只抓不命中、排除不排除）
        cbNameBaseAllCjkLetter = CheckBox(this).apply {
            text = "只抓文件名主体为中文汉字或英文字母的（去掉扩展名并忽略首尾空白后只含中文汉字和 A-Z/a-z/全角字母，可混合，如 会议Report、讲义PDF；含数字/标点/空格或空主体不算命中；和下面「排除文件名主体为中文汉字或英文字母」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbNameBaseAllCjkLetter)
        cbExcludeNameBaseAllCjkLetter = CheckBox(this).apply {
            text = "排除文件名主体为中文汉字或英文字母的（去掉扩展名并忽略首尾空白后只含中文汉字和英文字母的文件不要；空主体不排除；和上面「只抓文件名主体为中文汉字或英文字母」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbExcludeNameBaseAllCjkLetter)
        cbNameBaseAllCjkLetter.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbExcludeNameBaseAllCjkLetter.isChecked) cbExcludeNameBaseAllCjkLetter.isChecked = false
        }
        cbExcludeNameBaseAllCjkLetter.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbNameBaseAllCjkLetter.isChecked) cbNameBaseAllCjkLetter.isChecked = false
        }
        // v1.4.0：常用上传者（和常用关键词一样的用法，作用于上面的上传者框）
        c3.addView(TextView(this).apply {
            text = "常用上传者（点一下直接填进上面的上传者框；长按某个删除；最多 ${UploaderFavorites.MAX_COUNT} 个）"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(4), 0, dp(2))
        })
        val rowUploaderFavOps = row(c3)
        val btnSaveUploaderFav = button(rowUploaderFavOps, "＋ 把上传者框里的词存为常用", primary = false)
        btnSaveUploaderFav.setOnClickListener { saveCurrentUploaderAsFav() }
        val uploaderFavScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        uploaderFavRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        uploaderFavScroll.addView(uploaderFavRow)
        c3.addView(uploaderFavScroll)
        loadFavUploaders()
        rebuildFavUploaderChips()
        // v1.6.0：上传者正则（上传人名字匹配才抓）
        etUploaderRegex = edit(c3, "上传者正则：上传人名字匹配这个正则才抓（忽略大小写，空 = 不限；如 张三|老师）", InputType.TYPE_CLASS_TEXT)
        etExcludeUploader = edit(c3, "排除上传者：上传人名字包含这些词就不要（空 = 不排除）", InputType.TYPE_CLASS_TEXT)
        // v1.4.6：常用排除上传者（作用于上面的排除上传者框）
        c3.addView(TextView(this).apply {
            text = "常用排除上传者（点一下直接填进上面的排除上传者框；长按某个删除；最多 ${ExcludeUploaderFavorites.MAX_COUNT} 个）"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(4), 0, dp(2))
        })
        val rowExcludeUploaderFavOps = row(c3)
        val btnSaveExcludeUploaderFav = button(rowExcludeUploaderFavOps, "＋ 把排除上传者框里的词存为常用", primary = false)
        btnSaveExcludeUploaderFav.setOnClickListener { saveCurrentExcludeUploaderAsFav() }
        val excludeUploaderFavScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        excludeUploaderFavRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        excludeUploaderFavScroll.addView(excludeUploaderFavRow)
        c3.addView(excludeUploaderFavScroll)
        loadFavExcludeUploaders()
        rebuildFavExcludeUploaderChips()
        // v1.5.0：排除上传者正则（上传者名字匹配就排除，忽略大小写，空 = 不排除）
        etExcludeUploaderRegex = edit(c3, "排除上传者正则：上传人名字匹配这个正则就不要（忽略大小写，空 = 不排除；如 机器人|测试）", InputType.TYPE_CLASS_TEXT)
        etExcludePath = edit(c3, "排除路径：所在文件夹路径包含这些词就不要（如 旧版 备份；空 = 不排除）", InputType.TYPE_CLASS_TEXT)
        // v1.4.6：常用排除路径（作用于上面的排除路径框）
        c3.addView(TextView(this).apply {
            text = "常用排除路径（点一下直接填进上面的排除路径框；长按某个删除；最多 ${ExcludePathFavorites.MAX_COUNT} 个）"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(4), 0, dp(2))
        })
        val rowExcludePathFavOps = row(c3)
        val btnSaveExcludePathFav = button(rowExcludePathFavOps, "＋ 把排除路径框里的词存为常用", primary = false)
        btnSaveExcludePathFav.setOnClickListener { saveCurrentExcludePathAsFav() }
        val excludePathFavScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        excludePathFavRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        excludePathFavScroll.addView(excludePathFavRow)
        c3.addView(excludePathFavScroll)
        loadFavExcludePaths()
        rebuildFavExcludePathChips()
        c3.addView(TextView(this).apply {
            text = "提示：只填自定义名称、并把上面类型「全不选」且后缀留空 = 不限类型，纯按文件名搜（扫描后看「命中文件预览」就知道有没有命中）。"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(2), 0, dp(2))
        })
        val rowSize = row(c3)
        etMinMb = edit(rowSize, "最小 MB", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, weight = 1f)
        etMaxMb = edit(rowSize, "最大 MB", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, weight = 1f)
        etDays = edit(rowSize, "最近 N 天", InputType.TYPE_CLASS_NUMBER, weight = 1f)
        // v1.7.7：排除大小区间（MB，可只填一边，按字节换算后含边界；落在区间内的不要）
        val rowExcludeSize = row(c3)
        etExcludeMinMb = edit(rowExcludeSize, "排除大小：最小 MB（含边界，空/0 = 不限）", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, weight = 1f)
        etExcludeMaxMb = edit(rowExcludeSize, "排除大小：最大 MB（含边界，空/0 = 不限）", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, weight = 1f)
        c3.addView(TextView(this).apply {
            text = "排除大小区间：只填「最小」= 大于等于该大小的不要；只填「最大」= 小于等于该大小的不要；两边都填 = 落在区间内（含边界）的不要；单位 MB，和上面大小范围可叠加。"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(2), 0, dp(2))
        })
        // v1.3.2：大小快捷档位（点一下直接填最小/最大 MB）
        for (chunk in QuickFilters.SIZE_PRESETS.chunked(3)) {
            val r = row(c3)
            for (p in chunk) {
                val b = button(r, p.label, primary = false)
                b.setOnClickListener {
                    etMinMb.setText(p.minMb)
                    etMaxMb.setText(p.maxMb)
                    toast("大小已设为：${p.label}")
                }
            }
            for (i in chunk.size until 3) r.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        }
        // v1.3.2：最近 N 天快捷档位
        for (chunk in QuickFilters.DAY_PRESETS.chunked(3)) {
            val r = row(c3)
            for (p in chunk) {
                val b = button(r, p.label, primary = false)
                b.setOnClickListener {
                    etDays.setText(p.days)
                    toast("最近天数已设为：${p.label}")
                }
            }
            for (i in chunk.size until 3) r.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        }
        // v1.1.0：只抓 N 天以前上传的 + v1.4.2：最近 N 小时内上传
        val rowOlder = row(c3)
        etOlderDays = edit(rowOlder, "早于 N 天（只抓 N 天前上传的旧文件，空 = 不限）", InputType.TYPE_CLASS_NUMBER, weight = 1f)
        etRecentHours = edit(rowOlder, "最近 N 小时（只抓 N 小时内上传的，空 = 不限）", InputType.TYPE_CLASS_NUMBER, weight = 1f)
        // v1.3.4：上传日期区间（含起止当天，格式 YYYY-MM-DD，可只填一边）
        c3.addView(TextView(this).apply {
            text = "上传日期区间（可选，格式 YYYY-MM-DD，含起止当天；可只填一边；和「最近 N 天 / 早于 N 天」可叠加）"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(4), 0, dp(2))
        })
        val rowDateRange = row(c3)
        etAfterDate = edit(rowDateRange, "开始日期 YYYY-MM-DD（含当天，空 = 不限）", InputType.TYPE_CLASS_TEXT, weight = 1f)
        etBeforeDate = edit(rowDateRange, "结束日期 YYYY-MM-DD（含当天，空 = 不限）", InputType.TYPE_CLASS_TEXT, weight = 1f)
        // v1.7.1：排除上传日期区间（本地时区含起止当天；落在区间内的不要）
        val rowExcludeDateRange = row(c3)
        etExcludeAfterDate = edit(rowExcludeDateRange, "排除上传日期：从该天起不要（YYYY-MM-DD，含当天，空 = 不排除）", InputType.TYPE_CLASS_TEXT, weight = 1f)
        etExcludeBeforeDate = edit(rowExcludeDateRange, "排除上传日期：到该天止不要（YYYY-MM-DD，含当天，空 = 不排除）", InputType.TYPE_CLASS_TEXT, weight = 1f)
        c3.addView(TextView(this).apply {
            text = "排除上传日期按本地时区（含起止当天）：只填「从」= 该天及以后上传的不要；只填「到」= 该天及以前上传的不要；两边都填 = 这个区间内的不要；上传时间未知不过滤。"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(2), 0, dp(2))
        })
        // v1.4.8：上传时段（按北京时间 0~23 点，可只填一边，开始 > 结束表示跨夜）
        val rowUploadHour = row(c3)
        etUploadHourStart = edit(rowUploadHour, "上传时段：从几点（0~23，北京时间，空 = 不限）", InputType.TYPE_CLASS_NUMBER, weight = 1f)
        etUploadHourEnd = edit(rowUploadHour, "到几点（0~23，跨夜可填 22 到 6，空 = 不限）", InputType.TYPE_CLASS_NUMBER, weight = 1f)
        c3.addView(TextView(this).apply {
            text = "上传时段按北京时间判断小时：只填「从」= 该小时到 23 点，只填「到」= 0 点到该小时；「从」大于「到」表示跨夜（如 22 到 6）；上传时间未知不过滤。"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(2), 0, dp(2))
        })
        // v1.7.1：排除上传时段（北京时间 0~23 点，可只填一边，开始 > 结束表示跨夜）
        val rowExcludeHour = row(c3)
        etExcludeHourStart = edit(rowExcludeHour, "排除上传时段：从几点不要（0~23，北京时间，空 = 不排除）", InputType.TYPE_CLASS_NUMBER, weight = 1f)
        etExcludeHourEnd = edit(rowExcludeHour, "到几点不要（0~23，跨夜可填 22 到 6，空 = 不排除）", InputType.TYPE_CLASS_NUMBER, weight = 1f)
        c3.addView(TextView(this).apply {
            text = "排除上传时段规则同上：只填「从」= 该小时到 23 点不要；只填「到」= 0 点到该小时不要；「从」大于「到」表示跨夜（如 22 到 6）；上传时间未知不过滤。"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(2), 0, dp(2))
        })
        // v1.4.9：上传星期（北京时间；多选/区间；空 = 不限）
        val rowUploadWeekday = row(c3)
        etUploadWeekdays = edit(rowUploadWeekday, "上传星期（北京时间：1=周一 … 7=周日，如 1,3,5 或 1-5 或 周一~周五；空 = 不限）", InputType.TYPE_CLASS_TEXT)
        c3.addView(TextView(this).apply {
            text = "上传星期按北京时间判断：1=周一、7=周日；支持 1,3,5 / 1-5 / 周一,周三 / 周一~周五（全角数字也认）；上传时间未知不过滤。"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(2), 0, dp(2))
        })
        // v1.7.0：排除上传星期（这些星期上传的不要；空 = 不排除）
        val rowExcludeWeekday = row(c3)
        etExcludeWeekdays = edit(rowExcludeWeekday, "排除上传星期（北京时间：如 6,7 或 周六~周日；这些天上传的不要；空 = 不排除）", InputType.TYPE_CLASS_TEXT)
        // v1.5.0：上传年份（北京时间；支持多选/区间；空 = 不限）
        val rowUploadYears = row(c3)
        etUploadYears = edit(rowUploadYears, "上传年份（北京时间：如 2024 或 2024,2026 或 2024-2027；空 = 不限）", InputType.TYPE_CLASS_TEXT)
        c3.addView(TextView(this).apply {
            text = "上传年份按北京时间判断：支持 2024,2026 / 2024-2027 / 2024~2027（全角数字也认）；可和上传日期区间、上传星期叠加；上传时间未知不过滤。"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(2), 0, dp(2))
        })
        // v1.7.0：排除上传年份（这些年份上传的不要；空 = 不排除）
        val rowExcludeYears = row(c3)
        etExcludeYears = edit(rowExcludeYears, "排除上传年份（北京时间：如 2023 或 2023,2024 或 2020-2022；这些年份上传的不要；空 = 不排除）", InputType.TYPE_CLASS_TEXT)
        // v1.6.0：上传月份（北京时间 1~12；支持多选/区间；空 = 不限）
        val rowUploadMonths = row(c3)
        etUploadMonths = edit(rowUploadMonths, "上传月份（北京时间：1~12，如 1,3,12 或 1-6；空 = 不限）", InputType.TYPE_CLASS_TEXT)
        c3.addView(TextView(this).apply {
            text = "上传月份按北京时间判断：支持 1,3,12 / 1-6 / 1~6（全角数字也认）；可和上传年份、上传日期区间、上传星期叠加；上传时间未知不过滤。"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(2), 0, dp(2))
        })
        // v1.7.0：排除上传月份（这些月份上传的不要；空 = 不排除）
        val rowExcludeMonths = row(c3)
        etExcludeMonths = edit(rowExcludeMonths, "排除上传月份（北京时间：1~12，如 7,8 或 6-8；这些月份上传的不要；空 = 不排除）", InputType.TYPE_CLASS_TEXT)
        // v1.4.0：上传日期快捷档位（点一下自动填开始/结束日期；近7天/近30天含今天）
        for (chunk in QuickFilters.DATE_PRESETS.chunked(3)) {
            val r = row(c3)
            for (p in chunk) {
                val b = button(r, p.label, primary = false)
                b.setOnClickListener {
                    val range = QuickFilters.dateRange(p.key, java.time.LocalDate.now()) ?: return@setOnClickListener
                    etAfterDate.setText(range.afterDate)
                    etBeforeDate.setText(range.beforeDate)
                    toast(
                        if (range.afterDate.isEmpty() && range.beforeDate.isEmpty()) "上传日期已设为：不限"
                        else "上传日期已设为：${p.label}（${range.afterDate} ~ ${range.beforeDate}）",
                    )
                }
            }
            for (i in chunk.size until 3) r.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        }
        // v1.3.0：扫描范围限制（最多下探几层子目录 / 单群扫描最长几秒）
        val rowScanLimits = row(c3)
        etMaxDepth = edit(rowScanLimits, "最多下探 N 层子目录（空/0 = 不限）", InputType.TYPE_CLASS_NUMBER, weight = 1f)
        etMaxScanSec = edit(rowScanLimits, "单群扫描限时 秒（空/0 = 不限）", InputType.TYPE_CLASS_NUMBER, weight = 1f)
        cbRecursive = CheckBox(this).apply {
            text = "递归抓取所有子文件夹"
            textSize = 13.5f
            isChecked = true
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbRecursive)
        c3.addView(TextView(this).apply {
            text = "已下载过的文件会自动跳过（按 fileId 记录，可在底部「清空已下载记录」重置）。"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
        })
        // 强制重新下载（v1.1.0）：忽略上面的已下载跳过
        cbForceRedownload = CheckBox(this).apply {
            text = "强制重新下载：忽略「已下载自动跳过」，已下过的也重新下一遍（覆盖同名文件）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbForceRedownload)
        // v1.3.4：下载完成后校验 MD5（群文件条目带 MD5 时）
        cbVerifyMd5 = CheckBox(this).apply {
            text = "下载完成后校验 MD5（群文件条目带 MD5 时核对，不一致自动换下一个下载源，仍不行记失败）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbVerifyMd5)
        // v1.2.0：跳过这些目录（剪枝）——整个子文件夹不下探
        etPrune = edit(c3, "跳过这些目录（逗号/空格分隔，如 备份, 旧版）：整个子文件夹不下探", InputType.TYPE_CLASS_TEXT)
        // v1.4.8：常用目录剪枝词（作用于上面剪枝框）
        c3.addView(TextView(this).apply {
            text = "常用剪枝词（点一下直接填进上面的剪枝框；长按某个删除；最多 ${PruneFavorites.MAX_COUNT} 个）"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(4), 0, dp(2))
        })
        val rowPruneFavOps = row(c3)
        val btnSavePruneFav = button(rowPruneFavOps, "＋ 把剪枝框里的内容存为常用剪枝词", primary = false)
        btnSavePruneFav.setOnClickListener { saveCurrentPruneAsFav() }
        val pruneFavScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        pruneFavRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        pruneFavScroll.addView(pruneFavRow)
        c3.addView(pruneFavScroll)
        loadFavPrunes()
        rebuildFavPruneChips()
        cbSkipEmpty = CheckBox(this).apply {
            text = "跳过 0 字节空文件（群文件里的占位空文件不抓）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbSkipEmpty)
        // v1.7.5：只抓 0 字节空文件（和上面的「跳过 0 字节空文件」互斥）
        cbOnlyEmpty = CheckBox(this).apply {
            text = "只抓 0 字节空文件（群里那种 0 字节占位空文件才要；和上面「跳过 0 字节空文件」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbOnlyEmpty)
        cbSkipEmpty.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbOnlyEmpty.isChecked) cbOnlyEmpty.isChecked = false
        }
        cbOnlyEmpty.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbSkipEmpty.isChecked) cbSkipEmpty.isChecked = false
        }
        // v1.4.0：只抓热门文件（下载次数 >= N）+ v1.4.2：最多下载次数上限（<= N）
        val rowHot = row(c3)
        etMinDownloadTimes = edit(rowHot, "只抓下载次数 ≥ N 的热门文件（空/0 = 不限）", InputType.TYPE_CLASS_NUMBER, weight = 1f)
        etMaxDownloadTimes = edit(rowHot, "最多下载次数 ≤ N（冷门文件，空/0 = 不限）", InputType.TYPE_CLASS_NUMBER, weight = 1f)
        // v1.4.2：文件名长度范围（按完整文件名的字符数）
        val rowNameLen = row(c3)
        etMinNameLen = edit(rowNameLen, "文件名最短字数（空/0 = 不限）", InputType.TYPE_CLASS_NUMBER, weight = 1f)
        etMaxNameLen = edit(rowNameLen, "文件名最长字数（空/0 = 不限）", InputType.TYPE_CLASS_NUMBER, weight = 1f)
        // v1.7.19：文件名主体长度范围（去掉扩展名后的名字，按码点数；不含扩展名）
        val rowBaseNameLen = row(c3)
        etMinBaseNameLen = edit(rowBaseNameLen, "文件名主体最短字数（不含扩展名，空/0 = 不限）", InputType.TYPE_CLASS_NUMBER, weight = 1f)
        etMaxBaseNameLen = edit(rowBaseNameLen, "文件名主体最长字数（不含扩展名，空/0 = 不限）", InputType.TYPE_CLASS_NUMBER, weight = 1f)
        c3.addView(TextView(this).apply {
            text = "文件名主体 = 去掉最后一段扩展名后的名字（如「第1课.pdf」主体是「第1课」），按码点数算字数（emoji 算 1 个）；和上面「文件名最短/最长字数」（含扩展名）是两个独立条件，可同时使用。"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(2), 0, dp(2))
        })
        // v1.7.27：扩展名长度范围（按码点，无后缀算 0；NFKC 开启时全角先归一）
        val rowExtLen = row(c3)
        etMinExtLen = edit(rowExtLen, "扩展名最短字数（无后缀算 0，空/0 = 不限）", InputType.TYPE_CLASS_NUMBER, weight = 1f)
        etMaxExtLen = edit(rowExtLen, "扩展名最长字数（空/0 = 不限）", InputType.TYPE_CLASS_NUMBER, weight = 1f)
        c3.addView(TextView(this).apply {
            text = "扩展名 = 文件名最后一段后缀（如「讲义.PDF」的扩展名是 pdf，按码点数算字数；没有后缀的 README、结尾孤点「纪要.」长度按 0 算；NFKC 开启时全角点/全角字母先归一）。填最短 1 就只留下带后缀的文件。"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(2), 0, dp(2))
        })
        // v1.7.1：排除文件名长度范围（按完整文件名字符数，含边界；落在范围内即排除）
        val rowExcludeNameLen = row(c3)
        etExcludeMinNameLen = edit(rowExcludeNameLen, "排除文件名长度：最短字数（空/0 = 不限）", InputType.TYPE_CLASS_NUMBER, weight = 1f)
        etExcludeMaxNameLen = edit(rowExcludeNameLen, "排除文件名长度：最长字数（空/0 = 不限）", InputType.TYPE_CLASS_NUMBER, weight = 1f)
        c3.addView(TextView(this).apply {
            text = "排除文件名长度和上面同一口径（按完整文件名 trim 后字符数，含边界）：长度落在这个范围内就不抓；只填一边时另一边不限；两边都留空/0 = 不排除。"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(2), 0, dp(2))
        })
        // v1.4.8：所在文件夹深度范围（根目录 0，/资料 1，/资料/子目录 2；0/空 = 不限）
        val rowFolderDepth = row(c3)
        etMinFolderDepth = edit(rowFolderDepth, "所在文件夹最少层数（根目录=0，空/0 = 不限）", InputType.TYPE_CLASS_NUMBER, weight = 1f)
        etMaxFolderDepth = edit(rowFolderDepth, "所在文件夹最多层数（空/0 = 不限）", InputType.TYPE_CLASS_NUMBER, weight = 1f)
        c3.addView(TextView(this).apply {
            text = "所在文件夹层数按目录路径算：根目录 0 层，/资料 1 层，/资料/子目录 2 层；和上面「最多下探 N 层子目录」不是一回事。"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(2), 0, dp(2))
        })
        // v1.7.12：排除所在文件夹深度区间（落在这个层数范围内就排除；0/空 = 不限）
        val rowExcludeFolderDepth = row(c3)
        etExcludeMinFolderDepth = edit(rowExcludeFolderDepth, "排除所在文件夹最少层数（空/0 = 不限）", InputType.TYPE_CLASS_NUMBER, weight = 1f)
        etExcludeMaxFolderDepth = edit(rowExcludeFolderDepth, "排除所在文件夹最多层数（空/0 = 不限）", InputType.TYPE_CLASS_NUMBER, weight = 1f)
        c3.addView(TextView(this).apply {
            text = "v1.7.12：排除所在文件夹深度（含边界，只填一边时另一边不限）：例如最少填 1、最多留空 = 只要不在群根目录的文件（留在子文件夹里的都排除）；最少 0/空、最多 0/空 = 不排除。和上面「所在文件夹最少/最多层数」是两个独立条件，会同时生效。"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(2), 0, dp(2))
        })
        // v1.4.0：跳过已失效文件
        cbSkipDead = CheckBox(this).apply {
            text = "跳过已失效文件（群文件条目带失效标记时不抓）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbSkipDead)
        // v1.7.5：排除隐藏文件（文件名以 . 开头）
        cbSkipHidden = CheckBox(this).apply {
            text = "排除隐藏文件（文件名以 . 开头的不要，如 .gitignore、.nomedia；文件夹里的其他文件不受影响）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbSkipHidden)
        cbOnlyNew = CheckBox(this).apply {
            text = "只抓还没下载过的新文件（预览/统计/下载都只算本地还没有的；勾「强制重新下载」时不生效）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbOnlyNew)
        // v1.4.2：只抓较上次扫描新增的文件
        cbOnlyAdded = CheckBox(this).apply {
            text = "只抓较上次扫描新增的文件（第一次扫描没有对比基准不过滤；从第二次扫描起只留新增项）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbOnlyAdded)
        // v1.4.4：只抓重复文件 / 只抓带 MD5 / 文件名含数字或中文 / 排除根目录 / 跳过上传时间未知
        cbDuplicatesOnly = CheckBox(this).apply {
            text = "只抓重复文件（扫描后只留出现 ≥2 次的文件：默认按文件名忽略大小写归组，群里同名多版本/多人传同一份时用）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbDuplicatesOnly)
        cbDuplicatesByMd5 = CheckBox(this).apply {
            text = "重复文件按 MD5 判定（勾上会自动同时勾选「只抓重复文件」；MD5 相同的算同一份，空 MD5 不参与；不勾则按文件名）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbDuplicatesByMd5)
        // v1.4.5：MD5 判定依赖「只抓重复文件」，自动联动——勾 MD5 就自动勾上只抓重复；取消只抓重复时顺手取消 MD5
        cbDuplicatesOnly.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (!checked && cbDuplicatesByMd5.isChecked) cbDuplicatesByMd5.isChecked = false
        }
        cbDuplicatesByMd5.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && !cbDuplicatesOnly.isChecked) cbDuplicatesOnly.isChecked = true
        }
        cbRequireMd5 = CheckBox(this).apply {
            text = "只抓带 MD5 的群文件（群文件条目的 MD5 为空就不算命中；配合 MD5 校验/去重时可用）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbRequireMd5)
        cbNameHasDigit = CheckBox(this).apply {
            text = "只抓文件名含数字的（按去掉扩展名后的名字主体判断，mp3/mp4/7z 扩展名里的数字不算；如 第3课、2027 期末）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbNameHasDigit)
        // v1.7.5：只抓文件名主体以数字开头的（去掉扩展名后；忽略主体开头空白）
        cbNameStartsWithDigit = CheckBox(this).apply {
            text = "只抓文件名主体以数字开头的（去掉扩展名后看第一个字符，如 01_讲义.pdf、2027 期末.docx；「第1课」这种数字在中间的不算；和「排除文件名含数字」「排除文件名主体以数字开头」「只抓文件名主体以英文字母开头」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbNameStartsWithDigit)
        // v1.7.7：只抓文件名主体以数字结尾的（去掉扩展名后看最后一个字符；和「排除文件名含数字」互斥）
        cbNameEndsWithDigit = CheckBox(this).apply {
            text = "只抓文件名主体以数字结尾的（去掉扩展名后看最后一个字符，如 第12课2.pdf、IMG_001.jpg 这种编号系列；和「排除文件名含数字」「排除文件名主体以数字结尾」「只抓文件名主体以英文字母结尾」「只抓文件名主体以中文结尾」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbNameEndsWithDigit)
        // v1.7.7：只抓文件名含空格 / 排除文件名含空格（互斥）
        cbNameHasSpace = CheckBox(this).apply {
            text = "只抓文件名含空格的（完整文件名去掉首尾空白后，中间含空格 / 全角空格 / 制表符；如 期末 复习.pdf；和「排除文件名含空格」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbNameHasSpace)
        cbExcludeNameSpace = CheckBox(this).apply {
            text = "排除文件名含空格的（完整文件名去掉首尾空白后，中间含空格 / 全角空格 / 制表符就排除；和「只抓文件名含空格」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbExcludeNameSpace)
        // v1.7.27：只抓文件名含全角字符 / 排除文件名含全角字符（互斥）
        cbNameHasFullwidth = CheckBox(this).apply {
            text = "只抓文件名含全角字符的（完整文件名去掉首尾空白后，含全角字母/数字/标点/全角空格，如 讲义（终稿）.PDF、１２３.txt；中文汉字不算全角；NFKC 开启时全角先归一成半角，这个条件就筛不到全角了；和「排除文件名含全角字符」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbNameHasFullwidth)
        cbExcludeNameHasFullwidth = CheckBox(this).apply {
            text = "排除文件名含全角字符的（完整文件名去掉首尾空白后，含全角字母/数字/标点/全角空格就排除；NFKC 开启时全角已归一，不会排除；和「只抓文件名含全角字符」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbExcludeNameHasFullwidth)
        cbNameHasCjk = CheckBox(this).apply {
            text = "只抓文件名含中文的（文件名里没有汉字的不要，过滤纯英文/数字命名资料）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbNameHasCjk)
        // v1.4.6：只抓含英文字母 / 排除含中文 / 排除含数字
        cbNameHasLetter = CheckBox(this).apply {
            text = "只抓文件名含英文字母的（按去掉扩展名后的名字主体判断，A-Z / a-z、全角字母也算；过滤纯数字或纯中文命名，如 lesson.pdf、Unit2）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbNameHasLetter)
        cbExcludeNameCjk = CheckBox(this).apply {
            text = "排除文件名含中文的（文件名里只要有汉字就不要，用来过滤中文命名资料；和「只抓文件名含中文」「只抓文件名主体以中文结尾」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbExcludeNameCjk)
        cbExcludeNameDigit = CheckBox(this).apply {
            text = "排除文件名含数字的（按去掉扩展名后的名字主体判断，mp3/mp4/7z 扩展名不算；如 第3课、2027 期末 会被排除；和「只抓文件名含数字」「只抓文件名主体以数字开头」「只抓文件名主体以数字结尾」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbExcludeNameDigit)
        // v1.7.0：排除文件名含英文字母（按去掉扩展名后的名字主体判断；和「只抓文件名含英文字母」互斥）
        cbExcludeNameLetter = CheckBox(this).apply {
            text = "排除文件名含英文字母的（按去掉扩展名后的名字主体判断，A-Z / a-z、全角字母都算；如 lesson.pdf、Unit2 会被排除；和「只抓文件名含英文字母」「只抓文件名主体以英文字母结尾」「只抓文件名主体以英文字母开头」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbExcludeNameLetter)
        // v1.7.8：只抓/排除文件名主体以英文字母结尾、排除主体以数字开头、只抓主体以中文结尾
        cbNameEndsWithLetter = CheckBox(this).apply {
            text = "只抓文件名主体以英文字母结尾的（去掉扩展名后看最后一个字符，如 report.pdf、第3课a.pptx；全角字母也算；和「排除文件名含英文字母」「排除文件名主体以英文字母结尾」「只抓文件名主体以数字结尾」「只抓文件名主体以中文结尾」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbNameEndsWithLetter)
        cbExcludeNameEndsWithLetter = CheckBox(this).apply {
            text = "排除文件名主体以英文字母结尾的（去掉扩展名后最后一个字符是 A-Z / a-z / 全角字母就排除；和「只抓文件名主体以英文字母结尾」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbExcludeNameEndsWithLetter)
        cbExcludeNameStartsWithDigit = CheckBox(this).apply {
            text = "排除文件名主体以数字开头的（去掉扩展名后第一个字符是数字就排除，如 01_讲义.pdf、2027 期末.docx；「第1课」数字在中间的不算；和「只抓文件名主体以数字开头」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbExcludeNameStartsWithDigit)
        cbNameEndsWithCjk = CheckBox(this).apply {
            text = "只抓文件名主体以中文结尾的（去掉扩展名后最后一个字是汉字，如 数学第12课.pdf、语文期末复习.pdf；和「排除文件名含中文」「排除文件名主体以中文结尾」「只抓文件名主体以数字结尾」「只抓文件名主体以英文字母结尾」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbNameEndsWithCjk)
        // v1.7.10：补齐主体首尾字符筛选的 4 个反向开关
        cbNameStartsWithLetter = CheckBox(this).apply {
            text = "只抓文件名主体以英文字母开头的（去掉扩展名后看第一个字符，如 report.pdf、Unit2 讲义.docx；全角字母也算；和「排除文件名含英文字母」「排除文件名主体以英文字母开头」「只抓文件名主体以数字开头」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbNameStartsWithLetter)
        cbExcludeNameStartsWithLetter = CheckBox(this).apply {
            text = "排除文件名主体以英文字母开头的（去掉扩展名后第一个字符是 A-Z / a-z / 全角字母就排除；和「只抓文件名主体以英文字母开头」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbExcludeNameStartsWithLetter)
        // v1.7.14：只抓 / 排除文件名主体以中文开头（去掉扩展名后看第一个字符）
        cbNameStartsWithCjk = CheckBox(this).apply {
            text = "只抓文件名主体以中文开头的（去掉扩展名后看第一个字符，是汉字才算，如 数学第12课.pdf、通知.pdf；和「排除文件名含中文」「排除文件名主体以中文开头」「只抓文件名主体以数字开头」「只抓文件名主体以英文字母开头」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbNameStartsWithCjk)
        cbExcludeNameStartsWithCjk = CheckBox(this).apply {
            text = "排除文件名主体以中文开头的（去掉扩展名后第一个字符是汉字就排除，如 数学第12课.pdf、通知.pdf；和「只抓文件名主体以中文开头」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbExcludeNameStartsWithCjk)
        cbExcludeNameEndsWithCjk = CheckBox(this).apply {
            text = "排除文件名主体以中文结尾的（去掉扩展名后最后一个字是汉字就排除；和「只抓文件名主体以中文结尾」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbExcludeNameEndsWithCjk)
        cbExcludeNameEndsWithDigit = CheckBox(this).apply {
            text = "排除文件名主体以数字结尾的（去掉扩展名后最后一个字符是数字就排除；和「只抓文件名主体以数字结尾」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbExcludeNameEndsWithDigit)
        // v1.4.7：自相矛盾的勾选对互斥——勾「只抓含中文/数字」自动取消对应的「排除含中文/数字」，反之亦然
        cbNameHasDigit.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbExcludeNameDigit.isChecked) cbExcludeNameDigit.isChecked = false
        }
        cbExcludeNameDigit.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked) {
                if (cbNameHasDigit.isChecked) cbNameHasDigit.isChecked = false
                if (cbNameStartsWithDigit.isChecked) cbNameStartsWithDigit.isChecked = false
                if (cbNameEndsWithDigit.isChecked) cbNameEndsWithDigit.isChecked = false
            }
        }
        // v1.7.5：只抓文件名主体以数字开头，同样和「排除文件名含数字」互斥
        cbNameStartsWithDigit.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked) {
                if (cbExcludeNameDigit.isChecked) cbExcludeNameDigit.isChecked = false
                if (cbExcludeNameStartsWithDigit.isChecked) cbExcludeNameStartsWithDigit.isChecked = false
                // v1.7.11：同一位置只能有一种字符类别（开头数字 / 英文字母 / 中文 三选一）
                if (cbNameStartsWithLetter.isChecked) cbNameStartsWithLetter.isChecked = false
                // v1.7.14：补中文开头
                if (cbNameStartsWithCjk.isChecked) cbNameStartsWithCjk.isChecked = false
            }
        }
        // v1.7.7：只抓文件名主体以数字结尾，同样和「排除文件名含数字」互斥；v1.7.10 再加「排除文件名主体以数字结尾」
        cbNameEndsWithDigit.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked) {
                if (cbExcludeNameDigit.isChecked) cbExcludeNameDigit.isChecked = false
                if (cbExcludeNameEndsWithDigit.isChecked) cbExcludeNameEndsWithDigit.isChecked = false
                // v1.7.11：结尾三选一（数字 / 英文字母 / 中文），勾这个就取消另外两个「只抓」
                if (cbNameEndsWithLetter.isChecked) cbNameEndsWithLetter.isChecked = false
                if (cbNameEndsWithCjk.isChecked) cbNameEndsWithCjk.isChecked = false
            }
        }
        // v1.7.7：文件名含空格 / 排除含空格 互斥
        cbNameHasSpace.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbExcludeNameSpace.isChecked) cbExcludeNameSpace.isChecked = false
        }
        cbExcludeNameSpace.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbNameHasSpace.isChecked) cbNameHasSpace.isChecked = false
        }
        // v1.7.27：文件名含全角 / 排除含全角 互斥
        cbNameHasFullwidth.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbExcludeNameHasFullwidth.isChecked) cbExcludeNameHasFullwidth.isChecked = false
        }
        cbExcludeNameHasFullwidth.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbNameHasFullwidth.isChecked) cbNameHasFullwidth.isChecked = false
        }
        cbNameHasCjk.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbExcludeNameCjk.isChecked) cbExcludeNameCjk.isChecked = false
        }
        cbExcludeNameCjk.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked) {
                if (cbNameHasCjk.isChecked) cbNameHasCjk.isChecked = false
                if (cbNameEndsWithCjk.isChecked) cbNameEndsWithCjk.isChecked = false
                // v1.7.14：排除含中文 与 只抓主体以中文开头 互斥
                if (cbNameStartsWithCjk.isChecked) cbNameStartsWithCjk.isChecked = false
            }
        }
        // v1.7.0：含英文字母 / 排除含英文字母 互斥
        cbNameHasLetter.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbExcludeNameLetter.isChecked) cbExcludeNameLetter.isChecked = false
        }
        cbExcludeNameLetter.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked) {
                if (cbNameHasLetter.isChecked) cbNameHasLetter.isChecked = false
                if (cbNameEndsWithLetter.isChecked) cbNameEndsWithLetter.isChecked = false
                if (cbNameStartsWithLetter.isChecked) cbNameStartsWithLetter.isChecked = false
            }
        }
        // v1.7.8：文件名主体以字母结尾 / 排除以字母结尾 / 排除以数字开头 / 只抓以中文结尾
        cbNameEndsWithLetter.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked) {
                if (cbExcludeNameLetter.isChecked) cbExcludeNameLetter.isChecked = false
                if (cbExcludeNameEndsWithLetter.isChecked) cbExcludeNameEndsWithLetter.isChecked = false
                // v1.7.11：结尾三选一（数字 / 英文字母 / 中文），勾这个就取消另外两个「只抓」
                if (cbNameEndsWithDigit.isChecked) cbNameEndsWithDigit.isChecked = false
                if (cbNameEndsWithCjk.isChecked) cbNameEndsWithCjk.isChecked = false
            }
        }
        cbExcludeNameEndsWithLetter.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbNameEndsWithLetter.isChecked) cbNameEndsWithLetter.isChecked = false
        }
        cbExcludeNameStartsWithDigit.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbNameStartsWithDigit.isChecked) cbNameStartsWithDigit.isChecked = false
        }
        cbNameEndsWithCjk.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked) {
                if (cbExcludeNameCjk.isChecked) cbExcludeNameCjk.isChecked = false
                if (cbExcludeNameEndsWithCjk.isChecked) cbExcludeNameEndsWithCjk.isChecked = false
                // v1.7.11：结尾三选一（数字 / 英文字母 / 中文），勾这个就取消另外两个「只抓」
                if (cbNameEndsWithDigit.isChecked) cbNameEndsWithDigit.isChecked = false
                if (cbNameEndsWithLetter.isChecked) cbNameEndsWithLetter.isChecked = false
            }
        }
        // v1.7.10：主体首尾字符的反向 4 个开关互斥
        cbNameStartsWithLetter.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked) {
                if (cbExcludeNameLetter.isChecked) cbExcludeNameLetter.isChecked = false
                if (cbExcludeNameStartsWithLetter.isChecked) cbExcludeNameStartsWithLetter.isChecked = false
                // v1.7.11：同一位置只能有一种字符类别（开头数字 / 英文字母 / 中文 三选一）
                if (cbNameStartsWithDigit.isChecked) cbNameStartsWithDigit.isChecked = false
                // v1.7.14：补中文开头
                if (cbNameStartsWithCjk.isChecked) cbNameStartsWithCjk.isChecked = false
            }
        }
        cbExcludeNameStartsWithLetter.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbNameStartsWithLetter.isChecked) cbNameStartsWithLetter.isChecked = false
        }
        cbExcludeNameEndsWithCjk.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbNameEndsWithCjk.isChecked) cbNameEndsWithCjk.isChecked = false
        }
        cbExcludeNameEndsWithDigit.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbNameEndsWithDigit.isChecked) cbNameEndsWithDigit.isChecked = false
        }
        // v1.7.14：主体以中文开头（只抓 / 排除）及和数字/字母开头、排除含中文的互斥收口
        cbNameStartsWithCjk.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked) {
                if (cbExcludeNameCjk.isChecked) cbExcludeNameCjk.isChecked = false
                if (cbExcludeNameStartsWithCjk.isChecked) cbExcludeNameStartsWithCjk.isChecked = false
                if (cbNameStartsWithDigit.isChecked) cbNameStartsWithDigit.isChecked = false
                if (cbNameStartsWithLetter.isChecked) cbNameStartsWithLetter.isChecked = false
            }
        }
        cbExcludeNameStartsWithCjk.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbNameStartsWithCjk.isChecked) cbNameStartsWithCjk.isChecked = false
        }
        cbSkipRootFiles = CheckBox(this).apply {
            text = "排除根目录文件（只抓子文件夹里的，群文件根目录散落的文件不算命中）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbSkipRootFiles)
        // v1.7.14：只抓根目录文件（和「排除根目录文件」互斥）
        cbOnlyRootFiles = CheckBox(this).apply {
            text = "只抓根目录文件（只抓群文件根目录散落的文件，子文件夹里的不算命中；和上面「排除根目录文件」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbOnlyRootFiles)
        cbSkipUnknownTime = CheckBox(this).apply {
            text = "跳过上传时间未知的文件（群文件条目没有上传时间的不算命中，配合日期/最近 N 天筛选更干净）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbSkipUnknownTime)
        // v1.6.0：只抓上传时间未知的文件（和「跳过上传时间未知」互斥）
        cbOnlyUnknownTime = CheckBox(this).apply {
            text = "只抓上传时间未知的文件（群文件条目没有上传时间的才算命中；和上面「跳过上传时间未知」互斥）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c3.addView(cbOnlyUnknownTime)
        cbSkipUnknownTime.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbOnlyUnknownTime.isChecked) cbOnlyUnknownTime.isChecked = false
        }
        cbOnlyUnknownTime.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbSkipUnknownTime.isChecked) cbSkipUnknownTime.isChecked = false
        }
        // v1.7.14：排除根目录文件 / 只抓根目录文件 互斥
        cbSkipRootFiles.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbOnlyRootFiles.isChecked) cbOnlyRootFiles.isChecked = false
        }
        cbOnlyRootFiles.setOnCheckedChangeListener { _, checked ->
            if (applyingDraft) return@setOnCheckedChangeListener
            if (checked && cbSkipRootFiles.isChecked) cbSkipRootFiles.isChecked = false
        }

        // ---- 4. 操作 ----
        val c4 = card(root, "4. 扫描 / 抓取")
        // 下载计划设置（v1.0.8）：数量/体积上限、下载顺序、重复去重、并发数
        val rowCaps = row(c4)
        etMaxResults = edit(rowCaps, "最多抓前 N 个（空/0 = 不限）", InputType.TYPE_CLASS_NUMBER, weight = 1f)
        etPerGroupLimit = edit(rowCaps, "每群最多 N 个（空/0 = 不限）", InputType.TYPE_CLASS_NUMBER, weight = 1f)
        etMaxTotalMb = edit(rowCaps, "最多下 X MB（空/0 = 不限）", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, weight = 1f)
        // v1.4.0：每群下载体积上限
        val rowGroupCap = row(c4)
        etPerGroupMaxMb = edit(rowGroupCap, "每群最多下 X MB（空/0 = 不限）", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, weight = 1f)
        // v1.4.0：仅 Wi-Fi / 仅充电时下载（不满足条件时拒绝开始下载）
        cbWifiOnly = CheckBox(this).apply {
            text = "仅 Wi-Fi 时下载（移动网络下拒绝开始，避免偷偷跑流量）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c4.addView(cbWifiOnly)
        cbChargeOnly = CheckBox(this).apply {
            text = "仅在充电时下载（没在充电时拒绝开始，省电）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c4.addView(cbChargeOnly)
        // v1.2.0：失败自动重试轮数 + 下载限速
        val rowRetryLimit = row(c4)
        etAutoRetry = edit(rowRetryLimit, "失败自动重试 N 轮（0~3，空/0 = 不重试）", InputType.TYPE_CLASS_NUMBER, weight = 1f)
        etSpeedLimit = edit(rowRetryLimit, "限速 KB/s（空/0 = 不限速）", InputType.TYPE_CLASS_NUMBER, weight = 1f)
        // v1.3.0：限速快捷档位（点一下直接填进限速框）
        val rowSpeedQuick = row(c4)
        for ((label, kbps) in listOf("不限速" to "", "512 KB/s" to "512", "1024 KB/s" to "1024", "2048 KB/s" to "2048")) {
            val b = button(rowSpeedQuick, label, primary = false)
            b.setOnClickListener {
                etSpeedLimit.setText(kbps)
                toast(if (kbps.isEmpty()) "已设为不限速" else "限速已设为 $kbps KB/s")
            }
        }
        // v1.3.2：保存文件名前缀（支持 {群名} 占位）
        c4.addView(TextView(this).apply {
            text = "保存文件名前缀（可选：加在每个文件名前面，支持 {群名} 占位，如 2027_ 或 {群名}_；空 = 不加）"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(4), 0, dp(2))
        })
        etFilePrefix = edit(c4, "文件名前缀（空 = 不加；支持 {群名} 占位）", InputType.TYPE_CLASS_TEXT)
        // v1.4.9：常用文件名前缀（作用于上面前缀框）
        c4.addView(TextView(this).apply {
            text = "常用文件名前缀（点一下直接填进上面的前缀框；长按某个删除；最多 ${FilePrefixFavorites.MAX_COUNT} 个）"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(4), 0, dp(2))
        })
        val rowPrefixFavOps = row(c4)
        val btnSavePrefixFav = button(rowPrefixFavOps, "＋ 把前缀框里的内容存为常用前缀", primary = false)
        btnSavePrefixFav.setOnClickListener { saveCurrentPrefixAsFav() }
        val prefixFavScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        filePrefixFavRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        prefixFavScroll.addView(filePrefixFavRow)
        c4.addView(prefixFavScroll)
        loadFavPrefixes()
        rebuildFavPrefixChips()
        // v1.4.0：保存文件名模板（支持占位符，一次替换不二次展开）
        c4.addView(TextView(this).apply {
            text = "保存文件名模板（可选：给保存的每个文件重新起名；支持 {原名} {基名} {扩展名} {群名} {群号} {上传者} {日期} {月日} {年} {月} {日} {时} {时分} {季度} {周} {序号} {序号2} {序号3} {序号4} {分类}（{类型} 同义） {年月} {大小} {大小档} {星期} {下载次数} {MD5前8}（{月}/{日}/{时} 两位补零，{时分} = HH-mm 北京时间，{季度} = Q1~Q4，{大小} = 格式化后的文件大小如 1.50 MB，{序号2}/{序号3}/{序号4} = 2/3/4 位补零序号如 01 / 001 / 0001）；模板里没写 {原名} / {扩展名} 时自动补原扩展名；如 {日期}_{上传者}_{原名} 或 {年月}_{分类}_{序号}_{基名}；留空 = 用原文件名；上面的文件名前缀会加在模板结果最前面）"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(4), 0, dp(2))
        })
        etFileNameTemplate = edit(c4, "文件名模板，如 {序号}_{原名}（空 = 用原文件名）", InputType.TYPE_CLASS_TEXT)
        // v1.4.8：常用文件名模板（作用于上面模板框）
        c4.addView(TextView(this).apply {
            text = "常用文件名模板（点一下直接填进上面的模板框；长按某个删除；最多 ${FileNameTemplateFavorites.MAX_COUNT} 个）"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(4), 0, dp(2))
        })
        val rowTplFavOps = row(c4)
        val btnSaveTplFav = button(rowTplFavOps, "＋ 把模板框里的模板存为常用模板", primary = false)
        btnSaveTplFav.setOnClickListener { saveCurrentTemplateAsFav() }
        val tplFavScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        fileNameTemplateFavRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        tplFavScroll.addView(fileNameTemplateFavRow)
        c4.addView(tplFavScroll)
        loadFavTemplates()
        rebuildFavTemplateChips()
        // 保存目录结构（v1.1.0）：群目录下面按什么归档
        c4.addView(TextView(this).apply {
            text = "保存目录结构（群目录下面怎么归档；默认按类型分目录，和以前一样）"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(4), 0, dp(2))
        })
        // v1.3.0：选项变多，每行最多 3 个按钮（最后一行不足的补空位保持等宽）
        for (chunk in DirLayout.values().toList().chunked(3)) {
            val r = row(c4)
            for (m in chunk) {
                val b = button(r, m.label, primary = false)
                dirLayoutButtons[m.key] = b
                b.setOnClickListener {
                    dirLayout = m.key
                    refreshDirLayoutButtons()
                }
            }
            for (i in chunk.size until 3) {
                r.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
            }
        }
        // v1.3.4：自定义目录模板（保存目录结构选「自定义目录」时生效）
        c4.addView(TextView(this).apply {
            text = "自定义目录模板（上面选「自定义目录」时生效）：用 / 分多级，支持 {群名} {群号} {分类}（{类型} 同义） {扩展名} {上传者} {年月} {日期} {月日} {年} {月} {日} {时} {时分} {季度} {周} {大小} {大小档} {星期} {下载次数} {MD5前8}（{月}/{日}/{时} 两位补零，{时分} = HH-mm 北京时间，{季度} = Q1~Q4，{大小} = 格式化后的文件大小如 1.50 MB）；例如 {分类}/{年月} 或 资料/{上传者}；留空 = 按类型分目录"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(4), 0, dp(2))
        })
        etDirTemplate = edit(c4, "自定义目录模板，如 {分类}/{年月}（空 = 按类型）", InputType.TYPE_CLASS_TEXT)
        // v1.4.9：常用保存目录模板（作用于上面目录模板框）
        c4.addView(TextView(this).apply {
            text = "常用目录模板（点一下直接填进上面的目录模板框；长按某个删除；最多 ${DirTemplateFavorites.MAX_COUNT} 个）"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(4), 0, dp(2))
        })
        val rowDirFavOps = row(c4)
        val btnSaveDirFav = button(rowDirFavOps, "＋ 把目录模板框里的内容存为常用目录", primary = false)
        btnSaveDirFav.setOnClickListener { saveCurrentDirTemplateAsFav() }
        val dirFavScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        dirTemplateFavRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        dirFavScroll.addView(dirTemplateFavRow)
        c4.addView(dirFavScroll)
        loadFavDirTemplates()
        rebuildFavDirTemplateChips()
        c4.addView(TextView(this).apply {
            text = "下载顺序（先扫描再按这个顺序排下载任务；默认 = 扫描顺序）"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(4), 0, dp(2))
        })
        for (chunk in SortMode.values().toList().chunked(3)) {
            val r = row(c4)
            for (m in chunk) {
                val b = button(r, m.label, primary = false)
                sortButtons[m.key] = b
                b.setOnClickListener {
                    sortMode = m.key
                    refreshSortButtons()
                }
            }
            for (i in chunk.size until 3) {
                r.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
            }
        }
        cbDedupe = CheckBox(this).apply {
            text = "重复文件只下一次（同 MD5，或同名同大小；保留哪个看下面）"
            textSize = 13.5f
            setTextColor(getColor(R.color.text_primary))
        }
        c4.addView(cbDedupe)
        // v1.4.2：同名去重（按文件名归组，不看 MD5/大小）
        cbDedupeByName = CheckBox(this).apply {
            text = "同名文件只下一次（按文件名去重，不看 MD5/大小；上面「重复文件只下一次」和下面的「去重保留策略」同时生效）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c4.addView(cbDedupeByName)
        // v1.3.4：去重保留策略（勾了「重复文件只下一次」才生效）
        c4.addView(TextView(this).apply {
            text = "去重时保留哪个（勾上面「重复文件只下一次」才生效；输出位置仍按这组重复第一次出现的位置）"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(2), 0, dp(2))
        })
        for (chunk in DedupeKeep.values().toList().chunked(2)) {
            val r = row(c4)
            for (m in chunk) {
                val b = button(r, m.label, primary = false)
                dedupeKeepButtons[m.key] = b
                b.setOnClickListener {
                    dedupeKeep = m.key
                    refreshDedupeKeepButtons()
                    toast("去重保留方式已设为：${m.label}${if (!cbDedupe.isChecked) "（记得勾「重复文件只下一次」）" else ""}")
                }
            }
            for (i in chunk.size until 2) r.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        }
        refreshDedupeKeepButtons()
        val rowConc = row(c4)
        rowConc.addView(TextView(this).apply {
            text = "同时下载："
            textSize = 12.5f
            setTextColor(getColor(R.color.text_secondary))
        })
        for (n in listOf(1, 2, 4)) {
            val b = button(rowConc, "并发 $n", primary = false)
            concurrencyButtons[n] = b
            b.setOnClickListener {
                concurrency = n
                refreshConcurrencyButtons()
            }
        }
        refreshSortButtons()
        refreshDirLayoutButtons()
        refreshConcurrencyButtons()
        refreshKeywordModeButtons()
        refreshDedupeKeepButtons()
        // v1.3.0：完成后震动提醒（存本机，默认关）
        cbVibrateDone = CheckBox(this).apply {
            text = "任务完成 / 出错时震动提醒"
            textSize = 13.5f
            setTextColor(getColor(R.color.text_primary))
            isChecked = appPrefs().getBoolean(KEY_VIBRATE_DONE, false)
        }
        cbVibrateDone.setOnCheckedChangeListener { _, checked ->
            appPrefs().edit().putBoolean(KEY_VIBRATE_DONE, checked).apply()
        }
        c4.addView(cbVibrateDone)
        // v1.3.2：下载有失败项时自动导出失败清单 CSV
        cbAutoExportFailures = CheckBox(this).apply {
            text = "下载有失败项时自动导出失败清单 CSV（存到保存根目录 失败清单_时间.csv）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c4.addView(cbAutoExportFailures)
        // v1.6.0：下载/重试完成后自动导出合并总清单 CSV
        cbAutoExportSummary = CheckBox(this).apply {
            text = "下载/重试完成后自动导出合并总清单 CSV（存到保存根目录 总清单_时间.csv；取消不导出，多群合并一份）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c4.addView(cbAutoExportSummary)
        // v1.7.0：下载/重试完成后自动导出 HTML 报告
        cbAutoExportHtmlReport = CheckBox(this).apply {
            text = "下载/重试完成后自动导出 HTML 报告（存到保存根目录 扫描报告_时间.html；离线网页可搜索/排序；取消不导出）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c4.addView(cbAutoExportHtmlReport)
        // v1.4.2：任务结束后自动清理残留 .part 临时文件
        cbAutoCleanParts = CheckBox(this).apply {
            text = "任务结束后自动清理残留 .part 临时文件（下载/重试完成或取消后自动清，日志会记清理数量与释放空间）"
            textSize = 13.5f
            isChecked = false
            setTextColor(getColor(R.color.text_primary))
        }
        c4.addView(cbAutoCleanParts)
        val rowOps = row(c4)
        btnScan = button(rowOps, "扫描匹配文件", primary = false)
        btnGrab = button(rowOps, "开始抓取", primary = true)
        btnStop = button(rowOps, "停止", primary = false)
        btnScan.setOnClickListener {
            val cfg = buildConfigOrNull() ?: return@setOnClickListener
            sendJob("scan", cfg)
        }
        btnGrab.setOnClickListener {
            val cfg = buildConfigOrNull() ?: return@setOnClickListener
            sendJob("grab", cfg)
        }
        btnStop.setOnClickListener {
            // v1.1.1：停止请求单独起线程直发，不排在 io 上（刷新群列表/导出清单等慢请求可能占着 io 十几秒）
            if (!destroyed) {
                Thread({ ProtocolClient.call(JSONObject().put("cmd", "stop"), 2000) }, "qqgrab-ui-stop").apply { isDaemon = true }.start()
            }
            toast("正在停止…")
        }
        // v1.3.4：直接抓取上次扫描结果（不重新扫描，复用上次扫描的命中与配置）
        val rowOpsLast = row(c4)
        btnGrabLast = button(rowOpsLast, "直接抓取上次扫描结果（不重新扫描）", primary = false)
        btnGrabLast.setOnClickListener { grabLast() }
        tvScanSummary = TextView(this).apply {
            text = "扫描结果会显示在这里"
            textSize = 13f
            setTextColor(getColor(R.color.text_primary))
            setPadding(0, dp(8), 0, 0)
            setLineSpacing(0f, 1.15f)
        }
        c4.addView(tvScanSummary)

        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000
            progress = 0
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(10)).apply { topMargin = dp(8) }
        }
        c4.addView(progressBar)
        tvDl = TextView(this).apply {
            text = "下载进度会显示在这里"
            textSize = 13f
            setTextColor(getColor(R.color.text_primary))
            setPadding(0, dp(4), 0, 0)
            setLineSpacing(0f, 1.15f)
        }
        c4.addView(tvDl)
        val rowTools = row(c4)
        val btnExport = button(rowTools, "导出扫描清单", primary = false)
        btnExport.setOnClickListener { exportManifest() }
        // v1.3.4：合并总清单（所有群一份 CSV，多出群号/群名列）
        val btnExportSummary = button(rowTools, "导出总清单", primary = false)
        btnExportSummary.setOnClickListener { exportSummary() }
        val btnClear = button(rowTools, "清空已下载记录", primary = false)
        btnClear.setOnClickListener { clearLedger() }
        // v1.1.0：重试失败项 / 导出运行日志
        val rowTools2 = row(c4)
        val btnRetry = button(rowTools2, "重试失败项", primary = false)
        btnRetry.setOnClickListener { retryFailed() }
        val btnExportLogs = button(rowTools2, "导出运行日志", primary = false)
        btnExportLogs.setOnClickListener { exportLogs() }
        // v1.3.0：导出下载失败清单 CSV
        val btnExportFailures = button(rowTools2, "导出失败清单", primary = false)
        btnExportFailures.setOnClickListener { exportFailures() }
        // v1.4.2：导出命中文件 HTML 报告（离线网页，可搜索/排序）
        val rowTools3 = row(c4)
        val btnExportHtml = button(rowTools3, "导出 HTML 报告（网页版，可搜索/排序）", primary = false)
        btnExportHtml.setOnClickListener { exportHtmlReport() }
        // v1.4.4：导出纯文件名 TXT / 重置上次扫描对比基准
        val rowTools4 = row(c4)
        val btnExportNames = button(rowTools4, "导出纯文件名 TXT", primary = false)
        btnExportNames.setOnClickListener { exportNames() }
        val btnResetBaseline = button(rowTools4, "重置扫描基准", primary = false)
        btnResetBaseline.setOnClickListener { resetBaseline() }
        // v1.4.6：导出未下载文件名 TXT（跳过本地已下载）
        val rowTools5 = row(c4)
        val btnExportUndoneNames = button(rowTools5, "导出未下载文件名 TXT（跳过本地已有）", primary = false)
        btnExportUndoneNames.setOnClickListener { exportUndoneNames() }
        // v1.4.8：导出重复文件清单 CSV / 扩展名统计 CSV
        val rowTools6 = row(c4)
        val btnExportDuplicates = button(rowTools6, "导出重复文件清单 CSV", primary = false)
        btnExportDuplicates.setOnClickListener { exportDuplicates() }
        val btnExportExtStats = button(rowTools6, "导出扩展名统计 CSV", primary = false)
        btnExportExtStats.setOnClickListener { exportExtStats() }
        // v1.4.9：导出上传者统计 CSV / 上传月份统计 CSV / 按群统计 CSV
        val rowTools7 = row(c4)
        val btnExportUploaderStats = button(rowTools7, "导出上传者统计 CSV", primary = false)
        btnExportUploaderStats.setOnClickListener { exportUploaderStats() }
        val btnExportMonthStats = button(rowTools7, "导出上传月份统计 CSV", primary = false)
        btnExportMonthStats.setOnClickListener { exportMonthStats() }
        val rowTools8 = row(c4)
        val btnExportGroupStats = button(rowTools8, "导出按群统计 CSV（多群扫描结果）", primary = false)
        btnExportGroupStats.setOnClickListener { exportGroupStats() }
        // v1.5.0：导出未下载清单 CSV / 按文件夹统计 CSV / 上传者×分类交叉统计 CSV
        val rowTools9 = row(c4)
        val btnExportUndoneCsv = button(rowTools9, "导出未下载清单 CSV", primary = false)
        btnExportUndoneCsv.setOnClickListener { exportUndoneCsv() }
        val btnExportFolderStats = button(rowTools9, "导出按文件夹统计 CSV", primary = false)
        btnExportFolderStats.setOnClickListener { exportFolderStats() }
        val rowTools10 = row(c4)
        val btnExportUploaderCategory = button(rowTools10, "导出上传者×分类统计 CSV", primary = false)
        btnExportUploaderCategory.setOnClickListener { exportUploaderCategory() }
        val btnExportCategoryStats = button(rowTools10, "导出按类型统计 CSV", primary = false)
        btnExportCategoryStats.setOnClickListener { exportCategoryStats() }
        // v1.7.0：导出按大小档统计 CSV
        val rowTools11 = row(c4)
        val btnExportSizeStats = button(rowTools11, "导出按大小档统计 CSV", primary = false)
        btnExportSizeStats.setOnClickListener { exportSizeStats() }
        // v1.7.1：按上传星期 / 上传时段 / 上传年份统计 CSV + 最大文件 Top 50 CSV
        val rowTools12 = row(c4)
        val btnExportWeekdayStats = button(rowTools12, "导出按星期统计 CSV", primary = false)
        btnExportWeekdayStats.setOnClickListener { exportWeekdayStats() }
        val btnExportHourStats = button(rowTools12, "导出按时段统计 CSV", primary = false)
        btnExportHourStats.setOnClickListener { exportHourStats() }
        val rowTools13 = row(c4)
        val btnExportYearStats = button(rowTools13, "导出按年份统计 CSV", primary = false)
        btnExportYearStats.setOnClickListener { exportYearStats() }
        val btnExportLargestFiles = button(rowTools13, "导出最大文件 Top50 CSV", primary = false)
        btnExportLargestFiles.setOnClickListener { exportLargestFiles() }
        // v1.7.3：导出已下载清单 CSV（只列本地已下载的命中）
        val rowTools14 = row(c4)
        val btnExportDoneCsv = button(rowTools14, "导出已下载清单 CSV", primary = false)
        btnExportDoneCsv.setOnClickListener { exportDoneCsv() }
        // v1.7.5：导出当前筛选条件报告 TXT（0 条命中也能导出，方便核对为什么没搜到）
        val rowTools15 = row(c4)
        val btnExportFilterReport = button(rowTools15, "导出筛选条件报告 TXT", primary = false)
        btnExportFilterReport.setOnClickListener { exportFilterReport() }
        // v1.7.7：导出已下载文件名 TXT / 按上传季度统计 CSV
        val rowTools16 = row(c4)
        val btnExportDoneNames = button(rowTools16, "导出已下载文件名 TXT", primary = false)
        btnExportDoneNames.setOnClickListener { exportDoneNames() }
        val btnExportQuarterStats = button(rowTools16, "导出按上传季度统计 CSV", primary = false)
        btnExportQuarterStats.setOnClickListener { exportQuarterStats() }
        val rowTools17 = row(c4)
        val btnExportWeekStats = button(rowTools17, "导出按上传周统计 CSV", primary = false)
        btnExportWeekStats.setOnClickListener { exportWeekStats() }
        // v1.7.10：按文件名长度统计 CSV（8字及以下 / 9-16字 / 17-32字 / 33-64字 / 65字及以上）
        val rowTools18 = row(c4)
        val btnExportNameLenStats = button(rowTools18, "导出按文件名长度统计 CSV", primary = false)
        btnExportNameLenStats.setOnClickListener { exportNameLenStats() }
        // v1.7.12：按上传日期统计 CSV（yyyy-MM-dd + 未知时间）
        val rowTools19 = row(c4)
        val btnExportDayStats = button(rowTools19, "导出按上传日期统计 CSV", primary = false)
        btnExportDayStats.setOnClickListener { exportDayStats() }
        // v1.7.14：按群聊 × 类型交叉统计 CSV / 按下载次数分档统计 CSV
        val rowTools20 = row(c4)
        val btnExportGroupCategory = button(rowTools20, "导出按群聊×类型交叉统计 CSV", primary = false)
        btnExportGroupCategory.setOnClickListener { exportGroupCategory() }
        val btnExportDownloadBands = button(rowTools20, "导出按下载次数分档统计 CSV", primary = false)
        btnExportDownloadBands.setOnClickListener { exportDownloadBands() }
        // v1.7.16：按群聊 × 上传者交叉统计 CSV
        val rowTools21 = row(c4)
        val btnExportGroupUploader = button(rowTools21, "导出按群聊×上传者交叉统计 CSV", primary = false)
        btnExportGroupUploader.setOnClickListener { exportGroupUploader() }
        // v1.7.18：按群聊 × 月份交叉统计 CSV
        val rowTools22 = row(c4)
        val btnExportGroupMonth = button(rowTools22, "导出按群聊×月份交叉统计 CSV", primary = false)
        btnExportGroupMonth.setOnClickListener { exportGroupMonth() }
        // v1.7.19：按群聊 × 扩展名交叉统计 CSV / 按上传者 × 扩展名交叉统计 CSV
        val rowTools23 = row(c4)
        val btnExportGroupExt = button(rowTools23, "导出按群聊×扩展名交叉统计 CSV", primary = false)
        btnExportGroupExt.setOnClickListener { exportGroupExt() }
        val btnExportUploaderExt = button(rowTools23, "导出按上传者×扩展名交叉统计 CSV", primary = false)
        btnExportUploaderExt.setOnClickListener { exportUploaderExt() }
        // v1.7.21：按群聊 × 大小档交叉统计 CSV / 按上传者 × 月份交叉统计 CSV
        val rowTools24 = row(c4)
        val btnExportGroupSize = button(rowTools24, "导出按群聊×大小档交叉统计 CSV", primary = false)
        btnExportGroupSize.setOnClickListener { exportGroupSize() }
        val btnExportUploaderMonth = button(rowTools24, "导出按上传者×月份交叉统计 CSV", primary = false)
        btnExportUploaderMonth.setOnClickListener { exportUploaderMonth() }
        // v1.7.23：按扩展名 × 大小档交叉统计 CSV / 按类型 × 月份交叉统计 CSV
        val rowTools25 = row(c4)
        val btnExportExtSize = button(rowTools25, "导出按扩展名×大小档交叉统计 CSV", primary = false)
        btnExportExtSize.setOnClickListener { exportExtSize() }
        val btnExportCategoryMonth = button(rowTools25, "导出按类型×月份交叉统计 CSV", primary = false)
        btnExportCategoryMonth.setOnClickListener { exportCategoryMonth() }
        // v1.7.24：按类型 × 大小档交叉统计 CSV / 按扩展名 × 月份交叉统计 CSV
        val rowTools26 = row(c4)
        val btnExportCategorySize = button(rowTools26, "导出按类型×大小档交叉统计 CSV", primary = false)
        btnExportCategorySize.setOnClickListener { exportCategorySize() }
        val btnExportExtMonth = button(rowTools26, "导出按扩展名×月份交叉统计 CSV", primary = false)
        btnExportExtMonth.setOnClickListener { exportExtMonth() }
        // v1.7.25：按上传者 × 大小档交叉统计 CSV / 按群聊 × 星期交叉统计 CSV
        val rowTools27 = row(c4)
        val btnExportUploaderSize = button(rowTools27, "导出按上传者×大小档交叉统计 CSV", primary = false)
        btnExportUploaderSize.setOnClickListener { exportUploaderSize() }
        val btnExportGroupWeekday = button(rowTools27, "导出按群聊×星期交叉统计 CSV", primary = false)
        btnExportGroupWeekday.setOnClickListener { exportGroupWeekday() }
        // v1.7.27：按群聊 × 年份交叉统计 CSV / 按上传者 × 星期交叉统计 CSV
        val rowTools28 = row(c4)
        val btnExportGroupYear = button(rowTools28, "导出按群聊×年份交叉统计 CSV", primary = false)
        btnExportGroupYear.setOnClickListener { exportGroupYear() }
        val btnExportUploaderWeekday = button(rowTools28, "导出按上传者×星期交叉统计 CSV", primary = false)
        btnExportUploaderWeekday.setOnClickListener { exportUploaderWeekday() }
        // v1.7.29：按上传者 × 年份交叉统计 CSV / 按扩展名 × 星期交叉统计 CSV / 按类型 × 年份交叉统计 CSV
        // v1.7.30 修复：3 个长标题按钮挤在同一行时每列只剩约 1/3 宽，文字折成多行；改为和前面一致的一行两个 + 单独一行
        val rowTools29 = row(c4)
        val btnExportUploaderYear = button(rowTools29, "导出按上传者×年份交叉统计 CSV", primary = false)
        btnExportUploaderYear.setOnClickListener { exportUploaderYear() }
        val btnExportExtWeekday = button(rowTools29, "导出按扩展名×星期交叉统计 CSV", primary = false)
        btnExportExtWeekday.setOnClickListener { exportExtWeekday() }
        val rowTools29b = row(c4)
        val btnExportCategoryYear = button(rowTools29b, "导出按类型×年份交叉统计 CSV", primary = false)
        btnExportCategoryYear.setOnClickListener { exportCategoryYear() }
        // v1.7.31：按类型 × 星期交叉统计 CSV / 按扩展名 × 年份交叉统计 CSV / 按大小档 × 星期交叉统计 CSV
        // 同样按一行两个 + 单独一行排，避免长标题挤在一行折成多行
        val rowTools31 = row(c4)
        val btnExportCategoryWeekday = button(rowTools31, "导出按类型×星期交叉统计 CSV", primary = false)
        btnExportCategoryWeekday.setOnClickListener { exportCategoryWeekday() }
        val btnExportExtYear = button(rowTools31, "导出按扩展名×年份交叉统计 CSV", primary = false)
        btnExportExtYear.setOnClickListener { exportExtYear() }
        val rowTools31b = row(c4)
        val btnExportSizeWeekday = button(rowTools31b, "导出按大小档×星期交叉统计 CSV", primary = false)
        btnExportSizeWeekday.setOnClickListener { exportSizeWeekday() }
        // v1.7.33：按类型 × 季度 / 按扩展名 × 季度 / 按大小档 × 季度交叉统计 CSV（一行两个 + 单独一行）
        val rowTools33 = row(c4)
        val btnExportCategoryQuarter = button(rowTools33, "导出按类型×季度交叉统计 CSV", primary = false)
        btnExportCategoryQuarter.setOnClickListener { exportCategoryQuarter() }
        val btnExportExtQuarter = button(rowTools33, "导出按扩展名×季度交叉统计 CSV", primary = false)
        btnExportExtQuarter.setOnClickListener { exportExtQuarter() }
        val rowTools33b = row(c4)
        val btnExportSizeQuarter = button(rowTools33b, "导出按大小档×季度交叉统计 CSV", primary = false)
        btnExportSizeQuarter.setOnClickListener { exportSizeQuarter() }
        // v1.7.35：按群聊 × 季度 / 按上传者 × 季度 / 按大小档 × 年份交叉统计 CSV（一行两个 + 单独一行）
        val rowTools35 = row(c4)
        val btnExportGroupQuarter = button(rowTools35, "导出按群聊×季度交叉统计 CSV", primary = false)
        btnExportGroupQuarter.setOnClickListener { exportGroupQuarter() }
        val btnExportUploaderQuarter = button(rowTools35, "导出按上传者×季度交叉统计 CSV", primary = false)
        btnExportUploaderQuarter.setOnClickListener { exportUploaderQuarter() }
        val rowTools35b = row(c4)
        val btnExportSizeYear = button(rowTools35b, "导出按大小档×年份交叉统计 CSV", primary = false)
        btnExportSizeYear.setOnClickListener { exportSizeYear() }
        // v1.7.37：按大小档 × 月份 / 按星期 × 季度 / 按类型 × 扩展名交叉统计 CSV（一行两个 + 单独一行）
        val rowTools37 = row(c4)
        val btnExportSizeMonth = button(rowTools37, "导出按大小档×月份交叉统计 CSV", primary = false)
        btnExportSizeMonth.setOnClickListener { exportSizeMonth() }
        val btnExportWeekdayQuarter = button(rowTools37, "导出按星期×季度交叉统计 CSV", primary = false)
        btnExportWeekdayQuarter.setOnClickListener { exportWeekdayQuarter() }
        val rowTools37b = row(c4)
        val btnExportCategoryExt = button(rowTools37b, "导出按类型×扩展名交叉统计 CSV", primary = false)
        btnExportCategoryExt.setOnClickListener { exportCategoryExt() }
        // v1.7.39：按类型 × 下载次数档 / 按上传者 × 下载次数档 / 按上传时段 × 星期交叉统计 CSV（一行两个 + 单独一行）
        val rowTools39 = row(c4)
        val btnExportCategoryDownload = button(rowTools39, "导出按类型×下载次数档交叉统计 CSV", primary = false)
        btnExportCategoryDownload.setOnClickListener { exportCategoryDownload() }
        val btnExportUploaderDownload = button(rowTools39, "导出按上传者×下载次数档交叉统计 CSV", primary = false)
        btnExportUploaderDownload.setOnClickListener { exportUploaderDownload() }
        val rowTools39b = row(c4)
        val btnExportHourWeekday = button(rowTools39b, "导出按上传时段×星期交叉统计 CSV", primary = false)
        btnExportHourWeekday.setOnClickListener { exportHourWeekday() }

        // ---- 5. 命中预览 ----
        val c5 = card(root, "5. 命中文件预览（条数可选 100/200/500/1000）")
        // v1.4.9：预览关键词筛选（文件名 / 文件夹 / 上传者 / 群名 / 群号，多词空格分隔需全部命中）
        etPreviewQuery = edit(c5, "预览搜索：空格分隔多词全部命中，前面加 - 排除；字段前缀：name:文件名 base:基名 ext:后缀 path:文件夹 up:上传者 group:群聊 type:类型 md5:哈希 id:文件ID size:大小 dl:下载次数 len:文件名长度 depth:文件夹深度 time:时间 re:正则；v1.7.16 支持 | 或条件和 * ? 通配符（如 ext:pdf|docx name:*第?课* size:>=10mb dl:>=100 time:7d）；v1.7.18 新增 len:>=4 len:4-10 depth:0 depth:1-3；v1.7.19 新增 md5:abc123 id:文件ID base:讲义；v1.7.21 新增 hour:8-18 weekday:周一-周五/周末 year:2024-2026 month:6-8 folder:文件夹名；v1.7.23 新增 day:1-15 quarter:1-2/Q2 pathlen:>=10 groupcode:群号 dup:name/md5；v1.7.24 新增 baselen:>=4 extlen:3 uplen:>=2 foldernamelen:2-10；v1.7.25 新增 digitcount:>=4 lettercount:>=2 cjkcount:>=1 spacecount:1；v1.7.27 新增 punctcount:>=2 fullwidthcount:1 uppercount:>=2 lowercount:>=2；v1.7.29 新增 underscorecount:>=2 hyphencount:1 questioncount:>=1 bracketcount:2；v1.7.31 新增 coloncount:>=1 semicoloncount:1 commacount:1 symbolcount:>=1；v1.7.33 新增 anylettercount:>=1 alnumcount:>=1 markcount:1 controlcount:0；v1.7.35 新增 vowelcount:>=2 consonantcount:>=2 wordcount:>=2 repeatcount:>=1；v1.7.37 新增 uniquecount:>=2 maxwordlen:>=4 asciicount:>=1 emojicount:>=1；v1.7.39 新增 dotcount:>=2 nonasciicount:>=4 minwordlen:>=1 utf8len:>=12；空 = 全部", InputType.TYPE_CLASS_TEXT)
        etPreviewQuery.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (!::tvPreview.isInitialized || !connected || previewBaseKey.isEmpty() || lastState == "scanning") return
                val key = previewLoadKey(previewBaseKey, cbPreviewUndone.isChecked, cbPreviewDone.isChecked)
                if (key != previewKey) loadPreview(key)
            }
        })
        // v1.5.0：预览排序（默认原顺序 / 大到小 / 小到大 / 新到旧 / 按名字 / 自然顺序；只改预览展示顺序）
        previewSort = PreviewSort.fromKey(appPrefs().getString(KEY_PREVIEW_SORT, "")).key
        // v1.6.0：预览最多显示条数（100/200/500/1000，存本机，默认 200）
        previewLimit = PreviewLimit.parse(appPrefs().getString(KEY_PREVIEW_LIMIT, null))
        c5.addView(TextView(this).apply {
            text = "预览排序（只改下面的展示顺序，不影响扫描结果和下载顺序）"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(4), 0, dp(2))
        })
        for (chunk in PreviewSort.OPTIONS.chunked(3)) {
            val r = row(c5)
            for (o in chunk) {
                val b = button(r, o.label, primary = false)
                previewSortButtons[o.key] = b
                b.setOnClickListener {
                    if (previewSort == o.key) return@setOnClickListener
                    previewSort = o.key
                    appPrefs().edit().putString(KEY_PREVIEW_SORT, o.key).apply()
                    refreshPreviewSortButtons()
                    if (::tvPreview.isInitialized && connected && previewBaseKey.isNotEmpty() && lastState != "scanning") {
                        val key = previewLoadKey(previewBaseKey, cbPreviewUndone.isChecked, cbPreviewDone.isChecked)
                        if (key != previewKey) loadPreview(key)
                    }
                }
            }
            for (i in chunk.size until 3) r.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        }
        refreshPreviewSortButtons()
        // v1.6.0：预览条数（只影响下面预览一次显示多少条，不影响扫描/统计/下载）
        c5.addView(TextView(this).apply {
            text = "预览最多显示条数（默认 200；只影响下面预览一次显示多少条，不影响扫描、统计和下载）"
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(4), 0, dp(2))
        })
        for (chunk in PreviewLimit.OPTIONS.chunked(4)) {
            val r = row(c5)
            for (n in chunk) {
                val b = button(r, PreviewLimit.labelOf(n), primary = false)
                previewLimitButtons[n] = b
                b.setOnClickListener {
                    if (previewLimit == n) return@setOnClickListener
                    previewLimit = n
                    appPrefs().edit().putString(KEY_PREVIEW_LIMIT, n.toString()).apply()
                    refreshPreviewLimitButtons()
                    if (::tvPreview.isInitialized && connected && previewBaseKey.isNotEmpty() && lastState != "scanning") {
                        val key = previewLoadKey(previewBaseKey, cbPreviewUndone.isChecked, cbPreviewDone.isChecked)
                        if (key != previewKey) loadPreview(key)
                    }
                }
            }
            for (i in chunk.size until 4) r.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        }
        refreshPreviewLimitButtons()
        // v1.3.2：预览只看还没下载的
        cbPreviewUndone = CheckBox(this).apply {
            text = "预览只看还没下载的（跳过本地已有的文件）"
            textSize = 13f
            setTextColor(getColor(R.color.text_primary))
            isChecked = appPrefs().getBoolean(KEY_PREVIEW_UNDONE, false)
        }
        cbPreviewUndone.setOnCheckedChangeListener { _, checked ->
            // v1.7.0：和「只看已下载」互斥
            if (checked && ::cbPreviewDone.isInitialized && cbPreviewDone.isChecked) cbPreviewDone.isChecked = false
            appPrefs().edit().putBoolean(KEY_PREVIEW_UNDONE, checked).apply()
            // v1.3.3：下载进行中也能立刻切「只看还没下载」；用稳定的 baseKey 记住当前结果，
            // 下一次轮询不会因为临时 key 不同而重复请求；下载/重试结束由状态变化统一重拉
            if (::tvPreview.isInitialized && connected && previewBaseKey.isNotEmpty() && lastState != "scanning") {
                val done = if (::cbPreviewDone.isInitialized) cbPreviewDone.isChecked else false
                val key = previewLoadKey(previewBaseKey, checked, done)
                if (key != previewKey) loadPreview(key)
            }
        }
        c5.addView(cbPreviewUndone)
        // v1.7.0：预览只看已下载的（只要本地已经有的文件；和「只看还没下载的」互斥）
        cbPreviewDone = CheckBox(this).apply {
            text = "预览只看已下载的（只要本地已有的文件，跳过还没下载的）"
            textSize = 13f
            setTextColor(getColor(R.color.text_primary))
            isChecked = appPrefs().getBoolean(KEY_PREVIEW_DOWNLOADED, false)
        }
        cbPreviewDone.setOnCheckedChangeListener { _, checked ->
            if (checked && cbPreviewUndone.isChecked) cbPreviewUndone.isChecked = false
            appPrefs().edit().putBoolean(KEY_PREVIEW_DOWNLOADED, checked).apply()
            if (::tvPreview.isInitialized && connected && previewBaseKey.isNotEmpty() && lastState != "scanning") {
                val key = previewLoadKey(previewBaseKey, cbPreviewUndone.isChecked, checked)
                if (key != previewKey) loadPreview(key)
            }
        }
        c5.addView(cbPreviewDone)
        tvPreview = TextView(this).apply {
            text = "先点「扫描匹配文件」"
            textSize = 12.5f
            setTextColor(getColor(R.color.text_primary))
            typeface = Typeface.MONOSPACE
            setLineSpacing(0f, 1.12f)
        }
        c5.addView(tvPreview)

        // ---- 6. 运行日志 ----
        val c6 = card(root, "6. 运行日志")
        // v1.4.0：清理停止/被杀进程后残留的 .part 临时文件
        val rowLogTools = row(c6)
        val btnCleanParts = button(rowLogTools, "清理残留 .part 临时文件", primary = false)
        btnCleanParts.setOnClickListener { cleanParts() }
        tvLog = TextView(this).apply {
            text = "（暂无日志）"
            textSize = 11f
            setTextColor(getColor(R.color.text_secondary))
            typeface = Typeface.MONOSPACE
            setLineSpacing(0f, 1.1f)
        }
        c6.addView(tvLog)

        // ---- 7. 最近抓取记录（v1.0.8） ----
        val c7 = card(root, "7. 最近抓取记录（只存本机，最多 ${JobHistory.MAX_COUNT} 条）")
        tvJobHistory = TextView(this).apply {
            text = "（还没有抓取记录）"
            textSize = 12f
            setTextColor(getColor(R.color.text_primary))
            setLineSpacing(0f, 1.15f)
        }
        c7.addView(tvJobHistory)
        val rowHist = row(c7)
        val btnClearHist = button(rowHist, "清空抓取记录", primary = false)
        btnClearHist.setOnClickListener { clearJobHistory() }
        val btnExportHist = button(rowHist, "导出抓取记录", primary = false)
        btnExportHist.setOnClickListener { exportHistory() }

        restoreFilterDraft()
        restoreCheckedGroups()
        loadFavGroups()
        restoreJobHistory()
        setContentView(scroll)
        updateSelectedText()
        updateButtons()
    }

    private fun card(root: LinearLayout, title: String): LinearLayout {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) }
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(getColor(R.color.card_bg))
                setStroke(dp(1), getColor(R.color.divider))
            }
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        wrap.addView(TextView(this).apply {
            text = title
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(getColor(R.color.text_primary))
            setPadding(0, 0, 0, dp(6))
        })
        root.addView(wrap)
        return wrap
    }

    private fun row(parent: LinearLayout): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            parent.addView(this)
        }
    }

    private fun edit(parent: LinearLayout, hintText: String, inputType: Int, weight: Float = 1f): EditText {
        val e = EditText(this).apply {
            hint = hintText
            this.inputType = inputType
            textSize = 13f
            setSingleLine(true)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight)
        }
        parent.addView(e)
        return e
    }

    private fun button(parent: LinearLayout, text: String, primary: Boolean): Button {
        val b = Button(this).apply {
            this.text = text
            textSize = 13f
            isAllCaps = false
            minHeight = 0
            minimumHeight = 0
            setPadding(dp(10), dp(8), dp(10), dp(8))
            backgroundTintList = ColorStateList.valueOf(
                if (primary) getColor(R.color.brand_primary) else Color.parseColor("#E8EDF7"),
            )
            setTextColor(if (primary) Color.WHITE else getColor(R.color.text_primary))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = dp(3); rightMargin = dp(3) }
        }
        parent.addView(b)
        return b
    }

    // ============================== 交互逻辑 ==============================

    // ---- 上次筛选条件草稿（App 自己的 SharedPreferences；扫描/抓取发起时保存，下次打开自动填回） ----

    private fun currentFilterDraft(): FilterDraft {
        val types = LinkedHashSet<FileCategory>()
        for ((cat, cb) in typeChecks) if (cb.isChecked) types.add(cat)
        return FilterDraft(
            types = types,
            customExts = etCustomExt.text.toString(),
            noExt = cbNoExt.isChecked,
            excludeExts = etExcludeExt.text.toString(),
            keyword = etKeyword.text.toString(),
            excludeKeyword = etExclude.text.toString(),
            pathKeyword = etPathKeyword.text.toString(),
            uploaderKeyword = etUploader.text.toString(),
            excludeUploaderKeyword = etExcludeUploader.text.toString(),
            excludePathKeyword = etExcludePath.text.toString(),
            minMb = etMinMb.text.toString(),
            maxMb = etMaxMb.text.toString(),
            days = etDays.text.toString(),
            recursive = cbRecursive.isChecked,
            maxResults = etMaxResults.text.toString(),
            maxTotalMb = etMaxTotalMb.text.toString(),
            sortMode = sortMode,
            dedupe = cbDedupe.isChecked,
            concurrency = concurrency.toString(),
            wildcard = cbWildcard.isChecked,
            keywordAll = cbKeywordAll.isChecked,
            olderDays = etOlderDays.text.toString(),
            dirLayout = dirLayout,
            forceRedownload = cbForceRedownload.isChecked,
            // v1.2.0 新字段
            pruneKeywords = etPrune.text.toString(),
            skipEmpty = cbSkipEmpty.isChecked,
            onlyNew = cbOnlyNew.isChecked,
            autoRetry = etAutoRetry.text.toString(),
            speedLimitKbps = etSpeedLimit.text.toString(),
            // v1.3.0 新字段
            maxDepth = etMaxDepth.text.toString(),
            maxScanSeconds = etMaxScanSec.text.toString(),
            // v1.3.2 新字段
            autoExportFailures = cbAutoExportFailures.isChecked,
            filePrefix = etFilePrefix.text.toString(),
            // v1.3.4 新字段
            dirTemplate = etDirTemplate.text.toString(),
            perGroupLimit = etPerGroupLimit.text.toString(),
            verifyMd5 = cbVerifyMd5.isChecked,
            keywordMode = keywordMode,
            dedupeKeep = dedupeKeep,
            afterDate = etAfterDate.text.toString(),
            beforeDate = etBeforeDate.text.toString(),
            // v1.4.0 新字段
            fileNameTemplate = etFileNameTemplate.text.toString(),
            minDownloadTimes = etMinDownloadTimes.text.toString(),
            skipDead = cbSkipDead.isChecked,
            nfkc = cbNfkc.isChecked,
            perGroupMaxMb = etPerGroupMaxMb.text.toString(),
            wifiOnly = cbWifiOnly.isChecked,
            chargeOnly = cbChargeOnly.isChecked,
            // v1.4.2 新字段
            maxDownloadTimes = etMaxDownloadTimes.text.toString(),
            recentHours = etRecentHours.text.toString(),
            minNameLen = etMinNameLen.text.toString(),
            maxNameLen = etMaxNameLen.text.toString(),
            excludeNoExt = cbExcludeNoExt.isChecked,
            dedupeByName = cbDedupeByName.isChecked,
            autoCleanParts = cbAutoCleanParts.isChecked,
            onlyAdded = cbOnlyAdded.isChecked,
            // v1.4.4 新字段
            duplicatesOnly = cbDuplicatesOnly.isChecked,
            duplicatesByMd5 = cbDuplicatesByMd5.isChecked,
            requireMd5 = cbRequireMd5.isChecked,
            nameHasDigit = cbNameHasDigit.isChecked,
            nameHasCjk = cbNameHasCjk.isChecked,
            skipRootFiles = cbSkipRootFiles.isChecked,
            skipUnknownTime = cbSkipUnknownTime.isChecked,
            // v1.4.6 新字段
            nameHasLetter = cbNameHasLetter.isChecked,
            excludeNameCjk = cbExcludeNameCjk.isChecked,
            excludeNameDigit = cbExcludeNameDigit.isChecked,
            // v1.4.8 新字段
            nameRegex = etNameRegex.text.toString(),
            keywordBaseNameOnly = cbKeywordBaseNameOnly.isChecked,
            uploadHourStart = etUploadHourStart.text.toString(),
            uploadHourEnd = etUploadHourEnd.text.toString(),
            minFolderDepth = etMinFolderDepth.text.toString(),
            maxFolderDepth = etMaxFolderDepth.text.toString(),
            // v1.4.9 新字段
            excludeNameRegex = etExcludeNameRegex.text.toString(),
            uploadWeekdays = etUploadWeekdays.text.toString(),
            // v1.5.0 新字段
            pathRegex = etPathRegex.text.toString(),
            excludeUploaderRegex = etExcludeUploaderRegex.text.toString(),
            uploadYears = etUploadYears.text.toString(),
            // v1.6.0 新字段
            excludePathRegex = etExcludePathRegex.text.toString(),
            uploaderRegex = etUploaderRegex.text.toString(),
            uploadMonths = etUploadMonths.text.toString(),
            onlyUnknownTime = cbOnlyUnknownTime.isChecked,
            autoExportSummary = cbAutoExportSummary.isChecked,
            // v1.7.0 新字段
            excludeYears = etExcludeYears.text.toString(),
            excludeMonths = etExcludeMonths.text.toString(),
            excludeWeekdays = etExcludeWeekdays.text.toString(),
            excludeNameLetter = cbExcludeNameLetter.isChecked,
            autoExportHtmlReport = cbAutoExportHtmlReport.isChecked,
            // v1.7.1 新字段
            excludeHourStart = etExcludeHourStart.text.toString(),
            excludeHourEnd = etExcludeHourEnd.text.toString(),
            excludeAfterDate = etExcludeAfterDate.text.toString(),
            excludeBeforeDate = etExcludeBeforeDate.text.toString(),
            excludeMinNameLen = etExcludeMinNameLen.text.toString(),
            excludeMaxNameLen = etExcludeMaxNameLen.text.toString(),
            // v1.7.3 新字段
            strictExtMatch = cbStrictExtMatch.isChecked,
            keywordCaseSensitive = cbKeywordCaseSensitive.isChecked,
            excludeKeywordAll = cbExcludeKeywordAll.isChecked,
            // v1.7.5 新字段
            onlyEmpty = cbOnlyEmpty.isChecked,
            skipHidden = cbSkipHidden.isChecked,
            nameStartsWithDigit = cbNameStartsWithDigit.isChecked,
            pathUploaderAll = cbPathUploaderAll.isChecked,
            // v1.7.7 新字段
            nameHasSpace = cbNameHasSpace.isChecked,
            excludeNameSpace = cbExcludeNameSpace.isChecked,
            nameEndsWithDigit = cbNameEndsWithDigit.isChecked,
            excludeMinMb = etExcludeMinMb.text.toString(),
            excludeMaxMb = etExcludeMaxMb.text.toString(),
            // v1.7.8 新字段
            nameEndsWithLetter = cbNameEndsWithLetter.isChecked,
            excludeNameEndsWithLetter = cbExcludeNameEndsWithLetter.isChecked,
            excludeNameStartsWithDigit = cbExcludeNameStartsWithDigit.isChecked,
            nameEndsWithCjk = cbNameEndsWithCjk.isChecked,
            // v1.7.10 新字段
            nameStartsWithLetter = cbNameStartsWithLetter.isChecked,
            excludeNameStartsWithLetter = cbExcludeNameStartsWithLetter.isChecked,
            excludeNameEndsWithCjk = cbExcludeNameEndsWithCjk.isChecked,
            excludeNameEndsWithDigit = cbExcludeNameEndsWithDigit.isChecked,
            // v1.7.12 新字段
            keywordMinHits = etKeywordMinHits.text.toString(),
            excludeKeywordMinHits = etExcludeKeywordMinHits.text.toString(),
            extAll = cbExtAll.isChecked,
            excludeMinFolderDepth = etExcludeMinFolderDepth.text.toString(),
            excludeMaxFolderDepth = etExcludeMaxFolderDepth.text.toString(),
            // v1.7.14 新字段
            nameStartsWithCjk = cbNameStartsWithCjk.isChecked,
            excludeNameStartsWithCjk = cbExcludeNameStartsWithCjk.isChecked,
            onlyRootFiles = cbOnlyRootFiles.isChecked,
            // v1.7.18 新字段
            extMinHits = etExtMinHits.text.toString(),
            excludeExtMinHits = etExcludeExtMinHits.text.toString(),
            nameContainsUploader = cbNameContainsUploader.isChecked,
            excludeNameContainsUploader = cbExcludeNameContainsUploader.isChecked,
            // v1.7.19 新字段
            nameContainsGroup = cbNameContainsGroup.isChecked,
            excludeNameContainsGroup = cbExcludeNameContainsGroup.isChecked,
            nameContainsGroupCode = cbNameContainsGroupCode.isChecked,
            excludeNameContainsGroupCode = cbExcludeNameContainsGroupCode.isChecked,
            requireUploader = cbRequireUploader.isChecked,
            minBaseNameLen = etMinBaseNameLen.text.toString(),
            maxBaseNameLen = etMaxBaseNameLen.text.toString(),
            // v1.7.23 新字段
            nameBaseAllDigits = cbNameBaseAllDigits.isChecked,
            excludeNameBaseAllDigits = cbExcludeNameBaseAllDigits.isChecked,
            // v1.7.24 新字段
            nameBaseAllCjk = cbNameBaseAllCjk.isChecked,
            excludeNameBaseAllCjk = cbExcludeNameBaseAllCjk.isChecked,
            nameBaseAllLetter = cbNameBaseAllLetter.isChecked,
            excludeNameBaseAllLetter = cbExcludeNameBaseAllLetter.isChecked,
            // v1.7.25 新字段
            nameBaseAllAlnum = cbNameBaseAllAlnum.isChecked,
            excludeNameBaseAllAlnum = cbExcludeNameBaseAllAlnum.isChecked,
            nameBaseAllCjkLetter = cbNameBaseAllCjkLetter.isChecked,
            excludeNameBaseAllCjkLetter = cbExcludeNameBaseAllCjkLetter.isChecked,
            // v1.7.27 新字段
            minExtLen = etMinExtLen.text.toString(),
            maxExtLen = etMaxExtLen.text.toString(),
            nameHasFullwidth = cbNameHasFullwidth.isChecked,
            excludeNameHasFullwidth = cbExcludeNameHasFullwidth.isChecked,
        )
    }

    private fun saveFilterDraft() {
        getSharedPreferences(KeywordFavorites.PREFS_NAME, MODE_PRIVATE).edit()
            .putString(FilterDraft.PREFS_KEY, currentFilterDraft().encode())
            .apply()
    }

    private fun restoreFilterDraft() {
        val raw = getSharedPreferences(KeywordFavorites.PREFS_NAME, MODE_PRIVATE)
            .getString(FilterDraft.PREFS_KEY, "")
        if (raw.isNullOrBlank()) return
        applyDraftToUi(FilterDraft.decode(raw))
    }

    /** 把一份 [FilterDraft] 填回界面（上次草稿 / 套用常用预设共用）。 */
    private fun applyDraftToUi(d: FilterDraft) {
        applyingDraft = true
        try {
        for ((cat, cb) in typeChecks) cb.isChecked = cat in d.types
        etCustomExt.setText(d.customExts)
        cbNoExt.isChecked = d.noExt
        etExcludeExt.setText(d.excludeExts)
        etKeyword.setText(d.keyword)
        etExclude.setText(d.excludeKeyword)
        etPathKeyword.setText(d.pathKeyword)
        etUploader.setText(d.uploaderKeyword)
        etExcludeUploader.setText(d.excludeUploaderKeyword)
        etExcludePath.setText(d.excludePathKeyword)
        etMinMb.setText(d.minMb)
        etMaxMb.setText(d.maxMb)
        etDays.setText(d.days)
        cbRecursive.isChecked = d.recursive
        etMaxResults.setText(d.maxResults)
        etMaxTotalMb.setText(d.maxTotalMb)
        sortMode = SortMode.fromKey(d.sortMode).key
        cbDedupe.isChecked = d.dedupe
        concurrency = d.concurrency.trim().toIntOrNull()?.coerceIn(1, 4) ?: 2
        // v1.1.0 新字段
        cbWildcard.isChecked = d.wildcard
        cbKeywordAll.isChecked = d.keywordAll
        etOlderDays.setText(d.olderDays)
        dirLayout = DirLayout.fromKey(d.dirLayout).key
        cbForceRedownload.isChecked = d.forceRedownload
        // v1.2.0 新字段
        etPrune.setText(d.pruneKeywords)
        cbSkipEmpty.isChecked = d.skipEmpty
        cbOnlyNew.isChecked = d.onlyNew
        etAutoRetry.setText(d.autoRetry)
        etSpeedLimit.setText(d.speedLimitKbps)
        // v1.3.0 新字段
        etMaxDepth.setText(d.maxDepth)
        etMaxScanSec.setText(d.maxScanSeconds)
        // v1.3.2 新字段
        cbAutoExportFailures.isChecked = d.autoExportFailures
        etFilePrefix.setText(d.filePrefix)
        // v1.3.4 新字段
        etDirTemplate.setText(d.dirTemplate)
        etPerGroupLimit.setText(d.perGroupLimit)
        cbVerifyMd5.isChecked = d.verifyMd5
        keywordMode = NameMatchMode.fromKey(d.keywordMode).key
        dedupeKeep = DedupeKeep.fromKey(d.dedupeKeep).key
        etAfterDate.setText(d.afterDate)
        etBeforeDate.setText(d.beforeDate)
        // v1.4.0 新字段
        etFileNameTemplate.setText(d.fileNameTemplate)
        etMinDownloadTimes.setText(d.minDownloadTimes)
        cbSkipDead.isChecked = d.skipDead
        cbNfkc.isChecked = d.nfkc
        etPerGroupMaxMb.setText(d.perGroupMaxMb)
        cbWifiOnly.isChecked = d.wifiOnly
        cbChargeOnly.isChecked = d.chargeOnly
        // v1.4.2 新字段
        cbExcludeNoExt.isChecked = d.excludeNoExt
        etMaxDownloadTimes.setText(d.maxDownloadTimes)
        etRecentHours.setText(d.recentHours)
        etMinNameLen.setText(d.minNameLen)
        etMaxNameLen.setText(d.maxNameLen)
        cbOnlyAdded.isChecked = d.onlyAdded
        cbDedupeByName.isChecked = d.dedupeByName
        cbAutoCleanParts.isChecked = d.autoCleanParts
        // v1.4.4 新字段
        cbDuplicatesOnly.isChecked = d.duplicatesOnly
        cbDuplicatesByMd5.isChecked = d.duplicatesByMd5
        cbRequireMd5.isChecked = d.requireMd5
        cbNameHasDigit.isChecked = d.nameHasDigit
        cbNameHasCjk.isChecked = d.nameHasCjk
        cbSkipRootFiles.isChecked = d.skipRootFiles
        cbSkipUnknownTime.isChecked = d.skipUnknownTime
        // v1.4.6 新字段
        cbNameHasLetter.isChecked = d.nameHasLetter
        cbExcludeNameCjk.isChecked = d.excludeNameCjk
        cbExcludeNameDigit.isChecked = d.excludeNameDigit
        // v1.4.8 新字段
        etNameRegex.setText(d.nameRegex)
        cbKeywordBaseNameOnly.isChecked = d.keywordBaseNameOnly
        etUploadHourStart.setText(d.uploadHourStart)
        etUploadHourEnd.setText(d.uploadHourEnd)
        etMinFolderDepth.setText(d.minFolderDepth)
        etMaxFolderDepth.setText(d.maxFolderDepth)
        // v1.4.9 新字段
        etExcludeNameRegex.setText(d.excludeNameRegex)
        etUploadWeekdays.setText(d.uploadWeekdays)
        // v1.5.0 新字段
        etPathRegex.setText(d.pathRegex)
        etExcludeUploaderRegex.setText(d.excludeUploaderRegex)
        etUploadYears.setText(d.uploadYears)
        // v1.6.0 新字段
        etExcludePathRegex.setText(d.excludePathRegex)
        etUploaderRegex.setText(d.uploaderRegex)
        etUploadMonths.setText(d.uploadMonths)
        cbOnlyUnknownTime.isChecked = d.onlyUnknownTime
        cbAutoExportSummary.isChecked = d.autoExportSummary
        // v1.7.0 新字段
        etExcludeYears.setText(d.excludeYears)
        etExcludeMonths.setText(d.excludeMonths)
        etExcludeWeekdays.setText(d.excludeWeekdays)
        cbExcludeNameLetter.isChecked = d.excludeNameLetter
        cbAutoExportHtmlReport.isChecked = d.autoExportHtmlReport
        // v1.7.1 新字段
        etExcludeHourStart.setText(d.excludeHourStart)
        etExcludeHourEnd.setText(d.excludeHourEnd)
        etExcludeAfterDate.setText(d.excludeAfterDate)
        etExcludeBeforeDate.setText(d.excludeBeforeDate)
        etExcludeMinNameLen.setText(d.excludeMinNameLen)
        etExcludeMaxNameLen.setText(d.excludeMaxNameLen)
        // v1.7.3 新字段
        cbStrictExtMatch.isChecked = d.strictExtMatch
        cbKeywordCaseSensitive.isChecked = d.keywordCaseSensitive
        cbExcludeKeywordAll.isChecked = d.excludeKeywordAll
        // v1.7.5 新字段
        cbOnlyEmpty.isChecked = d.onlyEmpty
        cbSkipHidden.isChecked = d.skipHidden
        cbNameStartsWithDigit.isChecked = d.nameStartsWithDigit
        cbPathUploaderAll.isChecked = d.pathUploaderAll
        // v1.7.7 新字段
        cbNameHasSpace.isChecked = d.nameHasSpace
        cbExcludeNameSpace.isChecked = d.excludeNameSpace
        cbNameEndsWithDigit.isChecked = d.nameEndsWithDigit
        etExcludeMinMb.setText(d.excludeMinMb)
        etExcludeMaxMb.setText(d.excludeMaxMb)
        // v1.7.8 新字段
        cbNameEndsWithLetter.isChecked = d.nameEndsWithLetter
        cbExcludeNameEndsWithLetter.isChecked = d.excludeNameEndsWithLetter
        cbExcludeNameStartsWithDigit.isChecked = d.excludeNameStartsWithDigit
        cbNameEndsWithCjk.isChecked = d.nameEndsWithCjk
        // v1.7.10 新字段
        cbNameStartsWithLetter.isChecked = d.nameStartsWithLetter
        cbExcludeNameStartsWithLetter.isChecked = d.excludeNameStartsWithLetter
        cbExcludeNameEndsWithCjk.isChecked = d.excludeNameEndsWithCjk
        cbExcludeNameEndsWithDigit.isChecked = d.excludeNameEndsWithDigit
        // v1.7.12 新字段
        etKeywordMinHits.setText(d.keywordMinHits)
        etExcludeKeywordMinHits.setText(d.excludeKeywordMinHits)
        cbExtAll.isChecked = d.extAll
        etExcludeMinFolderDepth.setText(d.excludeMinFolderDepth)
        etExcludeMaxFolderDepth.setText(d.excludeMaxFolderDepth)
        // v1.7.14 新字段
        cbNameStartsWithCjk.isChecked = d.nameStartsWithCjk
        cbExcludeNameStartsWithCjk.isChecked = d.excludeNameStartsWithCjk
        cbOnlyRootFiles.isChecked = d.onlyRootFiles
        // v1.7.18 新字段
        etExtMinHits.setText(d.extMinHits)
        etExcludeExtMinHits.setText(d.excludeExtMinHits)
        cbNameContainsUploader.isChecked = d.nameContainsUploader
        cbExcludeNameContainsUploader.isChecked = d.excludeNameContainsUploader
        // v1.7.19 新字段
        cbNameContainsGroup.isChecked = d.nameContainsGroup
        cbExcludeNameContainsGroup.isChecked = d.excludeNameContainsGroup
        // v1.7.21 新字段
        cbNameContainsGroupCode.isChecked = d.nameContainsGroupCode
        cbExcludeNameContainsGroupCode.isChecked = d.excludeNameContainsGroupCode
        cbRequireUploader.isChecked = d.requireUploader
        etMinBaseNameLen.setText(d.minBaseNameLen)
        etMaxBaseNameLen.setText(d.maxBaseNameLen)
        // v1.7.23 新字段
        cbNameBaseAllDigits.isChecked = d.nameBaseAllDigits
        cbExcludeNameBaseAllDigits.isChecked = d.excludeNameBaseAllDigits
        // v1.7.24 新字段
        cbNameBaseAllCjk.isChecked = d.nameBaseAllCjk
        cbExcludeNameBaseAllCjk.isChecked = d.excludeNameBaseAllCjk
        cbNameBaseAllLetter.isChecked = d.nameBaseAllLetter
        cbExcludeNameBaseAllLetter.isChecked = d.excludeNameBaseAllLetter
        // v1.7.25 新字段
        cbNameBaseAllAlnum.isChecked = d.nameBaseAllAlnum
        cbExcludeNameBaseAllAlnum.isChecked = d.excludeNameBaseAllAlnum
        cbNameBaseAllCjkLetter.isChecked = d.nameBaseAllCjkLetter
        cbExcludeNameBaseAllCjkLetter.isChecked = d.excludeNameBaseAllCjkLetter
        // v1.7.27 新字段
        etMinExtLen.setText(d.minExtLen)
        etMaxExtLen.setText(d.maxExtLen)
        cbNameHasFullwidth.isChecked = d.nameHasFullwidth
        cbExcludeNameHasFullwidth.isChecked = d.excludeNameHasFullwidth
        } finally {
            applyingDraft = false
        }
        // v1.4.7 修复：老草稿/旧预设若同时含互斥项，批量回填后统一收口（排除优先，MD5 判定自动带上只抓重复），
        // 不能依赖监听器在设置顺序里互相改状态，否则套用预设后可能把该保留的勾选误清掉。
        if (cbNoExt.isChecked && cbExcludeNoExt.isChecked) cbNoExt.isChecked = false
        if (cbNameHasCjk.isChecked && cbExcludeNameCjk.isChecked) cbNameHasCjk.isChecked = false
        if (cbNameHasDigit.isChecked && cbExcludeNameDigit.isChecked) cbNameHasDigit.isChecked = false
        if (cbNameStartsWithDigit.isChecked && cbExcludeNameDigit.isChecked) cbNameStartsWithDigit.isChecked = false
        if (cbNameStartsWithCjk.isChecked && cbExcludeNameCjk.isChecked) cbNameStartsWithCjk.isChecked = false
        if (cbNameStartsWithCjk.isChecked && cbExcludeNameStartsWithCjk.isChecked) cbNameStartsWithCjk.isChecked = false
        if (cbNameEndsWithDigit.isChecked && cbExcludeNameDigit.isChecked) cbNameEndsWithDigit.isChecked = false
        if (cbNameHasSpace.isChecked && cbExcludeNameSpace.isChecked) cbNameHasSpace.isChecked = false
        // v1.7.27：文件名含全角 / 排除含全角互斥（排除优先）
        if (cbNameHasFullwidth.isChecked && cbExcludeNameHasFullwidth.isChecked) cbNameHasFullwidth.isChecked = false
        // v1.7.18：文件名包含上传者名字 只抓/排除互斥（排除优先）
        if (cbNameContainsUploader.isChecked && cbExcludeNameContainsUploader.isChecked) cbNameContainsUploader.isChecked = false
        // v1.7.19：文件名包含群名 只抓/排除互斥（排除优先）
        if (cbNameContainsGroup.isChecked && cbExcludeNameContainsGroup.isChecked) cbNameContainsGroup.isChecked = false
        if (cbNameContainsGroupCode.isChecked && cbExcludeNameContainsGroupCode.isChecked) cbNameContainsGroupCode.isChecked = false
        // v1.7.23：文件名主体纯数字 只抓/排除互斥（排除优先）
        if (cbNameBaseAllDigits.isChecked && cbExcludeNameBaseAllDigits.isChecked) cbNameBaseAllDigits.isChecked = false
        // v1.7.24：文件名主体纯中文 / 纯英文字母 各自只抓/排除互斥（排除优先）
        if (cbNameBaseAllCjk.isChecked && cbExcludeNameBaseAllCjk.isChecked) cbNameBaseAllCjk.isChecked = false
        if (cbNameBaseAllLetter.isChecked && cbExcludeNameBaseAllLetter.isChecked) cbNameBaseAllLetter.isChecked = false
        // v1.7.25：文件名主体纯英文字母数字 / 纯中文汉字或英文字母 各自只抓/排除互斥（排除优先）
        if (cbNameBaseAllAlnum.isChecked && cbExcludeNameBaseAllAlnum.isChecked) cbNameBaseAllAlnum.isChecked = false
        if (cbNameBaseAllCjkLetter.isChecked && cbExcludeNameBaseAllCjkLetter.isChecked) cbNameBaseAllCjkLetter.isChecked = false
        if (cbNameHasLetter.isChecked && cbExcludeNameLetter.isChecked) cbNameHasLetter.isChecked = false
        if (cbNameEndsWithLetter.isChecked && cbExcludeNameLetter.isChecked) cbNameEndsWithLetter.isChecked = false
        if (cbNameEndsWithLetter.isChecked && cbExcludeNameEndsWithLetter.isChecked) cbNameEndsWithLetter.isChecked = false
        if (cbNameStartsWithDigit.isChecked && cbExcludeNameStartsWithDigit.isChecked) cbNameStartsWithDigit.isChecked = false
        if (cbNameEndsWithCjk.isChecked && cbExcludeNameCjk.isChecked) cbNameEndsWithCjk.isChecked = false
        // v1.7.10：新互斥对批量回填后统一收口（排除优先）
        if (cbNameStartsWithLetter.isChecked && cbExcludeNameLetter.isChecked) cbNameStartsWithLetter.isChecked = false
        if (cbNameStartsWithLetter.isChecked && cbExcludeNameStartsWithLetter.isChecked) cbNameStartsWithLetter.isChecked = false
        if (cbNameEndsWithCjk.isChecked && cbExcludeNameEndsWithCjk.isChecked) cbNameEndsWithCjk.isChecked = false
        if (cbNameEndsWithDigit.isChecked && cbExcludeNameEndsWithDigit.isChecked) cbNameEndsWithDigit.isChecked = false
        // v1.7.11：主体开头/结尾的「只抓」条件同位置互斥（否则必然 0 命中）；老草稿/预设/口令同时带多个时
        // 按 数字 > 英文字母 > 中文 只保留一个（先收口和排除项的冲突，再收口同位置多个「只抓」）
        val bodyStart = BodyCharRules.startKind(
            cbNameStartsWithDigit.isChecked,
            cbNameStartsWithLetter.isChecked,
            cbNameStartsWithCjk.isChecked,
        )
        cbNameStartsWithDigit.isChecked = bodyStart == BodyCharRules.StartKind.DIGIT
        cbNameStartsWithLetter.isChecked = bodyStart == BodyCharRules.StartKind.LETTER
        cbNameStartsWithCjk.isChecked = bodyStart == BodyCharRules.StartKind.CJK
        val bodyEnd = BodyCharRules.endKind(
            cbNameEndsWithDigit.isChecked,
            cbNameEndsWithLetter.isChecked,
            cbNameEndsWithCjk.isChecked,
        )
        cbNameEndsWithDigit.isChecked = bodyEnd == BodyCharRules.EndKind.DIGIT
        cbNameEndsWithLetter.isChecked = bodyEnd == BodyCharRules.EndKind.LETTER
        cbNameEndsWithCjk.isChecked = bodyEnd == BodyCharRules.EndKind.CJK
        if (cbDuplicatesByMd5.isChecked && !cbDuplicatesOnly.isChecked) cbDuplicatesOnly.isChecked = true
        // v1.6.0：跳过时间未知 / 只抓时间未知互斥（老预设两者同时为 true 时优先跳过未知）
        if (cbSkipUnknownTime.isChecked && cbOnlyUnknownTime.isChecked) cbOnlyUnknownTime.isChecked = false
        // v1.7.5：跳过空文件 / 只抓空文件互斥（老草稿同时为 true 时优先跳过空文件）
        if (cbSkipEmpty.isChecked && cbOnlyEmpty.isChecked) cbOnlyEmpty.isChecked = false
        // v1.7.14：排除根目录 / 只抓根目录互斥（老草稿同时为 true 时优先排除根目录）
        if (cbSkipRootFiles.isChecked && cbOnlyRootFiles.isChecked) cbOnlyRootFiles.isChecked = false
        refreshSortButtons()
        refreshDirLayoutButtons()
        refreshConcurrencyButtons()
        refreshKeywordModeButtons()
        refreshDedupeKeepButtons()
    }

    // ---- 常用关键词（存 App 自己的 SharedPreferences，和 QQ 侧台账无关） ----

    private fun loadFavKeywords() {
        val raw = getSharedPreferences(KeywordFavorites.PREFS_NAME, MODE_PRIVATE)
            .getString(KeywordFavorites.PREFS_KEY, "")
        favKeywords = KeywordFavorites.parse(raw).toMutableList()
    }

    private fun persistFavKeywords() {
        getSharedPreferences(KeywordFavorites.PREFS_NAME, MODE_PRIVATE).edit()
            .putString(KeywordFavorites.PREFS_KEY, KeywordFavorites.serialize(favKeywords))
            .apply()
    }

    private fun rebuildFavChips() {
        favRow.removeAllViews()
        if (favKeywords.isEmpty()) {
            favRow.addView(TextView(this).apply {
                text = "（还没有常用关键词：在上面搜索框填好词，再点「＋ 把搜索框里的词存为常用」）"
                textSize = 12f
                setTextColor(getColor(R.color.text_secondary))
                setPadding(0, dp(4), 0, dp(4))
            })
            return
        }
        for (kw in favKeywords) {
            val chip = TextView(this).apply {
                text = kw
                textSize = 13f
                setTextColor(getColor(R.color.brand_primary))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                maxWidth = dp(220)
                setPadding(dp(10), dp(5), dp(10), dp(5))
                background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(Color.parseColor("#E8F0FE"))
                    setStroke(dp(1), getColor(R.color.brand_primary))
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { rightMargin = dp(6); topMargin = dp(4); bottomMargin = dp(4) }
                setOnClickListener {
                    etKeyword.setText(kw)
                    etKeyword.setSelection(etKeyword.text.length)
                    toast("已填入搜索框：$kw")
                }
                setOnLongClickListener {
                    deleteFavKeyword(kw)
                    true
                }
            }
            favRow.addView(chip)
        }
    }

    private fun saveCurrentKeywordAsFav() {
        val kw = etKeyword.text.toString().trim()
        if (kw.isEmpty()) {
            toast("先在「自定义名称」搜索框里输入关键词，再点保存")
            return
        }
        if (KeywordFavorites.contains(favKeywords, kw)) {
            toast("已经在常用关键词里了：$kw")
            return
        }
        val full = favKeywords.size >= KeywordFavorites.MAX_COUNT
        favKeywords = KeywordFavorites.add(favKeywords, kw).toMutableList()
        persistFavKeywords()
        rebuildFavChips()
        toast(if (full) "已存为常用关键词：$kw（最多 ${KeywordFavorites.MAX_COUNT} 个，最旧的已挤掉）" else "已存为常用关键词：$kw")
    }

    private fun deleteFavKeyword(kw: String) {
        favKeywords = KeywordFavorites.remove(favKeywords, kw).toMutableList()
        persistFavKeywords()
        rebuildFavChips()
        toast("已删除常用关键词：$kw")
    }

    // ---- 常用排除词（v1.3.2：和常用关键词一样的用法，作用于「排除词」输入框） ----

    private fun loadFavExcludeKeywords() {
        val raw = getSharedPreferences(KeywordFavorites.PREFS_NAME, MODE_PRIVATE)
            .getString(ExcludeFavorites.PREFS_KEY, "")
        favExcludeKeywords = ExcludeFavorites.parse(raw).toMutableList()
    }

    private fun persistFavExcludeKeywords() {
        getSharedPreferences(KeywordFavorites.PREFS_NAME, MODE_PRIVATE).edit()
            .putString(ExcludeFavorites.PREFS_KEY, ExcludeFavorites.serialize(favExcludeKeywords))
            .apply()
    }

    private fun rebuildFavExcludeChips() {
        excludeFavRow.removeAllViews()
        if (favExcludeKeywords.isEmpty()) {
            excludeFavRow.addView(TextView(this).apply {
                text = "（还没有常用排除词：在排除词框填好词，再点「＋ 把排除词框里的词存为常用排除词」）"
                textSize = 12f
                setTextColor(getColor(R.color.text_secondary))
                setPadding(0, dp(4), 0, dp(4))
            })
            return
        }
        for (kw in favExcludeKeywords) {
            val chip = TextView(this).apply {
                text = kw
                textSize = 13f
                setTextColor(getColor(R.color.brand_primary))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                maxWidth = dp(220)
                setPadding(dp(10), dp(5), dp(10), dp(5))
                background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(Color.parseColor("#E8F0FE"))
                    setStroke(dp(1), getColor(R.color.brand_primary))
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { rightMargin = dp(6); topMargin = dp(4); bottomMargin = dp(4) }
                setOnClickListener {
                    etExclude.setText(kw)
                    etExclude.setSelection(etExclude.text.length)
                    toast("已填入排除词框：$kw")
                }
                setOnLongClickListener {
                    deleteFavExclude(kw)
                    true
                }
            }
            excludeFavRow.addView(chip)
        }
    }

    private fun saveCurrentExcludeAsFav() {
        val kw = etExclude.text.toString().trim()
        if (kw.isEmpty()) {
            toast("先在「排除词」输入框里输入词，再点保存")
            return
        }
        if (ExcludeFavorites.contains(favExcludeKeywords, kw)) {
            toast("已经在常用排除词里了：$kw")
            return
        }
        val full = favExcludeKeywords.size >= ExcludeFavorites.MAX_COUNT
        favExcludeKeywords = ExcludeFavorites.add(favExcludeKeywords, kw).toMutableList()
        persistFavExcludeKeywords()
        rebuildFavExcludeChips()
        toast(if (full) "已存为常用排除词：$kw（最多 ${ExcludeFavorites.MAX_COUNT} 个，最旧的已挤掉）" else "已存为常用排除词：$kw")
    }

    private fun deleteFavExclude(kw: String) {
        favExcludeKeywords = ExcludeFavorites.remove(favExcludeKeywords, kw).toMutableList()
        persistFavExcludeKeywords()
        rebuildFavExcludeChips()
        toast("已删除常用排除词：$kw")
    }

    // ---- 常用上传者（v1.4.0：和常用关键词一样的用法，作用于「上传者关键词」输入框） ----

    private fun loadFavUploaders() {
        val raw = getSharedPreferences(KeywordFavorites.PREFS_NAME, MODE_PRIVATE)
            .getString(UploaderFavorites.PREFS_KEY, "")
        favUploaders = UploaderFavorites.parse(raw).toMutableList()
    }

    private fun persistFavUploaders() {
        getSharedPreferences(KeywordFavorites.PREFS_NAME, MODE_PRIVATE).edit()
            .putString(UploaderFavorites.PREFS_KEY, UploaderFavorites.serialize(favUploaders))
            .apply()
    }

    private fun rebuildFavUploaderChips() {
        uploaderFavRow.removeAllViews()
        if (favUploaders.isEmpty()) {
            uploaderFavRow.addView(TextView(this).apply {
                text = "（还没有常用上传者：在上传者框填好名字，再点「＋ 把上传者框里的词存为常用」）"
                textSize = 12f
                setTextColor(getColor(R.color.text_secondary))
                setPadding(0, dp(4), 0, dp(4))
            })
            return
        }
        for (name in favUploaders) {
            val chip = TextView(this).apply {
                text = name
                textSize = 13f
                setTextColor(getColor(R.color.brand_primary))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                maxWidth = dp(220)
                setPadding(dp(10), dp(5), dp(10), dp(5))
                background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(Color.parseColor("#E8F0FE"))
                    setStroke(dp(1), getColor(R.color.brand_primary))
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { rightMargin = dp(6); topMargin = dp(4); bottomMargin = dp(4) }
                setOnClickListener {
                    etUploader.setText(name)
                    etUploader.setSelection(etUploader.text.length)
                    toast("已填入上传者框：$name")
                }
                setOnLongClickListener {
                    deleteFavUploader(name)
                    true
                }
            }
            uploaderFavRow.addView(chip)
        }
    }

    private fun saveCurrentUploaderAsFav() {
        val name = etUploader.text.toString().trim()
        if (name.isEmpty()) {
            toast("先在「上传者关键词」输入框里输入名字，再点保存")
            return
        }
        if (UploaderFavorites.contains(favUploaders, name)) {
            toast("已经在常用上传者里了：$name")
            return
        }
        val full = favUploaders.size >= UploaderFavorites.MAX_COUNT
        favUploaders = UploaderFavorites.add(favUploaders, name).toMutableList()
        persistFavUploaders()
        rebuildFavUploaderChips()
        toast(if (full) "已存为常用上传者：$name（最多 ${UploaderFavorites.MAX_COUNT} 个，最旧的已挤掉）" else "已存为常用上传者：$name")
    }

    private fun deleteFavUploader(name: String) {
        favUploaders = UploaderFavorites.remove(favUploaders, name).toMutableList()
        persistFavUploaders()
        rebuildFavUploaderChips()
        toast("已删除常用上传者：$name")
    }

    // ---- 常用路径关键词（v1.4.4：作用于「路径关键词」输入框） ----

    private fun loadFavPaths() {
        val raw = getSharedPreferences(KeywordFavorites.PREFS_NAME, MODE_PRIVATE)
            .getString(PathFavorites.PREFS_KEY, "")
        favPaths = PathFavorites.parse(raw).toMutableList()
    }

    private fun persistFavPaths() {
        getSharedPreferences(KeywordFavorites.PREFS_NAME, MODE_PRIVATE).edit()
            .putString(PathFavorites.PREFS_KEY, PathFavorites.serialize(favPaths))
            .apply()
    }

    private fun rebuildFavPathChips() {
        pathFavRow.removeAllViews()
        if (favPaths.isEmpty()) {
            pathFavRow.addView(TextView(this).apply {
                text = "（还没有常用路径：在路径关键词框填好词，再点「＋ 把路径框里的词存为常用路径」）"
                textSize = 12f
                setTextColor(getColor(R.color.text_secondary))
                setPadding(0, dp(4), 0, dp(4))
            })
            return
        }
        for (path in favPaths) {
            val chip = TextView(this).apply {
                text = path
                textSize = 13f
                setTextColor(getColor(R.color.brand_primary))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                maxWidth = dp(220)
                setPadding(dp(10), dp(5), dp(10), dp(5))
                background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(Color.parseColor("#E8F0FE"))
                    setStroke(dp(1), getColor(R.color.brand_primary))
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { rightMargin = dp(6); topMargin = dp(4); bottomMargin = dp(4) }
                setOnClickListener {
                    etPathKeyword.setText(path)
                    etPathKeyword.setSelection(etPathKeyword.text.length)
                    toast("已填入路径关键词框：$path")
                }
                setOnLongClickListener {
                    deleteFavPath(path)
                    true
                }
            }
            pathFavRow.addView(chip)
        }
    }

    private fun saveCurrentPathAsFav() {
        val path = etPathKeyword.text.toString().trim()
        if (path.isEmpty()) {
            toast("先在「路径关键词」输入框里输入内容，再点保存")
            return
        }
        if (PathFavorites.contains(favPaths, path)) {
            toast("已经在常用路径里了：$path")
            return
        }
        val full = favPaths.size >= PathFavorites.MAX_COUNT
        favPaths = PathFavorites.add(favPaths, path).toMutableList()
        persistFavPaths()
        rebuildFavPathChips()
        toast(if (full) "已存为常用路径：$path（最多 ${PathFavorites.MAX_COUNT} 个，最旧的已挤掉）" else "已存为常用路径：$path")
    }

    private fun deleteFavPath(path: String) {
        favPaths = PathFavorites.remove(favPaths, path).toMutableList()
        persistFavPaths()
        rebuildFavPathChips()
        toast("已删除常用路径：$path")
    }

    // ---- 筛选口令（v1.3.2：复制 / 导入整页筛选条件） ----

    // ---- 常用目录剪枝词（v1.4.8：作用于「跳过这些目录」输入框） ----

    private fun loadFavPrunes() {
        val raw = getSharedPreferences(KeywordFavorites.PREFS_NAME, MODE_PRIVATE)
            .getString(PruneFavorites.PREFS_KEY, "")
        favPrunes = PruneFavorites.parse(raw).toMutableList()
    }

    private fun persistFavPrunes() {
        getSharedPreferences(KeywordFavorites.PREFS_NAME, MODE_PRIVATE).edit()
            .putString(PruneFavorites.PREFS_KEY, PruneFavorites.serialize(favPrunes))
            .apply()
    }

    private fun rebuildFavPruneChips() {
        pruneFavRow.removeAllViews()
        if (favPrunes.isEmpty()) {
            pruneFavRow.addView(TextView(this).apply {
                text = "（还没有常用剪枝词：在上面剪枝框填好关键词，再点「＋ 把剪枝框里的内容存为常用剪枝词」）"
                textSize = 12f
                setTextColor(getColor(R.color.text_secondary))
                setPadding(0, dp(4), 0, dp(4))
            })
            return
        }
        for (word in favPrunes) {
            val chip = TextView(this).apply {
                text = word
                textSize = 13f
                setTextColor(getColor(R.color.brand_primary))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                maxWidth = dp(220)
                setPadding(dp(10), dp(5), dp(10), dp(5))
                background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(Color.parseColor("#E8F0FE"))
                    setStroke(dp(1), getColor(R.color.brand_primary))
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { rightMargin = dp(6); topMargin = dp(4); bottomMargin = dp(4) }
                setOnClickListener {
                    etPrune.setText(word)
                    etPrune.setSelection(etPrune.text.length)
                    toast("已填入剪枝框：$word")
                }
                setOnLongClickListener {
                    deleteFavPrune(word)
                    true
                }
            }
            pruneFavRow.addView(chip)
        }
    }

    private fun saveCurrentPruneAsFav() {
        val word = etPrune.text.toString().trim()
        if (word.isEmpty()) {
            toast("先在「跳过这些目录」输入框里填好剪枝词（如 旧版 或 备份/2024），再点保存")
            return
        }
        if (PruneFavorites.contains(favPrunes, word)) {
            toast("已经在常用剪枝词里了：$word")
            return
        }
        val full = favPrunes.size >= PruneFavorites.MAX_COUNT
        favPrunes = PruneFavorites.add(favPrunes, word).toMutableList()
        persistFavPrunes()
        rebuildFavPruneChips()
        toast(if (full) "已存为常用剪枝词：$word（最多 ${PruneFavorites.MAX_COUNT} 个，最旧的已挤掉）" else "已存为常用剪枝词：$word")
    }

    private fun deleteFavPrune(word: String) {
        favPrunes = PruneFavorites.remove(favPrunes, word).toMutableList()
        persistFavPrunes()
        rebuildFavPruneChips()
        toast("已删除常用剪枝词：$word")
    }

    // ---- 常用文件名模板（v1.4.8：作用于「保存文件名模板」输入框） ----

    private fun loadFavTemplates() {
        val raw = getSharedPreferences(KeywordFavorites.PREFS_NAME, MODE_PRIVATE)
            .getString(FileNameTemplateFavorites.PREFS_KEY, "")
        favFileNameTemplates = FileNameTemplateFavorites.parse(raw).toMutableList()
    }

    private fun persistFavTemplates() {
        getSharedPreferences(KeywordFavorites.PREFS_NAME, MODE_PRIVATE).edit()
            .putString(FileNameTemplateFavorites.PREFS_KEY, FileNameTemplateFavorites.serialize(favFileNameTemplates))
            .apply()
    }

    private fun rebuildFavTemplateChips() {
        fileNameTemplateFavRow.removeAllViews()
        if (favFileNameTemplates.isEmpty()) {
            fileNameTemplateFavRow.addView(TextView(this).apply {
                text = "（还没有常用模板：在上面模板框填好模板，再点「＋ 把模板框里的模板存为常用模板」）"
                textSize = 12f
                setTextColor(getColor(R.color.text_secondary))
                setPadding(0, dp(4), 0, dp(4))
            })
            return
        }
        for (tpl in favFileNameTemplates) {
            val chip = TextView(this).apply {
                text = tpl
                textSize = 13f
                setTextColor(getColor(R.color.brand_primary))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                maxWidth = dp(260)
                setPadding(dp(10), dp(5), dp(10), dp(5))
                background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(Color.parseColor("#E8F0FE"))
                    setStroke(dp(1), getColor(R.color.brand_primary))
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { rightMargin = dp(6); topMargin = dp(4); bottomMargin = dp(4) }
                setOnClickListener {
                    etFileNameTemplate.setText(tpl)
                    etFileNameTemplate.setSelection(etFileNameTemplate.text.length)
                    toast("已填入模板框：$tpl")
                }
                setOnLongClickListener {
                    deleteFavTemplate(tpl)
                    true
                }
            }
            fileNameTemplateFavRow.addView(chip)
        }
    }

    private fun saveCurrentTemplateAsFav() {
        val tpl = etFileNameTemplate.text.toString().trim()
        if (tpl.isEmpty()) {
            toast("先在「文件名模板」输入框里填好模板（如 {序号}_{原名}），再点保存")
            return
        }
        if (FileNameTemplateFavorites.contains(favFileNameTemplates, tpl)) {
            toast("已经在常用文件名模板里了：$tpl")
            return
        }
        val full = favFileNameTemplates.size >= FileNameTemplateFavorites.MAX_COUNT
        favFileNameTemplates = FileNameTemplateFavorites.add(favFileNameTemplates, tpl).toMutableList()
        persistFavTemplates()
        rebuildFavTemplateChips()
        toast(if (full) "已存为常用文件名模板：$tpl（最多 ${FileNameTemplateFavorites.MAX_COUNT} 个，最旧的已挤掉）" else "已存为常用文件名模板：$tpl")
    }

    private fun deleteFavTemplate(tpl: String) {
        favFileNameTemplates = FileNameTemplateFavorites.remove(favFileNameTemplates, tpl).toMutableList()
        persistFavTemplates()
        rebuildFavTemplateChips()
        toast("已删除常用文件名模板：$tpl")
    }

    // ---- 常用文件名前缀（v1.4.9：作用于「保存文件名前缀」输入框） ----

    private fun loadFavPrefixes() {
        val raw = getSharedPreferences(KeywordFavorites.PREFS_NAME, MODE_PRIVATE)
            .getString(FilePrefixFavorites.PREFS_KEY, "")
        favFilePrefixes = FilePrefixFavorites.parse(raw).toMutableList()
    }

    private fun persistFavPrefixes() {
        getSharedPreferences(KeywordFavorites.PREFS_NAME, MODE_PRIVATE).edit()
            .putString(FilePrefixFavorites.PREFS_KEY, FilePrefixFavorites.serialize(favFilePrefixes))
            .apply()
    }

    private fun rebuildFavPrefixChips() {
        filePrefixFavRow.removeAllViews()
        if (favFilePrefixes.isEmpty()) {
            filePrefixFavRow.addView(TextView(this).apply {
                text = "（还没有常用前缀：在上面前缀框填好，再点「＋ 把前缀框里的内容存为常用前缀」）"
                textSize = 12f
                setTextColor(getColor(R.color.text_secondary))
                setPadding(0, dp(4), 0, dp(4))
            })
            return
        }
        for (p in favFilePrefixes) {
            filePrefixFavRow.addView(makeFavChip(
                p,
                onClick = {
                    etFilePrefix.setText(p)
                    etFilePrefix.setSelection(etFilePrefix.text.length)
                    toast("已填入前缀框：$p")
                },
                onLongClick = { deleteFavPrefix(p) },
            ))
        }
    }

    private fun saveCurrentPrefixAsFav() {
        val prefix = etFilePrefix.text.toString().trim()
        if (prefix.isEmpty()) {
            toast("先在「保存文件名前缀」输入框里填好内容（如 2027_ 或 {群名}_），再点保存")
            return
        }
        if (FilePrefixFavorites.contains(favFilePrefixes, prefix)) {
            toast("已经在常用文件名前缀里了：$prefix")
            return
        }
        val full = favFilePrefixes.size >= FilePrefixFavorites.MAX_COUNT
        favFilePrefixes = FilePrefixFavorites.add(favFilePrefixes, prefix).toMutableList()
        persistFavPrefixes()
        rebuildFavPrefixChips()
        toast(if (full) "已存为常用文件名前缀：$prefix（最多 ${FilePrefixFavorites.MAX_COUNT} 个，最旧的已挤掉）" else "已存为常用文件名前缀：$prefix")
    }

    private fun deleteFavPrefix(prefix: String) {
        favFilePrefixes = FilePrefixFavorites.remove(favFilePrefixes, prefix).toMutableList()
        persistFavPrefixes()
        rebuildFavPrefixChips()
        toast("已删除常用文件名前缀：$prefix")
    }

    // ---- 常用保存目录模板（v1.4.9：作用于「自定义目录模板」输入框） ----

    private fun loadFavDirTemplates() {
        val raw = getSharedPreferences(KeywordFavorites.PREFS_NAME, MODE_PRIVATE)
            .getString(DirTemplateFavorites.PREFS_KEY, "")
        favDirTemplates = DirTemplateFavorites.parse(raw).toMutableList()
    }

    private fun persistFavDirTemplates() {
        getSharedPreferences(KeywordFavorites.PREFS_NAME, MODE_PRIVATE).edit()
            .putString(DirTemplateFavorites.PREFS_KEY, DirTemplateFavorites.serialize(favDirTemplates))
            .apply()
    }

    private fun rebuildFavDirTemplateChips() {
        dirTemplateFavRow.removeAllViews()
        if (favDirTemplates.isEmpty()) {
            dirTemplateFavRow.addView(TextView(this).apply {
                text = "（还没有常用目录模板：在上面目录模板框填好，再点「＋ 把目录模板框里的内容存为常用目录」）"
                textSize = 12f
                setTextColor(getColor(R.color.text_secondary))
                setPadding(0, dp(4), 0, dp(4))
            })
            return
        }
        for (tpl in favDirTemplates) {
            dirTemplateFavRow.addView(makeFavChip(
                tpl,
                onClick = {
                    etDirTemplate.setText(tpl)
                    etDirTemplate.setSelection(etDirTemplate.text.length)
                    toast("已填入目录模板框：$tpl")
                },
                onLongClick = { deleteFavDirTemplate(tpl) },
            ))
        }
    }

    private fun saveCurrentDirTemplateAsFav() {
        val tpl = etDirTemplate.text.toString().trim()
        if (tpl.isEmpty()) {
            toast("先在「自定义目录模板」输入框里填好内容（如 {分类}/{年月}），再点保存")
            return
        }
        if (DirTemplateFavorites.contains(favDirTemplates, tpl)) {
            toast("已经在常用目录模板里了：$tpl")
            return
        }
        val full = favDirTemplates.size >= DirTemplateFavorites.MAX_COUNT
        favDirTemplates = DirTemplateFavorites.add(favDirTemplates, tpl).toMutableList()
        persistFavDirTemplates()
        rebuildFavDirTemplateChips()
        toast(if (full) "已存为常用目录模板：$tpl（最多 ${DirTemplateFavorites.MAX_COUNT} 个，最旧的已挤掉）" else "已存为常用目录模板：$tpl")
    }

    private fun deleteFavDirTemplate(tpl: String) {
        favDirTemplates = DirTemplateFavorites.remove(favDirTemplates, tpl).toMutableList()
        persistFavDirTemplates()
        rebuildFavDirTemplateChips()
        toast("已删除常用目录模板：$tpl")
    }

    /** 收藏标签的统一样式（点一下填入，长按删除）。 */
    private fun makeFavChip(textValue: String, onClick: () -> Unit, onLongClick: () -> Unit): TextView =
        TextView(this).apply {
            text = textValue
            textSize = 13f
            setTextColor(getColor(R.color.brand_primary))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = dp(260)
            setPadding(dp(10), dp(5), dp(10), dp(5))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.parseColor("#E8F0FE"))
                setStroke(dp(1), getColor(R.color.brand_primary))
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { rightMargin = dp(6); topMargin = dp(4); bottomMargin = dp(4) }
            setOnClickListener { onClick() }
            setOnLongClickListener { onLongClick(); true }
        }

    private fun copyFilterCode() {
        val code = FilterCodec.encode(currentFilterDraft())
        runCatching {
            val cm = getSystemService(ClipboardManager::class.java)
            cm.setPrimaryClip(ClipData.newPlainText("QQ群文件抓取器筛选口令", code))
        }.onSuccess {
            toast("筛选口令已复制（${code.length} 字），粘到输入框点「导入筛选口令」即可套用")
        }.onFailure {
            toast("复制筛选口令失败：${it.message}")
        }
    }

    private fun askImportFilterCode() {
        val input = EditText(this).apply {
            hint = "粘贴以 ${FilterCodec.PREFIX} 开头的筛选口令"
            textSize = 13f
            isSingleLine = false
            maxLines = 6
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        AlertDialog.Builder(this)
            .setTitle("导入筛选口令")
            .setMessage("粘贴别人分享的筛选口令（${FilterCodec.PREFIX} 开头），导入后会直接套用到当前筛选条件")
            .setView(input)
            .setPositiveButton("导入") { _, _ ->
                val d = FilterCodec.decode(input.text.toString())
                if (d == null) {
                    toast("口令不对：需要以 ${FilterCodec.PREFIX} 开头的完整筛选口令")
                } else {
                    applyDraftToUi(d)
                    saveFilterDraft()
                    toast("已导入筛选条件")
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    // ---- 常用后缀快捷词（v1.1.0：和常用关键词一样，作用于「自定义后缀」输入框） ----

    private fun loadFavExts() {
        val raw = getSharedPreferences(KeywordFavorites.PREFS_NAME, MODE_PRIVATE)
            .getString(ExtFavorites.PREFS_KEY, "")
        favExts = ExtFavorites.parse(raw).toMutableList()
    }

    private fun persistFavExts() {
        getSharedPreferences(KeywordFavorites.PREFS_NAME, MODE_PRIVATE).edit()
            .putString(ExtFavorites.PREFS_KEY, ExtFavorites.serialize(favExts))
            .apply()
    }

    private fun rebuildFavExtChips() {
        extFavRow.removeAllViews()
        if (favExts.isEmpty()) {
            extFavRow.addView(TextView(this).apply {
                text = "（还没有常用后缀：在上面自定义后缀框填好后缀，再点「＋ 把后缀框里的内容存为常用后缀」）"
                textSize = 12f
                setTextColor(getColor(R.color.text_secondary))
                setPadding(0, dp(4), 0, dp(4))
            })
            return
        }
        for (ex in favExts) {
            val chip = TextView(this).apply {
                text = ex
                textSize = 13f
                setTextColor(getColor(R.color.brand_primary))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                maxWidth = dp(220)
                setPadding(dp(10), dp(5), dp(10), dp(5))
                background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(Color.parseColor("#E8F0FE"))
                    setStroke(dp(1), getColor(R.color.brand_primary))
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { rightMargin = dp(6); topMargin = dp(4); bottomMargin = dp(4) }
                setOnClickListener {
                    etCustomExt.setText(ex)
                    etCustomExt.setSelection(etCustomExt.text.length)
                    toast("已填入自定义后缀框：$ex")
                }
                setOnLongClickListener {
                    deleteFavExt(ex)
                    true
                }
            }
            extFavRow.addView(chip)
        }
    }

    private fun saveCurrentExtAsFav() {
        val ex = etCustomExt.text.toString().trim()
        if (ex.isEmpty()) {
            toast("先在「自定义后缀」输入框里填好后缀（如 sai, blend 或 无后缀），再点保存")
            return
        }
        if (ExtFavorites.contains(favExts, ex)) {
            toast("已经在常用后缀里了：$ex")
            return
        }
        val full = favExts.size >= ExtFavorites.MAX_COUNT
        favExts = ExtFavorites.add(favExts, ex).toMutableList()
        persistFavExts()
        rebuildFavExtChips()
        toast(if (full) "已存为常用后缀：$ex（最多 ${ExtFavorites.MAX_COUNT} 个，最旧的已挤掉）" else "已存为常用后缀：$ex")
    }

    private fun deleteFavExt(ex: String) {
        favExts = ExtFavorites.remove(favExts, ex).toMutableList()
        persistFavExts()
        rebuildFavExtChips()
        toast("已删除常用后缀：$ex")
    }

    // ---- 常用排除后缀（v1.4.6：作用于「排除后缀」输入框） ----

    private fun loadFavExcludeExts() {
        val raw = getSharedPreferences(KeywordFavorites.PREFS_NAME, MODE_PRIVATE)
            .getString(ExcludeExtFavorites.PREFS_KEY, "")
        favExcludeExts = ExcludeExtFavorites.parse(raw).toMutableList()
    }

    private fun persistFavExcludeExts() {
        getSharedPreferences(KeywordFavorites.PREFS_NAME, MODE_PRIVATE).edit()
            .putString(ExcludeExtFavorites.PREFS_KEY, ExcludeExtFavorites.serialize(favExcludeExts))
            .apply()
    }

    private fun rebuildFavExcludeExtChips() {
        excludeExtFavRow.removeAllViews()
        if (favExcludeExts.isEmpty()) {
            excludeExtFavRow.addView(TextView(this).apply {
                text = "（还没有常用排除后缀：在排除后缀框填好后缀，再点「＋ 把排除后缀框里的内容存为常用排除后缀」）"
                textSize = 12f
                setTextColor(getColor(R.color.text_secondary))
                setPadding(0, dp(4), 0, dp(4))
            })
            return
        }
        for (ex in favExcludeExts) {
            val chip = TextView(this).apply {
                text = ex
                textSize = 13f
                setTextColor(getColor(R.color.brand_primary))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                maxWidth = dp(220)
                setPadding(dp(10), dp(5), dp(10), dp(5))
                background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(Color.parseColor("#E8F0FE"))
                    setStroke(dp(1), getColor(R.color.brand_primary))
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { rightMargin = dp(6); topMargin = dp(4); bottomMargin = dp(4) }
                setOnClickListener {
                    etExcludeExt.setText(ex)
                    etExcludeExt.setSelection(etExcludeExt.text.length)
                    toast("已填入排除后缀框：$ex")
                }
                setOnLongClickListener {
                    deleteFavExcludeExt(ex)
                    true
                }
            }
            excludeExtFavRow.addView(chip)
        }
    }

    private fun saveCurrentExcludeExtAsFav() {
        val ex = etExcludeExt.text.toString().trim()
        if (ex.isEmpty()) {
            toast("先在「排除后缀」输入框里填好后缀（如 png, jpg 或 _tmp），再点保存")
            return
        }
        if (ExcludeExtFavorites.contains(favExcludeExts, ex)) {
            toast("已经在常用排除后缀里了：$ex")
            return
        }
        val full = favExcludeExts.size >= ExcludeExtFavorites.MAX_COUNT
        favExcludeExts = ExcludeExtFavorites.add(favExcludeExts, ex).toMutableList()
        persistFavExcludeExts()
        rebuildFavExcludeExtChips()
        toast(if (full) "已存为常用排除后缀：$ex（最多 ${ExcludeExtFavorites.MAX_COUNT} 个，最旧的已挤掉）" else "已存为常用排除后缀：$ex")
    }

    private fun deleteFavExcludeExt(ex: String) {
        favExcludeExts = ExcludeExtFavorites.remove(favExcludeExts, ex).toMutableList()
        persistFavExcludeExts()
        rebuildFavExcludeExtChips()
        toast("已删除常用排除后缀：$ex")
    }

    // ---- 常用排除上传者（v1.4.6：作用于「排除上传者」输入框） ----

    private fun loadFavExcludeUploaders() {
        val raw = getSharedPreferences(KeywordFavorites.PREFS_NAME, MODE_PRIVATE)
            .getString(ExcludeUploaderFavorites.PREFS_KEY, "")
        favExcludeUploaders = ExcludeUploaderFavorites.parse(raw).toMutableList()
    }

    private fun persistFavExcludeUploaders() {
        getSharedPreferences(KeywordFavorites.PREFS_NAME, MODE_PRIVATE).edit()
            .putString(ExcludeUploaderFavorites.PREFS_KEY, ExcludeUploaderFavorites.serialize(favExcludeUploaders))
            .apply()
    }

    private fun rebuildFavExcludeUploaderChips() {
        excludeUploaderFavRow.removeAllViews()
        if (favExcludeUploaders.isEmpty()) {
            excludeUploaderFavRow.addView(TextView(this).apply {
                text = "（还没有常用排除上传者：在排除上传者框填好名字，再点「＋ 把排除上传者框里的词存为常用」）"
                textSize = 12f
                setTextColor(getColor(R.color.text_secondary))
                setPadding(0, dp(4), 0, dp(4))
            })
            return
        }
        for (name in favExcludeUploaders) {
            val chip = TextView(this).apply {
                text = name
                textSize = 13f
                setTextColor(getColor(R.color.brand_primary))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                maxWidth = dp(220)
                setPadding(dp(10), dp(5), dp(10), dp(5))
                background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(Color.parseColor("#E8F0FE"))
                    setStroke(dp(1), getColor(R.color.brand_primary))
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { rightMargin = dp(6); topMargin = dp(4); bottomMargin = dp(4) }
                setOnClickListener {
                    etExcludeUploader.setText(name)
                    etExcludeUploader.setSelection(etExcludeUploader.text.length)
                    toast("已填入排除上传者框：$name")
                }
                setOnLongClickListener {
                    deleteFavExcludeUploader(name)
                    true
                }
            }
            excludeUploaderFavRow.addView(chip)
        }
    }

    private fun saveCurrentExcludeUploaderAsFav() {
        val name = etExcludeUploader.text.toString().trim()
        if (name.isEmpty()) {
            toast("先在「排除上传者」输入框里输入名字，再点保存")
            return
        }
        if (ExcludeUploaderFavorites.contains(favExcludeUploaders, name)) {
            toast("已经在常用排除上传者里了：$name")
            return
        }
        val full = favExcludeUploaders.size >= ExcludeUploaderFavorites.MAX_COUNT
        favExcludeUploaders = ExcludeUploaderFavorites.add(favExcludeUploaders, name).toMutableList()
        persistFavExcludeUploaders()
        rebuildFavExcludeUploaderChips()
        toast(if (full) "已存为常用排除上传者：$name（最多 ${ExcludeUploaderFavorites.MAX_COUNT} 个，最旧的已挤掉）" else "已存为常用排除上传者：$name")
    }

    private fun deleteFavExcludeUploader(name: String) {
        favExcludeUploaders = ExcludeUploaderFavorites.remove(favExcludeUploaders, name).toMutableList()
        persistFavExcludeUploaders()
        rebuildFavExcludeUploaderChips()
        toast("已删除常用排除上传者：$name")
    }

    // ---- 常用排除路径（v1.4.6：作用于「排除路径」输入框） ----

    private fun loadFavExcludePaths() {
        val raw = getSharedPreferences(KeywordFavorites.PREFS_NAME, MODE_PRIVATE)
            .getString(ExcludePathFavorites.PREFS_KEY, "")
        favExcludePaths = ExcludePathFavorites.parse(raw).toMutableList()
    }

    private fun persistFavExcludePaths() {
        getSharedPreferences(KeywordFavorites.PREFS_NAME, MODE_PRIVATE).edit()
            .putString(ExcludePathFavorites.PREFS_KEY, ExcludePathFavorites.serialize(favExcludePaths))
            .apply()
    }

    private fun rebuildFavExcludePathChips() {
        excludePathFavRow.removeAllViews()
        if (favExcludePaths.isEmpty()) {
            excludePathFavRow.addView(TextView(this).apply {
                text = "（还没有常用排除路径：在排除路径框填好词，再点「＋ 把排除路径框里的词存为常用」）"
                textSize = 12f
                setTextColor(getColor(R.color.text_secondary))
                setPadding(0, dp(4), 0, dp(4))
            })
            return
        }
        for (path in favExcludePaths) {
            val chip = TextView(this).apply {
                text = path
                textSize = 13f
                setTextColor(getColor(R.color.brand_primary))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                maxWidth = dp(220)
                setPadding(dp(10), dp(5), dp(10), dp(5))
                background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(Color.parseColor("#E8F0FE"))
                    setStroke(dp(1), getColor(R.color.brand_primary))
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { rightMargin = dp(6); topMargin = dp(4); bottomMargin = dp(4) }
                setOnClickListener {
                    etExcludePath.setText(path)
                    etExcludePath.setSelection(etExcludePath.text.length)
                    toast("已填入排除路径框：$path")
                }
                setOnLongClickListener {
                    deleteFavExcludePath(path)
                    true
                }
            }
            excludePathFavRow.addView(chip)
        }
    }

    private fun saveCurrentExcludePathAsFav() {
        val path = etExcludePath.text.toString().trim()
        if (path.isEmpty()) {
            toast("先在「排除路径」输入框里输入内容，再点保存")
            return
        }
        if (ExcludePathFavorites.contains(favExcludePaths, path)) {
            toast("已经在常用排除路径里了：$path")
            return
        }
        val full = favExcludePaths.size >= ExcludePathFavorites.MAX_COUNT
        favExcludePaths = ExcludePathFavorites.add(favExcludePaths, path).toMutableList()
        persistFavExcludePaths()
        rebuildFavExcludePathChips()
        toast(if (full) "已存为常用排除路径：$path（最多 ${ExcludePathFavorites.MAX_COUNT} 个，最旧的已挤掉）" else "已存为常用排除路径：$path")
    }

    private fun deleteFavExcludePath(path: String) {
        favExcludePaths = ExcludePathFavorites.remove(favExcludePaths, path).toMutableList()
        persistFavExcludePaths()
        rebuildFavExcludePathChips()
        toast("已删除常用排除路径：$path")
    }

    // ---- 常用筛选预设（v1.0.8：整页筛选条件命名保存 / 一键套用 / 长按删除） ----

    private fun appPrefs() = getSharedPreferences(KeywordFavorites.PREFS_NAME, MODE_PRIVATE)

    private fun loadPresets() {
        presets = FilterPresets.parse(appPrefs().getString(FilterPresets.PREFS_KEY, "")).toMutableList()
    }

    private fun persistPresets() {
        appPrefs().edit().putString(FilterPresets.PREFS_KEY, FilterPresets.serialize(presets)).apply()
    }

    private fun rebuildPresetChips() {
        presetRow.removeAllViews()
        if (presets.isEmpty()) {
            presetRow.addView(TextView(this).apply {
                text = "（还没有预设：把筛选条件调好后点上面按钮存一套）"
                textSize = 12f
                setTextColor(getColor(R.color.text_secondary))
                setPadding(0, dp(4), 0, dp(4))
            })
            return
        }
        for (p in presets) {
            val chip = TextView(this).apply {
                text = p.name
                textSize = 13f
                setTextColor(getColor(R.color.brand_primary))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                maxWidth = dp(200)
                setPadding(dp(10), dp(5), dp(10), dp(5))
                background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(Color.parseColor("#E8F0FE"))
                    setStroke(dp(1), getColor(R.color.brand_primary))
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { rightMargin = dp(6); topMargin = dp(4); bottomMargin = dp(4) }
                setOnClickListener { applyPreset(p.name) }
                setOnLongClickListener { confirmDeletePreset(p.name); true }
            }
            presetRow.addView(chip)
        }
    }

    private fun askSavePreset() {
        val input = EditText(this).apply {
            hint = "给这套条件起个名字（如：数学讲义 / 视频大文件）"
            textSize = 14f
            setSingleLine(true)
        }
        AlertDialog.Builder(this)
            .setTitle("存为常用筛选预设")
            .setMessage("最多存 ${FilterPresets.MAX_COUNT} 套，同名会覆盖旧的；套用时会把整页筛选条件填回界面。")
            .setView(input)
            .setPositiveButton("保存") { _, _ ->
                val name = FilterPresets.cleanName(input.text.toString())
                if (name.isEmpty()) {
                    toast("名字不能为空")
                } else {
                    val existed = FilterPresets.find(presets, name) != null
                    presets = FilterPresets.upsert(presets, FilterPreset(name, currentFilterDraft())).toMutableList()
                    persistPresets()
                    rebuildPresetChips()
                    toast(if (existed) "已覆盖预设：$name" else "已存为预设：$name")
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun applyPreset(name: String) {
        val p = FilterPresets.find(presets, name) ?: return
        applyDraftToUi(p.draft)
        toast("已套用预设：${p.name}")
    }

    private fun confirmDeletePreset(name: String) {
        AlertDialog.Builder(this)
            .setTitle("删除预设")
            .setMessage("删除「$name」？")
            .setPositiveButton("删除") { _, _ ->
                presets = FilterPresets.remove(presets, name).toMutableList()
                persistPresets()
                rebuildPresetChips()
                toast("已删除预设：$name")
            }
            .setNegativeButton("取消", null)
            .show()
    }

    /** v1.3.0：一键把整页筛选条件重置成默认值（不影响勾选的群）。 */
    private fun resetFilterToDefault() {
        applyDraftToUi(FilterDraft())
        saveFilterDraft()
        toast("已重置为默认筛选条件（勾选的群不变）")
    }

    // ---- 常用群组（v1.3.0：把当前勾选的一批群命名保存、一键勾上、长按删除） ----

    private fun loadGroupPresets() {
        groupPresets = GroupPresets.parse(appPrefs().getString(GroupPresets.PREFS_KEY, "")).toMutableList()
    }

    private fun persistGroupPresets() {
        appPrefs().edit().putString(GroupPresets.PREFS_KEY, GroupPresets.serialize(groupPresets)).apply()
    }

    private fun rebuildGroupPresetChips() {
        groupPresetRow.removeAllViews()
        if (groupPresets.isEmpty()) {
            groupPresetRow.addView(TextView(this).apply {
                text = "（还没有常用群组：勾好群之后点上面按钮存一组）"
                textSize = 12f
                setTextColor(getColor(R.color.text_secondary))
                setPadding(0, dp(4), 0, dp(4))
            })
            return
        }
        for (p in groupPresets) {
            val chip = TextView(this).apply {
                text = "${p.name}（${p.codes.size}）"
                textSize = 13f
                setTextColor(getColor(R.color.brand_primary))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                maxWidth = dp(200)
                setPadding(dp(10), dp(5), dp(10), dp(5))
                background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(Color.parseColor("#E8F0FE"))
                    setStroke(dp(1), getColor(R.color.brand_primary))
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { rightMargin = dp(6); topMargin = dp(4); bottomMargin = dp(4) }
                setOnClickListener { applyGroupPreset(p.name) }
                setOnLongClickListener { confirmDeleteGroupPreset(p.name); true }
            }
            groupPresetRow.addView(chip)
        }
    }

    private fun askSaveGroupPreset() {
        if (groupChecked.isEmpty()) {
            toast("先勾选至少一个群，再存为常用群组")
            return
        }
        val count = groupChecked.size
        val input = EditText(this).apply {
            hint = "给这组群起个名字（如：资料群 / 学习小组）"
            textSize = 14f
            setSingleLine(true)
        }
        AlertDialog.Builder(this)
            .setTitle("存为常用群组")
            .setMessage("把当前勾选的 $count 个群存成一组？最多存 ${GroupPresets.MAX_COUNT} 组，同名会覆盖旧的。")
            .setView(input)
            .setPositiveButton("保存") { _, _ ->
                val name = GroupPresets.cleanName(input.text.toString())
                if (name.isEmpty()) {
                    toast("名字不能为空")
                } else {
                    val existed = GroupPresets.find(groupPresets, name) != null
                    groupPresets = GroupPresets.upsert(groupPresets, GroupPreset(name, groupChecked.toList())).toMutableList()
                    persistGroupPresets()
                    rebuildGroupPresetChips()
                    toast(if (existed) "已覆盖常用群组：$name" else "已存为常用群组：$name（$count 个群）")
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun applyGroupPreset(name: String) {
        val p = GroupPresets.find(groupPresets, name) ?: return
        val needNames = ArrayList<Long>()
        val added = ArrayList<GroupItem>()
        for (code in p.codes) {
            if (groupsAll.none { it.code == code } && added.none { it.code == code }) {
                added.add(GroupItem(code, "", ""))
            }
            groupChecked.add(code)
        }
        // v1.3.1：缺失的群用占位条目一次性插到最前面，逐个 add(0, ...) 会把顺序倒过来
        if (added.isNotEmpty()) groupsAll.addAll(0, added)
        for (code in p.codes) {
            val g = groupsAll.firstOrNull { it.code == code }
            if (g != null && g.name.isBlank() && g.remark.isBlank() && code !in needNames) needNames.add(code)
        }
        applyGroupFilter()
        if (needNames.isNotEmpty()) resolveGroupNames(needNames)
        toast("已套用常用群组：${p.name}（${p.codes.size} 个群）")
    }

    private fun confirmDeleteGroupPreset(name: String) {
        AlertDialog.Builder(this)
            .setTitle("删除常用群组")
            .setMessage("删除「$name」？（不会取消已经勾上的群）")
            .setPositiveButton("删除") { _, _ ->
                groupPresets = GroupPresets.remove(groupPresets, name).toMutableList()
                persistGroupPresets()
                rebuildGroupPresetChips()
                toast("已删除常用群组：$name")
            }
            .setNegativeButton("取消", null)
            .show()
    }

    // ---- 下载顺序 / 并发数 切换按钮（v1.0.8） ----

    private fun styleToggle(b: Button, active: Boolean) {
        b.backgroundTintList = ColorStateList.valueOf(
            if (active) getColor(R.color.brand_primary) else Color.parseColor("#E8EDF7"),
        )
        b.setTextColor(if (active) Color.WHITE else getColor(R.color.text_primary))
    }

    private fun refreshSortButtons() {
        for ((key, b) in sortButtons) {
            val active = key == sortMode
            b.text = if (active) "✓ " + SortMode.labelOf(key) else SortMode.labelOf(key)
            styleToggle(b, active)
        }
    }

    /** 命中预览排序切换按钮（v1.5.0）。 */
    private fun refreshPreviewSortButtons() {
        for ((key, b) in previewSortButtons) {
            val active = key == previewSort
            val label = PreviewSort.fromKey(key).label
            b.text = if (active) "✓ " + label else label
            styleToggle(b, active)
        }
    }

    /** 命中预览条数切换按钮（v1.6.0）。 */
    private fun refreshPreviewLimitButtons() {
        for ((n, b) in previewLimitButtons) {
            val active = n == previewLimit
            val label = PreviewLimit.labelOf(n)
            b.text = if (active) "✓ " + label else label
            styleToggle(b, active)
        }
    }

    /** 保存目录结构切换按钮（v1.1.0）。 */
    private fun refreshDirLayoutButtons() {
        for ((key, b) in dirLayoutButtons) {
            val active = key == dirLayout
            b.text = if (active) "✓ " + DirLayout.labelOf(key) else DirLayout.labelOf(key)
            styleToggle(b, active)
        }
    }

    private fun refreshConcurrencyButtons() {
        for ((n, b) in concurrencyButtons) {
            val active = n == concurrency
            b.text = if (active) "✓ 并发 $n" else "并发 $n"
            styleToggle(b, active)
        }
    }

    /** 名称匹配方式切换按钮（v1.3.4）。 */
    private fun refreshKeywordModeButtons() {
        for ((key, b) in keywordModeButtons) {
            val active = key == keywordMode
            b.text = if (active) "✓ " + NameMatchMode.labelOf(key) else NameMatchMode.labelOf(key)
            styleToggle(b, active)
        }
    }

    /** 去重保留策略切换按钮（v1.3.4）。 */
    private fun refreshDedupeKeepButtons() {
        for ((key, b) in dedupeKeepButtons) {
            val active = key == dedupeKeep
            b.text = if (active) "✓ " + DedupeKeep.labelOf(key) else DedupeKeep.labelOf(key)
            styleToggle(b, active)
        }
    }

    // ---- 最近抓取记录（v1.0.8：每次任务结束记一条摘要，只存本机） ----

    private fun restoreJobHistory() {
        val p = appPrefs()
        jobHistory = JobHistory.parse(p.getString(JobHistory.PREFS_KEY, "")).toMutableList()
        lastRecordedJobId = p.getLong(JobHistory.LAST_JOB_KEY, -1L)
        renderJobHistory()
    }

    private fun renderJobHistory() {
        if (!::tvJobHistory.isInitialized) return
        tvJobHistory.text = if (jobHistory.isEmpty()) {
            "（还没有抓取记录）"
        } else {
            jobHistory.joinToString("\n") { JobHistory.format(it) }
        }
    }

    private fun clearJobHistory() {
        jobHistory.clear()
        appPrefs().edit().remove(JobHistory.PREFS_KEY).apply()
        renderJobHistory()
        toast("已清空抓取记录")
    }

    /** 任务到了收尾状态（done / cancelled / error）且这个 jobId 还没记过 → 记一条「最近抓取记录」。 */
    private fun recordJobIfNeeded(st: JSONObject, state: String) {
        if (state != "done" && state != "cancelled" && state != "error") return
        val jobId = st.optLong("jobId", 0L)
        if (jobId <= 0L || jobId == lastRecordedJobId) return
        val scan = st.optJSONObject("scan")
        val dl = st.optJSONObject("download")
        // v1.0.9：download 一直没启动（idle）= 只扫描任务，记录里不显示「完成 0 跳过 0 失败 0」
        val kind = if ((dl?.optString("state") ?: "idle") == "idle") JobHistory.KIND_SCAN else JobHistory.KIND_GRAB
        val rec = JobRecord(
            // jobId 就是任务开始时间（毫秒）；用它当记录时间，比「界面第一次看到收尾状态」的时间准
            atSec = if (jobId > 0L) jobId / 1000L else System.currentTimeMillis() / 1000L,
            groups = scan?.optInt("groupsTotal", 0) ?: 0,
            matched = scan?.optInt("matched", 0) ?: 0,
            matchedBytes = scan?.optLong("matchedBytes", 0L) ?: 0L,
            done = dl?.optInt("done", 0) ?: 0,
            skipped = dl?.optInt("skipped", 0) ?: 0,
            failed = dl?.optInt("failed", 0) ?: 0,
            elapsedMs = scan?.optLong("elapsedMs", 0L) ?: 0L,
            state = state,
            kind = kind,
        )
        lastRecordedJobId = jobId
        jobHistory = JobHistory.add(jobHistory, rec).toMutableList()
        appPrefs().edit()
            .putString(JobHistory.PREFS_KEY, JobHistory.serialize(jobHistory))
            .putLong(JobHistory.LAST_JOB_KEY, jobId)
            .apply()
        renderJobHistory()
        vibrateDoneIfNeeded()
    }

    /** v1.3.0：任务结束（完成 / 出错）时按勾选状态震动提醒；出错震一下，成功震两下（v1.3.1 起主动取消不震）。 */
    private fun vibrateDoneIfNeeded() {
        if (!::cbVibrateDone.isInitialized || !cbVibrateDone.isChecked) return
        // v1.3.1：勾选项写的是「任务完成 / 出错时震动提醒」，用户主动取消不震
        if (lastState == "cancelled") return
        runCatching {
            val vibrator = getSystemService(Vibrator::class.java) ?: return
            if (!vibrator.hasVibrator()) return
            val pattern = if (lastState == "done") longArrayOf(0, 120, 90, 120) else longArrayOf(0, 300)
            vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
        }
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    /** 页面销毁后线程池已 shutdown：再 submit 会抛 RejectedExecutionException，统一走这里兜底（v1.0.9）。 */
    private fun ioExec(block: () -> Unit) = execOn(io, block)

    /** v1.1.1：状态轮询专用线程（不和任何用户操作互相排队）。 */
    private fun pollExec(block: () -> Unit) = execOn(pollIo, block)

    /** v1.1.1：批量查群名专用线程。 */
    private fun resolveExec(block: () -> Unit) = execOn(resolveIo, block)

    private fun execOn(exec: java.util.concurrent.ExecutorService, block: () -> Unit) {
        if (destroyed) return
        try {
            exec.execute(block)
        } catch (_: java.util.concurrent.RejectedExecutionException) {
        }
    }

    private fun asyncCall(req: JSONObject, timeoutMs: Int = 4000, cb: (JSONObject?) -> Unit) {
        ioExec {
            val r = ProtocolClient.call(req, timeoutMs)
            main.post { if (!destroyed) cb(r) }
        }
    }

    private fun loadGroups() {
        tvHint.text = "正在加载群列表…"
        asyncCall(JSONObject().put("cmd", "groups"), 12000) { r ->
            if (r == null) {
                tvHint.text = "群列表加载失败：连不上 QQ 进程（确认 LSPosed 已启用模块并重启过 QQ）"
                restoreCheckedIntoList()
                return@asyncCall
            }
            if (!r.optBoolean("ok")) {
                tvHint.text = "群列表加载失败：${r.optString("error")}"
                restoreCheckedIntoList()
                return@asyncCall
            }
            val arr = r.optJSONArray("groups") ?: JSONArray()
            groupsAll.clear()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val code = o.optString("code").toLongOrNull() ?: continue
                groupsAll.add(GroupItem(code, o.optString("name"), o.optString("remark")))
            }
            // 手动输入群号添加、或已勾选但不在 QQ 群列表里的群：刷新后补回列表，不能悄悄丢掉（否则会从「已选」和抓取目标里消失）
            for (code in groupChecked) {
                if (groupsAll.none { it.code == code }) groupsAll.add(GroupItem(code, "", ""))
            }
            // v1.1.1：勾选了但还没有名字的占位群（手动加过 / 之前查询失败），列表加载完后顺手再查一次群名
            val needNames = groupsAll.filter { it.name.isBlank() && it.remark.isBlank() && groupChecked.contains(it.code) }.map { it.code }
            tvHint.text = "已加载 ${groupsAll.size} 个群（来源：${r.optString("source")}）。在下面列表勾选一个或多个群（可搜索过滤，点「全选」一键勾上当前列表；长按某个群可星标为常用群，★ 的排最前），也可以手动输入一个或多个群号添加。"
            applyGroupFilter()
            if (needNames.isNotEmpty()) resolveGroupNames(needNames)
        }
    }

    /** 群列表加载失败时（v1.0.9）：把已记住/手动添加的已勾选群补进列表（名字空、只显示群号），保证还能按群号发起抓取。 */
    private fun restoreCheckedIntoList() {
        for (code in groupChecked) {
            if (groupsAll.none { it.code == code }) groupsAll.add(GroupItem(code, "", ""))
        }
        applyGroupFilter()
    }

    private fun groupSortButtonText(): String =
        "排序：${GroupListFilter.SortMode.fromKey(groupSortMode).label}"

    private fun applyGroupFilter() {
        val q = etSearch.text.toString().trim()
        val onlyChecked = ::cbGroupOnlyChecked.isInitialized && cbGroupOnlyChecked.isChecked
        val onlyUnchecked = ::cbGroupOnlyUnchecked.isInitialized && cbGroupOnlyUnchecked.isChecked
        val onlyStarred = ::cbGroupOnlyFav.isInitialized && cbGroupOnlyFav.isChecked
        // v1.3.2：群过滤抽成纯逻辑 GroupListFilter（搜索 + 只看已勾选 + 只看星标）；
        // v1.7.3：新增只看未勾选 + 排序（默认/按群名/按群号）
        val items = groupsAll.map {
            GroupFilterItem(
                code = it.code,
                display = it.display,
                name = it.name,
                checked = groupChecked.contains(it.code),
                starred = favGroups.contains(it.code),
            )
        }
        val filtered = GroupListFilter.filter(items, q, onlyChecked, onlyStarred, onlyUnchecked)
        val byCode = groupsAll.associateBy { it.code }
        // v1.1.0：星标的常用群排在最前面（两组内部保持选定排序的先后顺序）；
        // v1.7.15 修复：改为走 orderForDisplay，「已勾选排前」时星标只在已勾选/未勾选两组内部置顶，不会把未勾选星标群顶到已勾选群前面
        val matched = GroupListFilter.orderForDisplay(filtered, groupSortMode, favGroups)
            .mapNotNull { byCode[it.code] }
        groupsShown.clear()
        groupsShown.addAll(matched)
        rebuildGroupList()
        updateSelectedText()
    }

    private fun rebuildGroupList() {
        if (!::groupListBox.isInitialized) return
        groupListBox.removeAllViews()
        btnSelectAll.text = "全选（${groupsShown.size}）"
        val rows = groupsShown.size
        val h = when {
            rows == 0 -> dp(44)
            rows >= 6 -> dp(220)
            else -> dp(10 + 36 * rows)
        }
        groupScroll.layoutParams = groupScroll.layoutParams.apply { height = h }
        if (rows == 0) {
            val filteredOut = (::cbGroupOnlyChecked.isInitialized && cbGroupOnlyChecked.isChecked) ||
                (::cbGroupOnlyUnchecked.isInitialized && cbGroupOnlyUnchecked.isChecked) ||
                (::cbGroupOnlyFav.isInitialized && cbGroupOnlyFav.isChecked)
            groupListBox.addView(TextView(this).apply {
                text = when {
                    groupsAll.isEmpty() -> "（群列表还没加载：稍等，或点「刷新群列表」）"
                    filteredOut -> "（没有符合过滤条件的群：可取消「只看已勾选 / 只看未勾选 / 只看星标」或清空搜索）"
                    else -> "（没有匹配「${etSearch.text}」的群）"
                }
                textSize = 12f
                setTextColor(getColor(R.color.text_secondary))
                setPadding(dp(4), dp(8), 0, dp(8))
            })
            return
        }
        for (g in groupsShown) {
            val starred = favGroups.contains(g.code)
            val cb = CheckBox(this).apply {
                text = (if (starred) "★ " else "") + "${g.display}（${g.code}）"
                textSize = 13f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(getColor(R.color.text_primary))
                isChecked = groupChecked.contains(g.code)
                minHeight = 0
                minimumHeight = 0
                setPadding(0, dp(2), 0, dp(2))
            }
            cb.setOnCheckedChangeListener { _, checked ->
                if (checked) groupChecked.add(g.code) else groupChecked.remove(g.code)
                updateSelectedText()
                // v1.3.3：「只看已勾选」开着时取消勾选，这一行要立刻从列表里消失；
                // v1.7.4 修复：「只看未勾选」开着时勾选，这一行也要立刻消失（统一走 GroupListFilter.shouldRefreshAfterToggle）
                val onlyCheckedNow = ::cbGroupOnlyChecked.isInitialized && cbGroupOnlyChecked.isChecked
                val onlyUncheckedNow = ::cbGroupOnlyUnchecked.isInitialized && cbGroupOnlyUnchecked.isChecked
                if (GroupListFilter.shouldRefreshAfterToggle(checked, onlyCheckedNow, onlyUncheckedNow)) {
                    applyGroupFilter()
                }
            }
            // v1.1.0：长按群星标 / 取消星标（常用群排在最前面）
            cb.setOnLongClickListener {
                toggleFavGroup(g)
                true
            }
            groupListBox.addView(cb)
        }
    }

    private fun emptyGroupsHint(): String {
        if (groupsAll.isEmpty()) return "列表里没有群：先点「刷新群列表」"
        val filtered = (::cbGroupOnlyChecked.isInitialized && cbGroupOnlyChecked.isChecked) ||
            (::cbGroupOnlyUnchecked.isInitialized && cbGroupOnlyUnchecked.isChecked) ||
            (::cbGroupOnlyFav.isInitialized && cbGroupOnlyFav.isChecked) ||
            (::etSearch.isInitialized && etSearch.text.toString().isNotBlank())
        return if (filtered) "当前列表没有群：先取消「只看已勾选 / 只看未勾选 / 只看星标」或清空搜索" else "列表里没有群：先点「刷新群列表」"
    }

    /**
     * v1.7.11 修复：批量勾选/取消当前列表后，如果还开着对应的「只看已勾选 / 只看未勾选」，
     * 刚操作的这批群会立刻被过滤掉、列表整页变空（看起来像群全没了 / 没勾上）。
     * 检测到这种情况就自动关掉那个过滤开关（它的监听器会刷新列表），并把结果告诉 toast。
     */
    private fun afterGroupBatchChange(shownBefore: List<GroupItem>): GroupListFilter.EmptyingFilter {
        val onlyChecked = ::cbGroupOnlyChecked.isInitialized && cbGroupOnlyChecked.isChecked
        val onlyUnchecked = ::cbGroupOnlyUnchecked.isInitialized && cbGroupOnlyUnchecked.isChecked
        val dropped = GroupListFilter.emptyingFilterAfterBatch(
            onlyChecked, onlyUnchecked, shownBefore.map { it.code }, groupChecked,
        )
        when (dropped) {
            GroupListFilter.EmptyingFilter.ONLY_CHECKED -> cbGroupOnlyChecked.isChecked = false
            GroupListFilter.EmptyingFilter.ONLY_UNCHECKED -> cbGroupOnlyUnchecked.isChecked = false
            GroupListFilter.EmptyingFilter.NONE -> applyGroupFilter()
        }
        return dropped
    }

    private fun droppedFilterHint(dropped: GroupListFilter.EmptyingFilter): String = when (dropped) {
        GroupListFilter.EmptyingFilter.ONLY_CHECKED -> "；已自动关掉「只看已勾选」以显示结果"
        GroupListFilter.EmptyingFilter.ONLY_UNCHECKED -> "；已自动关掉「只看未勾选」以显示结果"
        GroupListFilter.EmptyingFilter.NONE -> ""
    }

    private fun selectAllShownGroups() {
        if (groupsShown.isEmpty()) {
            toast(emptyGroupsHint())
            return
        }
        val shown = groupsShown.toList()
        val n = shown.size
        for (g in shown) groupChecked.add(g.code)
        // v1.3.3：统一走 applyGroupFilter，按钮计数 / 空提示 / 「只看已勾选」列表一起刷新
        val dropped = afterGroupBatchChange(shown)
        toast("已勾选当前列表的 $n 个群" + droppedFilterHint(dropped))
    }

    private fun invertGroupSelection() {
        if (groupsShown.isEmpty()) {
            toast(emptyGroupsHint())
            return
        }
        val shown = groupsShown.toList()
        val n = shown.size
        for (g in shown) {
            if (!groupChecked.remove(g.code)) groupChecked.add(g.code)
        }
        val dropped = afterGroupBatchChange(shown)
        toast("已反选当前列表的 $n 个群" + droppedFilterHint(dropped))
    }

    /** v1.7.8：只取消当前筛选列表里显示的群（筛选范围外的已勾选群保留）。 */
    private fun unselectShownGroups() {
        if (groupsShown.isEmpty()) {
            toast(emptyGroupsHint())
            return
        }
        val shown = groupsShown.toList()
        val n = GroupListFilter.unselectShown(groupChecked, shown.map { it.code })
        val dropped = afterGroupBatchChange(shown)
        toast(
            (if (n == 0) "当前列表里的群本来就没勾选" else "已取消当前列表的 $n 个群（其他已勾选群保留）") +
                droppedFilterHint(dropped),
        )
    }

    private fun clearGroupSelection() {
        val shown = groupsShown.toList()
        groupChecked.clear()
        val dropped = afterGroupBatchChange(shown)
        toast("已取消全部勾选" + droppedFilterHint(dropped))
    }

    /** v1.7.10：只勾选当前筛选列表里显示的群（先清掉其他勾选，再把当前列表全部勾上）。 */
    private fun selectOnlyShownGroups() {
        if (groupsShown.isEmpty()) {
            toast(emptyGroupsHint())
            return
        }
        val shown = groupsShown.toList()
        val codes = shown.map { it.code }
        val before = groupChecked.size
        val removed = GroupListFilter.selectOnlyShown(groupChecked, codes)
        val added = groupChecked.size - (before - removed)
        val dropped = afterGroupBatchChange(shown)
        toast(
            "已只勾选当前列表的 ${codes.toSet().size} 个群（清掉其他 $removed 个" +
                (if (added > 0) "，新勾上 $added 个" else "") + "）" + droppedFilterHint(dropped),
        )
    }

    /** v1.7.12：清掉当前筛选列表之外的勾选，只保留列表里已勾选的群（不新勾）。 */
    private fun retainOnlyShownGroups() {
        if (groupsShown.isEmpty()) {
            toast(emptyGroupsHint())
            return
        }
        val shown = groupsShown.toList()
        val removed = GroupListFilter.retainOnlyShown(groupChecked, shown.map { it.code })
        applyGroupFilter()
        toast(
            if (removed == 0) "当前列表外的群本来就没勾选（已选 ${groupChecked.size} 个）"
            else "已清掉当前列表外的 $removed 个勾选，保留列表里已勾的 ${groupChecked.size} 个群",
        )
    }

    /** v1.7.12：一键勾选全部星标群（保留已有勾选）。 */
    private fun selectAllFavGroups() {
        if (favGroups.isEmpty()) {
            toast("还没有星标群：长按群列表里的群可以加星标")
            return
        }
        val shownBefore = groupsShown.toList()
        val added = GroupListFilter.addAll(groupChecked, favGroups)
        if (added == 0) {
            toast("全部 ${favGroups.size} 个星标群已经都勾上了")
            return
        }
        val dropped = afterGroupBatchChange(shownBefore)
        toast("已勾选全部星标群，新勾上 $added 个（共 ${favGroups.size} 个星标群）" + droppedFilterHint(dropped))
    }

    private fun updateSelectedText() {
        if (!::tvSelected.isInitialized) return
        saveCheckedGroups()
        val chosen = groupsAll.filter { groupChecked.contains(it.code) }
        tvSelected.text = when {
            chosen.isNotEmpty() -> {
                val names = chosen.take(3).joinToString("、") { it.display }
                val more = if (chosen.size > 3) " 等" else ""
                "已选 ${chosen.size} 个群：$names$more"
            }
            groupChecked.isNotEmpty() -> "已记住上次勾选的 ${groupChecked.size} 个群（连上 QQ、群列表加载完后显示）"
            else -> "还没勾选群：在上面列表勾一个或多个，或手动输入群号添加"
        }
    }

    // ---- 记住上次勾选的群（v1.0.8：勾选一变就存，下次打开 App 自动恢复） ----

    private fun saveCheckedGroups() {
        getSharedPreferences(KeywordFavorites.PREFS_NAME, MODE_PRIVATE).edit()
            .putString(KEY_CHECKED_GROUPS, groupChecked.joinToString(","))
            .apply()
    }

    private fun restoreCheckedGroups() {
        val raw = getSharedPreferences(KeywordFavorites.PREFS_NAME, MODE_PRIVATE)
            .getString(KEY_CHECKED_GROUPS, "").orEmpty()
        for (p in raw.split(',')) {
            val c = p.trim().toLongOrNull() ?: continue
            // v1.7.6 修复：恢复勾选也校验 5~12 位合法群号，避免脏缓存让「已选数量」和复制结果对不上
            if (GroupInput.isValidCode(c)) groupChecked.add(c)
        }
    }

    // ---- 星标常用群（v1.1.0：长按群切换星标，存本机 SharedPreferences） ----

    private fun loadFavGroups() {
        val raw = getSharedPreferences(KeywordFavorites.PREFS_NAME, MODE_PRIVATE)
            .getString(FavoriteGroups.PREFS_KEY, "")
        favGroups = FavoriteGroups.parse(raw).toMutableList()
    }

    private fun persistFavGroups() {
        getSharedPreferences(KeywordFavorites.PREFS_NAME, MODE_PRIVATE).edit()
            .putString(FavoriteGroups.PREFS_KEY, FavoriteGroups.serialize(favGroups))
            .apply()
    }

    private fun toggleFavGroup(g: GroupItem) {
        val wasFav = favGroups.contains(g.code)
        favGroups = FavoriteGroups.toggle(favGroups, g.code).toMutableList()
        persistFavGroups()
        applyGroupFilter()
        toast(if (wasFav) "已取消星标：${g.display}" else "已星标为常用群：${g.display}（排最前）")
    }

    private fun useManualCode() {
        // v1.1.0：支持一次输入/粘贴多个群号（空格/逗号/顿号/分号/换行分隔都行）
        val codes = GroupInput.parseCodes(etManual.text.toString())
        if (codes.isEmpty()) {
            toast("请输入正确的群号（5~12 位数字，可一次输入多个，用空格/逗号隔开）")
            return
        }
        val needNames = ArrayList<Long>()
        val added = ArrayList<GroupItem>()
        for (code in codes) {
            val existing = groupsAll.firstOrNull { it.code == code }
            if (existing == null) {
                added.add(GroupItem(code, "", ""))
                needNames.add(code)
            } else if (existing.name.isBlank() && existing.remark.isBlank()) {
                // v1.1.1：之前没查到名字的占位群，这次顺手再查一次
                needNames.add(code)
            }
            groupChecked.add(code)
        }
        // v1.1.1：按输入顺序整体放到最前面（之前逐个 add(0) 会把用户输入的顺序倒过来）
        if (added.isNotEmpty()) groupsAll.addAll(0, added)
        etManual.setText("")
        applyGroupFilter()
        updateSelectedText()
        val parts = ArrayList<String>()
        if (added.isNotEmpty()) parts.add("新增 ${added.size} 个")
        if (needNames.isNotEmpty()) parts.add("正在查群名…")
        val suffix = if (parts.isEmpty()) "" else "（${parts.joinToString("，")}）"
        toast("已勾选 ${codes.size} 个群$suffix")
        if (needNames.isNotEmpty()) resolveGroupNames(needNames)
    }

    /** 批量查群名（v1.1.0）：后台单线程逐个问 QQ 进程，查到一个更新一个列表项（v1.1.1 起走独立 resolveIo，不堵状态轮询）。 */
    private fun resolveGroupNames(codes: List<Long>) {
        resolveExec {
            for (code in codes) {
                if (destroyed) return@resolveExec
                val r = ProtocolClient.call(JSONObject().put("cmd", "resolveGroup").put("code", code.toString()), 5000)
                val name = r?.optString("name", "").orEmpty()
                if (name.isNotBlank()) {
                    main.post {
                        if (destroyed) return@post
                        val idx = groupsAll.indexOfFirst { it.code == code }
                        if (idx >= 0 && groupsAll[idx].name.isBlank()) {
                            val old = groupsAll[idx]
                            groupsAll[idx] = GroupItem(code, name, old.remark)
                            applyGroupFilter()
                        }
                    }
                }
            }
        }
    }

    private fun mbToBytes(raw: String): Long {
        val v = raw.trim().toDoubleOrNull() ?: return 0L
        if (v <= 0) return 0L
        return (v * 1024.0 * 1024.0).toLong()
    }

    private fun buildConfigOrNull(): JSONObject? {
        val targets = groupsAll.filter { groupChecked.contains(it.code) }
        if (targets.isEmpty()) {
            toast("请先勾选至少一个群（在上面列表勾选，或手动输入群号添加）")
            return null
        }
        // v1.3.4：上传日期区间格式校验
        val afterDate = etAfterDate.text.toString().trim()
        val beforeDate = etBeforeDate.text.toString().trim()
        val afterStart = Formats.dateStartSec(afterDate)
        val beforeEnd = Formats.dateEndSec(beforeDate)
        if (afterDate.isNotEmpty() && afterStart == null) {
            toast("开始日期格式不对：请按 YYYY-MM-DD 填写（例如 2026-09-01），或留空")
            return null
        }
        if (beforeDate.isNotEmpty() && beforeEnd == null) {
            toast("结束日期格式不对：请按 YYYY-MM-DD 填写（例如 2026-12-31），或留空")
            return null
        }
        if (afterStart != null && beforeEnd != null && afterStart > beforeEnd) {
            toast("开始日期不能晚于结束日期")
            return null
        }
        // v1.7.1：排除上传日期区间格式校验（和上面同样的日期规则）
        val excludeAfterRaw = etExcludeAfterDate.text.toString().trim()
        val excludeBeforeRaw = etExcludeBeforeDate.text.toString().trim()
        val excludeAfterStart = Formats.dateStartSec(excludeAfterRaw)
        val excludeBeforeEnd = Formats.dateEndSec(excludeBeforeRaw)
        if (excludeAfterRaw.isNotEmpty() && excludeAfterStart == null) {
            toast("排除上传日期「从」格式不对：请按 YYYY-MM-DD 填写（例如 2026-09-01），或留空")
            return null
        }
        if (excludeBeforeRaw.isNotEmpty() && excludeBeforeEnd == null) {
            toast("排除上传日期「到」格式不对：请按 YYYY-MM-DD 填写（例如 2026-12-31），或留空")
            return null
        }
        if (excludeAfterStart != null && excludeBeforeEnd != null && excludeAfterStart > excludeBeforeEnd) {
            toast("排除上传日期的开始日期不能晚于结束日期")
            return null
        }
        // v1.4.8：文件名正则 / 上传时段 / 所在文件夹深度 校验
        val nameRegexText = etNameRegex.text.toString().trim()
        if (nameRegexText.isNotEmpty()) {
            val err = runCatching { Regex(nameRegexText, RegexOption.IGNORE_CASE) }.exceptionOrNull()
            if (err != null) {
                toast("文件名正则写法不对：${err.message?.take(80) ?: "语法错误"}")
                return null
            }
        }
        // v1.4.9：排除文件名正则 / 上传星期 校验
        val excludeNameRegexText = etExcludeNameRegex.text.toString().trim()
        if (excludeNameRegexText.isNotEmpty()) {
            val err = runCatching { Regex(excludeNameRegexText, RegexOption.IGNORE_CASE) }.exceptionOrNull()
            if (err != null) {
                toast("排除文件名正则写法不对：${err.message?.take(80) ?: "语法错误"}")
                return null
            }
        }
        val uploadWeekdaysRaw = etUploadWeekdays.text.toString().trim()
        if (uploadWeekdaysRaw.isNotEmpty() && ScanConfig.parseWeekdayMask(uploadWeekdaysRaw) == 0) {
            toast("上传星期写法不对：支持 1~7（周一=1 … 周日=7），可写 1,3,5 或 1-5 或 周一~周五（空 = 不限）")
            return null
        }
        // v1.5.0：路径正则 / 排除上传者正则 / 上传年份 校验
        val pathRegexText = etPathRegex.text.toString().trim()
        if (pathRegexText.isNotEmpty()) {
            val err = runCatching { Regex(pathRegexText, RegexOption.IGNORE_CASE) }.exceptionOrNull()
            if (err != null) {
                toast("路径正则写法不对：${err.message?.take(80) ?: "语法错误"}")
                return null
            }
        }
        val excludeUploaderRegexText = etExcludeUploaderRegex.text.toString().trim()
        if (excludeUploaderRegexText.isNotEmpty()) {
            val err = runCatching { Regex(excludeUploaderRegexText, RegexOption.IGNORE_CASE) }.exceptionOrNull()
            if (err != null) {
                toast("排除上传者正则写法不对：${err.message?.take(80) ?: "语法错误"}")
                return null
            }
        }
        val uploadYearsRaw = etUploadYears.text.toString().trim()
        if (uploadYearsRaw.isNotEmpty() && ScanConfig.parseYearSet(uploadYearsRaw).isEmpty()) {
            toast("上传年份写法不对：支持 2024 或 2024,2026 或 2024-2027（年份范围 1970~2100；空 = 不限）")
            return null
        }
        // v1.6.0：排除路径正则 / 上传者正则 / 上传月份 校验
        val excludePathRegexText = etExcludePathRegex.text.toString().trim()
        if (excludePathRegexText.isNotEmpty()) {
            val err = runCatching { Regex(excludePathRegexText, RegexOption.IGNORE_CASE) }.exceptionOrNull()
            if (err != null) {
                toast("排除路径正则写法不对：${err.message?.take(80) ?: "语法错误"}")
                return null
            }
        }
        val uploaderRegexText = etUploaderRegex.text.toString().trim()
        if (uploaderRegexText.isNotEmpty()) {
            val err = runCatching { Regex(uploaderRegexText, RegexOption.IGNORE_CASE) }.exceptionOrNull()
            if (err != null) {
                toast("上传者正则写法不对：${err.message?.take(80) ?: "语法错误"}")
                return null
            }
        }
        val uploadMonthsRaw = etUploadMonths.text.toString().trim()
        if (uploadMonthsRaw.isNotEmpty() && ScanConfig.parseMonthSet(uploadMonthsRaw).isEmpty()) {
            toast("上传月份写法不对：支持 1,3,12 或 1-6（月份 1~12；空 = 不限）")
            return null
        }
        // v1.7.0：排除上传年份 / 排除上传月份 / 排除上传星期 校验
        val excludeYearsRaw = etExcludeYears.text.toString().trim()
        if (excludeYearsRaw.isNotEmpty() && ScanConfig.parseYearSet(excludeYearsRaw).isEmpty()) {
            toast("排除上传年份写法不对：支持 2023 或 2023,2024 或 2020-2022（年份范围 1970~2100；空 = 不排除）")
            return null
        }
        val excludeMonthsRaw = etExcludeMonths.text.toString().trim()
        if (excludeMonthsRaw.isNotEmpty() && ScanConfig.parseMonthSet(excludeMonthsRaw).isEmpty()) {
            toast("排除上传月份写法不对：支持 7,8 或 6-8（月份 1~12；空 = 不排除）")
            return null
        }
        val excludeWeekdaysRaw = etExcludeWeekdays.text.toString().trim()
        if (excludeWeekdaysRaw.isNotEmpty() && ScanConfig.parseWeekdayMask(excludeWeekdaysRaw) == 0) {
            toast("排除上传星期写法不对：支持 1~7（周一=1 … 周日=7），可写 6,7 或 1-5 或 周六~周日（空 = 不排除）")
            return null
        }
        val hourStartRaw = etUploadHourStart.text.toString().trim()
        var uploadHourStart = -1
        if (hourStartRaw.isNotEmpty()) {
            val v = hourStartRaw.toIntOrNull()
            if (v == null || v !in 0..23) {
                toast("上传时段「从几点」请填 0~23 的整数（留空 = 不限）")
                return null
            }
            uploadHourStart = v
        }
        val hourEndRaw = etUploadHourEnd.text.toString().trim()
        var uploadHourEnd = -1
        if (hourEndRaw.isNotEmpty()) {
            val v = hourEndRaw.toIntOrNull()
            if (v == null || v !in 0..23) {
                toast("上传时段「到几点」请填 0~23 的整数（留空 = 不限）")
                return null
            }
            uploadHourEnd = v
        }
        // v1.7.1：排除上传时段校验（北京时间 0~23，留空 = 不排除）
        val excludeHourStartRaw = etExcludeHourStart.text.toString().trim()
        var excludeHourStart = -1
        if (excludeHourStartRaw.isNotEmpty()) {
            val v = excludeHourStartRaw.toIntOrNull()
            if (v == null || v !in 0..23) {
                toast("排除上传时段「从几点」请填 0~23 的整数（留空 = 不排除）")
                return null
            }
            excludeHourStart = v
        }
        val excludeHourEndRaw = etExcludeHourEnd.text.toString().trim()
        var excludeHourEnd = -1
        if (excludeHourEndRaw.isNotEmpty()) {
            val v = excludeHourEndRaw.toIntOrNull()
            if (v == null || v !in 0..23) {
                toast("排除上传时段「到几点」请填 0~23 的整数（留空 = 不排除）")
                return null
            }
            excludeHourEnd = v
        }
        val minFolderRaw = etMinFolderDepth.text.toString().trim()
        var minFolderDepth = 0
        if (minFolderRaw.isNotEmpty()) {
            val v = minFolderRaw.toIntOrNull()
            if (v == null || v < 0 || v > 100) {
                toast("所在文件夹最少层数请填 0~100 的整数（留空或 0 = 不限）")
                return null
            }
            minFolderDepth = v
        }
        val maxFolderRaw = etMaxFolderDepth.text.toString().trim()
        var maxFolderDepth = 0
        if (maxFolderRaw.isNotEmpty()) {
            val v = maxFolderRaw.toIntOrNull()
            if (v == null || v < 0 || v > 100) {
                toast("所在文件夹最多层数请填 0~100 的整数（留空或 0 = 不限）")
                return null
            }
            maxFolderDepth = v
        }
        if (minFolderDepth > 0 && maxFolderDepth > 0 && minFolderDepth > maxFolderDepth) {
            toast("所在文件夹最少层数不能大于最多层数（两者留空或 0 = 不限）")
            return null
        }
        // v1.7.12：关键词/排除词至少命中 N 个、排除所在文件夹深度 校验
        val kwMinHitsRaw = etKeywordMinHits.text.toString().trim()
        var keywordMinHits = 0
        if (kwMinHitsRaw.isNotEmpty()) {
            val v = kwMinHitsRaw.toIntOrNull()
            if (v == null || v < 0 || v > 1000) {
                toast("关键词至少命中个数请填 0~1000 的整数（留空或 0 = 按任意/全部规则）")
                return null
            }
            keywordMinHits = v
        }
        // v1.7.13 修复：关键词/排除词只有分隔符（如「，,、」）时 ScanConfig 拆不出词条，原来会被静默忽略；
        // 构建配置时按真正拆出的词条校验（至少命中 N 个的校验也用它）。
        val kwText = etKeyword.text.toString()
        val kwTokens = ScanConfig.splitTokens(kwText)
        if (kwText.isNotBlank() && kwTokens.isEmpty()) {
            toast("自定义名称关键词只有分隔符、没有可匹配的词：请至少填一个关键词，或清空关键词")
            return null
        }
        val exKwText = etExclude.text.toString()
        val exKwTokens = ScanConfig.splitTokens(exKwText)
        if (exKwText.isNotBlank() && exKwTokens.isEmpty()) {
            toast("排除词只有分隔符、没有可匹配的词：请至少填一个排除词，或清空排除词")
            return null
        }
        if (keywordMinHits > 0 && kwTokens.isEmpty()) {
            toast("填了关键词至少命中 $keywordMinHits 个，请同时填至少一个有效关键词（关键词为空或只有分隔符时这个条件不起作用）")
            return null
        }
        val exKwMinHitsRaw = etExcludeKeywordMinHits.text.toString().trim()
        var excludeKeywordMinHits = 0
        if (exKwMinHitsRaw.isNotEmpty()) {
            val v = exKwMinHitsRaw.toIntOrNull()
            if (v == null || v < 0 || v > 1000) {
                toast("排除词至少命中个数请填 0~1000 的整数（留空或 0 = 按上面规则）")
                return null
            }
            excludeKeywordMinHits = v
        }
        if (excludeKeywordMinHits > 0 && exKwTokens.isEmpty()) {
            toast("填了排除词至少命中 $excludeKeywordMinHits 个，请同时填至少一个有效排除词（排除词为空或只有分隔符时这个条件不起作用）")
            return null
        }
        // v1.7.18：自定义后缀 / 排除后缀至少命中 N 个校验（0~1000；填 N 必须真的填了对应后缀）
        val extText = etCustomExt.text.toString()
        val extParsedCount = ScanConfig.parseCustomExts(extText).size
        // v1.7.20 修复：只有分隔符/非法字符时原来静默当成没填（类型全不选会退化成扫全部），这里明确拦下
        if (extText.isNotBlank() && !ScanConfig.hasUsableCustomExtInput(extText)) {
            toast("自定义后缀只有分隔符或无效字符，没有可匹配的后缀：请至少填一个后缀（或「无后缀」），或清空此框")
            return null
        }
        val extMinHitsRaw = etExtMinHits.text.toString().trim()
        var extMinHits = 0
        if (extMinHitsRaw.isNotEmpty()) {
            val v = extMinHitsRaw.toIntOrNull()
            if (v == null || v < 0 || v > 1000) {
                toast("自定义后缀至少命中个数请填 0~1000 的整数（留空或 0 = 按任意/全部规则）")
                return null
            }
            extMinHits = v
        }
        if (extMinHits > 0 && extParsedCount == 0) {
            toast("填了自定义后缀至少命中 $extMinHits 个，请同时填至少一个有效自定义后缀（留空或只有「无后缀」时这个条件不起作用）")
            return null
        }
        val excludeExtText = etExcludeExt.text.toString()
        val excludeExtParsedCount = ScanConfig.parseCustomExts(excludeExtText).size
        // v1.7.20 修复：排除后缀框写「无后缀」原来会被静默丢掉；只有分隔符/非法字符也静默忽略
        if (excludeExtText.isNotBlank() && ScanConfig.wantsNoExt(excludeExtText)) {
            toast("排除后缀框不支持写「无后缀」：要排除没有扩展名的文件，请勾选「排除空白后缀」")
            return null
        }
        if (excludeExtText.isNotBlank() && excludeExtParsedCount == 0) {
            toast("排除后缀只有分隔符或无效字符，没有可匹配的后缀：请至少填一个排除后缀，或清空此框")
            return null
        }
        val excludeExtMinHitsRaw = etExcludeExtMinHits.text.toString().trim()
        var excludeExtMinHits = 0
        if (excludeExtMinHitsRaw.isNotEmpty()) {
            val v = excludeExtMinHitsRaw.toIntOrNull()
            if (v == null || v < 0 || v > 1000) {
                toast("排除后缀至少命中个数请填 0~1000 的整数（留空或 0 = 按任意命中就排除）")
                return null
            }
            excludeExtMinHits = v
        }
        if (excludeExtMinHits > 0 && excludeExtParsedCount == 0) {
            toast("填了排除后缀至少命中 $excludeExtMinHits 个才排除，请同时填至少一个有效排除后缀（留空时这个条件不起作用）")
            return null
        }
        val exMinFolderRaw = etExcludeMinFolderDepth.text.toString().trim()
        var excludeMinFolderDepth = 0
        if (exMinFolderRaw.isNotEmpty()) {
            val v = exMinFolderRaw.toIntOrNull()
            if (v == null || v < 0 || v > 100) {
                toast("排除所在文件夹最少层数请填 0~100 的整数（留空或 0 = 不限）")
                return null
            }
            excludeMinFolderDepth = v
        }
        val exMaxFolderRaw = etExcludeMaxFolderDepth.text.toString().trim()
        var excludeMaxFolderDepth = 0
        if (exMaxFolderRaw.isNotEmpty()) {
            val v = exMaxFolderRaw.toIntOrNull()
            if (v == null || v < 0 || v > 100) {
                toast("排除所在文件夹最多层数请填 0~100 的整数（留空或 0 = 不限）")
                return null
            }
            excludeMaxFolderDepth = v
        }
        if (excludeMinFolderDepth > 0 && excludeMaxFolderDepth > 0 && excludeMinFolderDepth > excludeMaxFolderDepth) {
            toast("排除所在文件夹最少层数不能大于最多层数（两者留空或 0 = 不限）")
            return null
        }
        // v1.3.5：数字输入超大溢出不静默当 0（不限），直接拦下提示
        val maxResultsRaw = etMaxResults.text.toString().trim()
        val maxResults = if (maxResultsRaw.isEmpty()) 0 else maxResultsRaw.toIntOrNull()
        if (maxResults == null || maxResults < 0) {
            toast("最多抓前 N 个请填非负整数（留空或 0 = 不限）")
            return null
        }
        val perGroupRaw = etPerGroupLimit.text.toString().trim()
        val perGroupLimit = if (perGroupRaw.isEmpty()) 0 else perGroupRaw.toIntOrNull()
        if (perGroupLimit == null || perGroupLimit < 0 || perGroupLimit > 1_000_000) {
            toast("每群最多 N 个请填 0~1000000 的整数（留空或 0 = 不限）")
            return null
        }
        // v1.4.0：热门下载次数 / 每群体积上限 输入校验（超大/非法/负数直接拦下，不静默当 0）
        val minDlRaw = etMinDownloadTimes.text.toString().trim()
        val minDownloadTimes = if (minDlRaw.isEmpty()) 0 else minDlRaw.toIntOrNull()
        if (minDownloadTimes == null || minDownloadTimes < 0 || minDownloadTimes > 1_000_000_000) {
            toast("只抓下载次数请填 0~1000000000 的整数（留空或 0 = 不限）")
            return null
        }
        // v1.4.2：最多下载次数 / 最近 N 小时 / 文件名长度范围 输入校验
        val maxDlRaw = etMaxDownloadTimes.text.toString().trim()
        val maxDownloadTimes = if (maxDlRaw.isEmpty()) 0 else maxDlRaw.toIntOrNull()
        if (maxDownloadTimes == null || maxDownloadTimes < 0 || maxDownloadTimes > 1_000_000_000) {
            toast("最多下载次数请填 0~1000000000 的整数（留空或 0 = 不限）")
            return null
        }
        if (minDownloadTimes > 0 && maxDownloadTimes > 0 && maxDownloadTimes < minDownloadTimes) {
            toast("最多下载次数不能小于最少下载次数（两者留空或 0 = 不限）")
            return null
        }
        val recentRaw = etRecentHours.text.toString().trim()
        val recentHours = if (recentRaw.isEmpty()) 0 else recentRaw.toIntOrNull()
        if (recentHours == null || recentHours < 0 || recentHours > 1_000_000) {
            toast("最近 N 小时请填 0~1000000 的整数（留空或 0 = 不限）")
            return null
        }
        val minLenRaw = etMinNameLen.text.toString().trim()
        val minNameLen = if (minLenRaw.isEmpty()) 0 else minLenRaw.toIntOrNull()
        if (minNameLen == null || minNameLen < 0 || minNameLen > 10_000) {
            toast("文件名最短字数请填 0~10000 的整数（留空或 0 = 不限）")
            return null
        }
        val maxLenRaw = etMaxNameLen.text.toString().trim()
        val maxNameLen = if (maxLenRaw.isEmpty()) 0 else maxLenRaw.toIntOrNull()
        if (maxNameLen == null || maxNameLen < 0 || maxNameLen > 10_000) {
            toast("文件名最长字数请填 0~10000 的整数（留空或 0 = 不限）")
            return null
        }
        if (minNameLen > 0 && maxNameLen > 0 && minNameLen > maxNameLen) {
            toast("文件名最短字数不能大于最长字数（两者留空或 0 = 不限）")
            return null
        }
        // v1.7.19：文件名主体长度范围校验（0~10000，留空/0 = 该侧不限）
        val minBaseLenRaw = etMinBaseNameLen.text.toString().trim()
        val minBaseNameLen = if (minBaseLenRaw.isEmpty()) 0 else minBaseLenRaw.toIntOrNull()
        if (minBaseNameLen == null || minBaseNameLen < 0 || minBaseNameLen > 10_000) {
            toast("文件名主体最短字数请填 0~10000 的整数（留空或 0 = 不限）")
            return null
        }
        val maxBaseLenRaw = etMaxBaseNameLen.text.toString().trim()
        val maxBaseNameLen = if (maxBaseLenRaw.isEmpty()) 0 else maxBaseLenRaw.toIntOrNull()
        if (maxBaseNameLen == null || maxBaseNameLen < 0 || maxBaseNameLen > 10_000) {
            toast("文件名主体最长字数请填 0~10000 的整数（留空或 0 = 不限）")
            return null
        }
        if (minBaseNameLen > 0 && maxBaseNameLen > 0 && minBaseNameLen > maxBaseNameLen) {
            toast("文件名主体最短字数不能大于最长字数（两者留空或 0 = 不限）")
            return null
        }
        // v1.7.27：扩展名长度范围校验（0~10000，留空/0 = 该侧不限）
        val minExtLenRaw = etMinExtLen.text.toString().trim()
        val minExtLen = if (minExtLenRaw.isEmpty()) 0 else minExtLenRaw.toIntOrNull()
        if (minExtLen == null || minExtLen < 0 || minExtLen > 10_000) {
            toast("扩展名最短字数请填 0~10000 的整数（留空或 0 = 不限）")
            return null
        }
        val maxExtLenRaw = etMaxExtLen.text.toString().trim()
        val maxExtLen = if (maxExtLenRaw.isEmpty()) 0 else maxExtLenRaw.toIntOrNull()
        if (maxExtLen == null || maxExtLen < 0 || maxExtLen > 10_000) {
            toast("扩展名最长字数请填 0~10000 的整数（留空或 0 = 不限）")
            return null
        }
        if (minExtLen > 0 && maxExtLen > 0 && minExtLen > maxExtLen) {
            toast("扩展名最短字数不能大于最长字数（两者留空或 0 = 不限）")
            return null
        }
        // v1.7.1：排除文件名长度范围校验（0~10000，留空/0 = 该侧不限）
        val excludeMinLenRaw = etExcludeMinNameLen.text.toString().trim()
        var excludeMinNameLen = if (excludeMinLenRaw.isEmpty()) 0 else excludeMinLenRaw.toIntOrNull() ?: -1
        if (excludeMinNameLen < 0 || excludeMinNameLen > 10_000) {
            toast("排除文件名长度「最短字数」请填 0~10000 的整数（留空或 0 = 不限）")
            return null
        }
        val excludeMaxLenRaw = etExcludeMaxNameLen.text.toString().trim()
        var excludeMaxNameLen = if (excludeMaxLenRaw.isEmpty()) 0 else excludeMaxLenRaw.toIntOrNull() ?: -1
        if (excludeMaxNameLen < 0 || excludeMaxNameLen > 10_000) {
            toast("排除文件名长度「最长字数」请填 0~10000 的整数（留空或 0 = 不限）")
            return null
        }
        if (excludeMinNameLen > 0 && excludeMaxNameLen > 0 && excludeMinNameLen > excludeMaxNameLen) {
            toast("排除文件名长度最短字数不能大于最长字数（两者留空或 0 = 不限）")
            return null
        }
        // v1.7.7：排除大小区间校验（MB，可只填一边；留空/0 = 该侧不限）
        val excludeMinMbRaw = etExcludeMinMb.text.toString().trim()
        val excludeMinMbVal = if (excludeMinMbRaw.isEmpty()) 0.0 else excludeMinMbRaw.toDoubleOrNull()
        if (excludeMinMbVal == null || excludeMinMbVal.isNaN() || excludeMinMbVal.isInfinite() || excludeMinMbVal < 0.0) {
            toast("排除大小「最小 MB」请填非负数字（留空或 0 = 不限）")
            return null
        }
        val excludeMaxMbRaw = etExcludeMaxMb.text.toString().trim()
        val excludeMaxMbVal = if (excludeMaxMbRaw.isEmpty()) 0.0 else excludeMaxMbRaw.toDoubleOrNull()
        if (excludeMaxMbVal == null || excludeMaxMbVal.isNaN() || excludeMaxMbVal.isInfinite() || excludeMaxMbVal < 0.0) {
            toast("排除大小「最大 MB」请填非负数字（留空或 0 = 不限）")
            return null
        }
        val excludeMinSizeBytes = mbToBytes(excludeMinMbRaw)
        val excludeMaxSizeBytes = mbToBytes(excludeMaxMbRaw)
        if (excludeMinSizeBytes > 0L && excludeMaxSizeBytes > 0L && excludeMinSizeBytes > excludeMaxSizeBytes) {
            toast("排除大小「最小 MB」不能大于「最大 MB」（两者留空或 0 = 不限）")
            return null
        }
        val perGroupMbRaw = etPerGroupMaxMb.text.toString().trim()
        val perGroupMaxMb = if (perGroupMbRaw.isEmpty()) 0.0 else perGroupMbRaw.toDoubleOrNull()
        if (perGroupMaxMb == null || perGroupMaxMb.isNaN() || perGroupMaxMb.isInfinite() || perGroupMaxMb < 0.0) {
            toast("每群最多下 X MB 请填非负数字（留空或 0 = 不限）")
            return null
        }
        val types = JSONArray()
        for ((cat, cb) in typeChecks) if (cb.isChecked) types.put(cat.key)
        // 类型全不选 = 不限类型；但所有筛选条件/范围条件都空时就什么都匹配不到，拦一下。
        // v1.4.5 修复：之前只列了一部分条件，导致「类型全不选 + 只筛大小 / 只筛最近 N 天 / 只筛早于 N 天 /
        // 只跳过空文件 / 只跳过失效文件 / 只抓新文件 / 只抓新增 / 只填排除词 / 只设目录剪枝 / 只设下载数量上限」
        // 等合法用法被误拦「至少勾选一种文件类型」。现在统一判断是否设置了任意一个筛选或范围条件。
        val hasAnyFilter = types.length() > 0 ||
            etCustomExt.text.isNotBlank() || cbNoExt.isChecked || etExcludeExt.text.isNotBlank() ||
            etKeyword.text.isNotBlank() || etExclude.text.isNotBlank() ||
            etPathKeyword.text.isNotBlank() || etExcludePath.text.isNotBlank() ||
            etUploader.text.isNotBlank() || etExcludeUploader.text.isNotBlank() ||
            mbToBytes(etMinMb.text.toString()) > 0L || mbToBytes(etMaxMb.text.toString()) > 0L ||
            (etDays.text.toString().trim().toIntOrNull() ?: 0) > 0 ||
            (etOlderDays.text.toString().trim().toIntOrNull() ?: 0) > 0 ||
            afterDate.isNotEmpty() || beforeDate.isNotEmpty() ||
            nameRegexText.isNotEmpty() || uploadHourStart >= 0 || uploadHourEnd >= 0 ||
            excludeNameRegexText.isNotEmpty() || uploadWeekdaysRaw.isNotEmpty() ||
            pathRegexText.isNotEmpty() || excludeUploaderRegexText.isNotEmpty() || uploadYearsRaw.isNotEmpty() ||
            excludePathRegexText.isNotEmpty() || uploaderRegexText.isNotEmpty() || uploadMonthsRaw.isNotEmpty() ||
            excludeYearsRaw.isNotEmpty() || excludeMonthsRaw.isNotEmpty() || excludeWeekdaysRaw.isNotEmpty() ||
            cbExcludeNameLetter.isChecked ||
            cbOnlyUnknownTime.isChecked ||
            minFolderDepth > 0 || maxFolderDepth > 0 ||
            excludeMinFolderDepth > 0 || excludeMaxFolderDepth > 0 ||
            minDownloadTimes > 0 || maxDownloadTimes > 0 || recentHours > 0 ||
            minNameLen > 0 || maxNameLen > 0 || minBaseNameLen > 0 || maxBaseNameLen > 0 ||
            minExtLen > 0 || maxExtLen > 0 ||
            excludeAfterRaw.isNotEmpty() || excludeBeforeRaw.isNotEmpty() ||
            excludeHourStart >= 0 || excludeHourEnd >= 0 ||
            excludeMinNameLen > 0 || excludeMaxNameLen > 0 ||
            excludeMinSizeBytes > 0L || excludeMaxSizeBytes > 0L ||
            cbNameHasSpace.isChecked || cbExcludeNameSpace.isChecked || cbNameHasFullwidth.isChecked || cbExcludeNameHasFullwidth.isChecked || cbNameEndsWithDigit.isChecked ||
            cbNameEndsWithLetter.isChecked || cbExcludeNameEndsWithLetter.isChecked ||
            cbExcludeNameStartsWithDigit.isChecked || cbNameEndsWithCjk.isChecked ||
            cbNameStartsWithLetter.isChecked || cbExcludeNameStartsWithLetter.isChecked ||
            cbExcludeNameEndsWithCjk.isChecked || cbExcludeNameEndsWithDigit.isChecked ||
            cbSkipEmpty.isChecked || cbOnlyEmpty.isChecked || cbSkipDead.isChecked || cbSkipHidden.isChecked || cbExcludeNoExt.isChecked ||
            cbNameStartsWithDigit.isChecked || cbNameStartsWithCjk.isChecked || cbExcludeNameStartsWithCjk.isChecked ||
            cbOnlyNew.isChecked || cbOnlyAdded.isChecked ||
            cbDuplicatesOnly.isChecked || cbDuplicatesByMd5.isChecked || cbRequireMd5.isChecked ||
            cbNameHasDigit.isChecked || cbNameHasCjk.isChecked || cbNameHasLetter.isChecked ||
            cbExcludeNameCjk.isChecked || cbExcludeNameDigit.isChecked ||
            cbSkipRootFiles.isChecked || cbOnlyRootFiles.isChecked || cbSkipUnknownTime.isChecked ||
            cbNameContainsUploader.isChecked || cbExcludeNameContainsUploader.isChecked ||
            cbNameContainsGroup.isChecked || cbExcludeNameContainsGroup.isChecked || cbRequireUploader.isChecked ||
            cbNameContainsGroupCode.isChecked || cbExcludeNameContainsGroupCode.isChecked ||
            cbNameBaseAllDigits.isChecked || cbExcludeNameBaseAllDigits.isChecked ||
            cbNameBaseAllCjk.isChecked || cbExcludeNameBaseAllCjk.isChecked ||
            cbNameBaseAllLetter.isChecked || cbExcludeNameBaseAllLetter.isChecked ||
            cbNameBaseAllAlnum.isChecked || cbExcludeNameBaseAllAlnum.isChecked ||
            cbNameBaseAllCjkLetter.isChecked || cbExcludeNameBaseAllCjkLetter.isChecked ||
            etPrune.text.isNotBlank() || maxResults > 0 || perGroupLimit > 0 ||
            etMaxTotalMb.text.toString().trim().toDoubleOrNull()?.let { it > 0.0 } == true ||
            perGroupMaxMb > 0.0 ||
            (etMaxDepth.text.toString().trim().toIntOrNull() ?: 0) > 0 ||
            (etMaxScanSec.text.toString().trim().toIntOrNull() ?: 0) > 0
        if (!hasAnyFilter) {
            toast("至少勾选一种文件类型，或设置任意一个筛选/范围条件（后缀、关键词、路径、上传者、大小、时间、下载次数、文件名长度、只抓新/新增/重复、带 MD5、含数字/中文、排除条件、跳过空/失效/时间未知、目录剪枝、数量上限等）")
            return null
        }
        fun sentName(g: GroupItem): String = if (g.name.isBlank() && g.remark.isBlank()) "" else g.display
        val groupsArr = JSONArray()
        for (g in targets) {
            groupsArr.put(JSONObject().put("code", g.code.toString()).put("name", sentName(g)))
        }
        saveFilterDraft()
        return JSONObject().apply {
            put("groups", groupsArr)
            put("groupCode", targets.first().code.toString()) // 兼容旧单群字段
            put("groupName", sentName(targets.first()))
            put("types", types)
            put("customExts", etCustomExt.text.toString())
            put("noExt", cbNoExt.isChecked)
            put("excludeExts", etExcludeExt.text.toString())
            put("keyword", etKeyword.text.toString().trim())
            put("excludeKeyword", etExclude.text.toString().trim())
            put("pathKeyword", etPathKeyword.text.toString().trim())
            put("uploaderKeyword", etUploader.text.toString().trim())
            put("excludeUploaderKeyword", etExcludeUploader.text.toString().trim())
            put("excludePathKeyword", etExcludePath.text.toString().trim())
            put("minSize", mbToBytes(etMinMb.text.toString()))
            put("maxSize", mbToBytes(etMaxMb.text.toString()))
            put("afterDays", etDays.text.toString().trim().toIntOrNull() ?: 0)
            put("recursive", cbRecursive.isChecked)
            put("maxResults", maxResults)
            put("maxTotalMb", etMaxTotalMb.text.toString().trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0)
            put("sortMode", sortMode)
            put("dedupe", cbDedupe.isChecked)
            put("concurrency", concurrency)
            put("wildcard", cbWildcard.isChecked)
            put("keywordAll", cbKeywordAll.isChecked)
            put("olderDays", etOlderDays.text.toString().trim().toIntOrNull()?.coerceAtLeast(0) ?: 0)
            put("dirLayout", dirLayout)
            put("forceRedownload", cbForceRedownload.isChecked)
            // v1.2.0 新增
            put("pruneKeywords", etPrune.text.toString().trim())
            put("skipEmpty", cbSkipEmpty.isChecked)
            put("onlyNew", cbOnlyNew.isChecked)
            put("autoRetry", etAutoRetry.text.toString().trim().toIntOrNull()?.coerceIn(0, 3) ?: 0)
            put("speedLimitKbps", etSpeedLimit.text.toString().trim().toIntOrNull()?.coerceIn(0, 102400) ?: 0)
            // v1.3.0 新增
            put("maxDepth", etMaxDepth.text.toString().trim().toIntOrNull()?.coerceIn(0, 20) ?: 0)
            put("maxScanSeconds", etMaxScanSec.text.toString().trim().toIntOrNull()?.coerceIn(0, 86400) ?: 0)
            // v1.3.2 新增
            put("autoExportFailures", cbAutoExportFailures.isChecked)
            put("filePrefix", etFilePrefix.text.toString().trim())
            // v1.3.4 新增
            put("dirTemplate", etDirTemplate.text.toString().trim())
            put("perGroupLimit", perGroupLimit)
            put("verifyMd5", cbVerifyMd5.isChecked)
            put("keywordMode", keywordMode)
            put("dedupeKeep", dedupeKeep)
            put("afterDate", afterDate)
            put("beforeDate", beforeDate)
            // v1.4.0 新增
            put("fileNameTemplate", etFileNameTemplate.text.toString().trim())
            put("minDownloadTimes", minDownloadTimes)
            put("skipDead", cbSkipDead.isChecked)
            put("nfkc", cbNfkc.isChecked)
            put("perGroupMaxMb", perGroupMaxMb)
            put("wifiOnly", cbWifiOnly.isChecked)
            put("chargeOnly", cbChargeOnly.isChecked)
            // v1.4.2 新增
            put("maxDownloadTimes", maxDownloadTimes)
            put("recentHours", recentHours)
            put("minNameLen", minNameLen)
            put("maxNameLen", maxNameLen)
            put("excludeNoExt", cbExcludeNoExt.isChecked)
            put("dedupeByName", cbDedupeByName.isChecked)
            put("autoCleanParts", cbAutoCleanParts.isChecked)
            put("onlyAdded", cbOnlyAdded.isChecked)
            // v1.4.4 新增
            put("duplicatesOnly", cbDuplicatesOnly.isChecked)
            put("duplicatesByMd5", cbDuplicatesByMd5.isChecked)
            put("requireMd5", cbRequireMd5.isChecked)
            put("nameHasDigit", cbNameHasDigit.isChecked)
            put("nameHasCjk", cbNameHasCjk.isChecked)
            put("skipRootFiles", cbSkipRootFiles.isChecked)
            put("skipUnknownTime", cbSkipUnknownTime.isChecked)
            // v1.4.6 新增
            put("nameHasLetter", cbNameHasLetter.isChecked)
            put("excludeNameCjk", cbExcludeNameCjk.isChecked)
            put("excludeNameDigit", cbExcludeNameDigit.isChecked)
            // v1.4.8 新增
            put("nameRegex", nameRegexText)
            put("keywordBaseNameOnly", cbKeywordBaseNameOnly.isChecked)
            put("uploadHourStart", uploadHourStart)
            put("uploadHourEnd", uploadHourEnd)
            put("minFolderDepth", minFolderDepth)
            put("maxFolderDepth", maxFolderDepth)
            // v1.4.9 新增
            put("excludeNameRegex", excludeNameRegexText)
            put("uploadWeekdays", uploadWeekdaysRaw)
            // v1.5.0 新增
            put("pathRegex", pathRegexText)
            put("excludeUploaderRegex", excludeUploaderRegexText)
            put("uploadYears", uploadYearsRaw)
            // v1.6.0 新增
            put("excludePathRegex", excludePathRegexText)
            put("uploaderRegex", uploaderRegexText)
            put("uploadMonths", uploadMonthsRaw)
            put("onlyUnknownTime", cbOnlyUnknownTime.isChecked)
            put("autoExportSummary", cbAutoExportSummary.isChecked)
            // v1.7.0 新增
            put("excludeYears", excludeYearsRaw)
            put("excludeMonths", excludeMonthsRaw)
            put("excludeWeekdays", excludeWeekdaysRaw)
            put("excludeNameLetter", cbExcludeNameLetter.isChecked)
            put("autoExportHtmlReport", cbAutoExportHtmlReport.isChecked)
            // v1.7.1 新增
            put("excludeHourStart", excludeHourStart)
            put("excludeHourEnd", excludeHourEnd)
            put("excludeAfterDate", excludeAfterRaw)
            put("excludeBeforeDate", excludeBeforeRaw)
            put("excludeMinNameLen", excludeMinNameLen)
            put("excludeMaxNameLen", excludeMaxNameLen)
            // v1.7.3 新增
            put("strictExtMatch", cbStrictExtMatch.isChecked)
            put("keywordCaseSensitive", cbKeywordCaseSensitive.isChecked)
            put("excludeKeywordAll", cbExcludeKeywordAll.isChecked)
            // v1.7.5 新增
            put("onlyEmpty", cbOnlyEmpty.isChecked)
            put("skipHidden", cbSkipHidden.isChecked)
            put("nameStartsWithDigit", cbNameStartsWithDigit.isChecked)
            put("pathUploaderAll", cbPathUploaderAll.isChecked)
            // v1.7.7 新增
            put("nameHasSpace", cbNameHasSpace.isChecked)
            put("excludeNameSpace", cbExcludeNameSpace.isChecked)
            put("nameEndsWithDigit", cbNameEndsWithDigit.isChecked)
            put("excludeMinSize", excludeMinSizeBytes)
            put("excludeMaxSize", excludeMaxSizeBytes)
            // v1.7.8 新增
            put("nameEndsWithLetter", cbNameEndsWithLetter.isChecked)
            put("excludeNameEndsWithLetter", cbExcludeNameEndsWithLetter.isChecked)
            put("excludeNameStartsWithDigit", cbExcludeNameStartsWithDigit.isChecked)
            put("nameEndsWithCjk", cbNameEndsWithCjk.isChecked)
            // v1.7.10 新增
            put("nameStartsWithLetter", cbNameStartsWithLetter.isChecked)
            put("excludeNameStartsWithLetter", cbExcludeNameStartsWithLetter.isChecked)
            put("excludeNameEndsWithCjk", cbExcludeNameEndsWithCjk.isChecked)
            put("excludeNameEndsWithDigit", cbExcludeNameEndsWithDigit.isChecked)
            // v1.7.12 新增
            put("keywordMinHits", keywordMinHits)
            put("excludeKeywordMinHits", excludeKeywordMinHits)
            put("extAll", cbExtAll.isChecked)
            put("excludeMinFolderDepth", excludeMinFolderDepth)
            put("excludeMaxFolderDepth", excludeMaxFolderDepth)
            // v1.7.14 新增
            put("nameStartsWithCjk", cbNameStartsWithCjk.isChecked)
            put("excludeNameStartsWithCjk", cbExcludeNameStartsWithCjk.isChecked)
            put("onlyRootFiles", cbOnlyRootFiles.isChecked)
            // v1.7.18 新增
            put("extMinHits", extMinHits)
            put("excludeExtMinHits", excludeExtMinHits)
            put("nameContainsUploader", cbNameContainsUploader.isChecked)
            put("excludeNameContainsUploader", cbExcludeNameContainsUploader.isChecked)
            // v1.7.19 新增
            put("requireUploader", cbRequireUploader.isChecked)
            put("nameContainsGroup", cbNameContainsGroup.isChecked)
            put("excludeNameContainsGroup", cbExcludeNameContainsGroup.isChecked)
            put("nameContainsGroupCode", cbNameContainsGroupCode.isChecked)
            put("excludeNameContainsGroupCode", cbExcludeNameContainsGroupCode.isChecked)
            put("minBaseNameLen", minBaseNameLen)
            put("maxBaseNameLen", maxBaseNameLen)
            // v1.7.23 新增
            put("nameBaseAllDigits", cbNameBaseAllDigits.isChecked)
            put("excludeNameBaseAllDigits", cbExcludeNameBaseAllDigits.isChecked)
            // v1.7.24 新增
            put("nameBaseAllCjk", cbNameBaseAllCjk.isChecked)
            put("excludeNameBaseAllCjk", cbExcludeNameBaseAllCjk.isChecked)
            put("nameBaseAllLetter", cbNameBaseAllLetter.isChecked)
            put("excludeNameBaseAllLetter", cbExcludeNameBaseAllLetter.isChecked)
            // v1.7.25 新增
            put("nameBaseAllAlnum", cbNameBaseAllAlnum.isChecked)
            put("excludeNameBaseAllAlnum", cbExcludeNameBaseAllAlnum.isChecked)
            put("nameBaseAllCjkLetter", cbNameBaseAllCjkLetter.isChecked)
            put("excludeNameBaseAllCjkLetter", cbExcludeNameBaseAllCjkLetter.isChecked)
            // v1.7.27 新增
            put("minExtLen", minExtLen)
            put("maxExtLen", maxExtLen)
            put("nameHasFullwidth", cbNameHasFullwidth.isChecked)
            put("excludeNameHasFullwidth", cbExcludeNameHasFullwidth.isChecked)
        }
    }

    private fun sendJob(cmd: String, cfg: JSONObject) {
        tvHint.text = if (cmd == "scan") "正在启动扫描…" else "正在启动抓取（先扫描再下载）…"
        asyncCall(JSONObject().put("cmd", cmd).put("config", cfg), 6000) { r ->
            if (r == null) {
                toast("发送失败：连不上 QQ 进程")
                return@asyncCall
            }
            if (!r.optBoolean("ok")) {
                toast("启动失败：${r.optString("error")}")
                return@asyncCall
            }
            busy = true
            lastDlErrors = emptyList()
            updateButtons()
            main.removeCallbacks(pollRunnable)
            main.postDelayed(pollRunnable, 250)
        }
    }

    private fun exportManifest() {
        asyncCall(JSONObject().put("cmd", "export"), 4000) { r ->
            if (r != null && r.optBoolean("ok")) {
                val count = r.optInt("count", 1)
                val path = r.optString("path")
                toast(if (count > 1) "清单已导出（$count 个群各一份）：$path" else "清单已导出：$path")
            } else {
                toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
            }
        }
    }

    /** 直接抓取上次扫描结果（v1.3.4）：不重新扫描，直接进入下载阶段。 */
    private fun grabLast() {
        asyncCall(JSONObject().put("cmd", "grabLast"), 6000) { r ->
            if (r == null) {
                toast("发送失败：连不上 QQ 进程")
                return@asyncCall
            }
            if (!r.optBoolean("ok")) {
                toast("不能直接抓取：${r.optString("error")}")
                return@asyncCall
            }
            toast("用上次扫描结果开始抓取：命中 ${r.optInt("count")} 个（不再重新扫描）")
            busy = true
            lastDlErrors = emptyList()
            updateButtons()
            main.removeCallbacks(pollRunnable)
            main.postDelayed(pollRunnable, 250)
        }
    }

    /** 导出合并总清单（v1.3.4）：所有群命中合成一份 CSV 写到保存根目录。 */
    private fun exportSummary() {
        asyncCall(JSONObject().put("cmd", "exportSummary"), 5000) { r ->
            if (r != null && r.optBoolean("ok")) toast("总清单已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.4.2：导出命中文件 HTML 报告（离线网页，可搜索/排序）。 */
    private fun exportHtmlReport() {
        asyncCall(JSONObject().put("cmd", "exportReport"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("HTML 报告已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.4.4：导出纯文件名列表 TXT（每行一个文件名）。 */
    private fun exportNames() {
        asyncCall(JSONObject().put("cmd", "exportNames"), 6000) { r ->
            if (r != null && r.optBoolean("ok")) toast("纯文件名列表已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.4.6：导出还没下载的文件名列表 TXT（跳过本地已有，每行一个文件名）。 */
    private fun exportUndoneNames() {
        asyncCall(JSONObject().put("cmd", "exportUndoneNames"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("未下载文件名列表已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.4.8：导出重复文件清单 CSV（按上次扫描配置的按文件名/按 MD5 判定方式）。 */
    private fun exportDuplicates() {
        asyncCall(JSONObject().put("cmd", "exportDuplicates"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("重复文件清单已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.4.8：导出扩展名统计 CSV（按扩展名汇总文件数/大小/占比）。 */
    private fun exportExtStats() {
        asyncCall(JSONObject().put("cmd", "exportExtStats"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("扩展名统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.4.9：导出上传者统计 CSV（按上传者汇总文件数/大小/占比）。 */
    private fun exportUploaderStats() {
        asyncCall(JSONObject().put("cmd", "exportUploaderStats"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("上传者统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.4.9：导出上传月份统计 CSV（按上传年月汇总文件数/大小/占比）。 */
    private fun exportMonthStats() {
        asyncCall(JSONObject().put("cmd", "exportMonthStats"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("上传月份统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.4.9：导出按群统计 CSV（多群扫描时每个群的目录/文件/命中/错误统计）。 */
    private fun exportGroupStats() {
        asyncCall(JSONObject().put("cmd", "exportGroupStats"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("按群统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.5.0：导出未下载清单 CSV（跳过本地已有）。 */
    private fun exportUndoneCsv() {
        asyncCall(JSONObject().put("cmd", "exportUndoneCsv"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("未下载清单已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.3：导出已下载清单 CSV（只列本地已下载的命中，和未下载清单互补）。 */
    private fun exportDoneCsv() {
        asyncCall(JSONObject().put("cmd", "exportDoneCsv"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("已下载清单已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.7：导出已下载文件名列表 TXT（只列本地已下载的命中，每行一个文件名）。 */
    private fun exportDoneNames() {
        asyncCall(JSONObject().put("cmd", "exportDoneNames"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("已下载文件名列表已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.7：导出按上传季度统计 CSV（Q1~Q4 + 未知时间）。 */
    private fun exportQuarterStats() {
        asyncCall(JSONObject().put("cmd", "exportQuarterStats"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("按上传季度统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.8：导出按上传周统计 CSV（YYYY-Www + 未知时间）。 */
    private fun exportWeekStats() {
        asyncCall(JSONObject().put("cmd", "exportWeekStats"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("按上传周统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.10：导出按文件名长度统计 CSV（5 个长度档）。 */
    private fun exportNameLenStats() {
        asyncCall(JSONObject().put("cmd", "exportNameLenStats"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("按文件名长度统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.12：导出按上传日期统计 CSV（yyyy-MM-dd + 未知时间）。 */
    private fun exportDayStats() {
        asyncCall(JSONObject().put("cmd", "exportDayStats"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("按上传日期统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.14：导出按群聊 × 类型交叉统计 CSV（每个群各类型计数/合计/总大小/占比）。 */
    private fun exportGroupCategory() {
        asyncCall(JSONObject().put("cmd", "exportGroupCategory"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("群聊×类型交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.16：导出按群聊 × 上传者交叉统计 CSV（每个群里每位上传者的文件数/总大小/群内占比）。 */
    private fun exportGroupUploader() {
        asyncCall(JSONObject().put("cmd", "exportGroupUploader"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("群聊×上传者交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.18：导出按群聊 × 月份交叉统计 CSV（每个群里各上传月份的文件数/总大小/群内占比）。 */
    private fun exportGroupMonth() {
        asyncCall(JSONObject().put("cmd", "exportGroupMonth"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("群聊×月份交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.19：导出按群聊 × 扩展名交叉统计 CSV（每个群里各扩展名的文件数/总大小/群内占比）。 */
    private fun exportGroupExt() {
        asyncCall(JSONObject().put("cmd", "exportGroupExt"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("群聊×扩展名交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.19：导出按上传者 × 扩展名交叉统计 CSV（每位上传者各扩展名的文件数/总大小/上传者内占比）。 */
    private fun exportUploaderExt() {
        asyncCall(JSONObject().put("cmd", "exportUploaderExt"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("上传者×扩展名交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.21：导出按群聊 × 大小档交叉统计 CSV（每个群里四档大小各有几个文件、总大小和文件数占比）。 */
    private fun exportGroupSize() {
        asyncCall(JSONObject().put("cmd", "exportGroupSize"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("群聊×大小档交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.21：导出按上传者 × 月份交叉统计 CSV（每位上传者各上传月份的文件数/总大小/上传者内占比）。 */
    private fun exportUploaderMonth() {
        asyncCall(JSONObject().put("cmd", "exportUploaderMonth"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("上传者×月份交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.23：导出按扩展名 × 大小档交叉统计 CSV（每种扩展名四档大小的文件数/总大小/文件数占比）。 */
    private fun exportExtSize() {
        asyncCall(JSONObject().put("cmd", "exportExtSize"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("扩展名×大小档交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.23：导出按类型 × 月份交叉统计 CSV（每个大类各上传月份的文件数/总大小/类型内占比）。 */
    private fun exportCategoryMonth() {
        asyncCall(JSONObject().put("cmd", "exportCategoryMonth"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("类型×月份交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.24：导出按类型 × 大小档交叉统计 CSV（每个大类四档大小的文件数/总大小/文件数占比）。 */
    private fun exportCategorySize() {
        asyncCall(JSONObject().put("cmd", "exportCategorySize"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("类型×大小档交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.24：导出按扩展名 × 月份交叉统计 CSV（每种扩展名各上传月份的文件数/总大小/扩展名内占比）。 */
    private fun exportExtMonth() {
        asyncCall(JSONObject().put("cmd", "exportExtMonth"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("扩展名×月份交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.25：导出按上传者 × 大小档交叉统计 CSV（每位上传者四档大小的文件数/总大小/文件数占比）。 */
    private fun exportUploaderSize() {
        asyncCall(JSONObject().put("cmd", "exportUploaderSize"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("上传者×大小档交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.25：导出按群聊 × 星期交叉统计 CSV（每个群周一~周日的文件数/总大小/群内占比）。 */
    private fun exportGroupWeekday() {
        asyncCall(JSONObject().put("cmd", "exportGroupWeekday"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("群聊×星期交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.27：导出按群聊 × 年份交叉统计 CSV（每个群各上传年份的文件数/总大小/群内占比）。 */
    private fun exportGroupYear() {
        asyncCall(JSONObject().put("cmd", "exportGroupYear"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("群聊×年份交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.27：导出按上传者 × 星期交叉统计 CSV（每位上传者周一~周日的文件数/总大小/上传者内占比）。 */
    private fun exportUploaderWeekday() {
        asyncCall(JSONObject().put("cmd", "exportUploaderWeekday"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("上传者×星期交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.29：导出按上传者 × 年份交叉统计 CSV（每位上传者各上传年份的文件数/总大小/上传者内占比）。 */
    private fun exportUploaderYear() {
        asyncCall(JSONObject().put("cmd", "exportUploaderYear"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("上传者×年份交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.29：导出按扩展名 × 星期交叉统计 CSV（每种扩展名周一~周日的文件数/总大小/扩展名内占比）。 */
    private fun exportExtWeekday() {
        asyncCall(JSONObject().put("cmd", "exportExtWeekday"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("扩展名×星期交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.29：导出按文件类型 × 年份交叉统计 CSV（每个大类各上传年份的文件数/总大小/类型内占比）。 */
    private fun exportCategoryYear() {
        asyncCall(JSONObject().put("cmd", "exportCategoryYear"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("类型×年份交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.31：导出按文件类型 × 星期交叉统计 CSV（每个大类周一~周日的文件数/总大小/类型内占比）。 */
    private fun exportCategoryWeekday() {
        asyncCall(JSONObject().put("cmd", "exportCategoryWeekday"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("类型×星期交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.31：导出按扩展名 × 年份交叉统计 CSV（每种扩展名各上传年份的文件数/总大小/扩展名内占比）。 */
    private fun exportExtYear() {
        asyncCall(JSONObject().put("cmd", "exportExtYear"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("扩展名×年份交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.31：导出按大小档 × 星期交叉统计 CSV（四个大小档周一~周日的文件数/总大小/大小档内占比）。 */
    private fun exportSizeWeekday() {
        asyncCall(JSONObject().put("cmd", "exportSizeWeekday"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("大小档×星期交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.33：导出按文件类型 × 季度交叉统计 CSV（每个大类 Q1~Q4 的文件数/总大小/类型内占比）。 */
    private fun exportCategoryQuarter() {
        asyncCall(JSONObject().put("cmd", "exportCategoryQuarter"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("类型×季度交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.33：导出按扩展名 × 季度交叉统计 CSV（每种扩展名 Q1~Q4 的文件数/总大小/扩展名内占比）。 */
    private fun exportExtQuarter() {
        asyncCall(JSONObject().put("cmd", "exportExtQuarter"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("扩展名×季度交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.33：导出按大小档 × 季度交叉统计 CSV（四个大小档 Q1~Q4 的文件数/总大小/大小档内占比）。 */
    private fun exportSizeQuarter() {
        asyncCall(JSONObject().put("cmd", "exportSizeQuarter"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("大小档×季度交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.35：导出按群聊 × 季度交叉统计 CSV（每个群聊 Q1~Q4 的文件数/总大小/群内占比）。 */
    private fun exportGroupQuarter() {
        asyncCall(JSONObject().put("cmd", "exportGroupQuarter"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("群聊×季度交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.35：导出按上传者 × 季度交叉统计 CSV（每位上传者 Q1~Q4 的文件数/总大小/上传者内占比）。 */
    private fun exportUploaderQuarter() {
        asyncCall(JSONObject().put("cmd", "exportUploaderQuarter"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("上传者×季度交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.35：导出按大小档 × 年份交叉统计 CSV（四个大小档各上传年份的文件数/总大小/大小档内占比）。 */
    private fun exportSizeYear() {
        asyncCall(JSONObject().put("cmd", "exportSizeYear"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("大小档×年份交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.37：导出按大小档 × 月份交叉统计 CSV（四个大小档各上传月份 yyyy-MM 的文件数/总大小/大小档内占比）。 */
    private fun exportSizeMonth() {
        asyncCall(JSONObject().put("cmd", "exportSizeMonth"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("大小档×月份交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.37：导出按星期 × 季度交叉统计 CSV（周一~周日 Q1~Q4 的文件数/总大小/星期内占比）。 */
    private fun exportWeekdayQuarter() {
        asyncCall(JSONObject().put("cmd", "exportWeekdayQuarter"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("星期×季度交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.37：导出按类型 × 扩展名交叉统计 CSV（每个大类下各扩展名的文件数/总大小/类型内占比）。 */
    private fun exportCategoryExt() {
        asyncCall(JSONObject().put("cmd", "exportCategoryExt"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("类型×扩展名交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.39：导出按类型 × 下载次数档交叉统计 CSV（每个大类按 6 个下载次数档的文件数/总大小/类型内占比）。 */
    private fun exportCategoryDownload() {
        asyncCall(JSONObject().put("cmd", "exportCategoryDownload"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("类型×下载次数档交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.39：导出按上传者 × 下载次数档交叉统计 CSV（每位上传者按 6 个下载次数档的文件数/总大小/上传者内占比）。 */
    private fun exportUploaderDownload() {
        asyncCall(JSONObject().put("cmd", "exportUploaderDownload"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("上传者×下载次数档交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.39：导出按上传时段 × 上传星期交叉统计 CSV（北京时间 0~23 点 × 周一~周日，文件数/总大小/时段内占比）。 */
    private fun exportHourWeekday() {
        asyncCall(JSONObject().put("cmd", "exportHourWeekday"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("上传时段×星期交叉统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.14：导出按下载次数分档统计 CSV（0次 / 1-5次 / 6-20次 / 21-50次 / 51-100次 / 101次以上）。 */
    private fun exportDownloadBands() {
        asyncCall(JSONObject().put("cmd", "exportDownloadBands"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("下载次数分档统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.5：导出当前筛选条件报告 TXT（按本次扫描实际使用的条件生成，0 条命中也能导）。 */
    private fun exportFilterReport() {
        asyncCall(JSONObject().put("cmd", "exportFilterReport"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("筛选条件报告已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.5.0：导出按文件夹统计 CSV（按 群 + 所在文件夹 归组）。 */
    private fun exportFolderStats() {
        asyncCall(JSONObject().put("cmd", "exportFolderStats"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("按文件夹统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.5.0：导出上传者×分类交叉统计 CSV。 */
    private fun exportUploaderCategory() {
        asyncCall(JSONObject().put("cmd", "exportUploaderCategory"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("上传者×分类统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.6.0：导出按文件类型（大类）统计 CSV。 */
    private fun exportCategoryStats() {
        asyncCall(JSONObject().put("cmd", "exportCategoryStats"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("按类型统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.0：导出按文件大小档统计 CSV（小于1MB / 1-10MB / 10-100MB / 100MB以上）。 */
    private fun exportSizeStats() {
        asyncCall(JSONObject().put("cmd", "exportSizeStats"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("按大小档统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.1：导出按上传星期统计 CSV。 */
    private fun exportWeekdayStats() {
        asyncCall(JSONObject().put("cmd", "exportWeekdayStats"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("按星期统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.1：导出按上传时段统计 CSV。 */
    private fun exportHourStats() {
        asyncCall(JSONObject().put("cmd", "exportHourStats"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("按时段统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.1：导出按上传年份统计 CSV。 */
    private fun exportYearStats() {
        asyncCall(JSONObject().put("cmd", "exportYearStats"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("按年份统计已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.7.1：导出最大文件 Top 50 CSV。 */
    private fun exportLargestFiles() {
        asyncCall(JSONObject().put("cmd", "exportLargestFiles"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) toast("最大文件 Top50 已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.4.4：重置上次扫描对比基准（下次扫描重新当作第一次扫描）。 */
    private fun resetBaseline() {
        asyncCall(JSONObject().put("cmd", "resetBaseline"), 4000) { r ->
            if (r != null && r.optBoolean("ok")) toast("已重置上次扫描对比基准（下次扫描重新作为首次扫描）")
            else toast("重置失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    private fun clearLedger() {
        asyncCall(JSONObject().put("cmd", "clearLedger"), 4000) { r ->
            if (r != null && r.optBoolean("ok")) toast("已清空 ${r.optInt("cleared")} 条已下载记录")
            else toast("操作失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    /** v1.4.0：清理残留的 .part 临时文件（停止/被杀进程留下的半成品）。 */
    private fun cleanParts() {
        asyncCall(JSONObject().put("cmd", "cleanParts"), 8000) { r ->
            if (r != null && r.optBoolean("ok")) {
                val n = r.optInt("count", 0)
                val bytes = r.optLong("bytes", 0L)
                toast(if (n == 0) "没有残留的 .part 临时文件" else "已清理 $n 个残留 .part 临时文件，释放 ${Formats.size(bytes)}")
            } else {
                toast("清理失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
            }
        }
    }

    // ---- 重试失败项 / 导出运行日志（v1.1.0） ----

    private fun retryFailed() {
        asyncCall(JSONObject().put("cmd", "retryFailed"), 6000) { r ->
            if (r == null) {
                toast("发送失败：连不上 QQ 进程")
                return@asyncCall
            }
            if (!r.optBoolean("ok")) {
                toast("不能重试：${r.optString("error")}")
                return@asyncCall
            }
            toast("开始重试失败项：补下 ${r.optInt("count")} 个文件")
            busy = true
            updateButtons()
            main.removeCallbacks(pollRunnable)
            main.postDelayed(pollRunnable, 250)
        }
    }

    private fun exportLogs() {
        asyncCall(JSONObject().put("cmd", "exportLogs"), 4000) { r ->
            if (r != null && r.optBoolean("ok")) toast("日志已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    // ---- 导出下载失败清单 CSV（v1.3.0：本机拼好 CSV 文本，交给 QQ 进程写到保存目录） ----

    private fun exportFailures() {
        if (lastDlErrors.isEmpty()) {
            toast("没有失败项可导出（最近一次下载失败数为 0）")
            return
        }
        val csv = FailureCsv.build(lastDlErrors, System.currentTimeMillis())
        asyncCall(JSONObject().put("cmd", "exportFailures").put("content", csv), 6000) { r ->
            if (r != null && r.optBoolean("ok")) toast("失败清单已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    // ---- 导出最近抓取记录 CSV（v1.2.0：本机拼好 CSV 文本，交给 QQ 进程写到保存目录） ----

    private fun exportHistory() {
        if (jobHistory.isEmpty()) {
            toast("还没有抓取记录可导出")
            return
        }
        val csv = JobHistoryCsv.build(jobHistory, System.currentTimeMillis())
        asyncCall(JSONObject().put("cmd", "exportHistory").put("content", csv), 6000) { r ->
            if (r != null && r.optBoolean("ok")) toast("抓取记录已导出：${r.optString("path")}")
            else toast("导出失败：${r?.optString("error") ?: "连不上 QQ 进程"}")
        }
    }

    // ============================== 状态轮询 ==============================

    private val pollRunnable: Runnable = Runnable { pollOnce() }

    private fun pollOnce() {
        if (destroyed) return
        pollExec {
            val st = ProtocolClient.call(JSONObject().put("cmd", "status"), 2500)
            main.post {
                if (!destroyed) {
                    renderStatus(st)
                    main.removeCallbacks(pollRunnable)
                    main.postDelayed(pollRunnable, if (busy) 800L else 2000L)
                }
            }
        }
    }

    private fun renderStatus(st: JSONObject?) {
        if (st == null) {
            connected = false
            busy = false
            lastScanReady = false
            tvConn.text = "● 未连接 QQ 进程"
            tvConn.setTextColor(getColor(R.color.danger_red))
            tvHint.text = "连不上：1) LSPosed 里启用本模块并只勾 QQ；2) 强行停止 QQ 后重新打开；3) 本模块必须装在同一台手机上。"
            updateButtons()
            return
        }
        if (!connected) {
            connected = true
            loadGroups()
        }
        val ver = st.optString("qqVersion")
        val uin = st.optString("uin")
        tvConn.text = "● 已连接 QQ $ver · 账号 ${if (uin.isBlank()) "未知" else uin} · 模块 v${st.optString("version")}"
        tvConn.setTextColor(getColor(R.color.ok_green))

        currentJobId = st.optLong("jobId", 0L)
        val state = st.optString("state")
        busy = state == "scanning" || state == "downloading"
        if (state != lastState) {
            lastState = state
            // v1.3.3：任务状态一变（开扫/扫描完/下载中/下载完/取消/出错）都让预览失效重拉：
            // 之前只在 scanning 清 key，下载完不会重拉，「只看还没下载」和〔已下载〕标记会停在旧结果
            previewKey = ""
            if (state == "scanning") {
                previewBaseKey = ""
                tvPreview.text = "扫描中，完成后显示命中预览…"
            } else if (state == "idle") {
                previewBaseKey = ""
            }
        }
        val scanNow = st.optJSONObject("scan")
        lastScanReady = state != "scanning" && state != "downloading" &&
            scanNow?.optString("state") == "done" && scanNow.optInt("matched") > 0
        updateButtons()

        renderScan(scanNow, state)
        renderDownload(st.optJSONObject("download"))
        recordJobIfNeeded(st, state)
        val logs = st.optJSONArray("logs")
        if (logs != null) {
            val list = ArrayList<String>()
            val start = maxOf(0, logs.length() - 40)
            for (i in start until logs.length()) list.add(logs.optString(i))
            tvLog.text = if (list.isEmpty()) "（暂无日志）" else list.joinToString("\n")
        }
        val err = st.optString("lastError")
        if (err.isNotEmpty() && state == "error") {
            tvHint.text = "上一次任务出错：$err"
        }
    }

    private fun renderScan(scan: JSONObject?, overall: String) {
        scan ?: return
        val sState = scan.optString("state")
        val folders = scan.optInt("folders")
        val queued = scan.optInt("foldersQueued")
        val files = scan.optInt("filesSeen")
        val matched = scan.optInt("matched")
        val matchedBytes = scan.optLong("matchedBytes")
        val folder = scan.optString("currentFolder")
        val elapsed = scan.optLong("elapsedMs")
        val groupsTotal = scan.optInt("groupsTotal", 0)
        val groupsDone = scan.optInt("groupsDone", 0)
        previewGroupsTotal = groupsTotal
        when (sState) {
            "running" -> {
                val head = if (groupsTotal > 1) {
                    val curName = scan.optString("groupName").ifBlank { scan.optString("groupCode") }
                    "多群扫描中… 已完成 $groupsDone / $groupsTotal 个群（正在扫：$curName）\n"
                } else ""
                tvScanSummary.text = "${head}已扫目录 $folders（队列 $queued）· 已读文件 $files · 命中 $matched（${Formats.size(matchedBytes)}）\n当前目录：${if (folder.isBlank()) "/" else folder}"
            }
            "done" -> {
                val sb = StringBuilder()
                if (groupsTotal > 1) {
                    sb.append("扫描完成（$groupsTotal 个群）：目录 $folders 个 · 文件 $files 个 · 命中 $matched 个（${Formats.size(matchedBytes)}）· 用时 ${"%.1f".format(elapsed / 1000.0)}s")
                    val gs = scan.optJSONArray("groupStats")
                    if (gs != null && gs.length() > 0) {
                        val parts = ArrayList<String>()
                        for (i in 0 until minOf(10, gs.length())) {
                            val o = gs.optJSONObject(i) ?: continue
                            parts.add("${o.optString("name").ifBlank { o.optString("code") }} ${o.optInt("matched")} 个")
                        }
                        sb.append("\n各群命中：").append(parts.joinToString(" · "))
                        if (gs.length() > 10) sb.append(" …共 ${gs.length()} 个群")
                    }
                } else {
                    sb.append("扫描完成：目录 $folders 个 · 文件 $files 个 · 命中 $matched 个（${Formats.size(matchedBytes)}）· 用时 ${"%.1f".format(elapsed / 1000.0)}s")
                }
                // v1.3.4：较上次成功扫描的新增 / 消失 / 大小变化
                val delta = scan.optJSONObject("delta")
                if (delta != null && delta.optBoolean("available")) {
                    sb.append("\n较上次扫描：新增 ").append(delta.optInt("added"))
                        .append(" · 消失 ").append(delta.optInt("removed"))
                        .append(" · 大小变化 ").append(delta.optInt("changed"))
                }
                val byType = scan.optJSONObject("byType")
                if (byType != null && byType.length() > 0) {
                    sb.append("\n分类：")
                    val parts = ArrayList<String>()
                    for (k in byType.keys()) {
                        val o = byType.optJSONObject(k) ?: continue
                        parts.add("${o.optString("label", k)} ${o.optInt("count")} 个（${Formats.size(o.optLong("bytes"))}）")
                    }
                    sb.append(parts.joinToString(" · "))
                }
                // v1.2.0：命中文件扩展名 Top
                val topExts = scan.optJSONArray("topExts")
                if (topExts != null && topExts.length() > 0) {
                    val parts = ArrayList<String>()
                    for (i in 0 until topExts.length()) {
                        val o = topExts.optJSONObject(i) ?: continue
                        parts.add("${o.optString("ext")} ${o.optInt("count")}")
                    }
                    if (parts.isNotEmpty()) sb.append("\n扩展名 Top：").append(parts.joinToString(" · "))
                }
                // v1.3.0：命中文件上传者 Top
                val topUploaders = scan.optJSONArray("topUploaders")
                if (topUploaders != null && topUploaders.length() > 0) {
                    val parts = ArrayList<String>()
                    for (i in 0 until topUploaders.length()) {
                        val o = topUploaders.optJSONObject(i) ?: continue
                        parts.add("${o.optString("name")} ${o.optInt("count")}")
                    }
                    if (parts.isNotEmpty()) sb.append("\n上传者 Top：").append(parts.joinToString(" · "))
                }
                // v1.4.9：最大文件 Top（按大小从大到小，最多 5 个）
                val topLargest = scan.optJSONArray("topLargest")
                if (topLargest != null && topLargest.length() > 0) {
                    val parts = ArrayList<String>()
                    for (i in 0 until topLargest.length()) {
                        val o = topLargest.optJSONObject(i) ?: continue
                        parts.add("${o.optString("name")}（${Formats.size(o.optLong("size"))}）")
                    }
                    if (parts.isNotEmpty()) sb.append("\n最大文件 Top：").append(parts.joinToString(" · "))
                }
                // v1.5.0：文件夹 Top（按 群 + 所在文件夹 归组计数，最多 5 个）
                val topFolders = scan.optJSONArray("topFolders")
                if (topFolders != null && topFolders.length() > 0) {
                    val parts = ArrayList<String>()
                    for (i in 0 until topFolders.length()) {
                        val o = topFolders.optJSONObject(i) ?: continue
                        val folder = o.optString("folder").ifEmpty { "/" }
                        // v1.5.1 修复：多群扫描时群名可能没解析出来，空群名回退成群号，避免看不出是哪个群
                        val gname = o.optString("groupName").ifBlank { o.optString("groupCode") }
                        parts.add(
                            if (groupsTotal > 1 && gname.isNotBlank()) "【$gname】$folder（${o.optInt("count")}）"
                            else "$folder（${o.optInt("count")}）",
                        )
                    }
                    if (parts.isNotEmpty()) sb.append("\n文件夹 Top：").append(parts.joinToString(" · "))
                }
                // v1.6.0：下载次数 Top（只统计下载次数 > 0 的命中文件，最多 5 个）
                val topDownloads = scan.optJSONArray("topDownloads")
                if (topDownloads != null && topDownloads.length() > 0) {
                    val parts = ArrayList<String>()
                    for (i in 0 until topDownloads.length()) {
                        val o = topDownloads.optJSONObject(i) ?: continue
                        val name = o.optString("name")
                        val times = o.optInt("downloadTimes")
                        val gname = o.optString("groupName").ifBlank { o.optString("groupCode") }
                        parts.add(
                            if (groupsTotal > 1 && gname.isNotBlank()) "【$gname】$name（$times 次）"
                            else "$name（$times 次）",
                        )
                    }
                    if (parts.isNotEmpty()) sb.append("\n热门文件 Top：").append(parts.joinToString(" · "))
                }
                // v1.4.6：重复文件统计（按文件名 / 按 MD5）+ 已下载/未下载数量
                if (matched > 0) {
                    val dup = scan.optJSONObject("duplicates")
                    if (dup != null) {
                        sb.append("\n重复文件：按文件名 ").append(dup.optInt("nameGroups")).append(" 组 / ")
                            .append(dup.optInt("nameFiles")).append(" 个 · 按 MD5 ")
                            .append(dup.optInt("md5Groups")).append(" 组 / ").append(dup.optInt("md5Files")).append(" 个")
                    }
                    if (scan.has("doneCount")) {
                        sb.append("\n下载状态：已下载 ").append(scan.optInt("doneCount"))
                            .append(" 个 · 未下载 ").append(scan.optInt("undoneCount")).append(" 个")
                    }
                }
                val errs = scan.optJSONArray("errors")
                if (errs != null && errs.length() > 0) {
                    val es = ArrayList<String>()
                    for (i in 0 until minOf(3, errs.length())) es.add(errs.optString(i))
                    sb.append("\n注意：").append(es.joinToString("；"))
                    if (errs.length() > 3) sb.append(" …共 ${errs.length()} 条")
                }
                tvScanSummary.text = sb.toString()
                // v1.3.3：baseKey 带任务号防两次统计完全相同的任务不刷新；预览 key 再带「只看还没下载」维度
                previewBaseKey = "$currentJobId:${scan.optString("groupCode")}:$groupsTotal:$matched:$matchedBytes:$folders:$files"
                val key = previewLoadKey(previewBaseKey, cbPreviewUndone.isChecked, cbPreviewDone.isChecked)
                if (key != previewKey) loadPreview(key)
                if (overall == "done" && (matched == 0)) tvPreview.text = "（没有符合条件的文件）"
            }
            "cancelled" -> {
                previewBaseKey = ""
                val extra = if (groupsTotal > 1) "（已完成 $groupsDone / $groupsTotal 个群）" else ""
                tvScanSummary.text = "扫描已取消：已扫目录 $folders · 已读文件 $files · 已命中 $matched$extra"
            }
            "error" -> {
                previewBaseKey = ""
                tvScanSummary.text = "扫描出错：${scan.optJSONArray("errors")?.optString(0) ?: "未知错误"}"
            }
            else -> {
                if (overall == "idle") tvScanSummary.text = "还没有开始扫描"
            }
        }
    }

    private fun renderDownload(d: JSONObject?) {
        d ?: return
        val dState = d.optString("state")
        val total = d.optInt("total")
        val done = d.optInt("done")
        val failed = d.optInt("failed")
        val skipped = d.optInt("skipped")
        val bytesTotal = d.optLong("bytesTotal")
        val bytesDone = d.optLong("bytesDone")
        val current = d.optJSONArray("current")
        val saveRoot = d.optString("saveRoot")
        val mode = d.optString("mode")

        when (dState) {
            "running" -> {
                val now = System.currentTimeMillis()
                if (speedLastAt == 0L) {
                    speedLastAt = now
                    speedLastBytes = bytesDone
                } else if (now - speedLastAt >= 700) {
                    val delta = bytesDone - speedLastBytes
                    val dt = now - speedLastAt
                    if (delta >= 0) speedBps = delta * 1000 / dt
                    speedLastAt = now
                    speedLastBytes = bytesDone
                }
                val cur = ArrayList<String>()
                if (current != null) for (i in 0 until current.length()) cur.add(current.optString(i))
                tvDl.text = "下载中：完成 $done / $total · 跳过 $skipped · 失败 $failed\n已下载 ${Formats.size(bytesDone)} / ${Formats.size(bytesTotal)} · 速度 ${Formats.size(speedBps)}/s\n正在下载：${cur.joinToString("、").ifEmpty { "…" }}"
                progressBar.progress = if (bytesTotal > 0) ((bytesDone * 1000) / bytesTotal).toInt().coerceIn(0, 1000)
                else if (total > 0) (((done + skipped + failed) * 1000) / total).coerceIn(0, 1000) else 0
            }
            "done" -> {
                tvDl.text = "下载完成：完成 $done · 跳过 $skipped · 失败 $failed\n保存位置：$saveRoot（$mode）"
                progressBar.progress = 1000
                speedLastAt = 0L
                speedLastBytes = 0L
            }
            "cancelled" -> {
                tvDl.text = "下载已取消：完成 $done · 跳过 $skipped · 失败 $failed"
                speedLastAt = 0L
                speedLastBytes = 0L
            }
            "error" -> {
                tvDl.text = "下载出错（完成 $done / $total）"
                speedLastAt = 0L
                speedLastBytes = 0L
            }
            else -> {
                if (d.optInt("total") == 0 && dState == "idle") {
                    // 保持上一次显示
                }
            }
        }
        val errs = d.optJSONArray("errors")
        // v1.7.2 修复：导出失败清单优先用 allErrors（全量），errors 只是最近 30 条（给界面展示）
        val allErrs = d.optJSONArray("allErrors") ?: errs
        // v1.3.0：记住最近一次下载的失败明细（导出失败清单用）
        if (dState != "idle") {
            val errList = ArrayList<String>()
            if (allErrs != null) for (i in 0 until allErrs.length()) errList.add(allErrs.optString(i))
            lastDlErrors = errList
        }
        if (errs != null && errs.length() > 0 && dState != "idle") {
            val sb = StringBuilder(tvDl.text)
            sb.append("\n失败明细（前 3 条）：")
            for (i in 0 until minOf(3, errs.length())) sb.append("\n· ").append(errs.optString(i))
            tvDl.text = sb.toString()
        }
    }

    /** v1.4.9：预览刷新 key（任务结果 + 只看未下载 + 预览搜索词）；v1.5.0 加预览排序；v1.6.0 加预览条数；v1.7.0 加只看已下载。 */
    private fun previewLoadKey(base: String, undone: Boolean, done: Boolean = false): String {
        val q = if (::etPreviewQuery.isInitialized) etPreviewQuery.text.toString().trim() else ""
        return "$base:undone=$undone:done=$done:q=$q:s=$previewSort:n=$previewLimit"
    }

    private fun loadPreview(key: String) {
        previewKey = key
        // v1.3.2：在主线程先取好「只看未下载」开关值，避免后台线程读写界面控件
        val onlyUndone = cbPreviewUndone.isChecked
        // v1.7.0：预览只看已下载（在主线程取好）
        val onlyDownloaded = cbPreviewDone.isChecked
        // v1.4.9：预览关键词筛选（在主线程取好）
        val query = if (::etPreviewQuery.isInitialized) etPreviewQuery.text.toString().trim() else ""
        // v1.5.0：预览排序（在主线程取好）
        val sort = previewSort
        // v1.6.0：预览最多显示条数（在主线程取好）
        val limit = previewLimit
        ioExec {
            val r = ProtocolClient.call(
                JSONObject().put("cmd", "matches").put("offset", 0).put("limit", limit)
                    .put("onlyUndone", onlyUndone).put("onlyDownloaded", onlyDownloaded)
                    .put("query", query).put("sort", sort),
                5000,
            )
            main.post {
                if (destroyed) return@post
                // v1.3.3：切开关/换任务后旧请求才回来时丢弃，别覆盖新预览
                if (previewKey != key) return@post
                if (r == null || !r.optBoolean("ok")) {
                    tvPreview.text = "预览加载失败"
                    return@post
                }
                val total = r.optInt("total")
                val arr = r.optJSONArray("items")
                if (arr == null || arr.length() == 0) {
                    tvPreview.text = when {
                        query.isNotEmpty() && onlyUndone -> "（没有符合当前搜索词且未下载的命中文件）"
                        query.isNotEmpty() && onlyDownloaded -> "（没有符合当前搜索词且已下载的命中文件）"
                        query.isNotEmpty() -> "（没有符合当前搜索词的命中文件）"
                        onlyUndone -> "（没有未下载的命中文件）"
                        onlyDownloaded -> "（没有已下载的命中文件）"
                        else -> "（没有命中文件）"
                    }
                    return@post
                }
                val sb = StringBuilder()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    sb.append(i + 1).append(". ")
                    // v1.2.0：本地已下载过的文件在预览里打标
                    if (o.optBoolean("done")) sb.append("〔已下载〕")
                    val grp = o.optString("group")
                    if (previewGroupsTotal > 1 && grp.isNotBlank()) sb.append("【").append(grp).append("】")
                    sb.append("[").append(o.optString("categoryLabel")).append("] ")
                    sb.append(o.optString("name")).append(" · ").append(Formats.size(o.optLong("size")))
                    sb.append(" · ").append(o.optString("folder").ifEmpty { "/" })
                    val uploader = o.optString("uploader")
                    if (uploader.isNotBlank()) sb.append(" · ").append(uploader)
                    sb.append('\n')
                }
                if (total > arr.length()) {
                    sb.append("…共 ").append(total).append(" 个，这里只预览前 ").append(arr.length()).append(" 个")
                }
                tvPreview.text = sb.toString()
            }
        }
    }

    private fun updateButtons() {
        if (!::btnScan.isInitialized) return
        val enabled = connected && !busy
        btnScan.isEnabled = enabled
        btnGrab.isEnabled = enabled
        btnStop.isEnabled = busy
        btnScan.alpha = if (enabled) 1f else 0.5f
        btnGrab.alpha = if (enabled) 1f else 0.5f
        if (::btnGrabLast.isInitialized) {
            val lastEnabled = enabled && lastScanReady
            btnGrabLast.isEnabled = lastEnabled
            btnGrabLast.alpha = if (lastEnabled) 1f else 0.5f
        }
        btnStop.alpha = if (busy) 1f else 0.5f
    }
}
