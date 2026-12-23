package com.keendult.pour.test.label

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ClosedReceiveChannelException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/*
 * 님봇 라벨 프린터 통신. 신호 형식과 순서는 공개 라이브러리 niimbluelib 0.50.1을 읽고 옮김.
 * MIT License, Copyright (c) 2024 MultiMote (https://github.com/MultiMote/niimbluelib). 전문: native/THIRD_PARTY.md
 * B21로 실제 인쇄 확인 (2026-12-23, 사용자).
 */

/** 흑백 그림. true = 검정 */
class Raster(val w: Int, val h: Int, private val dot: BooleanArray) {
    operator fun get(x: Int, y: Int) = x in 0 until w && y in 0 until h && dot[y * w + x]
    /** 머리가 좁은 프린터는 라벨을 옆으로 눕혀 찍음 */
    fun turned() = Raster(h, w, BooleanArray(w * h) { i -> this[i / h, h - 1 - i % h] })
    /** 폭을 [n]점으로. 가운데를 기준으로 자르거나 흰 여백을 붙임 */
    fun fit(n: Int): Raster { val off = Math.floorDiv(w - n, 2); return Raster(n, h, BooleanArray(n * h) { this[it % n + off, it / n] }) }
}

/** 모델마다 인쇄하는 순서가 다름 (niimbluelib의 B1 · D110 · D110M_V4) */
enum class Job { B1, D110, V4 }

/** [job]이 없으면 인쇄 순서가 알려지지 않은 모델 · [side] = 라벨을 눕혀 찍음 · [beta] = 공개 목록에서 베타로 적힌 모델 */
enum class Model(val label: String, val ids: List<Int>, val dpi: Int, val job: Job?, val dark: Int = 3, val darkMax: Int = 5, val side: Boolean = false, val beta: Boolean = false) {
    B1_PRO("B1 Pro", listOf(4097), 300, Job.V4), B2_PRO("B2 Pro", listOf(6912), 300, null), B21_C2B("B21 (C2B)", listOf(771, 775), 203, Job.B1), B21S("B21S", listOf(777, 776), 203, Job.D110),
    B1("B1", listOf(4096), 203, Job.B1, beta = true), B1_SE("B1 SE", listOf(4098), 203, null, beta = true), B2("B2", listOf(6913), 203, null, beta = true), B3S("B3S", listOf(256, 260, 262), 203, null, beta = true),
    B21_PRO("B21 Pro", listOf(785), 300, Job.V4, beta = true), D110("D110", listOf(2304, 2305), 203, Job.D110, 2, 3, true, true), M2("M2", listOf(4608), 300, Job.B1, beta = true), N1("N1", listOf(3586), 203, Job.B1, 2, 3, true, true);
    /** 순서를 모르는 모델은 통신 버전으로 고름 (4 이상이면 새 방식) */
    fun jobFor(version: Int) = job ?: if (version >= 4) Job.V4 else Job.B1
    companion object { fun of(id: Int) = entries.firstOrNull { id in it.ids } }
}

data class Printer(val id: Int, val model: Model?, val version: Int, /** 프린터가 알려 준 한 줄 점 수. 모르면 0 */ val told: Int, val battery: Int?) {
    /** 한 줄에 찍는 점. 알려 주지 않으면 보통 폭(48mm · 눕히는 모델은 12mm)으로 봄 */
    val head get() = if (told > 0) told else model?.let { if (it.side) 96 else if (it.dpi == 300) 567 else 384 } ?: 384
    /** 50mm 라벨이 안 들어가는 프린터 */
    val slim get() = head * 25.4 / (model?.dpi ?: 203) < 40
}

class Packet(val cmd: Int, val data: ByteArray = byteArrayOf(1), /** 받을 답. 비어 있으면 답을 기다리지 않음 */ val reply: List<Int> = emptyList()) {
    /** 55 55 · 명령 · 길이 · 내용 · 앞의 셋을 모두 xor · AA AA. 처음 연결 명령만 앞에 03 */
    fun bytes(): ByteArray {
        val sum = data.fold(cmd xor data.size) { a, b -> a xor (b.toInt() and 255) }
        val b = of(0x55, 0x55, cmd, data.size) + data + of(sum, 0xAA, 0xAA)
        return if (cmd == CONNECT) of(3) + b else b
    }
    companion object {
        const val CONNECT = 0xC1
        fun of(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
        fun u16(v: Int) = of(v shr 8 and 255, v and 255)
        /** 조각나거나 붙어 온 신호에서 온전한 것만 꺼내고 나머지를 돌려줌 */
        fun parse(buf: ByteArray): Pair<List<Packet>, ByteArray> {
            val out = mutableListOf<Packet>(); var i = 0
            fun u(k: Int) = buf[k].toInt() and 255
            while (i < buf.size) {
                if (u(i) != 0x55 || i + 1 < buf.size && u(i + 1) != 0x55 || i + 2 < buf.size && u(i + 2) == 0x55) { i++; continue }   // 55가 셋이면 앞의 것은 부스러기
                if (i + 4 > buf.size) break
                val n = u(i + 3); val end = i + n + 7
                if (end > buf.size) break
                var sum = 0; for (k in i + 2..i + 3 + n) sum = sum xor u(k)
                if (sum == u(i + 4 + n) && u(end - 2) == 0xAA && u(end - 1) == 0xAA) { out += Packet(u(i + 2), buf.copyOfRange(i + 4, i + 4 + n)); i = end } else i++
            }
            return out to buf.copyOfRange(i, buf.size)
        }
    }
}

/** 그림과 설정을 프린터 신호로 */
object Page {
    const val GAPS = 1
    private fun u16(v: Int) = Packet.u16(v)
    private fun b(vararg v: Int) = Packet.of(*v)

    fun start(job: Job, pages: Int, dark: Int, paper: Int = GAPS): List<Packet> {
        val d = Packet(0x21, b(dark), listOf(0x31)); val p = Packet(0x23, b(paper), listOf(0x33))
        fun go(x: ByteArray) = Packet(0x01, x, listOf(0x02))
        return when (job) {
            Job.B1 -> listOf(d, p, go(u16(pages) + b(0, 0, 0, 0, 0)))
            Job.V4 -> listOf(p, d, go(u16(pages) + b(0, 0, 0, 0, 0, 1, 0)))   // 색 하나 · 빠르기 1
            Job.D110 -> listOf(d, p, go(b(1)))
        }
    }
    val status get() = Packet(0xA3, b(1), listOf(0xB3))
    val end get() = Packet(0xF3, b(1), listOf(0xF4))

    fun page(job: Job, r: Raster, head: Int): List<Packet> {
        val size = u16(r.h) + u16((r.w + 7) / 8 * 8); val one = u16(1)
        val begin = Packet(0x03, b(1), listOf(0x04)); fun sized(d: ByteArray) = Packet(0x13, d, listOf(0x14))
        return when (job) {
            Job.B1 -> listOf(begin, sized(size + one))
            Job.D110 -> listOf(Packet(0x20, b(1), listOf(0x30)), begin, sized(size), Packet(0x15, one, listOf(0x16)))
            Job.V4 -> listOf(Packet(0xA3, b(1)), sized(size + one + ByteArray(7)))   // 첫 신호를 흘리는 프린터가 있어 상태 묻기를 먼저
        } + rows(r, head) + Packet(0xE3, b(1), listOf(0xE4))
    }

    /** 같은 줄이 이어지면 한 번에. 200줄마다 끊음 */
    private fun rows(r: Raster, head: Int): List<Packet> {
        val out = mutableListOf<Packet>(); var at = 0; var n = 0; var last = ByteArray(0)
        fun flush() { if (n > 0) out += line(at, n, last, head); n = 0 }
        for (y in 0 until r.h) {
            val d = ByteArray((r.w + 7) / 8)
            for (x in 0 until r.w) if (r[x, y]) d[x / 8] = (d[x / 8].toInt() or (0x80 shr x % 8)).toByte()
            if (n > 0 && last.contentEquals(d)) n++ else { flush(); at = y; n = 1; last = d }
            if (y % 200 == 199) flush()
        }
        flush(); return out
    }

    private fun line(at: Int, n: Int, d: ByteArray, head: Int): Packet {
        val c = d.map { Integer.bitCount(it.toInt() and 255) }; val all = c.sum()
        if (all == 0) return Packet(0x84, u16(at) + b(n))
        // 머리를 셋으로 나눠 칸마다 검은 점을 셈. 안 나뉘면 합계
        val part = head / 8 / 3
        val count = if (part > 0 && d.size <= part * 3) IntArray(3) { k -> c.drop(k * part).take(part).sum() } else intArrayOf(0, all and 255, all shr 8)
        val top = u16(at) + b(*count, n)
        if (all > 6) return Packet(0x85, top + d)
        // 점이 6개 이하면 자리만 적음
        val dots = d.indices.flatMap { i -> (0..7).filter { d[i].toInt() and (0x80 shr it) != 0 }.map { i * 8 + it } }
        return Packet(0x83, dots.fold(top) { a, x -> a + u16(x) })
    }
}

class PrintFail(message: String) : Exception(message)

/** 프린터와 바이트를 주고받는 길 (블루투스 · 시험용 가짜). 끊기면 [got]이 닫힘 */
interface Wire { suspend fun send(b: ByteArray); val got: Channel<ByteArray> }

class Niimbot(private val wire: Wire) {
    private var left = ByteArray(0)

    private suspend fun ask(p: Packet, ms: Long = 1000): Packet? = try {
        if (p.reply.isNotEmpty()) { left = ByteArray(0); while (wire.got.tryReceive().isSuccess) Unit }
        wire.send(p.bytes())
        if (p.reply.isEmpty()) null else withTimeoutOrNull(ms) {
            var hit: Packet? = null
            while (hit == null) {
                val (l, rest) = Packet.parse(left + wire.got.receive()); left = rest
                for (g in l) when {
                    g.cmd == 0xDB -> throw PrintFail(why(g.data.firstOrNull()?.toInt() ?: 0))
                    g.cmd == 0x00 -> throw PrintFail("이 프린터가 받지 않는 명령이에요")
                    hit == null && g.cmd in p.reply -> hit = g
                }
            }
            hit
        }
    } catch (_: ClosedReceiveChannelException) { throw PrintFail(LOST) }

    private suspend fun need(p: Packet, ms: Long = 1000): Packet = ask(p, ms) ?: if (p.reply.isEmpty()) p else throw PrintFail("프린터가 답하지 않아요. 껐다 켜고 다시 해 주세요")
    /** 없어도 되는 정보 */
    private suspend fun info(cmd: Int, k: Int, vararg r: Int) = try { ask(Packet(cmd, Packet.of(k), r.toList()))?.data } catch (e: PrintFail) { if (e.message == LOST) throw e else null }
    private fun ByteArray.u(i: Int) = this[i].toInt() and 255

    /** 연결 인사와 모델 · 통신 버전 · 배터리 · 머리 폭 */
    suspend fun hello(): Printer {
        val v = when (need(Packet(Packet.CONNECT, Packet.of(1), listOf(0xC2))).data.firstOrNull()?.toInt()) {
            2 -> 1
            3 -> need(Packet(0xA5, Packet.of(1), listOf(0xB5))).data.let { d -> if (d.size < 13) 0 else (d.u(11) * 100 + d.u(12)).let { if (it >= 302) 5 else if (it >= 300) 4 else if (it >= 204) 3 else 0 } }
            else -> 0
        }
        val m = info(0x40, 8, 0x48)?.takeIf { it.isNotEmpty() } ?: throw PrintFail("모델을 읽지 못했어요. 다시 연결해 주세요")
        val id = (m.u(0) shl 8) + if (m.size > 1) m.u(1) else 0
        val bat = info(0x40, 10, 0x4A)?.takeIf { it.isNotEmpty() }?.u(0)?.let { if (it <= 4) it * 25 else it }
        val h = info(0xDC, 3, 0xDF)?.takeIf { it.size == 10 }
        return Printer(id, Model.of(id), v, h?.let { (it.u(4) shl 8) + it.u(5) } ?: 0, bat)
    }

    /** [pages] = 이미 프린터 해상도로 그린 라벨. [step] = 지금까지 다 찍은 장 수 */
    suspend fun print(p: Printer, pages: List<Raster>, dark: Int, step: (Int) -> Unit = {}) {
        val m = p.model ?: throw PrintFail("아직 모르는 님봇이에요 (번호 ${p.id})")
        val job = m.jobFor(p.version)
        val art = pages.map { r -> (if (m.side) r.turned() else r).let { if (it.w > p.head) it.fit(p.head) else it } }
        try {
            Page.start(job, art.size, dark.coerceIn(1, m.darkMax)).forEach { need(it) }
            art.forEachIndexed { i, r ->
                Page.page(job, r, p.head).forEach { need(it, 10_000) }
                if (job == Job.D110) finished(i + 1, step)
            }
            if (job != Job.D110) finished(art.size, step)
        } catch (e: PrintFail) {
            // 여러 장을 이어 보내는 방식은 멈추기 전에 나온 장 수를 물어봐야 앎 (이어서 뽑을 때 겹치지 않게)
            if (job != Job.D110 && e.message != LOST) try { ask(Page.status)?.data?.takeIf { it.size >= 4 }?.let { step(((it.u(0) shl 8) + it.u(1)).coerceAtMost(art.size)) } } catch (_: PrintFail) {}
            throw e
        } finally {
            withContext(NonCancellable) { try { ask(Page.end); if (job == Job.V4) ask(Packet(0xDC, Packet.of(1))) } catch (_: PrintFail) {} }
        }
    }

    private suspend fun finished(n: Int, step: (Int) -> Unit) {
        repeat(200) {
            val d = need(Page.status, 5000).data
            if (d.size < 4) throw PrintFail("인쇄 상태를 읽지 못했어요")
            if (d.size == 10 && d.u(6) != 0) throw PrintFail(why(d.u(6)))
            val at = (d.u(0) shl 8) + d.u(1); step(at.coerceAtMost(n)); if (at >= n) return
            delay(300)
        }
        throw PrintFail("인쇄가 끝났다는 답이 없어요")
    }

    companion object {
        const val LOST = "프린터와 연결이 끊겼어요"
        fun why(k: Int) = when (k) {
            1 -> "뚜껑이 열려 있어요"; 2, 8 -> "라벨이 없어요"; 3, 4 -> "프린터 배터리가 모자라요"; 5 -> "프린터에서 멈췄어요"; 7 -> "프린터가 뜨거워요. 잠시 뒤에 다시 해 주세요"
            9 -> "프린터가 다른 일을 하고 있어요"; 11 -> "프린터가 너무 차가워요"; 13, 14, 15 -> "리본을 확인해 주세요"; 16, 17 -> "이 프린터에 맞지 않는 라벨이에요"; else -> "프린터가 멈췄어요 (번호 $k)"
        }
    }
}
