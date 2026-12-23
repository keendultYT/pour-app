package com.keendult.pour.test.data

import com.keendult.pour.test.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 앱 사용 로그: 앱에서 있었던 일을 시간순으로 짧게. 폰에만 두고, 의견을 보낼 때 사용자가 켜 둔 경우에만 같이 감.
 * 원두 이름 · 닉네임 · 메모 · 숫자 기록은 적지 않음 (적는 곳마다 정해 둔 말만 씀)
 */
class Trail(private val dir: File) {
    private val file get() = File(dir, "trail.txt")
    private val fall get() = File(dir, "crash.txt")
    private val lines = ArrayDeque<String>()

    init {
        try { if (file.exists()) lines.addAll(file.readLines().takeLast(MAX)) } catch (_: Exception) {}
        add("앱 시작 ${BuildConfig.VERSION_NAME}")
    }

    fun add(s: String) = synchronized(lines) {
        val l = SimpleDateFormat("MM/dd HH:mm:ss", Locale.KOREA).format(Date()) + " " + s.replace('\n', ' ').take(160)
        if (lines.lastOrNull()?.substringAfter(' ')?.substringAfter(' ') != l.substringAfter(' ').substringAfter(' ')) lines += l   // 같은 일이 이어지면 처음 것만
        while (lines.size > MAX) lines.removeFirst()
    }
    fun text() = synchronized(lines) { lines.joinToString("\n") }
    fun save() { try { file.writeText(text()) } catch (_: Exception) {} }

    /** 앱이 꺼질 때: 까닭과 그때까지의 로그를 남겨 두고, 다시 열었을 때 보낼지 물음 */
    fun crashed(e: Throwable) {
        add("앱 꺼짐 ${e.javaClass.simpleName}"); save()
        try { fall.writeText("앱 ${BuildConfig.VERSION_NAME}\n" + e.stackTraceToString().take(20_000)) } catch (_: Exception) {}
    }
    fun crash(): String? = try { fall.takeIf { it.exists() && System.currentTimeMillis() - it.lastModified() < 7 * 86_400_000L }?.readText()?.ifBlank { null } } catch (_: Exception) { null }
    fun crashSeen() { fall.delete() }

    companion object {
        const val MAX = 200
        private var now: Trail? = null
        private var hooked = false
        /** 원래 하던 일(안드로이드가 앱을 닫음)은 그대로 이어짐 */
        fun watch(t: Trail) {
            now = t; if (hooked) return; hooked = true
            val before = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { th, e -> now?.crashed(e); before?.uncaughtException(th, e) }
        }
    }
}
