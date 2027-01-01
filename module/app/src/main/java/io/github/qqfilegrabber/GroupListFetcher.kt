package io.github.qqfilegrabber

import io.github.qqfilegrabber.core.GroupInfo
import java.lang.reflect.Proxy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * 群列表获取（三级回退，均不直接依赖 QQ 类）：
 * 1. `ITroopListRepoApi.getSortedJoinedValidTroopInfoFromCache()`（QRoute 取接口，QQ 9.2.5/9.3.95 实测）
 * 2. 内核 `IKernelGroupService.getGroupList(false, cb)` + `IKernelGroupListener.onGroupListUpdate`
 * 3. 最近会话 `IKernelRecentContactService.getRecentContactListSync()`（chatType==2 的群）
 * 再加手动输入群号兜底（界面输入，resolveGroupName 查群名）。
 */
class GroupListFetcher {

    data class Result(val groups: List<GroupInfo>, val source: String)

    fun fetch(): Result? {
        val repo = runCatching { fromTroopListRepo() }.getOrElse { emptyList() }
        if (repo.isNotEmpty()) {
            GrabLog.i("groups: ITroopListRepoApi 内存缓存命中 ${repo.size} 个群")
            return Result(repo, "trooplist")
        }
        val kernel = runCatching { fromKernelGroupList() }.getOrElse { emptyList() }
        if (kernel.isNotEmpty()) {
            GrabLog.i("groups: 内核 getGroupList 返回 ${kernel.size} 个群")
            return Result(kernel, "kernel")
        }
        val recent = runCatching { fromRecentContacts() }.getOrElse { emptyList() }
        if (recent.isNotEmpty()) {
            GrabLog.i("groups: 最近会话里找到 ${recent.size} 个群")
            return Result(recent, "recent")
        }
        GrabLog.w("groups: 三种群列表通道都没拿到数据")
        return null
    }

    // ---------- 1) ITroopListRepoApi ----------

    private fun fromTroopListRepo(): List<GroupInfo> {
        val cl = HostEnv.classLoader ?: return emptyList()
        val qroute = ReflectUtil.findClass("com.tencent.mobileqq.qroute.QRoute", cl) ?: return emptyList()
        val iface = ReflectUtil.findClass("com.tencent.qqnt.troop.ITroopListRepoApi", cl) ?: return emptyList()
        val api = ReflectUtil.staticMethodResult(qroute, "api", iface) ?: return emptyList()
        val list = (ReflectUtil.callNoArg(api, "getSortedJoinedValidTroopInfoFromCache") as? List<*>) ?: return emptyList()
        return list.mapNotNull { info -> info?.let { troopToGroup(it) } }.distinctBy { it.code }
    }

    private fun troopToGroup(info: Any): GroupInfo? {
        val codeStr = (ReflectUtil.field(info, info.javaClass, "troopuin") as? String)
            ?: (ReflectUtil.prop(info, "troopuin") as? String) ?: return null
        val code = codeStr.trim().toLongOrNull() ?: return null
        val nameFromNt = ReflectUtil.field(info, info.javaClass, "troopNameFromNT") as? String
        val name = ReflectUtil.field(info, info.javaClass, "troopname") as? String
        val remark = ReflectUtil.field(info, info.javaClass, "troopRemark") as? String
        val memberCount = (ReflectUtil.field(info, info.javaClass, "wMemberNum") as? Number)?.toInt() ?: 0
        val display = nameFromNt?.takeIf { it.isNotBlank() } ?: name.orEmpty()
        return GroupInfo(code = code, name = display, remark = remark.orEmpty(), memberCount = memberCount)
    }

    // ---------- 2) 内核 getGroupList ----------

    private fun fromKernelGroupList(): List<GroupInfo> {
        val cl = HostEnv.classLoader ?: return emptyList()
        val kernel = HostEnv.kernelService() ?: return emptyList()
        val session = ReflectUtil.callNoArg(kernel, "getWrapperSession") ?: kernel
        val groupService = ReflectUtil.callNoArg(session, "getGroupService")
            ?: ReflectUtil.callNoArg(kernel, "getGroupService") ?: return emptyList()
        val listenerIface = ReflectUtil.findClass("com.tencent.qqnt.kernel.nativeinterface.IKernelGroupListener", cl) ?: return emptyList()
        val cbIface = ReflectUtil.findClass("com.tencent.qqnt.kernel.nativeinterface.IOperateCallback", cl) ?: return emptyList()

        val latch = CountDownLatch(1)
        val holder = arrayOfNulls<List<Any>>(1)
        val listener = Proxy.newProxyInstance(cl, arrayOf(listenerIface)) { proxy, method, args ->
            when (method.name) {
                "onGroupListUpdate" -> {
                    val raw = args?.firstOrNull { it is List<*> } as? List<*>
                    if (raw != null && raw.isNotEmpty()) {
                        holder[0] = raw.filterNotNull()
                        latch.countDown()
                    }
                    defaultReturn(method.returnType)
                }
                else -> proxyResult(proxy, method, args, defaultReturn(method.returnType))
            }
        }
        val listenerId = (ReflectUtil.call(groupService, "addKernelGroupListener", listener) as? Number)?.toLong() ?: return emptyList()
        val opCallback = Proxy.newProxyInstance(cl, arrayOf(cbIface)) { proxy, method, args ->
            when (method.name) {
                "onResult" -> {
                    val code = (args?.getOrNull(0) as? Number)?.toInt() ?: -1
                    GrabLog.i("groups: kernel getGroupList 回调 code=$code msg=${args?.getOrNull(1)}")
                    if (code != 0) latch.countDown()
                    defaultReturn(method.returnType)
                }
                else -> proxyResult(proxy, method, args, defaultReturn(method.returnType))
            }
        }
        try {
            ReflectUtil.call(groupService, "getGroupList", false, opCallback)
            latch.await(8, TimeUnit.SECONDS)
        } finally {
            runCatching { ReflectUtil.call(groupService, "removeKernelGroupListener", listenerId) }
        }
        val raw = holder[0] ?: return emptyList()
        return raw.mapNotNull { item -> groupSimpleToGroup(item) }.distinctBy { it.code }
    }

    private fun groupSimpleToGroup(item: Any): GroupInfo? {
        val code = (ReflectUtil.callNoArg(item, "getGroupCode") as? Number)?.toLong() ?: return null
        if (code <= 0L) return null
        val status = ReflectUtil.callNoArg(item, "getGroupStatus")?.toString().orEmpty()
        if (status == "KDELETE") return null
        val name = reflectString(item, "getGroupName")
        val remark = reflectString(item, "getRemarkName")
        val memberCount = (ReflectUtil.callNoArg(item, "getMemberCount") as? Number)?.toInt() ?: 0
        return GroupInfo(code = code, name = name, remark = remark, memberCount = memberCount)
    }

    // ---------- 3) 最近会话 ----------

    private fun fromRecentContacts(): List<GroupInfo> {
        val kernel = HostEnv.kernelService() ?: return emptyList()
        val session = ReflectUtil.callNoArg(kernel, "getWrapperSession")
        val svc = session?.let { ReflectUtil.callNoArg(it, "getRecentContactService") }
            ?: ReflectUtil.callNoArg(kernel, "getRecentContactService") ?: return emptyList()
        var list = snapshotList(ReflectUtil.callNoArg(svc, "getRecentContactListSync"))
        if (list.isEmpty()) list = snapshotList(ReflectUtil.call(svc, "getRecentContactListSyncLimit", 300))
        val out = ArrayList<GroupInfo>()
        for (info in list) {
            if (info == null) continue
            val chatType = (ReflectUtil.callNoArg(info, "getChatType") as? Number)?.toInt() ?: 0
            if (chatType != 2) continue
            val peerUin = (ReflectUtil.callNoArg(info, "getPeerUin") as? Number)?.toLong() ?: 0L
            if (peerUin <= 0L) continue
            val name = reflectString(info, "getPeerName")
            val remark = reflectString(info, "getRemark")
            out.add(GroupInfo(code = peerUin, name = name, remark = remark))
        }
        return out.distinctBy { it.code }
    }

    private fun snapshotList(snapshot: Any?): List<Any?> {
        snapshot ?: return emptyList()
        val sorted = ReflectUtil.callNoArg(snapshot, "getSortedContactList") as? List<*>
        if (sorted != null) return sorted
        val changed = ReflectUtil.callNoArg(snapshot, "getChangedList") as? List<*>
        return changed.orEmpty()
    }

    // ---------- 手动群号查群名 ----------

    fun resolveGroupName(code: Long): String {
        val svc = HostEnv.runtimeService("com.tencent.mobileqq.troop.api.ITroopInfoService", "") ?: return ""
        val id = code.toString()
        val direct = ReflectUtil.call(svc, "getTroopNameByID", id) as? String
        if (!direct.isNullOrBlank()) return direct
        val info = ReflectUtil.call(svc, "getTroopInfo", id) ?: return ""
        val fromNt = ReflectUtil.field(info, info.javaClass, "troopNameFromNT") as? String
        val legacy = ReflectUtil.field(info, info.javaClass, "troopname") as? String
        return fromNt?.takeIf { it.isNotBlank() } ?: legacy.orEmpty()
    }

    private fun reflectString(owner: Any, method: String): String =
        (ReflectUtil.callNoArg(owner, method) as? String) ?: (ReflectUtil.callNoArg(owner, method)?.toString() ?: "")

    /** 让动态代理的 toString/hashCode/equals 正常返回，避免宿主对接口对象做比较时 NPE。 */
    private fun proxyResult(proxy: Any, method: java.lang.reflect.Method, args: Array<out Any?>?, fallback: Any?): Any? =
        when (method.name) {
            "toString" -> "qqgrab-proxy"
            "hashCode" -> System.identityHashCode(proxy)
            "equals" -> proxy === args?.getOrNull(0)
            else -> fallback
        }

    private fun defaultReturn(type: Class<*>): Any? = when (type) {
        java.lang.Boolean.TYPE -> false
        java.lang.Integer.TYPE -> 0
        java.lang.Long.TYPE -> 0L
        java.lang.Float.TYPE -> 0f
        java.lang.Double.TYPE -> 0.0
        java.lang.Short.TYPE -> 0.toShort()
        java.lang.Byte.TYPE -> 0.toByte()
        java.lang.Character.TYPE -> '\u0000'
        else -> null
    }
}
