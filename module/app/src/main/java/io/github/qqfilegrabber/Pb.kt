package io.github.qqfilegrabber

/**
 * QQ 自带 protobuf（com.tencent.mobileqq.pb.*）的反射工具。
 * 用法与 ModernQQ 群文件实现一致：消息字段直接是对象，标量字段是 PB*Field 包装。
 */
class Pb(private val cl: ClassLoader) {

    fun newPb(name: String): Any? = runCatching {
        Class.forName(name, true, cl).getConstructor().newInstance()
    }.getOrNull()

    /** 取字段对象（message 字段得到子消息对象；标量字段得到 PB*Field 包装）。 */
    fun fieldObj(container: Any, fieldName: String): Any? = runCatching {
        container.javaClass.getField(fieldName).get(container)
    }.getOrNull()

    fun set(container: Any, fieldName: String, value: Any?) {
        if (value == null) return
        val field = fieldObj(container, fieldName) ?: run {
            GrabLog.w("pb: field missing $fieldName on ${container.javaClass.simpleName}")
            return
        }
        val setter = field.javaClass.methods.firstOrNull { m ->
            if (m.name != "set" || m.parameterCount != 1) return@firstOrNull false
            val type = m.parameterTypes[0]
            when (value) {
                is Int -> type == Int::class.javaPrimitiveType || type == java.lang.Integer::class.java
                is Long -> type == java.lang.Long.TYPE || type == java.lang.Long::class.java
                is Boolean -> type == java.lang.Boolean.TYPE || type == java.lang.Boolean::class.java
                is String -> type == String::class.java
                else -> type.isInstance(value)
            }
        }
        if (setter == null) {
            GrabLog.w("pb: setter missing $fieldName value=${value.javaClass.simpleName} field=${field.javaClass.simpleName}")
            return
        }
        runCatching { setter.invoke(field, value) }.onFailure {
            GrabLog.w("pb: set $fieldName failed: ${it.javaClass.simpleName} ${it.message}")
        }
    }

    fun raw(container: Any, fieldName: String): Any? {
        val field = fieldObj(container, fieldName) ?: return null
        return runCatching { field.javaClass.getMethod("get").invoke(field) }.getOrNull()
    }

    fun int(container: Any, fieldName: String): Int = (raw(container, fieldName) as? Number)?.toInt() ?: 0

    fun long(container: Any, fieldName: String): Long = (raw(container, fieldName) as? Number)?.toLong() ?: 0L

    fun bool(container: Any, fieldName: String): Boolean = (raw(container, fieldName) as? Boolean) ?: false

    fun str(container: Any, fieldName: String): String = (raw(container, fieldName) as? String).orEmpty()

    /**
     * 读「字符串或字节串」字段：QQ 不同版本里同名 proto 字段可能是 string 也可能是 bytes
     * （例如 0x6d6 的 str_download_dns），两种都认，避免换版本后丢候选下载地址。
     */
    fun strLenient(container: Any, fieldName: String): String {
        return when (val v = raw(container, fieldName)) {
            null -> ""
            is String -> v
            else -> bytesOfByteString(v)?.toString(Charsets.UTF_8).orEmpty()
        }
    }

    /** 标记嵌套 message 字段「已设置」。不置的话父消息 writeTo 会跳过该子消息 → body 0 字节。 */
    fun setHasFlag(container: Any?, flag: Boolean = true) {
        container ?: return
        runCatching {
            container.javaClass.getMethod("setHasFlag", java.lang.Boolean.TYPE).invoke(container, flag)
        }.onFailure {
            GrabLog.w("pb: setHasFlag failed: ${it.javaClass.simpleName} ${it.message}")
        }
    }

    fun has(container: Any?, fieldName: String): Boolean {
        container ?: return false
        val field = fieldObj(container, fieldName) ?: return false
        return runCatching { field.javaClass.getMethod("has").invoke(field) as? Boolean }.getOrNull() ?: false
    }

    fun bytes(container: Any, fieldName: String): ByteArray? = bytesOfByteString(raw(container, fieldName))

    fun bytesOfByteString(bs: Any?): ByteArray? {
        bs ?: return null
        return runCatching { bs.javaClass.getMethod("toByteArray").invoke(bs) as? ByteArray }.getOrNull()
    }

    fun byteStringOf(bytes: ByteArray): Any? {
        return runCatching {
            val cls = Class.forName("com.tencent.mobileqq.pb.ByteStringMicro", true, cl)
            val method = cls.methods.firstOrNull {
                it.name == "copyFrom" && it.parameterCount == 1 && it.parameterTypes[0] == ByteArray::class.java
            } ?: return@runCatching null
            method.invoke(null, bytes)
        }.getOrNull()
    }

    fun parse(className: String, bytes: ByteArray): Any? {
        return try {
            val obj = newPb(className) ?: return null
            obj.javaClass.getMethod("mergeFrom", ByteArray::class.java).invoke(obj, bytes)
            obj
        } catch (t: Throwable) {
            GrabLog.w("pb: parse $className failed: ${t.javaClass.simpleName} ${t.message}")
            null
        }
    }

    fun bytesOf(message: Any?): ByteArray? {
        message ?: return null
        return runCatching { message.javaClass.getMethod("toByteArray").invoke(message) as? ByteArray }.getOrNull()
    }

    /** 取 repeated message 字段的列表（PBRepeatMessageField.get() 返回 List）。 */
    fun repeatedMessages(container: Any, fieldName: String): List<Any> {
        val field = fieldObj(container, fieldName) ?: return emptyList()
        val value = runCatching { field.javaClass.getMethod("get").invoke(field) }.getOrNull()
        @Suppress("UNCHECKED_CAST")
        return (value as? List<Any?>)?.filterNotNull().orEmpty()
    }
}
