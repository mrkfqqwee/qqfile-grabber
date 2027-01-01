package io.github.qqfilegrabber.core

/**
 * 下载前置条件检查（v1.4.0 仅 Wi-Fi / 仅充电时下载）：纯逻辑，方便单测。
 * 界面/控制器负责读取系统的网络与充电状态，这里只根据布尔值给出「能不能下 / 为什么不能下」。
 */
object DownloadGuard {
    /**
     * 两个开关都没开 → 永远允许（返回 null）。
     * 有开关开启但不满足条件 → 返回一条可直接展示/写入日志的中文原因；都满足 → null。
     */
    fun blockReason(wifiOnly: Boolean, chargeOnly: Boolean, isWifi: Boolean, isCharging: Boolean): String? {
        if (!wifiOnly && !chargeOnly) return null
        val reasons = ArrayList<String>()
        if (wifiOnly && !isWifi) reasons.add("当前不是 Wi-Fi 网络")
        if (chargeOnly && !isCharging) reasons.add("当前没有在充电")
        if (reasons.isEmpty()) return null
        return "下载条件不满足（${reasons.joinToString("，")}），已按设置中止下载"
    }
}
