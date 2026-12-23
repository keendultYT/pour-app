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

/** 라벨 한 장에 들어갈 것. grams: 라벨에 적을 무게 글 */
data class LabelSpec(val bean: Bean, val pack: Pack, val grams: String, val tall: Boolean, val qr: Boolean, val record: Record? = null, val message: String = "", /** 좁은 프린터용 작은 라벨의 높이: 15(폭 50) · 12(폭 40) · 0이면 보통 */ val slim: Int = 0)

/** 추출 기록 라벨. [bean] = 기록에 고른 원두(지웠으면 null), [dripper] = 레시피의 드리퍼 */
data class RecordSpec(val record: Record, val bean: Bean?, val dripper: String, val tall: Boolean, val qr: Boolean, val slim: Int = 0)

/**
 * 봉지 라벨: mm로 그려 300dpi 흑백 (님봇 B21 Pro용 50×30 · 50×80, 웹 LB와 같은 배치).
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

    fun draw(s: LabelSpec, dpi: Int = 300) = page(s.tall, s.slim, dpi) { w, h -> if (s.slim > 0) slim(s, w, h) else if (s.tall) tall(s) else small(s) }
    fun draw(s: RecordSpec, dpi: Int = 300) = page(s.tall, s.slim, dpi) { w, h -> if (s.slim > 0) recSlim(s, w, h) else if (s.tall) recTall(s) else recSmall(s) }

    private fun page(tall: Boolean, slim: Int, dpi: Int, ink: (Float, Float) -> Unit): Bitmap {
        k = dpi / 25.4f
        val w = if (slim == 12) 40 else 50; val h = if (slim > 0) slim else if (tall) 80 else 30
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
        var z = size
        fun ws() = q.map { max(if (named) wd(it.first, 2.4f, 700) else 0f, wd(it.second, z, 700)) }
        var w = ws()
        while (w.sum() + (q.size - 1) * 2.4f > r - l && z > 2.2f) { z -= .1f; w = ws() }
        val gap = min(if (named) 6f else 12f, if (q.size > 1) (r - l - w.sum()) / (q.size - 1) else 0f)
        var x = l
        q.forEachIndexed { i, (a, b) ->
            if (i > 0 && named) line(x - gap / 2, y - 1.5f, x - gap / 2, y + 3.6f, .4f)
            if (named) tx(a, x, y, 2.4f); tx(b, x, y + (if (named) 3.9f else 0f), z, 700); x += w[i] + gap
        }
    }

    private fun until(b: Bean) = b.roast?.let { md((it + b.peak * DAY).toLong()) + "까지" }.orEmpty()
    private fun roasted(b: Bean) = b.roast?.let(::md).orEmpty()
    private fun agedAt(b: Bean, x: Pack) = if (b.roast == null) "" else "${x.age}일째"

    /** 좁은 프린터: 이름 두 줄 · 무게 · 날짜와 번호 · QR만. 15mm 라벨도 가운데 12mm만 찍힘 */
    private fun slim(o: LabelSpec, w: Float, h: Float) {
        val x = o.pack; val ice = x.k == "f"; val big = h > 13; val m = if (big) 1.9f else 1.2f; val z = if (big) 9.6f else 9.2f
        val q = ice && o.qr; val r = if (q) w - z - m - 1.2f else w - m
        name(o.bean.label, m, if (big) 4.8f else 3.8f, r - m, if (big) 4f else 3.6f, if (big) 3.2f else 2.9f, if (big) 2.7f else 2.5f)
        val y = if (big) 12.7f else 10.6f
        val g = tx(o.grams + "g", m, y, if (big) 3.5f else 3.1f, 700)
        tx(if (ice) "${md(x.at)} 얼림 · ${x.no}번" else "${md(x.at)} 담음", m + g + 1.4f, y, if (big) 2.4f else 2.2f, 700, mx = r - m - g - 1.4f, lo = 1.7f)
        if (q) qr(packQr(o.bean, x), w - z - m, (h - z) / 2, z)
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
        if (fl.isEmpty() && memo.isEmpty()) tx("POUR", l, 76f, 2.6f, 700)
        if (u != null) { qr(u, 31.5f, 61f, 15f); tx("이 기록 보기", 39f, 78.6f, 2.2f, 700, Paint.Align.CENTER) }
    }

    /** 좁은 프린터: 이름 두 줄 · 날짜 · 시간 · 분쇄도만 */
    private fun recSlim(o: RecordSpec, w: Float, h: Float) {
        val r = o.record; val big = h > 13; val m = if (big) 1.9f else 1.2f; val y = if (big) 12.7f else 10.6f; val z = if (big) 3f else 2.7f
        name(r.bean ?: o.bean?.label ?: r.name, m, if (big) 4.8f else 3.8f, w - 2 * m, if (big) 4f else 3.6f, if (big) 3.2f else 2.9f, if (big) 2.7f else 2.5f)
        val a = tx(listOf(md(r.date), took(r)).filter { it.isNotEmpty() }.joinToString(" · "), m, y, z, 700)
        grind(r.grinder.orEmpty(), r.setting.orEmpty(), m + a + 2, y, z, w - 2 * m - a - 2)
    }

    private fun small(o: LabelSpec) {
        val b = o.bean; val x = o.pack; val ice = x.k == "f"; val q = ice && o.qr; val r = if (q) 33.5f else 47.5f
        name(b.label, 2.5f, 5.2f, 45f, 4.5f, 3.3f, 2.4f)
        tx(b.roaster, 2.5f, 11.5f, 2.2f, 700, mx = 45f)
        tx(b.notes.ifEmpty { listOf(b.origin, b.process).filter { it.isNotEmpty() }.joinToString(" · ") }, 2.5f, 14.2f, 2.4f, 700, mx = 45f)
        line(2.5f, 15.4f, 47.5f, 15.4f)
        val w = tx(o.grams + "g", 2.5f, 21f, 5.2f, 700)
        if (ice) tx("${x.no}번 봉지", r - 1.7f, 20.9f, 2.3f, 700, Paint.Align.RIGHT, r - 6 - w)
        cells(
            if (ice) listOf("얼린 날" to md(x.at), "얼릴 때" to agedAt(b, x)) + (if (q) emptyList() else listOf("로스팅" to roasted(b)))
            else listOf("담은 날" to md(x.at), "로스팅" to roasted(b), "마시기 좋은 때" to until(b)), 2.5f, r, 24.5f,
        )
        if (q) qr(packQr(b, x), 35f, 16.1f, 12.5f)
    }

    private fun tall(o: LabelSpec) {
        val b = o.bean; val x = o.pack; val rec = o.record; val l = 3f; val r = 47f; val ice = x.k == "f"
        var d = if (name(b.label, l, 6.6f, 44f, 5f, 4f, 2.2f) > 1) 2.6f else 0f
        val from = listOf(b.roaster, b.process).filter { it.isNotEmpty() }.joinToString(" · ")
        tx(from, l, 12.4f + d, 2.5f, 700, mx = 44f); if (from.isEmpty()) d -= 4
        tx(b.notes, l, 17.2f + d, 3.2f, 700, mx = 44f, lo = 2.4f); if (b.notes.isEmpty()) d -= 4
        line(l, 19.4f + d, r, 19.4f + d, .5f)
        cells(
            if (ice) listOf("무게" to o.grams + "g", "얼린 날" to md(x.at), "얼릴 때" to agedAt(b, x))
            else listOf("무게" to o.grams + "g", "로스팅" to roasted(b), "마시기 좋은 때" to until(b)), l, r, 23.2f + d, 3.4f,
        )
        line(l, 29.4f + d, r, 29.4f + d, .5f)
        val u = if (!o.qr) null else if (ice) packQr(b, x) else rec?.url
        if (rec != null) {
            val ps = rec.pours
            tx(if (ice) "가장 좋았던 추출" else "이렇게 내려 보세요", l, 33.7f + d, 2.3f)
            tx(rec.name, l, 38f + d, 3.6f, 700, mx = 44f)
            tx(listOfNotNull(rec.dose?.let { "원두 ${it.n()}g" }, "물 ${rec.poured.roundToInt()}g", rec.temp?.let { "${it.n()}°C" }, rec.seconds.takeIf { it > 0 }?.let(::clock)).joinToString(" · "), l, 42f + d, 2.6f, 700, mx = 44f)
            val two = ps.size > 4; val n = min(ps.size, if (two) 12 else 4)
            val rh = min(4.3f, ((if (u != null) 61.3f else 64f) - 47 - d) / max(1f, ceil(n / (if (two) 2f else 1f)) - 1)); val fs = min(2.8f, rh * .8f)
            ps.take(n).forEachIndexed { i, (at, g) ->
                val y = 47 + d + (if (two) i / 2 else i) * rh; val cx = l + if (two) (i % 2) * 22f else 0f
                tx(at?.let(::clock) ?: "${i + 1}번째", cx, y, fs, 700, mx = 8.6f)
                tx("${g.roundToInt()}g" + (if (two) "" else "까지") + if (i == n - 1 && ps.size > n) " …" else "", cx + 9.5f, y, fs, 700)
            }
        } else listOf("원산지" to b.origin, "지역" to b.region, "품종" to b.variety, "가공" to b.process).filter { it.second.isNotEmpty() }.forEachIndexed { i, (a, t) ->
            val y = 35 + d + i * 5.4f; tx(a, l, y, 2.3f, 700); tx(t, l + 10, y, 3f, 700, mx = 34f)
        }
        line(l, 65.4f, if (u != null) 28f else r, 65.4f, .4f)
        val mx = if (u != null) 25f else 44f
        if (ice) tx("${x.no}번 봉지", l, 71f, 3.4f, 700, mx = mx) else tx(o.message, l, 71f, 3f, 700, mx = mx, lo = 2f)
        tx("POUR", l, 76f, 2.6f, 700)
        if (u != null) {
            if (ice) { qr(u, 31.5f, 63f, 13f); tx("Pour에서 찍기", 38f, 78.6f, 2.2f, 700, Paint.Align.CENTER) }
            else { qr(u, 30f, 62.2f, 14.6f); tx("레시피 보기", 37.3f, 78.6f, 2.2f, 700, Paint.Align.CENTER) }
        }
    }
}
