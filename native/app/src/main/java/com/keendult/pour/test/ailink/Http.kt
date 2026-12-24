package com.keendult.pour.test.ailink

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class Req(val method: String, val path: String, val headers: Map<String, String>, val body: String, val from: String)
class Res(val code: Int, val body: String = "", val type: String = "application/json", val more: Map<String, String> = emptyMap())

/** 같은 와이파이의 PC와 말하는 아주 작은 웹 서버. 한 번 묻고 답하면 끊음. 크기 · 시간 · 동시에 받는 수를 모두 제한 */
class Http(private val handle: (Req) -> Res) {
    private var server: ServerSocket? = null
    private var pool: ThreadPoolExecutor? = null

    /** [ports] 가운데 비어 있는 첫 번호로 열고 그 번호를 돌려줌. 받는 주소는 [at] 하나뿐이라 모바일 데이터 쪽으로는 안 열림 */
    @Synchronized fun start(at: InetAddress, ports: List<Int>): Int {
        stop()
        var last: IOException? = null
        for (p in ports) {
            val s = ServerSocket(); s.reuseAddress = true
            try { s.bind(InetSocketAddress(at, p), 16) } catch (e: IOException) { last = e; s.close(); continue }
            val ex = ThreadPoolExecutor(0, 8, 20, TimeUnit.SECONDS, SynchronousQueue()) { r -> Thread(r, "ai-link").apply { isDaemon = true } }
            server = s; pool = ex
            thread(isDaemon = true, name = "ai-link-door") {
                while (!s.isClosed) {
                    val c = try { s.accept() } catch (_: IOException) { if (s.isClosed) break; Thread.sleep(50); continue }
                    try { ex.execute { serve(c) } } catch (_: RejectedExecutionException) { quiet { c.close() } }
                }
            }
            return s.localPort
        }
        throw last ?: IOException("no port")
    }

    @Synchronized fun stop() { server?.let { s -> quiet { s.close() } }; pool?.shutdown(); server = null; pool = null }

    private fun serve(c: Socket) = c.use {
        try {
            c.soTimeout = 8000
            val until = System.nanoTime() + 15_000_000_000L
            val res = try { val r = read(c.getInputStream(), c.inetAddress?.hostAddress.orEmpty(), until); if (r == null) return@use else handle(r) }
            catch (e: Bad) { Res(e.code) } catch (e: IOException) { throw e } catch (_: Exception) { Res(500) }
            val b = res.body.toByteArray()
            val h = StringBuilder("HTTP/1.1 ${res.code} ${WHY[res.code] ?: "OK"}\r\n")
            h.append("Content-Length: ${b.size}\r\nConnection: close\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\n")
            if (b.isNotEmpty()) h.append("Content-Type: ${res.type}; charset=utf-8\r\n")
            res.more.forEach { (k, v) -> h.append("$k: $v\r\n") }
            c.getOutputStream().run { write(h.append("\r\n").toString().toByteArray(Charsets.ISO_8859_1)); write(b); flush() }
        } catch (_: IOException) { }
    }

    private class Bad(val code: Int) : Exception()

    private fun read(i: InputStream, from: String, until: Long): Req? {
        val head = ByteArrayOutputStream(); var end = 0
        while (end < 4) {
            if (System.nanoTime() > until) throw Bad(408)
            val b = i.read(); if (b < 0) { if (head.size() == 0) return null; throw Bad(400) }
            head.write(b); if (head.size() > HEAD) throw Bad(431)
            end = if (b == (if (end % 2 == 0) 13 else 10)) end + 1 else if (b == 13) 1 else 0
        }
        val l = head.toString("ISO-8859-1").split("\r\n"); val first = l[0].split(" "); if (first.size != 3) throw Bad(400)
        val hs = HashMap<String, String>()
        l.drop(1).filter { it.isNotEmpty() }.forEach { s -> val k = s.indexOf(':'); if (k <= 0) throw Bad(400); if (hs.put(s.take(k).lowercase(), s.drop(k + 1).trim()) != null && s.take(k).lowercase() in ONCE) throw Bad(400) }
        if ("transfer-encoding" in hs) throw Bad(411)
        val n = hs["content-length"]?.let { it.toIntOrNull()?.takeIf { v -> v >= 0 } ?: throw Bad(400) } ?: 0
        if (n > BODY) throw Bad(413)
        val body = ByteArray(n); var got = 0
        while (got < n) { if (System.nanoTime() > until) throw Bad(408); val r = i.read(body, got, n - got); if (r < 0) throw Bad(400); got += r }
        return Req(first[0], first[1].substringBefore('?'), hs, String(body), from)
    }

    private inline fun quiet(f: () -> Unit) { try { f() } catch (_: IOException) { } }
    companion object {
        private const val HEAD = 16 * 1024; private const val BODY = 256 * 1024
        private val ONCE = setOf("host", "origin", "authorization", "content-length")
        private val WHY = mapOf(200 to "OK", 202 to "Accepted", 400 to "Bad Request", 401 to "Unauthorized", 403 to "Forbidden", 404 to "Not Found", 405 to "Method Not Allowed", 408 to "Request Timeout", 409 to "Conflict", 411 to "Length Required", 413 to "Content Too Large", 431 to "Request Header Fields Too Large", 500 to "Internal Server Error")
    }
}
