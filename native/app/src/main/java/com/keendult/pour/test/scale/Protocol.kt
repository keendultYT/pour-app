package com.keendult.pour.test.scale

import java.util.UUID
import kotlin.math.abs
import kotlin.math.pow

/** 저울 규격 (pour-guide index.html의 PARSE·scaleTare와 같은 규칙. 고치면 양쪽을 같이) */
enum class Kind { TIMEMORE, BOOKOO, DIFLUID, ACAIA, FELICITA, DECENT, JIMMY, MANTA }

fun uuid16(v: Int): UUID = UUID.fromString("%08x-0000-1000-8000-00805f9b34fb".format(v))

object Gatt {
    val BOOKOO: UUID = uuid16(0x0ffe)
    val DIFLUID: UUID = uuid16(0x00ee)
    val DIFLUID_TI: UUID = uuid16(0x00dd)
    val FELICITA: UUID = uuid16(0xffe0)
    val FFF0: UUID = uuid16(0xfff0)
    val ACAIA: UUID = UUID.fromString("49535343-fe7d-4ae5-8fa9-9fafd205e455")
    val ACAIA_W: UUID = UUID.fromString("49535343-8841-43f4-a8d4-ecbe34729bb3")
    val ACAIA_N: UUID = UUID.fromString("49535343-1e4d-4bd9-ba61-23c647249616")
    val ACAIA_OLD: UUID = uuid16(0x1820)
    val ACAIA_OLD_C: UUID = uuid16(0x2a80)
    val JIMMY: UUID = UUID.fromString("06c31822-8682-4744-9211-febc93e3bece")
    val JIMMY_N: UUID = UUID.fromString("06c31824-8682-4744-9211-febc93e3bece")
    val JIMMY_W: UUID = UUID.fromString("06c31823-8682-4744-9211-febc93e3bece")
    val SERVICES = setOf(FFF0, BOOKOO, DIFLUID, DIFLUID_TI, FELICITA, ACAIA, ACAIA_OLD, JIMMY)
}

val NAME_PREFIX = listOf(
    "timemore", "bookoo", "microbalance", "mb ", "difluid", "acaia", "lunar", "pearl", "pyxis", "proch",
    "cinco", "umbra", "felicita", "decent", "precisa", "cfs-9002", "aku", "varia", "hiroia", "jimmy",
    "bm-esp", "bm_esp", "bm esp", // 타임모어. 저절로 붙는 것 확인 (2026-12-23 사용자)
)

/** 회사 이름 없이 모델 이름만 보내는 것도 있어 이름 어디에 있든 봄 (베이직 3는 'Basic3'로 시작하기도 함 · Beanconqueror) */
private val NAME_PART = listOf("timemore", "basic3", "basic 3", "basic_3", "basic-3", "tes017", "bookoo", "felicita", "acaia", "difluid", "microbalance", "hiroia", "bm-esp")

fun looksLikeScale(name: String?, services: Collection<UUID>): Boolean =
    services.any { it in Gatt.SERVICES } || scaleName(name)

private fun scaleName(name: String?) = name != null && name.trim().lowercase().let { n -> isManta(n) || NAME_PREFIX.any(n::startsWith) || NAME_PART.any { it in n } }

/** 저절로 붙어도 되는 것. 이름이 저울이거나, 저울 회사만 쓰는 통로 번호일 때. FFF0·FFE0은 다른 기기도 흔히 써서 이름까지 봐야 함 */
fun surelyScale(name: String?, services: Collection<UUID>) =
    scaleName(name) || services.any { it in Gatt.SERVICES && it != Gatt.FFF0 && it != Gatt.FELICITA }

/** 만타브루 웨이마스터(ECS-02). 디센트와 통로 번호(FFF0·FFF4)가 같아 이름으로 먼저 가름 */
fun isManta(name: String?) = name.orEmpty().lowercase().let { "weighmaster" in it || "mantabrew" in it }

/** 지원 저울 보기: 실제로 써 본 것 · 규격대로 넣었지만 아직 못 써 본 것 */
val TRIED = listOf("타임모어 닷", "타임모어 베이직 3 링크", "타임모어 BM-ESP", "부쿠", "DiFluid Microbalance", "히로이아 지미", "펠리시타 아크")
val UNTRIED = listOf("만타브루 웨이마스터", "아카이아 (루나 · 펄 · 픽시스)", "디센트", "유레카 프리시사", "바리아 AKU")

/** 화면에 보일 이름. 타임모어는 회사 이름 대신 제품명, 모르는 제품은 저울이 보낸 이름에서 회사 이름만 뺌 (2026-12-23 사용자) */
fun scaleShown(name: String): String {
    val n = name.lowercase()
    return when {
        Regex("basic[ _-]?3").containsMatchIn(n) -> "Basic 3 Link"
        "timemore" in n -> name.replace(Regex("timemore", RegexOption.IGNORE_CASE), "").trim(' ', '_', '-').ifEmpty { "Timemore" }
        else -> name.trim()
    }
}

fun scaleLabel(name: String?, kind: Kind): String {
    val n = name.orEmpty().lowercase()
    return when (kind) {
        Kind.BOOKOO -> "Bookoo"
        Kind.DIFLUID -> "DiFluid"
        Kind.ACAIA -> "Acaia"
        Kind.FELICITA -> "Felicita"
        Kind.DECENT -> "Decent"
        Kind.JIMMY -> "Jimmy"
        Kind.MANTA -> "MantaBrew"
        Kind.TIMEMORE -> when {
            "precisa" in n || "cfs" in n -> "Eureka"
            "aku" in n || "varia" in n -> "Varia"
            else -> scaleShown(name.orEmpty()).ifEmpty { "Timemore" }
        }
    }
}

/** 신호 하나에서 읽은 것 */
data class Reading(val weight: Double? = null, val battery: Int? = null)

object Protocol {
    private fun ByteArray.u(i: Int) = this[i].toInt() and 0xff
    private fun ByteArray.i32be(i: Int) = (u(i) shl 24) or (u(i + 1) shl 16) or (u(i + 2) shl 8) or u(i + 3)
    private fun ByteArray.i16be(i: Int) = ((u(i) shl 8) or u(i + 1)).toShort().toInt()
    private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

    fun parse(kind: Kind, d: ByteArray): Reading {
        val r = when (kind) {
            Kind.TIMEMORE -> fff0(d)
            Kind.BOOKOO -> bookoo(d)
            Kind.DIFLUID -> difluid(d)
            Kind.ACAIA -> acaia(d)
            Kind.FELICITA -> felicita(d)
            Kind.DECENT -> if (d.size >= 4 && d.u(0) == 0x03 && (d.u(1) == 0xCE || d.u(1) == 0xCA)) Reading(d.i16be(2) / 10.0) else Reading()
            Kind.JIMMY -> jimmy(d)
            Kind.MANTA -> manta(d)
        }
        return if (r.weight != null && abs(r.weight) >= 10000) r.copy(weight = null) else r
    }

    /** 타임모어 · 유레카 · 바리아. 한 신호에 타임모어 무게가 여러 개 붙어 오면 마지막(가장 새) 값 */
    private fun fff0(d: ByteArray): Reading {
        if (d.size >= 9 && d.u(0) == 0xA5 && d.u(1) == 0x5A) {
            var out = Reading()
            var i = 0
            while (i + 8 <= d.size && d.u(i) == 0xA5 && d.u(i + 1) == 0x5A) {
                val cmd = d.u(i + 3)
                val dl = (d.u(i + 4) shl 8) or d.u(i + 5)
                if (dl > 64) break
                val end = i + 6 + dl
                if (cmd == 0x01 && dl >= 8 && i + 10 <= d.size) out = out.copy(weight = d.i32be(i + 6) / 10.0)
                else if (cmd == 0x05 && dl >= 1 && i + 6 < d.size) {
                    val b0 = d.u(i + 6)
                    val b1 = if (dl >= 2 && i + 7 < d.size) d.u(i + 7) else 255
                    out = out.copy(battery = if (b1 <= 100) b1 else if (b0 <= 100) b0 else out.battery)
                }
                i = end + 2
            }
            return out
        }
        if (d.size >= 10 && d.u(0) == 0xAA && d.u(1) == 0x09 && d.u(2) == 0x41) {
            val w = ((d.u(8) shl 8) or d.u(7)) / 10.0
            return Reading(if (d.u(6) == 1) -w else w)
        }
        if (d.size >= 6 && d.u(0) == 0xFA && d.u(1) == 0x01) {
            val w = (((d.u(3) and 0x0F) shl 16) or (d.u(4) shl 8) or d.u(5)) / 100.0
            return Reading(if (d.u(3) and 0x10 != 0) -w else w)
        }
        return Reading()
    }

    private fun bookoo(d: ByteArray): Reading {
        if (d.size < 20 || d.u(0) != 0x03 || d.u(1) != 0x0B) return Reading()
        var x = 0
        for (i in 0 until 19) x = x xor d.u(i)
        if (x != d.u(19)) return Reading()
        val w = ((d.u(7) shl 16) or (d.u(8) shl 8) or d.u(9)) / 100.0
        return Reading(if (d.u(6) == 1 || d.u(6) == 45) -w else w, d.u(13).takeIf { it <= 100 })
    }

    private fun difluid(d: ByteArray): Reading {
        var out = Reading()
        var i = 0
        while (i + 6 <= d.size) {
            if (d.u(i) != 0xDF || d.u(i + 1) != 0xDF) { i++; continue }
            val func = d.u(i + 2); val cmd = d.u(i + 3); val len = d.u(i + 4); val p = i + 5
            if (p + len > d.size) break
            if (func == 3 && cmd == 0 && len >= 4) {
                if (len < 13 || d.u(p + 12) == 0) out = out.copy(weight = d.i32be(p) / 10.0)
            } else if (func == 3 && cmd == 5 && len >= 2 && d.u(p + 1) <= 100) out = out.copy(battery = d.u(p + 1))
            i = p + len + 1
        }
        return out
    }

    private fun acaia(d: ByteArray): Reading {
        var out = Reading()
        for (i in 0..d.size - 5) {
            if (d.u(i) != 0xEF || d.u(i + 1) != 0xDD) continue
            val type = d.u(i + 2)
            if (type == 12 && i + 11 <= d.size && d.u(i + 4) == 5) {
                val p = i + 5
                val raw = (d.u(p + 3) shl 24) or (d.u(p + 2) shl 16) or (d.u(p + 1) shl 8) or d.u(p)
                val w = raw / 10.0.pow(d.u(p + 4))
                out = out.copy(weight = if (d.u(p + 5) and 2 != 0) -w else w)
            } else if (type == 8) (d.u(i + 4) and 0x7F).let { if (it <= 100) out = out.copy(battery = it) }
        }
        return out
    }

    private fun felicita(d: ByteArray): Reading {
        if (d.size < 9 || d.u(2) != 43 && d.u(2) != 45) return Reading()
        val s = String(d, 3, 6, Charsets.US_ASCII)
        if (s.any { it !in '0'..'9' }) return Reading()
        val w = s.toInt() / 100.0
        return Reading(if (d.u(2) == 45) -w else w)
    }

    private fun jimmy(d: ByteArray): Reading {
        if (d.size < 7) return Reading()
        var w = d.u(4) or (d.u(5) shl 8) or (d.u(6) shl 16)
        if (w >= 0x800000) w -= 0x1000000
        return Reading(if (d.u(0) > 0x08) w / 1000.0 * 28.3495 else w / 10.0)
    }

    /** 01 02 00 [상태: 0x10 = 마이너스] [무게 24비트, 0.1g] */
    private fun manta(d: ByteArray): Reading {
        if (d.size < 7 || d.u(0) != 0x01 || d.u(1) != 0x02) return Reading()
        val w = ((d.u(4) shl 16) or (d.u(5) shl 8) or d.u(6)) / 10.0
        return Reading(if (d.u(3) and 0x10 != 0) -w else w)
    }

    // ---------- 보내는 명령 ----------
    private fun crc16(b: ByteArray): Int {
        var c = 0xFFFF
        for (x in b) { c = c xor (x.toInt() and 0xff); repeat(8) { c = if (c and 1 != 0) (c ushr 1) xor 0xA001 else c ushr 1 } }
        return c
    }

    fun timemore(op: Int, cmd: Int, vararg data: Int): ByteArray {
        val f = bytes(0xA5, 0x5A, op, cmd, data.size shr 8, data.size and 255, *data)
        val c = crc16(f)
        return f + bytes(c shr 8, c and 255)
    }

    fun difluidCmd(func: Int, cmd: Int, vararg data: Int): ByteArray {
        val f = bytes(0xDF, 0xDF, func, cmd, data.size, *data)
        return f + bytes(f.sumOf { it.toInt() and 0xff } and 255)
    }

    fun acaiaCmd(type: Int, vararg p: Int): ByteArray {
        var a = 0; var b = 0
        p.forEachIndexed { i, x -> if (i % 2 == 1) b += x else a += x }
        return bytes(0xEF, 0xDD, type, *p, a and 255, b and 255)
    }

    /** 저울에 보낼 영점 명령 (0.2초 간격). 빈 목록이면 저울이 못 받으므로 앱 안에서 뺌 */
    fun tare(kind: Kind, label: String): List<ByteArray> = when (kind) {
        Kind.TIMEMORE -> if (label == "Eureka" || label == "Varia") emptyList() else listOf(timemore(3, 0x0D))
        Kind.BOOKOO -> listOf(bytes(0x03, 0x0A, 0x01, 0x00, 0x00, 0x08))
        Kind.DIFLUID -> listOf(difluidCmd(3, 2, 1))
        Kind.ACAIA -> listOf(acaiaCmd(4, 0))
        Kind.FELICITA -> listOf(bytes(0x54))
        Kind.JIMMY -> bytes(0x07, 0x00).let { listOf(it, it) }
        Kind.MANTA -> listOf(bytes(0x02), bytes(0x05, 0x00))   // 영점 · 짧은 소리
        Kind.DECENT -> emptyList()
    }

    val acaiaIdent: ByteArray = acaiaCmd(11, *"012345678901234".map { it.code }.toIntArray())
    val acaiaNotify: ByteArray = acaiaCmd(12, 9, 0, 1, 1, 2, 2, 5, 3, 4)
    val acaiaBeat: ByteArray = acaiaCmd(0, 2, 0)
    val decentStart: ByteArray = bytes(0x03, 0x0A, 0x01, 0x01, 0x00, 0x00, 0x09)
}
