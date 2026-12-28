package com.keendult.pour.test.roasting

import java.util.UUID

/** 로스터가 1초마다 알려 주는 것. [bt] 원두 온도, [et] 배기 온도, [heat]·[fan] 0~100 */
data class Reading(val et: Double, val bt: Double, val heat: Int, val fan: Int)

/** 로스터 기종 하나의 말. 다른 로스터를 붙일 때는 이것만 새로 만들고, 조절기([RoastPilot])는 그대로 씀 */
interface RoasterKind {
    val id: String; val label: String
    val service: UUID; val write: UUID; val notify: UUID
    fun isMine(name: String?): Boolean
    /** 연결하자마자 보낼 말, 볶기 시작할 때 보낼 말, 조용할 때 물어볼 말 */
    val hello: List<String>; val ready: List<String>; val poll: String
    fun heat(v: Int): String; fun fan(v: Int): String
    fun read(line: String): Reading?
}

/**
 * itop Buu 4.0. 사용자의 기기에서 직접 확인한 것(2026-12-28)만 씀: Nordic UART 통로, 1초마다 8칸,
 * 둘째 = 배기, 셋째 = 원두, 여섯째 = 화력, 일곱째 = 팬. 센 배출은 기기 버튼으로만 됨
 */
object Buu4 : RoasterKind {
    override val id = "buu4"; override val label = "Buu 4.0"
    private fun uart(n: Int): UUID = UUID.fromString("6e40000$n-b5a3-f393-e0a9-e50e24dcca9e")
    override val service = uart(1); override val write = uart(2); override val notify = uart(3)
    // 같은 통로를 쓰는 다른 기기가 많아서 이름까지 봄
    override fun isMine(name: String?) = name.orEmpty().uppercase().replace(" ", "").startsWith("BUU4")
    override val hello = listOf("UNITS;C"); override val ready = listOf("PID;OFF"); override val poll = "READ"
    override fun heat(v: Int) = "OT1;${v.coerceIn(0, 100)}"
    override fun fan(v: Int) = "DCFAN;${v.coerceIn(0, 100)}"
    override fun read(line: String): Reading? {
        val a = line.trim().split(','); if (a.size != 8) return null
        val v = a.map { it.trim().toDoubleOrNull()?.takeIf(Double::isFinite) ?: return null }
        return Reading(v[1], v[2], v[5].toInt(), v[6].toInt())
    }
}

val ROASTERS: List<RoasterKind> = listOf(Buu4)

/** 나뉘어 온 조각을 줄로 이음 */
class Lines {
    private val b = StringBuilder()
    fun feed(x: ByteArray): List<String> {
        b.append(String(x, Charsets.UTF_8)); val out = mutableListOf<String>()
        while (true) { val i = b.indexOf("\n"); if (i < 0) break; out += b.substring(0, i).trim(); b.delete(0, i + 1) }
        if (b.length > 512) b.clear()
        return out.filter { it.isNotEmpty() }
    }
    fun clear() { b.clear() }
}
