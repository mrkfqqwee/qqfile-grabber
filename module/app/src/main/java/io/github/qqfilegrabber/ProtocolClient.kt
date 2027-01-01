package io.github.qqfilegrabber

import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.Socket

/** 界面进程 → QQ 进程（127.0.0.1:38471）的同步客户端；失败返回 null。 */
object ProtocolClient {
    fun call(req: JSONObject, timeoutMs: Int = 2500): JSONObject? {
        return try {
            Socket().use { s ->
                s.connect(InetSocketAddress("127.0.0.1", GrabServer.PORT), timeoutMs)
                s.soTimeout = timeoutMs
                val out = BufferedWriter(OutputStreamWriter(s.getOutputStream(), Charsets.UTF_8))
                out.write(req.toString())
                out.write("\n")
                out.flush()
                val line = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8)).readLine() ?: return null
                JSONObject(line)
            }
        } catch (_: Throwable) {
            null
        }
    }
}
