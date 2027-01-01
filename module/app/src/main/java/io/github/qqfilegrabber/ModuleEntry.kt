package io.github.qqfilegrabber

import android.app.Application
import android.content.Context
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

/**
 * LSPosed 入口：只作用于 QQ 主进程（com.tencent.mobileqq）。
 * 1. hook Application.attach(Context) —— 拿到 Application 后立刻初始化 HostEnv 并启动 127.0.0.1:38471 控制端口；
 * 2. 兜底线程：万一 attach 没命中，每 1.5s 用 AndroidAppHelper.currentApplication() 再试（最多 3 分钟）。
 */
class ModuleEntry : IXposedHookLoadPackage {

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName != HostEnv.PKG_QQ) return
        val proc = lpparam.processName
        if (!proc.isNullOrBlank() && proc != lpparam.packageName) return // 只在主进程

        runCatching {
            XposedHelpers.findAndHookMethod(
                Application::class.java,
                "attach",
                Context::class.java,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val ctx = param.args[0] as? Context ?: return
                        runCatching { HostEnv.init(lpparam.classLoader, ctx) }
                    }
                },
            )
        }.onFailure {
            GrabLog.w("Application.attach hook 失败：${it.javaClass.simpleName} ${it.message}")
        }

        Thread({
            for (i in 0 until 120) {
                try {
                    val ctx = runCatching {
                        val cls = Class.forName("android.app.AndroidAppHelper")
                        cls.getMethod("currentApplication").invoke(null) as? Context
                    }.getOrNull()
                    if (ctx != null) {
                        HostEnv.init(lpparam.classLoader, ctx)
                        return@Thread
                    }
                    Thread.sleep(1500)
                } catch (_: Throwable) {
                }
            }
        }, "qqgrab-boot").apply { isDaemon = true }.start()
    }
}
