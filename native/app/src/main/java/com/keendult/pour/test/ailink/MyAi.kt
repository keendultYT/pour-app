package com.keendult.pour.test.ailink

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.net.URL
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.concurrent.thread
import kotlin.coroutines.resumeWithException

/** 추출 조언을 물어볼 사용자의 AI. Pour 서버를 거치지 않고 폰에서 바로 감 */
enum class AiKind(val label: String, val sub: String, val who: String, val base: String, /** 키를 만드는 곳 */ val desk: String = "") {
    PC("Ollama · LM Studio", "", "내 PC의 AI", ""),
    GPT("ChatGPT API", "", "ChatGPT", "https://api.openai.com/v1", "platform.openai.com"),
    GEMINI("제미나이 API", "", "제미나이", "https://generativelanguage.googleapis.com/v1beta/openai", "aistudio.google.com"),
    CLAUDE("클로드 API", "", "클로드", "https://api.anthropic.com/v1", "platform.claude.com"),
    OTHER("다른 주소", "OpenAI 호환 주소를 직접 넣기", "내 AI", "");
    val typed get() = base.isEmpty()
}

data class MyAi(val kind: AiKind, val base: String, val model: String, val key: String = "") { override fun toString() = "MyAi($kind, $model)" }   // 키가 로그에 찍히지 않게

/** [away] = 그 AI에 닿지 못함 */
class AiFail(message: String, val away: Boolean = false, /** 키가 있어야 하거나 틀림 */ val locked: Boolean = false) : Exception(message)

/** API 키를 잠그고 여는 곳. 시험에서는 가짜로 바꿈 */
interface Locker { fun seal(b: ByteArray): ByteArray; fun open(b: ByteArray): ByteArray }

/** 폰의 보안 저장소에 있는 열쇠로 잠금. 열쇠는 앱 밖으로 나오지 않음 */
class PhoneLocker : Locker {
    private fun key(): SecretKey {
        val s = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (s.getKey(NAME, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(NAME, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        }.generateKey()
    }
    override fun seal(b: ByteArray): ByteArray = Cipher.getInstance(WAY).run { init(Cipher.ENCRYPT_MODE, key()); val c = doFinal(b); byteArrayOf(iv.size.toByte()) + iv + c }
    override fun open(b: ByteArray): ByteArray { val n = b[0].toInt(); return Cipher.getInstance(WAY).run { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, b, 1, n)); doFinal(b, 1 + n, b.size - 1 - n) } }
    private companion object { const val NAME = "pour-ai-key"; const val WAY = "AES/GCM/NoPadding" }
}

/** 고른 AI 하나를 적어 둠. 폰 백업에 안 담기는 자리의 파일이고 키는 잠가서 */
class MyAiFile(private val f: File, private val lock: Locker) {
    fun read(): MyAi? = try {
        if (!f.exists()) null else JSONObject(f.readText()).let { o ->
            val k = o.optString("key"); MyAi(AiKind.valueOf(o.getString("kind")), o.getString("base"), o.getString("model"), if (k.isEmpty()) "" else lock.open(Base64.getDecoder().decode(k)).decodeToString())
        }
    } catch (_: Exception) { null }   // 열쇠가 사라졌으면(앱 옮기기 등) 다시 연결하게 함
    fun write(a: MyAi?) {
        if (a == null) { f.delete(); return }
        val o = JSONObject().put("kind", a.kind.name).put("base", a.base).put("model", a.model); if (a.key.isNotEmpty()) o.put("key", Base64.getEncoder().encodeToString(lock.seal(a.key.toByteArray())))
        val t = File(f.path + ".new"); t.writeText(o.toString()); if (!t.renameTo(f)) { f.delete(); t.renameTo(f) }
    }
}

/** 집 안의 주소인지. 암호화 없는 http는 여기로만 보냄 */
internal fun InetAddress.nearby() = isLoopbackAddress || isSiteLocalAddress || isLinkLocalAddress || address.let { it.size == 4 && it[0].toInt() and 255 == 100 && it[1].toInt() and 255 in 64..127 || it.size == 16 && it[0].toInt() and 254 == 252 }

/** 적은 주소 → 물어볼 자리들. PC는 포트를 안 적으면 두 프로그램의 기본 포트를 차례로 */
internal fun places(kind: AiKind, text: String): List<String> {
    val bad = AiFail("주소를 다시 확인해 주세요"); val t = text.trim().trimEnd('/').removeSuffix("/chat/completions").removeSuffix("/models"); if (t.isEmpty()) throw AiFail("주소를 넣어 주세요")
    val u = try { URI(if ("://" in t) t else (if (kind == AiKind.PC) "http://" else "https://") + t) } catch (_: java.net.URISyntaxException) { throw bad }
    if (u.scheme?.lowercase() !in listOf("http", "https") || u.host.isNullOrEmpty() || u.host.lowercase() in listOf("http", "https") || u.userInfo != null || u.query != null) throw bad
    val path = u.path.orEmpty().trimEnd('/').ifEmpty { "/v1" }
    fun at(p: Int) = "${u.scheme.lowercase()}://${u.host}${if (p > 0) ":$p" else ""}$path"
    return if (kind == AiKind.PC && u.port < 0 && u.scheme.equals("http", true)) listOf(at(11434), at(1234)) else listOf(at(u.port))
}

/** 같은 와이파이(앞 세 자리가 같은 주소)에서 [port]가 열린 PC 주소들. 연결해 보기만 하고 아무것도 보내지 않음 */
internal suspend fun findPc(home: InetAddress, port: Int): List<String> = kotlinx.coroutines.coroutineScope {
    val me = home.address; if (me.size != 4) return@coroutineScope emptyList()
    val gate = kotlinx.coroutines.sync.Semaphore(48)
    (1..254).filter { it != me[3].toInt() and 255 }.map { n -> async(kotlinx.coroutines.Dispatchers.IO) {
        gate.withPermit {
            val a = InetAddress.getByAddress(byteArrayOf(me[0], me[1], me[2], n.toByte()))
            try { java.net.Socket().use { it.connect(java.net.InetSocketAddress(a, port), 700) }; a.hostAddress } catch (_: java.io.IOException) { null }
        }
    } }.awaitAll().filterNotNull()
}

/** OpenAI 호환 형식으로 묻고, 클로드만 자기 형식으로 */
class AiCaller(private val log: (String) -> Unit = {}) {
    /** 쓸 수 있는 모델 (이름, 보여 줄 이름) */
    suspend fun models(ai: MyAi): List<Pair<String, String>> {
        val o = call(ai, "/models" + if (ai.kind == AiKind.CLAUDE) "?limit=100" else "", null, 15_000)
        val a = o.optJSONArray("data") ?: throw AiFail("이 주소에는 AI가 없는 것 같아요")
        val l = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.filter { it.optString("id").isNotEmpty() }
        val r = when (ai.kind) {
            AiKind.CLAUDE -> l.map { it.getString("id") to it.optString("display_name").ifEmpty { it.getString("id") } }
            AiKind.GPT -> l.filter { TALK.containsMatchIn(it.getString("id")) && !OFF.containsMatchIn(it.getString("id")) }.sortedByDescending { it.optLong("created") }.map { it.getString("id").let { i -> i to i } }
            AiKind.GEMINI -> l.map { it.getString("id") }.filter { "gemini" in it && !OFF.containsMatchIn(it) }.map { it to it.removePrefix("models/") }.sortedWith { x, y -> newer(x.second, y.second) }
            else -> l.map { it.getString("id") }.filter { "embed" !in it.lowercase() }.map { it to it }
        }
        if (r.isEmpty()) throw AiFail(if (ai.kind == AiKind.PC) "연결은 됐지만 받아 둔 모델이 없어요. PC에서 모델을 먼저 받아 주세요" else "쓸 수 있는 모델이 없어요")
        return r.take(60)
    }

    suspend fun ask(ai: MyAi, system: String, user: String): String {
        val one = { r: String, t: String -> JSONObject().put("role", r).put("content", t) }
        val claude = ai.kind == AiKind.CLAUDE
        val b = JSONObject().put("model", ai.model).put("stream", false)
        if (claude) b.put("max_tokens", 16000).put("system", system).put("messages", JSONArray().put(one("user", user))) else b.put("messages", JSONArray().put(one("system", system)).put(one("user", user)))
        val o = call(ai, if (claude) "/messages" else "/chat/completions", b, 300_000)
        val none = AiFail("AI가 답을 비워 보냈어요. 다시 물어봐 주세요")
        val t = if (claude) { if (o.optString("stop_reason") == "refusal") throw AiFail("AI가 이 질문에는 답하지 않았어요"); o.optJSONArray("content").texts() }
            else (o.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message") ?: throw none).let { m -> m.optJSONArray("content")?.texts() ?: if (m.isNull("content")) "" else m.optString("content") }
        // 생각하는 과정을 답에 섞어 보내는 모델이 있음
        return t.replace(Regex("<think>.*?</think>", RegexOption.DOT_MATCHES_ALL), "").substringAfterLast("</think>").trim().ifEmpty { throw none }
    }
    private fun JSONArray?.texts() = if (this == null) "" else (0 until length()).mapNotNull { optJSONObject(it) }.filter { it.optString("type") == "text" }.joinToString("") { it.optString("text") }

    private suspend fun call(ai: MyAi, path: String, body: JSONObject?, wait: Int): JSONObject {
        val (code, text) = try { send(ai, path, body, wait) } catch (e: java.io.IOException) {
            log("닿지 않음"); throw AiFail(if (e is java.net.SocketTimeoutException && body != null) "답이 너무 오래 걸려서 멈췄어요" else if (ai.kind.typed) "${ai.kind.who}에 닿지 않아요" else "인터넷 연결을 확인해 주세요", true)
        }
        val o = try { JSONObject(text) } catch (_: org.json.JSONException) { null }
        if (code in 200..299) return o ?: throw AiFail("이 주소에는 AI가 없는 것 같아요")
        // 문의할 때 알려 줄 수 있게 거절한 종류를 붙임. 회사가 보낸 글은 키 일부가 섞일 수 있어 안 보여 줌
        val why = o?.optJSONObject("error")?.let { e -> listOf(e.optString("type"), e.optString("code")).firstOrNull { it.matches(Regex("[a-z_]{4,40}")) } }; val tag = " (" + listOfNotNull("$code", why).joinToString(" ") + ")"
        log("거절$tag")
        val m = (o?.optJSONObject("error")?.let { "${it.optString("message")} ${it.optString("code")} ${it.optString("type")}" } ?: text.take(600)).lowercase()
        val locked = code == 401 || code == 403 || code == 400 && "api key" in m
        throw AiFail(locked = locked, message = tag.let { t -> (when {
            code == 402 || listOf("credit", "quota", "billing").any { it in m } -> "남은 요금이나 한도가 없어요. 그 회사의 API 화면에서 확인해 주세요"
            locked -> if (ai.key.isEmpty()) "이 AI는 API 키가 있어야 해요" else if (ai.kind == AiKind.CLAUDE && !ai.key.startsWith("sk-ant-api")) "클로드 API 키가 아닌 것 같아요. API 키는 보통 sk-ant-api로 시작해요" else "API 키가 맞지 않거나 쓸 수 없는 키예요"
            code == 429 -> "지금은 물어본 사람이 많거나 한도를 넘었어요. 조금 뒤에 다시 해 주세요"
            code in 300..399 -> "주소가 다른 곳으로 넘어가요. 주소를 다시 확인해 주세요"
            code >= 500 -> "그 AI가 지금은 답하지 못해요. 조금 뒤에 다시 해 주세요"
            body == null -> "이 주소에는 AI가 없는 것 같아요"
            else -> "이 모델로는 물어볼 수 없어요. 다른 모델을 골라 주세요"
        }) + t })
    }

    private suspend fun send(ai: MyAi, path: String, body: JSONObject?, wait: Int): Pair<Int, String> = suspendCancellableCoroutine { k ->
        val u = URL(ai.base + path); val c = u.openConnection() as HttpURLConnection
        k.invokeOnCancellation { thread { c.disconnect() } }
        thread(name = "my-ai") {
            val r = runCatching {
                if (u.protocol != "https" && !InetAddress.getAllByName(u.host.trim('[', ']')).all { it.nearby() }) throw AiFail("집 밖의 주소는 https로 시작해야 해요")
                c.connectTimeout = 8_000; c.readTimeout = wait; c.useCaches = false; c.instanceFollowRedirects = false   // 키가 다른 곳으로 따라가지 않게
                c.setRequestProperty("Accept", "application/json")
                if (ai.kind == AiKind.CLAUDE) { c.setRequestProperty("x-api-key", ai.key); c.setRequestProperty("anthropic-version", "2026-10-21") } else if (ai.key.isNotEmpty()) c.setRequestProperty("Authorization", "Bearer ${ai.key}")
                if (body != null) { val b = body.toString().toByteArray(); c.requestMethod = "POST"; c.doOutput = true; c.setFixedLengthStreamingMode(b.size); c.setRequestProperty("Content-Type", "application/json"); c.outputStream.use { it.write(b) } }
                val code = c.responseCode; code to ((if (code < 400) c.inputStream else c.errorStream)?.use { s ->
                    val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(16_384); while (true) { val n = s.read(buf); if (n < 0) break; out.write(buf, 0, n); if (out.size() > 2_000_000) throw AiFail("답이 너무 길어요") }; out.toByteArray().decodeToString()
                } ?: "")
            }
            c.disconnect()
            r.fold({ v -> k.resumeWith(Result.success(v)) }, { e -> k.resumeWithException(if (e is java.io.IOException || e is AiFail) e else java.io.IOException(e)) })
        }
    }

    private companion object {
        val TALK = Regex("^(gpt-|o\\d|chatgpt)"); val OFF = Regex("audio|realtime|image|tts|transcribe|search|instruct|embed|codex|moderation|live|robotics|computer|deep-research|gpt-3")
        /** 'gemini-3.5-flash'처럼 숫자가 큰 것을 먼저 */
        fun newer(a: String, b: String): Int {
            val num = { s: String -> Regex("\\d+(\\.\\d+)?").find(s)?.value?.toDoubleOrNull() ?: 0.0 }
            return num(b).compareTo(num(a)).let { if (it != 0) it else a.compareTo(b) }
        }
    }
}
