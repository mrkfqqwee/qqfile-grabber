package io.github.qqfilegrabber

import java.lang.reflect.Proxy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

data class OidbResponse(val result: Int, val errorMsg: String, val body: ByteArray)

/**
 * OIDB 请求发送：走 QQ 的 IProtoReqManager（与官方 TroopFile 业务同一通道）。
 * 包体 = tencent.im.oidb.oidb_sso$OIDBSSOPkg(command, service_type, bodybuffer, client_version)。
 * 回调 IProtoRespBack.onProtoResp(ProtoResp, ProtoReq) → ProtoResp.resp(FromServiceMsg).getWupBuffer()。
 */
class OidbClient(private val pb: Pb) {

    @Volatile
    private var protoManager: Any? = null

    private fun protoReqManager(): Any? {
        protoManager?.let { return it }
        val svc = HostEnv.runtimeService("com.tencent.mobileqq.transfile.api.IProtoReqManager", "") ?: return null
        protoManager = svc
        return svc
    }

    private fun buildOidbPackage(command: Int, serviceType: Int, body: ByteArray): ByteArray? {
        val pkg = pb.newPb("tencent.im.oidb.oidb_sso\$OIDBSSOPkg") ?: run {
            GrabLog.w("oidb: OIDBSSOPkg 类缺失")
            return null
        }
        pb.set(pkg, "uint32_command", command)
        pb.set(pkg, "uint32_service_type", serviceType)
        val bs = pb.byteStringOf(body) ?: run {
            GrabLog.w("oidb: ByteStringMicro.copyFrom 失败")
            return null
        }
        pb.set(pkg, "bytes_bodybuffer", bs)
        val clientVersion = runCatching {
            val cl = HostEnv.classLoader ?: return@runCatching ""
            Class.forName("com.tencent.common.config.AppSetting", true, cl)
                .getMethod("n").invoke(null) as? String
        }.getOrNull().orEmpty()
        if (clientVersion.isNotBlank()) pb.set(pkg, "str_client_version", clientVersion)
        return pb.bytesOf(pkg)
    }

    /** 发送 OIDB 并阻塞等待响应；超时/失败返回 null。 */
    fun send(cmd: String, command: Int, serviceType: Int, body: ByteArray, timeoutMs: Long = 8_000L): OidbResponse? {
        val cl = HostEnv.classLoader ?: return null
        val manager = protoReqManager() ?: run {
            GrabLog.w("oidb: IProtoReqManager 不可用（cmd=$cmd）")
            return null
        }
        val pkg = buildOidbPackage(command, serviceType, body) ?: return null

        val reqClass = ReflectUtil.findClass("com.tencent.mobileqq.transfile.api.impl.ProtoReqManagerImpl\$ProtoReq", cl) ?: run {
            GrabLog.w("oidb: ProtoReq 类缺失")
            return null
        }
        val cbClass = ReflectUtil.findClass("com.tencent.mobileqq.transfile.api.impl.ProtoReqManagerImpl\$IProtoRespBack", cl) ?: run {
            GrabLog.w("oidb: IProtoRespBack 类缺失")
            return null
        }
        val req = runCatching { reqClass.getConstructor().newInstance() }.getOrNull() ?: return null
        val latch = CountDownLatch(1)
        val holder = arrayOfNulls<ByteArray>(1)
        val callback = Proxy.newProxyInstance(cl, arrayOf(cbClass)) { proxy, method, args ->
            when (method.name) {
                "onProtoResp" -> {
                    runCatching {
                        val protoResp = args?.getOrNull(0) ?: return@runCatching
                        val fromMsg = ReflectUtil.field(protoResp, protoResp.javaClass, "resp")
                        val wup = fromMsg?.javaClass?.getMethod("getWupBuffer")?.invoke(fromMsg) as? ByteArray
                        holder[0] = wup
                    }.onFailure {
                        GrabLog.w("oidb: 解析 ProtoResp 失败 ${it.javaClass.simpleName} ${it.message}")
                    }
                    latch.countDown()
                    null
                }
                "toString" -> "qqgrab-proto-cb"
                "hashCode" -> System.identityHashCode(proxy)
                "equals" -> proxy === args?.getOrNull(0)
                else -> null
            }
        }
        runCatching {
            reqClass.getField("ssoCmd").set(req, cmd)
            reqClass.getField("reqBody").set(req, pkg)
            reqClass.getField("callback").set(req, callback)
        }.onFailure {
            GrabLog.w("oidb: 填充 ProtoReq 失败 ${it.javaClass.simpleName} ${it.message}")
            return null
        }
        val sendMethod = manager.javaClass.methods.firstOrNull { it.name == "sendProtoReq" && it.parameterCount == 1 } ?: run {
            GrabLog.w("oidb: sendProtoReq 方法缺失")
            return null
        }
        runCatching { sendMethod.invoke(manager, req) }.onFailure { t ->
            val cause = (t as? java.lang.reflect.InvocationTargetException)?.targetException ?: t
            GrabLog.w("oidb: sendProtoReq 失败 cmd=$cmd ${cause.javaClass.simpleName} ${cause.message}")
            return null
        }
        if (!latch.await(timeoutMs, TimeUnit.MILLISECONDS)) {
            GrabLog.w("oidb: 响应超时 cmd=$cmd（${timeoutMs}ms）")
            return null
        }
        val raw = holder[0]
        if (raw == null || raw.isEmpty()) {
            GrabLog.w("oidb: 空响应 cmd=$cmd")
            return null
        }
        val rspPkg = pb.parse("tencent.im.oidb.oidb_sso\$OIDBSSOPkg", raw)
        val looksLikeSso = rspPkg != null &&
            (pb.has(rspPkg, "uint32_command") || pb.has(rspPkg, "uint32_result") || pb.has(rspPkg, "bytes_bodybuffer"))
        if (!looksLikeSso) {
            // 个别通道直接回 body（不带 OIDBSSOPkg），按 body 透传
            return OidbResponse(0, "", raw)
        }
        return OidbResponse(
            result = pb.int(rspPkg, "uint32_result"),
            errorMsg = pb.str(rspPkg, "str_error_msg"),
            body = pb.bytes(rspPkg, "bytes_bodybuffer") ?: ByteArray(0),
        )
    }
}
