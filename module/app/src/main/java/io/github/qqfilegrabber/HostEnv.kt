package io.github.qqfilegrabber

import android.content.Context
import android.os.Build
import android.os.Environment
import java.io.File

/**
 * 宿主环境：QQ 进程的 ClassLoader / Context / AppRuntime / 版本信息。
 * 全部反射探测，不直接依赖 QQ 的任何类（QQ 版本升级时只影响功能，不会让模块加载崩）。
 */
object HostEnv {
    const val PKG_QQ = "com.tencent.mobileqq"

    @Volatile
    var classLoader: ClassLoader? = null
        private set
    @Volatile
    var appContext: Context? = null
        private set
    @Volatile
    var packageName: String = ""
        private set

    @Volatile
    private var cachedRuntime: Any? = null
    @Volatile
    private var cachedKernel: Any? = null

    @Synchronized
    fun init(cl: ClassLoader, ctx: Context) {
        val first = classLoader == null
        if (classLoader == null) classLoader = cl
        if (appContext == null) appContext = ctx.applicationContext ?: ctx
        if (packageName.isBlank()) packageName = runCatching { ctx.packageName }.getOrDefault(PKG_QQ)
        runCatching { GrabLog.attachFile(File(ctx.filesDir, "qqfilegrab.log")) }
        if (first) GrabLog.i("HostEnv init: pkg=$packageName cl=${cl.javaClass.name}")
        GrabServer.ensureStarted()
    }

    fun runtime(): Any? {
        cachedRuntime?.let { return it }
        val r = runCatching { probeRuntime() }.getOrNull()
        if (r != null) cachedRuntime = r
        return r
    }

    private fun currentApplicationCompat(): Context? {
        appContext?.let { return it }
        return runCatching {
            val cls = Class.forName("android.app.AndroidAppHelper")
            cls.getMethod("currentApplication").invoke(null) as? Context
        }.getOrNull()
    }

    private fun probeRuntime(): Any? {
        val cl = classLoader ?: return null
        // 1) mqq.app.MobileQQ 静态实例
        val mqqCls = ReflectUtil.findClass("mqq.app.MobileQQ", cl)
        if (mqqCls != null) {
            val holders = ArrayList<Any>()
            for (n in listOf("sMobileQQ", "mMobileQQ", "sInstance", "INSTANCE")) {
                ReflectUtil.field(null, mqqCls, n)?.let { holders.add(it) }
            }
            for (n in listOf("getMobileQQ", "getInstance", "peekMobileQQ")) {
                ReflectUtil.staticMethodResult(mqqCls, n)?.let { holders.add(it) }
            }
            for (h in holders) {
                for (n in listOf("peekAppRuntime", "getRuntime", "getAppRuntime", "getCurrentRuntime", "appRuntime")) {
                    val v = ReflectUtil.callNoArg(h, n)
                    if (looksLikeRuntime(v)) return v
                }
                findRuntimeInFields(h)?.let { return it }
            }
        }
        // 2) Application（AndroidAppHelper / 当前 Context）
        val app = currentApplicationCompat()
        if (app != null) {
            for (n in listOf("peekAppRuntime", "getRuntime", "getAppRuntime", "getCurrentRuntime")) {
                val v = ReflectUtil.callNoArg(app, n)
                if (looksLikeRuntime(v)) return v
            }
            findRuntimeInFields(app)?.let { return it }
        }
        // 3) ActivityThread.currentApplication()
        val at = ReflectUtil.findClass("android.app.ActivityThread", cl)
        if (at != null) {
            val cur = ReflectUtil.staticMethodResult(at, "currentApplication")
            if (cur != null && cur !== app) {
                for (n in listOf("peekAppRuntime", "getRuntime", "getAppRuntime")) {
                    val v = ReflectUtil.callNoArg(cur, n)
                    if (looksLikeRuntime(v)) return v
                }
                findRuntimeInFields(cur)?.let { return it }
            }
        }
        return null
    }

    private fun findRuntimeInFields(owner: Any): Any? {
        var c: Class<*>? = owner.javaClass
        var guard = 0
        while (c != null && guard++ < 16) {
            val n = c!!.name
            if (!n.startsWith("android.") && !n.startsWith("java.") && !n.startsWith("kotlin.")) {
                val fields = runCatching { c.declaredFields }.getOrDefault(emptyArray())
                for (f in fields) {
                    val nameHit = f.name.contains("runtime", true) || f.name.contains("appinterface", true)
                    val typeHit = f.type.name.contains("AppRuntime") || f.type.name.endsWith("QQAppInterface")
                    if (!nameHit && !typeHit) continue
                    val v = runCatching {
                        f.isAccessible = true
                        f.get(if (java.lang.reflect.Modifier.isStatic(f.modifiers)) null else owner)
                    }.getOrNull()
                    if (looksLikeRuntime(v)) return v
                }
            }
            c = c.superclass
        }
        return null
    }

    fun looksLikeRuntime(o: Any?): Boolean {
        if (o == null) return false
        if (o.javaClass.name == "java.lang.Runtime") return false
        var c: Class<*>? = o.javaClass
        while (c != null) {
            val n = c!!.name
            if (n == "mqq.app.AppRuntime" || n.endsWith(".AppRuntime") || n.endsWith("QQAppInterface")) return true
            c = c.superclass
        }
        return hasMethod(o.javaClass, "getRuntimeService", 2)
    }

    private fun hasMethod(c: Class<*>, name: String, count: Int): Boolean {
        var cc: Class<*>? = c
        while (cc != null) {
            if (runCatching { cc!!.declaredMethods.any { it.name == name && it.parameterCount == count } }.getOrDefault(false)) return true
            cc = cc.superclass
        }
        return false
    }

    /** AppRuntime.getRuntimeService(Class, String)；process 传 "" 表示当前进程，内核服务常用 "all"。 */
    fun runtimeService(className: String, process: String = ""): Any? {
        val rt = runtime() ?: return null
        val cl = classLoader ?: return null
        val cls = ReflectUtil.findClass(className, cl) ?: return null
        var c: Class<*>? = rt.javaClass
        while (c != null) {
            val m = runCatching {
                c!!.declaredMethods.firstOrNull {
                    it.name == "getRuntimeService" && it.parameterCount == 2 && it.parameterTypes[0] == Class::class.java
                }
            }.getOrNull()
            if (m != null) {
                val r = runCatching {
                    m.isAccessible = true
                    m.invoke(rt, cls, process)
                }
                if (r.isSuccess) return r.getOrNull()
            }
            c = c.superclass
        }
        return null
    }

    fun kernelService(): Any? {
        cachedKernel?.let { return it }
        val k = runtimeService("com.tencent.qqnt.kernel.api.IKernelService", "all")
        if (k != null) cachedKernel = k
        return k
    }

    fun qqVersionName(): String {
        val ctx = appContext ?: return ""
        return runCatching { ctx.packageManager.getPackageInfo(PKG_QQ, 0).versionName ?: "" }.getOrDefault("")
    }

    fun qqVersionCode(): Long {
        val ctx = appContext ?: return 0L
        return runCatching {
            val pkg = ctx.packageManager.getPackageInfo(PKG_QQ, 0)
            if (Build.VERSION.SDK_INT >= 28) pkg.longVersionCode else @Suppress("DEPRECATION") pkg.versionCode.toLong()
        }.getOrDefault(0L)
    }

    fun currentUin(): String {
        val rt = runtime() ?: return ""
        return (ReflectUtil.callNoArg(rt, "getCurrentUin") as? String)
            ?: (ReflectUtil.callNoArg(rt, "getAccount") as? String)
            ?: ""
    }

    @Suppress("DEPRECATION")
    fun saveRoot(): File =
        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "QQ群文件抓取器")
}
