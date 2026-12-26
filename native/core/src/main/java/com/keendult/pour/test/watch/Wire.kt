package com.keendult.pour.test.watch

import com.keendult.pour.test.data.g
import com.keendult.pour.test.data.n
import com.keendult.pour.test.scale.Brew
import com.keendult.pour.test.scale.Meter
import com.keendult.pour.test.scale.Phase
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream
import kotlin.math.ceil
import kotlin.math.max

/** 폰이 워치에 보여 줄 것. [act] = 워치에서 누를 수 있는 단추 이름 (없으면 단추 없음) */
data class Tell(
    val code: Int, val name: String = "", val hint: String = "", val sub: String = "", val tone: String = "", val act: String = "",
    val step: Int = 0, val steps: Int = 0, val weight: Double = 0.0, val target: Double = 0.0, val time: Double = 0.0, val ring: Double = 0.0, val flow: Double = 0.0, val over: Boolean = false,
) {
    companion object { const val PREP = 0; const val READY = 1; const val POUR = 2; const val WAIT = 3; const val DRAW = 4; const val DONE = 5; const val COUNT = 6; const val NOW = "지금 부어요" }
}

/**
 * 폰(블루투스 손님) ↔ 워치(블루투스 주인)의 약속. 0x01 숫자와 0x04 글자는 예전 워치 앱 1.8 · 웹과 같음.
 * 0x10(폰→워치) · 0x90(워치→폰)은 앱끼리만: JSON을 눌러 담아 여러 조각으로. [1] 1=첫 조각 2=끝 조각
 */
object Wire {
    val SERVICE: UUID = UUID.fromString("c0ffee01-7a3b-4e2c-9f10-50c3a7e1d2b4")
    val STATE: UUID = UUID.fromString("c0ffee02-7a3b-4e2c-9f10-50c3a7e1d2b4")
    val CTRL: UUID = UUID.fromString("c0ffee04-7a3b-4e2c-9f10-50c3a7e1d2b4")
    val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    const val DOWN = 0x10; const val UP = 0x90
    private const val MOST = 600_000

    fun state(t: Tell, seq: Int): ByteArray {
        val b = ByteArray(16); fun two(i: Int, v: Int) { b[i] = v.toByte(); b[i + 1] = (v shr 8).toByte() }
        val w = Math.round(t.weight * 10).toInt()
        b[0] = 1; b[1] = (t.code or if (t.over) 0x80 else 0).toByte(); b[2] = t.step.toByte(); b[3] = t.steps.toByte(); two(4, w); b[6] = (w shr 16).toByte()
        two(7, Math.round(t.target).toInt().coerceIn(0, 65535)); two(9, Math.round(t.time * 10).toInt().coerceIn(0, 65535))
        b[11] = Math.round(t.ring.coerceIn(0.0, 1.0) * 255).toInt().toByte(); b[12] = Math.round(t.flow * 10).toInt().coerceIn(0, 255).toByte(); two(14, seq)
        return b
    }
    fun words(t: Tell) = byteArrayOf(4) + listOf(t.name, t.hint, t.sub, t.tone, t.act).joinToString("\u001f").toByteArray()

    /** [room] = 한 번에 보낼 수 있는 바이트 */
    fun frames(o: JSONObject, room: Int, op: Int): List<ByteArray> {
        val z = ByteArrayOutputStream().also { DeflaterOutputStream(it, Deflater(9, true)).use { d -> d.write(o.toString().toByteArray()) } }.toByteArray()
        val n = max(1, room - 2); val k = (z.size + n - 1) / n
        return List(k) { i -> byteArrayOf(op.toByte(), ((if (i == 0) 1 else 0) or (if (i == k - 1) 2 else 0)).toByte()) + z.copyOfRange(i * n, minOf(z.size, (i + 1) * n)) }
    }

    /** 조각을 모음. 다 모이면 JSON, 아직이거나 깨졌으면 null */
    class Join(private val op: Int) {
        private var buf: ByteArrayOutputStream? = null
        fun add(b: ByteArray): JSONObject? {
            if (b.size < 2 || b[0] != op.toByte()) return null
            if (b[1].toInt() and 1 != 0) buf = ByteArrayOutputStream()
            val o = buf ?: return null
            if (o.size() + b.size > MOST) { buf = null; return null }
            o.write(b, 2, b.size - 2)
            if (b[1].toInt() and 2 == 0) return null
            buf = null
            return try {
                val x = ByteArrayOutputStream(); val part = ByteArray(8192)
                InflaterInputStream(o.toByteArray().inputStream(), Inflater(true)).use { s -> while (true) { val n = s.read(part); if (n < 0) break; x.write(part, 0, n); if (x.size() > MOST * 10) return null } }
                JSONObject(x.toString("UTF-8"))
            } catch (_: Exception) { null }
        }
    }
}

/** 레시피로 내리는 중 */
fun Brew.tell(live: Boolean): Tell {
    val r = recipe; val i = index; val n = r.pours.size; val t = time(); val gd = guide(live)
    val base = Tell(Tell.WAIT, step = i, steps = n, weight = weight, time = t, ring = gd.ring, flow = if (live) max(0.0, flow) else 0.0)
    if (paused) return base.copy(name = "일시정지", sub = "폰에서 이어 가요")
    if (active && !live) return base.copy(name = "저울 신호가 없어요", sub = "시간은 계속 가요")
    return when (phase) {
        Phase.PREP -> base.copy(
            code = Tell.PREP, name = if (r.water != null) "드리퍼를 올려요" else if (!dosed && tared == 0.0) "서버와 드리퍼를" else "원두 담기",
            sub = if (r.water != null) "" else if (!dosed && tared == 0.0) "올리고 영점" else "목표 ${r.dose.n()}g", act = "준비 끝",
        )
        Phase.READY -> base.copy(code = Tell.READY, name = "첫 푸어 ${r.pours[0].goal}", sub = "물을 부으면 시작")
        Phase.POUR -> {
            val p = r.pours[i]; val over = weight > p.top + 2
            base.copy(code = Tell.POUR, target = p.target, name = if (i > 0 && steps[i].startT == null) Tell.NOW else "${i + 1}/$n 푸어", hint = "${p.goal}까지 부어요", over = over, sub = if (over) "+${(weight - p.top).toInt()}g" else "", tone = if (over) "warn" else "go")
        }
        Phase.WAIT -> {
            val nx = r.pours[i + 1]; val add = Math.round(nx.target - (steps[i].endW ?: r.pours[i].target)).toInt()
            if (nx.at == null) base.copy(name = "물이 빠지면 부어요", sub = "다음 +${add}g")
            else { val s = ceil(left ?: 0.0).toInt(); base.copy(code = if (s in 1..5) Tell.COUNT else Tell.WAIT, name = "기다려요", hint = "+${add}g", sub = "다음 ${s}초", tone = "amber") }
        }
        Phase.DRAW -> base.copy(code = Tell.DRAW, name = "드로다운", sub = if (r.end.isEmpty()) "" else "목표 ${r.end}", tone = if (gd.tone == com.keendult.pour.test.scale.Tone.WARN) "warn" else "")
        Phase.BYPASS -> base.copy(code = Tell.POUR, step = n, name = "서버에 물 더하기", weight = shownWeight, sub = gd.sub)
        Phase.DONE -> base.copy(code = Tell.DONE, name = "완성", ring = 1.0)
    }
}

/** 레시피 없이. [t] = 지금(초) */
fun Meter.tell(t: Double, live: Boolean): Tell = when {
    running && !live -> Tell(Tell.WAIT, "저울 신호가 없어요", sub = "시간은 계속 가요", weight = weight, time = time(t))
    running -> Tell(Tell.POUR, "저울 추출", sub = "유량 ${flowShown.g()}", weight = weight, time = time(t), ring = time(t) % 60 / 60)
    finished != null -> Tell(Tell.DONE, "완성", weight = weight, time = time(t), ring = 1.0)
    else -> Tell(Tell.PREP, "저울만 쓰기", weight = weight, act = "시작")
}
