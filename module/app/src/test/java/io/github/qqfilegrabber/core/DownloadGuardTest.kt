package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadGuardTest {

    @Test
    fun bothSwitchesOff_alwaysAllowed() {
        assertNull(DownloadGuard.blockReason(false, false, isWifi = false, isCharging = false))
        assertNull(DownloadGuard.blockReason(false, false, isWifi = true, isCharging = true))
    }

    @Test
    fun wifiOnly_blocksOnMobileData_andAllowsOnWifiOrEthernet() {
        val blocked = DownloadGuard.blockReason(wifiOnly = true, chargeOnly = false, isWifi = false, isCharging = true)
        assertNotNull(blocked)
        assertTrue(blocked!!.contains("Wi-Fi"))
        assertTrue(blocked.contains("中止下载"))
        assertNull(DownloadGuard.blockReason(wifiOnly = true, chargeOnly = false, isWifi = true, isCharging = false))
    }

    @Test
    fun chargeOnly_blocksWhenNotCharging() {
        val blocked = DownloadGuard.blockReason(wifiOnly = false, chargeOnly = true, isWifi = true, isCharging = false)
        assertNotNull(blocked)
        assertTrue(blocked!!.contains("充电"))
        assertNull(DownloadGuard.blockReason(wifiOnly = false, chargeOnly = true, isWifi = false, isCharging = true))
    }

    @Test
    fun bothSwitches_requireBothConditions_andListEveryMissingReason() {
        val bothBad = DownloadGuard.blockReason(wifiOnly = true, chargeOnly = true, isWifi = false, isCharging = false)
        assertNotNull(bothBad)
        assertTrue(bothBad!!.contains("Wi-Fi"))
        assertTrue(bothBad.contains("充电"))
        val onlyWifi = DownloadGuard.blockReason(wifiOnly = true, chargeOnly = true, isWifi = true, isCharging = false)
        assertEquals("下载条件不满足（当前没有在充电），已按设置中止下载", onlyWifi)
        assertNull(DownloadGuard.blockReason(wifiOnly = true, chargeOnly = true, isWifi = true, isCharging = true))
    }
}
