package io.github.qqfilegrabber.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 命中文件 HTML 报告（v1.4.2）：
 * 把一次扫描的命中列表生成一个完全离线的网页（内联 CSS/JS，不依赖外网）：
 * - 顶部汇总：命中数、总大小、涉及群数、上传者数、生成时间
 * - 可按 9 列点击排序的表格（数值列按数值排，文本列按本地化字符串排）
 * - 一个搜索框 + 类型下拉，边输边过滤（文件名 / 群名 / 上传者 / 目录 / 类型）
 * 所有来自群文件的文字都做 HTML 转义，防止文件名里的 `<script>` 之类注入页面。
 */
object HtmlReport {

    /** HTML 转义（& < > " '）；属性值和单元格文字都先过这里。 */
    fun escapeHtml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    fun build(matches: List<MatchEntry>, nowSec: Long = System.currentTimeMillis() / 1000L): String {
        val totalBytes = matches.sumOf { it.size.coerceAtLeast(0L) }
        val groupKeys = matches.map { it.groupCode to it.groupName.trim() }.distinct()
        val uploaders = matches.map { it.uploader.trim() }.filter { it.isNotEmpty() }.distinct()
        val generated = runCatching {
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(nowSec.coerceAtLeast(0L) * 1000L))
        }.getOrDefault("-")
        val typeCounts = matches.groupingBy { it.category }.eachCount()

        val sb = StringBuilder(64 * 1024)
        sb.append("<!DOCTYPE html>\n<html lang=\"zh-CN\">\n<head>\n<meta charset=\"utf-8\">\n")
        sb.append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n")
        sb.append("<title>QQ群文件抓取器 · 命中文件报告</title>\n")
        sb.append("<style>\n")
        sb.append(":root{--bg:#f4f6fb;--card:#fff;--line:#e3e8f0;--text:#1b2230;--sub:#667085;--brand:#2563eb;}")
        sb.append("\n*{box-sizing:border-box}body{margin:0;padding:16px;background:var(--bg);color:var(--text);font:14px/1.5 -apple-system,BlinkMacSystemFont,'Segoe UI','PingFang SC','Microsoft YaHei',sans-serif}")
        sb.append("\nh1{font-size:20px;margin:0 0 4px}.sub{color:var(--sub);font-size:12px;margin-bottom:12px}")
        sb.append("\n.cards{display:flex;flex-wrap:wrap;gap:10px;margin-bottom:12px}")
        sb.append("\n.card{background:var(--card);border:1px solid var(--line);border-radius:10px;padding:10px 14px;min-width:120px}")
        sb.append("\n.card b{display:block;font-size:18px;color:var(--brand)}.card span{font-size:12px;color:var(--sub)}")
        sb.append("\n.tools{display:flex;flex-wrap:wrap;gap:8px;margin-bottom:10px;align-items:center}")
        sb.append("\ninput,select{padding:8px 10px;border:1px solid var(--line);border-radius:8px;background:#fff;font-size:13px;color:var(--text)}")
        sb.append("\ninput{flex:1;min-width:180px}.count{font-size:12px;color:var(--sub)}")
        sb.append("\n.wrap{overflow:auto;background:var(--card);border:1px solid var(--line);border-radius:10px}")
        sb.append("\ntable{border-collapse:collapse;width:100%;min-width:980px;font-size:13px}")
        sb.append("\nth,td{padding:8px 10px;border-bottom:1px solid var(--line);text-align:left;vertical-align:top;word-break:break-all}")
        sb.append("\nth{background:#f8fafc;position:sticky;top:0;cursor:pointer;white-space:nowrap;user-select:none}")
        sb.append("\nth:hover{color:var(--brand)}tbody tr:hover{background:#f5f9ff}")
        sb.append("\ntd.num{text-align:right;white-space:nowrap}.tag{display:inline-block;padding:1px 7px;border-radius:9px;background:#e8f0fe;color:var(--brand);font-size:12px;white-space:nowrap}")
        sb.append("\n.empty{padding:28px;text-align:center;color:var(--sub);background:var(--card);border:1px solid var(--line);border-radius:10px}")
        sb.append("\n</style>\n</head>\n<body>\n")
        sb.append("<h1>QQ群文件抓取器 · 命中文件报告</h1>\n")
        sb.append("<div class=\"sub\">生成时间：").append(escapeHtml(generated)).append(" · 离线单文件，可直接用浏览器打开</div>\n")
        sb.append("<div class=\"cards\">\n")
        sb.append("<div class=\"card\"><b>").append(matches.size).append("</b><span>命中文件（个）</span></div>\n")
        sb.append("<div class=\"card\"><b>").append(escapeHtml(Formats.size(totalBytes))).append("</b><span>总大小</span></div>\n")
        sb.append("<div class=\"card\"><b>").append(groupKeys.size).append("</b><span>涉及群聊（个）</span></div>\n")
        sb.append("<div class=\"card\"><b>").append(uploaders.size).append("</b><span>上传者（人）</span></div>\n")
        sb.append("</div>\n")

        if (matches.isEmpty()) {
            sb.append("<div class=\"empty\">没有命中文件</div>\n")
            sb.append("</body>\n</html>\n")
            return sb.toString()
        }

        sb.append("<div class=\"tools\">\n")
        sb.append("<input id=\"q\" type=\"search\" placeholder=\"搜索文件名 / 群名 / 上传者 / 目录 / 类型…\">\n")
        sb.append("<select id=\"ft\"><option value=\"\">全部类型（").append(matches.size).append("）</option>\n")
        for (cat in FileCategory.values()) {
            val n = typeCounts[cat] ?: 0
            if (n > 0) {
                sb.append("<option value=\"").append(escapeHtml(cat.key)).append("\">")
                    .append(escapeHtml(cat.label)).append("（").append(n).append("）</option>\n")
            }
        }
        sb.append("</select>\n")
        sb.append("<span class=\"count\">当前显示 <b id=\"shown\">").append(matches.size).append("</b> / ").append(matches.size).append(" 个（点表头可排序）</span>\n")
        sb.append("</div>\n")
        sb.append("<div class=\"wrap\">\n<table id=\"tbl\">\n<thead><tr>\n")
        sb.append("<th data-k=\"idx\">#</th>\n")
        sb.append("<th data-k=\"group\">群聊</th>\n")
        sb.append("<th data-k=\"name\">文件名</th>\n")
        sb.append("<th data-k=\"type\">类型</th>\n")
        sb.append("<th data-k=\"size\">大小</th>\n")
        sb.append("<th data-k=\"uploader\">上传者</th>\n")
        sb.append("<th data-k=\"time\">上传时间</th>\n")
        sb.append("<th data-k=\"folder\">所在目录</th>\n")
        sb.append("<th data-k=\"downloads\">下载次数</th>\n")
        sb.append("</tr></thead>\n<tbody>\n")
        for ((i, m) in matches.withIndex()) {
            val groupText = when {
                m.groupName.isNotBlank() && m.groupCode > 0L -> "${m.groupName.trim()}（${m.groupCode}）"
                m.groupName.isNotBlank() -> m.groupName.trim()
                m.groupCode > 0L -> m.groupCode.toString()
                else -> ""
            }
            val folderText = m.folderPath.ifEmpty { "/" }
            val searchText = listOf(m.name, groupText, m.uploader, folderText, m.category.label)
                .joinToString(" ").lowercase(Locale.ROOT)
            sb.append("<tr data-row=\"1\"")
            sb.append(" data-idx=\"").append(i + 1).append("\"")
            sb.append(" data-name=\"").append(escapeHtml(m.name.lowercase(Locale.ROOT))).append("\"")
            sb.append(" data-group=\"").append(escapeHtml(groupText.lowercase(Locale.ROOT))).append("\"")
            sb.append(" data-type=\"").append(escapeHtml(m.category.label)).append("\"")
            sb.append(" data-typekey=\"").append(escapeHtml(m.category.key)).append("\"")
            sb.append(" data-size=\"").append(m.size.coerceAtLeast(0L)).append("\"")
            sb.append(" data-uploader=\"").append(escapeHtml(m.uploader.trim().lowercase(Locale.ROOT))).append("\"")
            sb.append(" data-time=\"").append(m.uploadTimeSec.coerceAtLeast(0L)).append("\"")
            sb.append(" data-folder=\"").append(escapeHtml(folderText.lowercase(Locale.ROOT))).append("\"")
            sb.append(" data-downloads=\"").append(m.downloadTimes.coerceAtLeast(0)).append("\"")
            sb.append(" data-search=\"").append(escapeHtml(searchText)).append("\"")
            sb.append(">\n")
            sb.append("<td class=\"num\">").append(i + 1).append("</td>")
            sb.append("<td>").append(escapeHtml(groupText.ifEmpty { "-" })).append("</td>")
            sb.append("<td>").append(escapeHtml(m.name)).append("</td>")
            sb.append("<td><span class=\"tag\">").append(escapeHtml(m.category.label)).append("</span></td>")
            sb.append("<td class=\"num\" title=\"").append(m.size.coerceAtLeast(0L)).append(" 字节\">").append(escapeHtml(Formats.size(m.size))).append("</td>")
            sb.append("<td>").append(escapeHtml(m.uploader.trim().ifEmpty { "-" })).append("</td>")
            sb.append("<td>").append(escapeHtml(Formats.time(m.uploadTimeSec))).append("</td>")
            sb.append("<td>").append(escapeHtml(folderText)).append("</td>")
            sb.append("<td class=\"num\">").append(m.downloadTimes.coerceAtLeast(0)).append("</td>")
            sb.append("</tr>\n")
        }
        sb.append("</tbody>\n</table>\n</div>\n")
        sb.append("<script>\n")
        sb.append("(function(){\n")
        sb.append("  var q=document.getElementById('q'),ft=document.getElementById('ft'),shown=document.getElementById('shown');\n")
        sb.append("  var tb=document.querySelector('#tbl tbody');\n")
        sb.append("  var rows=Array.prototype.slice.call(tb.querySelectorAll('tr[data-row]'));\n")
        sb.append("  function applyFilter(){\n")
        sb.append("    var s=(q.value||'').trim().toLowerCase(),t=ft.value||'',n=0;\n")
        sb.append("    rows.forEach(function(r){\n")
        sb.append("      var ok=(!s||r.dataset.search.indexOf(s)>=0)&&(!t||r.dataset.typekey===t);\n")
        sb.append("      r.style.display=ok?'':'none';\n")
        sb.append("      if(ok)n++;\n")
        sb.append("    });\n")
        sb.append("    shown.textContent=String(n);\n")
        sb.append("  }\n")
        sb.append("  q.addEventListener('input',applyFilter);\n")
        sb.append("  ft.addEventListener('change',applyFilter);\n")
        sb.append("  var asc={};\n")
        sb.append("  Array.prototype.forEach.call(document.querySelectorAll('#tbl th[data-k]'),function(th){\n")
        sb.append("    th.addEventListener('click',function(){\n")
        sb.append("      var k=th.dataset.k,dir=asc[k]?-1:1,numeric=(k==='idx'||k==='size'||k==='time'||k==='downloads');\n")
        sb.append("      asc[k]=!asc[k];\n")
        sb.append("      rows.sort(function(a,b){\n")
        sb.append("        var va=a.dataset[k]||'',vb=b.dataset[k]||'';\n")
        sb.append("        if(numeric){va=Number(va)||0;vb=Number(vb)||0;return (va-vb)*dir;}\n")
        sb.append("        return va.localeCompare(vb,'zh')*dir;\n")
        sb.append("      });\n")
        sb.append("      rows.forEach(function(r){tb.appendChild(r);});\n")
        sb.append("    });\n")
        sb.append("  });\n")
        sb.append("})();\n")
        sb.append("</script>\n</body>\n</html>\n")
        return sb.toString()
    }
}
