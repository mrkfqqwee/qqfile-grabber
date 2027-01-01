package io.github.qqfilegrabber

import java.lang.reflect.Method

/** 反射小工具：全部失败返回 null，不抛异常。 */
object ReflectUtil {
    fun findClass(name: String, cl: ClassLoader?): Class<*>? =
        runCatching { Class.forName(name, false, cl) }.getOrNull()

    /** 在类层级里找无参方法并调用。 */
    fun callNoArg(owner: Any, name: String): Any? {
        var c: Class<*>? = owner.javaClass
        while (c != null) {
            val m = runCatching { c!!.declaredMethods.firstOrNull { it.name == name && it.parameterCount == 0 } }.getOrNull()
            if (m != null) {
                return runCatching {
                    m.isAccessible = true
                    m.invoke(owner)
                }.getOrNull()
            }
            c = c.superclass
        }
        return null
    }

    /** 按名字 + 参数个数找方法并调用（参数类型按 isInstance / 基本类型兼容判断）。 */
    fun call(owner: Any, name: String, vararg args: Any?): Any? {
        var c: Class<*>? = owner.javaClass
        while (c != null) {
            val methods = runCatching { c!!.declaredMethods }.getOrDefault(emptyArray())
            for (m in methods) {
                if (m.name != name || m.parameterCount != args.size) continue
                if (!accepts(m, args)) continue
                val r = runCatching {
                    m.isAccessible = true
                    m.invoke(owner, *args)
                }
                if (r.isSuccess) return r.getOrNull()
            }
            c = c.superclass
        }
        return null
    }

    private fun accepts(m: Method, args: Array<out Any?>): Boolean {
        val types = m.parameterTypes
        for (i in args.indices) {
            val arg = args[i] ?: continue
            val t = types[i]
            if (t.isInstance(arg)) continue
            if (boxed(t).isInstance(arg)) continue
            return false
        }
        return true
    }

    private fun boxed(t: Class<*>): Class<*> = when (t) {
        Integer.TYPE -> java.lang.Integer::class.java
        java.lang.Long.TYPE -> java.lang.Long::class.java
        java.lang.Boolean.TYPE -> java.lang.Boolean::class.java
        java.lang.Integer.TYPE -> java.lang.Integer::class.java
        java.lang.Double.TYPE -> java.lang.Double::class.java
        java.lang.Float.TYPE -> java.lang.Float::class.java
        java.lang.Character.TYPE -> java.lang.Character::class.java
        else -> t
    }

    /** 读字段（沿类层级找）。 */
    fun field(owner: Any?, cls: Class<*>, name: String): Any? {
        var c: Class<*>? = cls
        while (c != null) {
            val f = runCatching { c!!.declaredFields.firstOrNull { it.name == name } }.getOrNull()
            if (f != null) {
                return runCatching {
                    f.isAccessible = true
                    f.get(if (java.lang.reflect.Modifier.isStatic(f.modifiers)) null else owner)
                }.getOrNull()
            }
            c = c.superclass
        }
        return null
    }

    /** 读属性：先试 getXxx()/isXxx()/xxx()，再试字段 xxx。 */
    fun prop(owner: Any, name: String): Any? {
        val cap = name.replaceFirstChar { it.uppercase() }
        for (m in listOf("get$cap", "is$cap", name)) {
            var c: Class<*>? = owner.javaClass
            while (c != null) {
                val mm = runCatching { c!!.declaredMethods.firstOrNull { it.name == m && it.parameterCount == 0 } }.getOrNull()
                if (mm != null) {
                    val r = runCatching {
                        mm.isAccessible = true
                        mm.invoke(owner)
                    }
                    if (r.isSuccess) return r.getOrNull()
                }
                c = c.superclass
            }
        }
        return field(owner, owner.javaClass, name)
    }

    fun staticMethodResult(cls: Class<*>, name: String, vararg args: Any?): Any? {
        val methods = runCatching { cls.declaredMethods }.getOrDefault(emptyArray())
        for (m in methods) {
            if (m.name != name || m.parameterCount != args.size) continue
            if (!accepts(m, args)) continue
            val r = runCatching {
                m.isAccessible = true
                m.invoke(null, *args)
            }
            if (r.isSuccess) return r.getOrNull()
        }
        return null
    }
}
