package com.keendult.pour.test.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import com.keendult.pour.test.R
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** 라벨 크기 (mm) */
data class Mm(val w: Int, val h: Int) {
    /** 이름 · 한 줄 · QR만 들어가는 얇은 라벨 */
    val slim get() = h < 20
    /** 추출 기록까지 들어가는 긴 라벨 */
    val long get() = h >= 55
    val key get() = "${w}x$h"
    override fun toString() = "$w × $h"
    companion object {
        val SMALL = Mm(50, 30); val LONG = Mm(50, 80)
        val ALL = listOf(SMALL, LONG, Mm(50, 50), Mm(40, 60), Mm(40, 30), Mm(40, 20), Mm(30, 20), Mm(50, 15), Mm(40, 12))
        val W = 20..50; val H = 12..100
        fun of(s: String?) = s?.split("x")?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 2 && it[0] in W && it[1] in H }?.let { Mm(it[0], it[1]) }
    }
}

/** 라벨에서 넣고 뺄 수 있는 것. 이름과 무게는 늘 들어감 */
fun labelItems(k: String): List<Pair<String, String>> = listOf("s" to "로스터리", "no" to "로스터리 노트", "o" to "원산지", "v" to "품종", "p" to "가공", "r" to "로스팅 날") +
    (if (k == "f") listOf("f" to "얼린 날", "a" to "얼릴 때 며칠째", "k" to "소분 번호") else listOfNotNull("f" to "담은 날", "a" to "마시기 좋은 때", ("k" to "소분 번호").takeIf { k == "r" })) + ("q" to "QR")
/** 처음 넣는 것. [bare] = 긴 라벨인데 추출 기록이 없어 빈자리가 큼 → 원두 정보로 채움 */
fun firstItems(k: String, bare: Boolean): Set<String> = (if (k == "f") setOf("s", "no", "f", "a", "k", "q") else if (k == "r") setOf("s", "no", "r", "f", "k", "q") else setOf("s", "no", "r", "f", "a", "q")) + if (bare) setOf("o", "v", "p") else emptySet()

/** 봉지 라벨 한 장에 들어갈 것. grams: 라벨에 적을 무게 글 */
data class LabelSpec(val bean: Bean, val pack: Pack, val grams: String, val size: Mm, val items: Set<String>, val record: Record? = null, val message: String = "")

/** 추출 기록 라벨. [bean] = 기록에 고른 원두(지웠으면 null), [dripper] = 레시피의 드리퍼 */
data class RecordSpec(val record: Record, val bean: Bean?, val dripper: String, val size: Mm, val qr: Boolean)

/** 그린 라벨과, 자리가 모자라 뺀 것들의 이름 */
class Art(val pic: Bitmap, val lost: List<String>, val size: Mm)

/**
 * 라벨: mm로 그려 프린터 해상도의 흑백으로. 50×30 · 50×80은 맞춰 둔 배치, 높이 20 미만은 한 줄 배치,
 * 나머지는 [solve]가 다 들어가는 가장 큰 글자를 찾고 그래도 안 되면 덜 중요한 것부터 뺌.
 * 글자는 모두 굵게(700), 선은 0.4mm부터: 얇은 획은 B21에서 갈색으로 보임(2026-12-23 사용자 사진).
 * 긴 글은 두 줄 → 글자 줄이기 → …, 없는 값은 칸째 빼고 위로 당김.
 */
class LabelPrinter(ctx: Context) {
    private val faces = listOf(700).associateWith { w ->
        val f = Font.Builder(ctx.resources, R.font.pretendard).setFontVariationSettings("'wght' $w").setWeight(w).build()
        Typeface.CustomFallbackBuilder(FontFamily.Builder(f).build()).build()
    }
    private var k = 300 / 25.4f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
    private lateinit var c: Canvas

    fun draw(s: LabelSpec, dpi: Int = 300) = art(s, dpi).pic
    fun draw(s: RecordSpec, dpi: Int = 300) = art(s, dpi).pic
    fun art(s: LabelSpec, dpi: Int = 300): Art { var lost = emptyList<String>(); val b = page(s.size, dpi) { w, h -> when { s.size == Mm.SMALL -> small(s); s.size == Mm.LONG -> tall(s); s.size.slim -> lost = slim(s, w, h); else -> lost = free(s, w, h) } }; return Art(b, lost, s.size) }
    fun art(s: RecordSpec, dpi: Int = 300): Art { var lost = emptyList<String>(); val b = page(s.size, dpi) { w, h -> when { s.size == Mm.SMALL -> recSmall(s); s.size == Mm.LONG -> recTall(s); s.size.slim -> recSlim(s, w, h); else -> lost = recFree(s, w, h) } }; return Art(b, lost, s.size) }

    private fun page(m: Mm, dpi: Int, ink: (Float, Float) -> Unit): Bitmap {
        k = dpi / 25.4f
        val w = m.w; val h = m.h
        val b = Bitmap.createBitmap((w * k).roundToInt(), (h * k).roundToInt(), Bitmap.Config.ARGB_8888)
        c = Canvas(b).apply { drawColor(Color.WHITE) }
        ink(w.toFloat(), h.toFloat())
        // 열전사는 흑백 점이라 회색을 없앰
        val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        for (i in px.indices) px[i] = if (Color.red(px[i]) < 150) Color.BLACK else Color.WHITE
        b.setPixels(px, 0, b.width, 0, 0, b.width, b.height)
        return b
    }

    private fun wd(s: String, z: Float, w: Int): Float { p.typeface = faces[w]; p.textSize = z * k; return p.measureText(s) / k }

    private fun tx(text: String, x: Float, y: Float, size: Float, w: Int = 700, al: Paint.Align = Paint.Align.LEFT, mx: Float = 99f, lo: Float = size * .85f): Float {
        var s = text; if (s.isEmpty()) return 0f
        var z = size
        while (wd(s, z, w) > mx && z > lo) z -= .1f
        if (wd(s, z, w) > mx) { while (s.isNotEmpty() && wd("$s…", z, w) > mx) s = s.dropLast(1); s = s.trimEnd(' ', '·') + "…" }
        val r = wd(s, z, w)
        p.textAlign = al; p.style = Paint.Style.FILL; c.drawText(s, x * k, y * k, p); p.textAlign = Paint.Align.LEFT
        return r
    }

    /** 이름: 한 줄에 되면 한 줄, 아니면 두 줄. 줄 수를 돌려줌 */
    private fun name(s: String, x: Float, y: Float, mx: Float, z1: Float, z2: Float, lo: Float, b: Int = 700, /** 두 줄일 때 위로 */ up: Float = 0f): Int {
        var z = z1
        while (wd(s, z, b) > mx && z > z2) z -= .1f
        if (wd(s, z, b) <= mx) { tx(s, x, y + z2 * .45f + .2f, z, b); return 1 }
        fun cut(z: Float): Pair<String, String> {
            val w = s.split(" ").toMutableList(); var a = ""
            while (w.isNotEmpty() && wd((if (a.isEmpty()) "" else "$a ") + w[0], z, b) <= mx) a += (if (a.isEmpty()) "" else " ") + w.removeAt(0)
            if (a.isEmpty()) { var n = s.length; while (n > 1 && wd(s.take(n), z, b) > mx) n--; return s.take(n) to s.drop(n) }
            return a to w.joinToString(" ")
        }
        z = z2; var l = cut(z)
        while (wd(l.second, z, b) > mx && z > lo) { z -= .05f; l = cut(z) }
        tx(l.first, x, y - up, z, b); tx(l.second, x, y - up + z * (if (up > 0) 1.14f else 1.18f), z, b, mx = mx, lo = z)
        return 2
    }

    private fun line(x: Float, y: Float, x2: Float, y2: Float, t: Float = .5f) { p.strokeWidth = t * k; c.drawLine(x * k, y * k, x2 * k, y2 * k, p) }

    private fun qr(s: String, x: Float, y: Float, z: Float) {
        val m = Encoder.encode(s, ErrorCorrectionLevel.M).matrix
        val u = floor(z * k / m.width).toInt(); val o = ((z * k - u * m.width) / 2).roundToInt()
        val l = (x * k).roundToInt() + o; val t = (y * k).roundToInt() + o
        p.isAntiAlias = false
        for (r in 0 until m.height) for (i in 0 until m.width) if (m[i, r].toInt() == 1) c.drawRect((l + i * u).toFloat(), (t + r * u).toFloat(), (l + (i + 1) * u).toFloat(), (t + (r + 1) * u).toFloat(), p)
        p.isAntiAlias = true
    }

    private fun cells(all: List<Pair<String, String>>, l: Float, r: Float, y: Float, size: Float = 3.2f, /** 값 위에 이름을 적음 */ named: Boolean = true) {
        val q = all.filter { it.second.isNotEmpty() }; if (q.isEmpty()) return
        var z = size; var nz = 2.4f
        fun ws() = q.map { max(if (named) wd(it.first, nz, 700) else 0f, wd(it.second, z, 700)) }
        var w = ws()
        while (w.sum() + (q.size - 1) * 2.4f > r - l && z > 2.2f) { z -= .1f; if (named) nz = min(nz, max(2f, z)); w = ws() }
        val gap = min(if (named) 6f else 12f, if (q.size > 1) (r - l - w.sum()) / (q.size - 1) else 0f)
        var x = l
        q.forEachIndexed { i, (a, b) ->
            if (i > 0 && named) line(x - gap / 2, y - 1.5f, x - gap / 2, y + 3.6f, .4f)
            if (named) tx(a, x, y, nz); tx(b, x, y + (if (named) 3.9f else 0f), z, 700); x += w[i] + gap
        }
    }

    private fun until(b: Bean) = b.roast?.let { md((it + b.peak * DAY).toLong()) + "까지" }.orEmpty()
    private fun roasted(b: Bean) = b.roast?.let(::md).orEmpty()
    private fun agedAt(b: Bean, x: Pack) = if (b.roast == null) "" else "${b.ageOf(x)}일째"

    /** 이 라벨에 실제로 적을 것: 고른 것 가운데 값이 있는 것 */
    private fun has(o: LabelSpec): Set<String> { val b = o.bean; val own = o.pack.k != "g"
        return o.items.filterTo(mutableSetOf()) { when (it) { "s" -> b.roaster.isNotEmpty(); "no" -> b.notes.isNotEmpty(); "o" -> b.origin.isNotEmpty(); "v" -> b.variety.isNotEmpty(); "p" -> b.process.isNotEmpty(); "r" -> b.roast != null; "a" -> b.roast != null; "k" -> own; "q" -> own || o.record?.url != null; else -> true } }
    }
    private fun dates(o: LabelSpec, use: Set<String>): List<Pair<String, String>> { val b = o.bean; val x = o.pack; val ice = x.k == "f"
        return listOfNotNull(("얼린 날" to md(x.frozenOn)).takeIf { ice && "f" in use }, ("얼릴 때" to agedAt(b, x)).takeIf { ice && "a" in use }, ("담은 날" to md(x.at)).takeIf { !ice && "f" in use }, ("로스팅" to roasted(b)).takeIf { "r" in use }, ("마시기 좋은 때" to until(b)).takeIf { !ice && "a" in use })
    }
    private fun names(k: String, lost: Collection<String>) = labelItems(k).filter { it.first in lost }.map { it.second }
    private fun code(o: LabelSpec) = if (o.pack.k != "g") packQr(o.bean, o.pack) else o.record?.url

    /** 얇은 라벨: 이름 두 줄 · 무게 · 날짜와 번호 · QR만. 15mm 라벨도 좁은 프린터에서는 가운데 12mm만 찍힘 */
    private fun slim(o: LabelSpec, w: Float, h: Float): List<String> {
        val x = o.pack; val ice = x.k == "f"; val day = if (ice) x.frozenOn else x.at; val big = h > 13; val m = if (big) 1.9f else 1.2f; val z = if (big) 9.6f else 9.2f; val use = has(o)
        val q = x.k != "g" && "q" in use && w >= 30; val r = if (q) w - z - m - 1.2f else w - m
        name(o.bean.label, m, if (big) 4.8f else 3.8f, r - m, if (big) 4f else 3.6f, if (big) 3.2f else 2.9f, if (big) 2.7f else 2.5f)
        val y = h - if (big) 2.3f else 1.4f
        val g = tx(o.grams + "g", m, y, if (big) 3.5f else 3.1f, 700)
        val t = listOfNotNull((md(day) + if (ice) " 얼림" else " 담음").takeIf { "f" in use }, "${x.no}번".takeIf { "k" in use }).joinToString(" · ")
        val room = r - m - g - 1.4f; val s = if (wd(t, 1.7f, 700) > room) t.substringBefore(" · ").let { if (wd(it, 1.7f, 700) > room) md(day).takeIf { "f" in use }.orEmpty() else it } else t
        if (room > 5) tx(s, m + g + 1.4f, y, if (big) 2.4f else 2.2f, 700, mx = room, lo = 1.7f)
        if (q) qr(packQr(o.bean, x), w - z - m, (h - z) / 2, z)
        return names(x.k, use - setOf("f", "k") - (if (q) setOf("q") else emptySet()))
    }

    // ---------- 크기가 자유로운 배치 ----------
    private fun wrap(t: String, z: Float, mx: Float): List<String> {
        if (wd(t, z, 700) <= mx) return listOf(t)
        val w = t.split(" ").toMutableList(); var a = w.removeAt(0)
        while (w.isNotEmpty() && wd(a + " " + w[0], z, 700) <= mx) a += " " + w.removeAt(0)
        return if (w.isEmpty()) listOf(a) else listOf(a, w.joinToString(" "))
    }
    /** 이름: 조금 줄여 한 줄 → 두 줄 → 더 줄이기. 그래도 넘치면 그릴 때 …로 */
    private fun fit(t: String, z: Float, mx: Float, lo: Float): Pair<List<String>, Float> {
        var q = z; while (wd(t, q, 700) > mx && q > z * .8f) q -= .05f
        if (wd(t, q, 700) <= mx) return listOf(t) to q
        q = z * .86f; while (q > lo && wrap(t, q, mx).any { wd(it, q, 700) > mx }) q -= .05f
        return wrap(t, q, mx) to q
    }

    /** 위에서 아래로 쌓기. [f] = 글자 배율, [put]이 거짓이면 재기만 함. QR은 오른쪽 아래, 글은 QR을 비켜 감 */
    private inner class Flow(val w: Float, val h: Float, val f: Float, val put: Boolean, val code: String?) {
        val m = (w * .055f).coerceIn(1.5f, 3f); var y = m; var bad = false
        // 203dpi 프린터에서도 QR 한 칸이 3점은 되게
        val z = code?.let { max(Encoder.encode(it, ErrorCorrectionLevel.M).matrix.width * 3 * 25.4f / 203 + .15f, min(14f, min((h - 2 * m) * .52f, w * .3f))) } ?: 0f
        private val qy = h - m - z
        fun lim(at: Float) = if (code != null && at > qy - .6f) w - 2 * m - z - 1.6f else w - 2 * m
        fun title(t: String) {
            var mx = w - 2 * m; var p = fit(t, 4.4f * f, mx, 2.5f)
            // 낮은 라벨에서 이름이 QR 옆까지 내려오면 QR을 비켜 다시 맞춤
            if (code != null && y + p.second * (if (p.first.size > 1) 2.3f else 1.1f) > qy) { mx = w - 2 * m - z - 1.6f; if (mx < 12) bad = true; p = fit(t, 4.4f * f, mx, 2.5f) }
            val (l, q) = p
            l.forEachIndexed { i, s -> y += q * if (i > 0) 1.16f else .92f; if (put) tx(s, m, y, q, mx = mx, lo = q) }
            y += 1.5f * f
        }
        fun text(t: String, size: Float, gap: Float, two: Boolean = false) {
            if (t.isEmpty()) return
            val s = size * f; val mx = lim(y + s); if (mx < 6) { bad = true; return }
            (if (two) wrap(t, s, mx) else listOf(t)).forEachIndexed { i, q -> if (f > .82f && wd(q, s, 700) > mx * if (two) 1f else 1.12f) bad = true; y += s * if (i > 0) 1.16f else .92f; if (put) tx(q, m, y, s, mx = mx, lo = s * .7f) }
            y += gap * f
        }
        fun rule(up: Float, down: Float) { if (put) line(m, y + up, m + lim(y + .6f), y + up, .45f); y += down * f }
        fun weight(g: String, side: String) {
            val s = 4.8f * f; y += s * .8f; val a = wd(g, s, 700); if (a > lim(y)) bad = true; if (put) tx(g, m, y, s, mx = lim(y))
            if (side.isNotEmpty()) { val n = 2.5f * f; if (a + 2 + wd(side, n, 700) > lim(y)) bad = true else if (put) tx(side, m + a + 2, y, n) }
            y += 1.4f * f
        }
        fun pairs(all: List<Pair<String, String>>) {
            val kz = 2.2f * f; val vz = 3 * f; var row = mutableListOf<Pair<String, String>>(); var used = 0f
            fun wide(c: Pair<String, String>) = max(wd(c.first, kz, 700), wd(c.second, vz, 700))
            fun flush() {
                if (row.isEmpty()) return
                y += kz * .95f; var x = m
                row.forEachIndexed { i, c -> if (put) { if (i > 0) line(x - 1.5f * f, y - kz * .7f, x - 1.5f * f, y + vz, .4f); tx(c.first, x, y, kz); tx(c.second, x, y + vz * 1.05f, vz) }; x += wide(c) + 3 * f }
                y += vz * 1.05f + 1.2f * f; row = mutableListOf(); used = 0f
            }
            all.filter { it.second.isNotEmpty() }.forEach { c ->
                val a = wide(c); if (row.isNotEmpty() && used + 3 * f + a > lim(y + kz + vz)) flush()
                if (a > lim(y + kz + vz)) bad = true
                used += (if (row.isEmpty()) 0f else 3 * f) + a; row += c
            }
            flush()
        }
        fun facts(l: List<Pair<String, String>>) {
            if (l.isEmpty()) return
            if (h < 45) { text(l.joinToString(" · ") { it.second }, 2.4f, .6f); return }
            y += .6f * f; val x = l.maxOf { wd(it.first, 2.1f * f, 700) } + 1.6f
            l.forEach { (a, t) -> y += 2.8f * f; val room = lim(y) - x; if (wd(t, 2.7f * f, 700) > room * 1.12f) bad = true; if (put && room > 3) { tx(a, m, y, 2.1f * f); tx(t, m + x, y, 2.7f * f, mx = room, lo = 1.9f) }; y += .9f * f }
        }
        fun end(): Boolean { if (put && code != null) qr(code, w - m - z, qy, z); return !bad && y <= h - m + .6f }
    }
    /** 다 들어가는 가장 큰 배율을 찾아 그림. 가장 작아도 안 되면 [drop] 차례로 뺌. 뺀 것을 돌려줌 */
    private fun solve(w: Float, h: Float, first: Set<String>, drop: List<String>, code: String?, body: Flow.(Set<String>) -> Unit): List<String> {
        val use = first.toMutableSet(); val lost = mutableListOf<String>()
        // 폭이 좁으면 QR이 글자리를 다 차지하므로 먼저 뺌
        if ("q" in use && (code == null || w < 30 && h < 40)) { use -= "q"; if (code != null) lost += "q" }
        while (true) {
            var f = 1.45f
            while (f >= .8f) { if (Flow(w, h, f, false, code.takeIf { "q" in use }).run { body(use); end() }) { Flow(w, h, f, true, code.takeIf { "q" in use }).run { body(use); end() }; return lost }; f -= .02f }
            val d = drop.firstOrNull { it in use }
            if (d == null) { Flow(w, h, .8f, true, null).run { body(use); end() }; return lost }
            use -= d; lost += d
        }
    }
    private fun brewed(r: Record) = listOfNotNull(r.dose?.let { "원두 ${it.n()}g" }, "물 ${r.poured.roundToInt()}g") to listOfNotNull(r.temp?.let { "${it.n()}°C" }, r.seconds.takeIf { it > 0 }?.let(::clock))

    private fun free(o: LabelSpec, w: Float, h: Float): List<String> {
        val b = o.bean; val x = o.pack; val ice = x.k != "g"; val rec = o.record.takeIf { o.size.long }
        val all = has(o) + (if (rec != null) setOf("rec") else emptySet()) + if (!ice && o.message.isNotBlank() && o.size.long) setOf("msg") else emptySet()
        val lost = solve(w, h, all, listOf("rec", "p", "v", "o", "msg", "r", "a", "k", "s", "no", "f", "q"), code(o)) { u ->
            title(b.label); if ("s" in u) text(b.roaster, 2.5f, .9f); if ("no" in u) text(b.notes, 2.7f, .9f, w < 36 || h >= 40); rule(.3f, 1.5f)
            weight(o.grams + "g", if ("k" in u) "${x.no}번 소분" else ""); pairs(dates(o, u))
            facts(listOfNotNull(("원산지" to b.origin).takeIf { "o" in u }, ("품종" to b.variety).takeIf { "v" in u }, ("가공" to b.process).takeIf { "p" in u }))
            if (rec != null && "rec" in u) { rule(.4f, 1.9f); text(if (ice) "가장 좋았던 추출" else "이렇게 내려 보세요", 2f, .7f); text(rec.name, 2.9f, .8f); val (a, c) = brewed(rec); text(a.joinToString(" · "), 2.3f, .7f); text(c.joinToString(" · "), 2.3f, .3f) }
            if ("msg" in u) text(o.message, 2.6f, .3f)
        }
        return names(x.k, lost) + (if ("rec" in lost) listOf("추출 기록") else emptyList()) + if ("msg" in lost) listOf("한마디") else emptyList()
    }

    private fun recFree(o: RecordSpec, w: Float, h: Float): List<String> {
        val r = o.record; val t = r.bean ?: o.bean?.label.orEmpty(); val from = listOf(o.bean?.roaster.orEmpty(), o.bean?.notes.orEmpty()).filter { it.isNotEmpty() }.joinToString(" · ")
        val mill = listOf(r.grinder.orEmpty(), r.setting.orEmpty()).filter { it.isNotEmpty() }.joinToString(" "); val taste = r.flavors.joinToString(" · "); val memo = r.memo?.replace(Regex("\\s+"), " ").orEmpty()
        val said = listOf("s" to "로스터리", "n" to "레시피", "g" to "분쇄도", "t" to "온도", "c" to "시간", "d" to "날짜", "l" to "내 맛", "m" to "메모", "q" to "QR")
        val all = setOfNotNull("s".takeIf { from.isNotEmpty() }, "n".takeIf { t.isNotEmpty() }, "g".takeIf { mill.isNotEmpty() }, "t".takeIf { degrees(r).isNotEmpty() }, "c".takeIf { took(r).isNotEmpty() }, "d", "l".takeIf { taste.isNotEmpty() }, "m".takeIf { memo.isNotEmpty() }, "q".takeIf { o.qr && r.url != null && h >= 40 })
        val lost = solve(w, h, all, listOf("m", "l", "s", "n", "t", "g", "c", "q", "d"), r.url) { u ->
            title(t.ifEmpty { r.name }); if ("s" in u) text(from, 2.4f, .9f, h >= 40); rule(.3f, 1.5f)
            weight(ratio(r), ""); pairs(listOfNotNull(("온도" to degrees(r)).takeIf { "t" in u }, ("시간" to took(r)).takeIf { "c" in u }, ("날짜" to md(r.date)).takeIf { "d" in u }))
            if ("n" in u) text(r.name, 2.8f, .9f); if ("g" in u) text(mill, 2.6f, .9f, true); if ("l" in u) text(taste, 2.6f, .9f); if ("m" in u) text(memo, 2.3f, .4f, true)
        }
        return said.filter { it.first in lost }.map { it.second }
    }

    // ---------- 추출 기록 (웹 LB의 recS · recL과 같은 자리) ----------
    /** 분쇄도: 값은 자르지 않고 그라인더 이름만 줄임 */
    private fun grind(n: String, v: String, x: Float, y: Float, z: Float, mx: Float) {
        val w = if (v.isEmpty()) 0f else wd(v, z, 700) + 1.4f
        val lo = min(2.3f, z * .8f); val room = mx - w
        // 두어 글자밖에 못 들어가면 '코…'처럼 되니 이름을 빼고 값만
        val a = if (v.isNotEmpty() && room < 7 && wd(n, lo, 700) > room) 0f else tx(n, x, y, z * .9f, 700, mx = room, lo = lo)
        tx(v, x + if (a > 0) a + 1.4f else 0f, y, z, 700, mx = mx)
    }
    private fun ratio(r: Record) = (r.dose?.takeIf { it > 0 }?.let { "${it.n()}→" } ?: "") + "${r.poured.roundToInt()}g"
    private fun took(r: Record) = if (r.seconds > 0) clock(r.seconds) else ""
    private fun degrees(r: Record) = r.tempC?.let { "${it.n()}°C" }.orEmpty()

    /** 네 줄: 원두 · 로스터리와 날짜 · 숫자 셋 · 레시피와 분쇄도 */
    private fun recSmall(o: RecordSpec) {
        val r = o.record; val t = r.bean ?: o.bean?.label.orEmpty(); val g = r.grinder.orEmpty(); val v = r.setting.orEmpty()
        name(t.ifEmpty { r.name }, 2.5f, 5.4f, 45f, 4.8f, 3.3f, 2.8f, up = .7f)
        tx(listOf(o.bean?.roaster.orEmpty(), o.bean?.notes.orEmpty()).filter { it.isNotEmpty() }.joinToString(" · "), 2.5f, 12.5f, 2.8f, mx = 34f)
        tx(md(r.date), 47.5f, 12.5f, 2.8f, al = Paint.Align.RIGHT)
        line(2.5f, 14.4f, 47.5f, 14.4f, .6f)
        cells(listOf("" to ratio(r), "" to degrees(r), "" to took(r)), 2.5f, 47.5f, 20.4f, 4.8f, false)
        val left = if (t.isEmpty()) r.flavors.joinToString(" · ") else r.name
        // 분쇄도 값은 다 적고, 레시피와 그라인더 이름이 자리를 나눔
        val gw = if (g.isEmpty() && v.isEmpty()) 0f else min((if (g.isEmpty()) 0f else wd(g, 3.06f, 700) + 1.4f) + wd(v, 3.4f, 700) + .1f, if (left.isEmpty()) 45f else 20f)
        if (gw > 0) {
            val k = if (v.isEmpty()) 0f else tx(v, 47.5f, 26.8f, 3.4f, 700, Paint.Align.RIGHT, gw) + 1.4f
            if (g.isNotEmpty() && (gw - k >= 7 || k == 0f || wd(g, 2.7f, 700) <= gw - k)) tx(g, 47.5f - k, 26.8f, 3.06f, 700, Paint.Align.RIGHT, gw - k, 2.3f)
        }
        tx(left, 2.5f, 26.8f, 3.2f, mx = 45f - if (gw > 0) gw + 2 else 0f)
    }

    private fun recTall(o: RecordSpec) {
        val r = o.record; val b = o.bean; val t = r.bean ?: b?.label.orEmpty(); val g = r.grinder.orEmpty(); val v = r.setting.orEmpty(); val l = 3f; val e = 47f
        var dr = o.dripper
        if (dr.isNotEmpty() && g.isNotEmpty() && min(15f, wd(dr, 3f, 700)) + 3 + wd(g, 2.3f, 700) + 1.4f + wd(v, 3.2f, 700) > 44) dr = ""   // 자리가 모자라면 드리퍼보다 그라인더 이름을 살림
        var d = if (name(t.ifEmpty { r.name }, l, 6.4f, 44f, 5f, 4f, 2.2f) > 1) 2.4f else 0f
        val ro = b?.roaster.orEmpty(); val no = b?.notes.orEmpty()
        tx(ro, l, 11.8f + d, 2.5f, 700, mx = 44f); if (ro.isEmpty()) d -= 3.6f
        tx(no, l, 15.8f + d, 2.9f, 700, mx = 44f, lo = 2.3f); if (no.isEmpty()) d -= 4
        line(l, 17.6f + d, e, 17.6f + d, .5f)
        tx(if (t.isEmpty()) "추출 기록" else r.name, l, 22f + d, 3.4f, 700, mx = 29f)
        tx(java.text.SimpleDateFormat("yyyy.M.d", java.util.Locale.US).format(java.util.Date(r.date)), e, 22f + d, 2.2f, 700, Paint.Align.RIGHT)
        cells(listOf("원두 → 물" to ratio(r), "비율" to r.dose?.takeIf { it > 0 }?.let { "1:${(r.poured / it).n()}" }.orEmpty(), "온도" to degrees(r), "시간" to took(r)), l, e, 26f + d)
        var y = 33.2f + d
        if (dr.isNotEmpty() || g.isNotEmpty() || v.isNotEmpty()) {
            var x = l; val gr = g.isNotEmpty() || v.isNotEmpty()
            if (dr.isNotEmpty()) { tx("드리퍼", l, y, 2.4f); x = l + max(6.5f, tx(dr, l, y + 3.9f, 3f, 700, mx = if (gr) 15f else 44f, lo = 2.2f)) + 3 }
            if (gr) { if (dr.isNotEmpty()) line(x - 1.5f, y - 1.3f, x - 1.5f, y + 3.6f, .4f); tx("분쇄도", x, y, 2.4f); grind(g, v, x, y + 3.9f, 3.2f, e - x) }
            y += 6.8f
        }
        val s = r.samples
        if (s.size > 5) {
            val h = 57 - y; val end = max(r.seconds, s.last().t).toFloat(); val top = (s.maxOf { it.w } * 1.05).toFloat().takeIf { it > 0 } ?: 1f
            line(l, 57f, e, 57f, .4f)
            val path = android.graphics.Path(); s.forEachIndexed { i, q -> val px = (l + q.t.toFloat() / end * 44) * k; val py = (y + h - max(0f, q.w.toFloat()) / top * h) * k; if (i == 0) path.moveTo(px, py) else path.lineTo(px, py) }
            p.style = Paint.Style.STROKE; p.strokeWidth = .8f * k; p.strokeJoin = Paint.Join.ROUND; c.drawPath(path, p); p.style = Paint.Style.FILL
            val gap = if (end > 600) 180 else if (end > 300) 120 else 60; var at = gap
            while (at < end * .97f) { tx(clock(at.toDouble()), min(e - 2.5f, l + at / end * 44), 59.6f, 2.4f, 700, Paint.Align.CENTER); at += gap }
        }
        val u = if (o.qr) r.url else null; val m = if (u != null) 26f else 44f; var q = 64.2f; val fl = r.flavors.joinToString(" · "); val memo = r.memo?.replace(Regex("\\s+"), " ").orEmpty()
        if (fl.isNotEmpty()) { tx("내 맛", l, q, 2.4f); tx(fl, l, q + 3.8f, 2.8f, 700, mx = m, lo = 2.2f); q += 7.8f }
        if (memo.isNotEmpty()) { tx("메모", l, q, 2.4f); name(memo, l, q + 3.2f, m, 2.5f, 2.4f, 2.1f, 700) }
        if (fl.isEmpty() && memo.isEmpty()) tx("더블블룸", l, 76f, 2.6f, 700)
        if (u != null) { qr(u, 31.5f, 61f, 15f); tx("이 기록 보기", 39f, 78.6f, 2.2f, 700, Paint.Align.CENTER) }
    }

    /** 좁은 프린터: 이름 두 줄 · 날짜 · 시간 · 분쇄도만 */
    private fun recSlim(o: RecordSpec, w: Float, h: Float) {
        val r = o.record; val big = h > 13; val m = if (big) 1.9f else 1.2f; val y = h - if (big) 2.3f else 1.4f; val z = if (big) 3f else 2.7f
        name(r.bean ?: o.bean?.label ?: r.name, m, if (big) 4.8f else 3.8f, w - 2 * m, if (big) 4f else 3.6f, if (big) 3.2f else 2.9f, if (big) 2.7f else 2.5f)
        val a = tx(listOf(md(r.date), took(r)).filter { it.isNotEmpty() }.joinToString(" · "), m, y, z, 700)
        if (w - 2 * m - a > 8) grind(r.grinder.orEmpty(), r.setting.orEmpty(), m + a + 2, y, z, w - 2 * m - a - 2)
    }

    /** 50 × 30. 뺀 줄만큼 이름과 남은 글자가 커짐 */
    private fun small(o: LabelSpec) {
        val b = o.bean; val x = o.pack; val u = has(o); val q = x.k != "g" && "q" in u; val r = if (q) 33.5f else 47.5f
        val a = listOf(b.roaster.takeIf { "s" in u }, b.origin.takeIf { "o" in u }, b.variety.takeIf { "v" in u }, b.process.takeIf { "p" in u }).filterNotNull().joinToString(" · "); val n = if ("no" in u) b.notes else ""
        val rows = listOf(a, n).count { it.isNotEmpty() }; val (l, z) = fit(b.label, listOf(7f, 5.8f, 4.6f)[rows], 45f, 2.8f)
        if (l.size > 1) l.forEachIndexed { i, t -> tx(t, 2.5f, 4.3f + i * 3.7f, min(z, 3.3f), mx = 45f, lo = 2.4f) } else tx(b.label, 2.5f, listOf(9.6f, 7.4f, 6.2f)[rows], z, mx = 45f)
        tx(a, 2.5f, if (rows > 1) 10.6f else 12.4f, if (rows > 1) 2.4f else 3f, mx = 45f, lo = 2f); tx(n, 2.5f, if (rows > 1) 13.8f else 12.4f, if (rows > 1) 2.6f else 3f, mx = 45f, lo = 2f)
        line(2.5f, 15.4f, 47.5f, 15.4f)
        val d = dates(o, u).filter { it.second.isNotEmpty() }; val big = d.isEmpty()
        val w = tx(o.grams + "g", 2.5f, if (big) 25f else 21f, if (big) 8f else 5.2f, mx = r - 2.5f)
        if ("k" in u) tx("${x.no}번 소분", r - 1.7f, if (big) 24.8f else 20.9f, if (big) 3f else 2.3f, 700, Paint.Align.RIGHT, r - 6 - w, 1.9f)
        cells(d, 2.5f, r, 24.5f)
        if (q) qr(packQr(b, x), 35f, 16.1f, 12.5f)
    }

    /** 50 × 80. 위에서부터 고른 것만 쌓고, 남은 자리에 추출 기록 */
    private fun tall(o: LabelSpec) {
        val b = o.bean; val x = o.pack; val rec = o.record; val l = 3f; val r = 47f; val ice = x.k != "g"; val has = has(o)
        val u = if ("q" in has) code(o) else null; var y = 7.4f
        val (t, z) = fit(b.label, 5f, 44f, 3f); t.forEachIndexed { i, q -> if (i > 0) y += z * 1.16f; tx(q, l, y, z, mx = 44f, lo = min(z, 2.6f)) }
        if ("s" in has) { y += 5; tx(b.roaster, l, y, 2.8f, mx = 44f) }
        if ("no" in has) { y += 4.8f; tx(b.notes, l, y, 3.2f, mx = 44f, lo = 2.4f) }
        y += 2.6f; line(l, y, r, y); y += 3.8f
        cells(listOf("무게" to o.grams + "g") + dates(o, has), l, r, y, 3.4f); y += 6.2f; line(l, y, r, y)
        val f = listOfNotNull(("원산지" to b.origin).takeIf { "o" in has }, ("품종" to b.variety).takeIf { "v" in has }, ("가공" to b.process).takeIf { "p" in has })
        if (f.isNotEmpty()) { y += 1; f.forEach { (a, v) -> y += if (f.size > 2) 4.3f else 5.4f; tx(a, l, y, 2.4f); tx(v, l + 10, y, 3.2f, mx = 34f) }; if (rec != null) { y += 2.2f; line(l, y, r, y) } }
        if (rec != null) {
            y += 4; tx(if (ice) "가장 좋았던 추출" else "이렇게 내려 보세요", l, y, 2.4f); tx(rec.name, l, y + 4.2f, 3.6f, mx = 44f)
            val (a, c) = brewed(rec); tx((a + c).joinToString(" · "), l, y + 8, 2.7f, mx = if (u != null && y + 8 > 61.5f) 27f else 44f, lo = 1.9f); y += 12.8f
            // 푸어: 한 줄에 하나, 자리가 모자라면 두 칸, 그래도 넘치면 …
            val ps = rec.pours; val room = (if (u != null) 61.3f else 64f) - y; val rows = if (room < 0) 0 else floor(room / 2.9f).toInt() + 1
            if (rows > 0 && ps.isNotEmpty()) {
                val two = ps.size > min(4, rows); val n = min(ps.size, if (two) rows * 2 else rows); val lines = ceil(n / if (two) 2f else 1f).toInt()
                val rh = min(4.3f, room / max(1, lines - 1)); val fs = min(2.8f, rh * .8f)
                ps.take(n).forEachIndexed { i, (at, g) ->
                    val py = y + (if (two) i / 2 else i) * rh; val cx = l + if (two) (i % 2) * 22f else 0f
                    tx(at?.let(::clock) ?: "${i + 1}번째", cx, py, fs, 700, mx = 8.6f)
                    tx("${g.roundToInt()}g" + (if (two) "" else "까지") + if (i == n - 1 && ps.size > n) " …" else "", cx + 9.5f, py, fs, 700)
                }
            }
        }
        line(l, 65.4f, if (u != null) 28f else r, 65.4f, .4f)
        val mx = if (u != null) 25f else 44f
        if (ice) { if ("k" in has) tx("${x.no}번 소분", l, 71f, 3.4f, 700, mx = mx) } else tx(o.message, l, 71f, 3f, 700, mx = mx, lo = 2f)
        tx("더블블룸", l, 76f, 2.6f, 700)
        if (u != null) {
            if (ice) { qr(u, 31.5f, 63f, 13f); tx("앱에서 찍기", 38f, 78.6f, 2.2f, 700, Paint.Align.CENTER) }
            else { qr(u, 30f, 62.2f, 14.6f); tx("레시피 보기", 37.3f, 78.6f, 2.2f, 700, Paint.Align.CENTER) }
        }
    }
}
