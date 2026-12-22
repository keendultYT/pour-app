package com.keendult.pour.test.grind

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** 사진. [read]는 그 칸의 0xAARRGGBB */
interface Pic { val w: Int; val h: Int; fun read(x: Int, y: Int, w: Int, h: Int): IntArray }

private fun red(c: Int) = c shr 16 and 255
private fun green(c: Int) = c shr 8 and 255
private fun blue(c: Int) = c and 255
private fun luma(c: Int) = .3 * red(c) + .59 * green(c) + .11 * blue(c)

/** 넓이 평균으로 줄이기 (한 번에 [STRIP]줄씩 읽어 메모리를 아낌) */
fun Pic.shrink(longest: Int, pick: (Int) -> Double): Plane {
    val s = min(1.0, longest.toDouble() / max(w, h)); val lw = max(32, Math.round(w * s).toInt()); val lh = max(32, Math.round(h * s).toInt())
    val sum = DoubleArray(lw * lh); val cnt = IntArray(lw * lh); var y = 0
    while (y < h) {
        val n = min(STRIP, h - y); val px = read(0, y, w, n)
        for (j in 0 until n) { val ly = ((y + j).toLong() * lh / h).toInt() * lw; for (i in 0 until w) { val o = ly + (i.toLong() * lw / w).toInt(); sum[o] += pick(px[j * w + i]); cnt[o]++ } }
        y += n
    }
    return Plane(lw, lh, ByteArray(lw * lh) { (sum[it] / max(1, cnt[it])).toInt().toByte() })
}
private const val STRIP = 128
fun Pic.shrinkBlue(longest: Int) = shrink(longest) { blue(it).toDouble() }

/** 인쇄 시트 (PG-SHEET v1). 숫자는 A4 안의 mm */
object Sheet {
    val MARKS = listOf(45.0 to 25.0, 165.0 to 25.0, 165.0 to 145.0, 45.0 to 145.0)
    private const val AX = 55.0; private const val AY = 35.0; private const val SIDE = 100.0
    const val R_IN = 46.0
    private const val CX = 30.0; private const val CY = 165.0; private const val CW = 85.6; private const val CH = 53.98
    private class Coin(val x: Double, val y: Double, val d: Double, val name: String)
    private val COINS = listOf(Coin(150.0, 180.0, 26.5, "500원"), Coin(150.0, 212.0, 24.0, "100원"))

    /** 종이 mm → 사진 픽셀 */
    class Flat(from: List<Pair<Double, Double>>, to: List<Pair<Double, Double>>) {
        private val h = DoubleArray(8)
        init {
            val a = Array(8) { DoubleArray(9) }
            for (i in 0 until 4) { val (x, y) = from[i]; val (u, v) = to[i]; a[2 * i] = doubleArrayOf(x, y, 1.0, 0.0, 0.0, 0.0, -u * x, -u * y, u); a[2 * i + 1] = doubleArrayOf(0.0, 0.0, 0.0, x, y, 1.0, -v * x, -v * y, v) }
            for (c in 0 until 8) {
                val p = (c until 8).maxBy { abs(a[it][c]) }; val t = a[c]; a[c] = a[p]; a[p] = t
                for (r in 0 until 8) if (r != c) { val f = a[r][c] / a[c][c]; for (k in c..8) a[r][k] -= f * a[c][k] }
            }
            for (i in 0 until 8) h[i] = a[i][8] / a[i][i]
        }
        private fun d(x: Double, y: Double) = h[6] * x + h[7] * y + 1
        fun u(x: Double, y: Double) = (h[0] * x + h[1] * y + h[2]) / d(x, y)
        fun v(x: Double, y: Double) = (h[3] * x + h[4] * y + h[5]) / d(x, y)
    }

    class Marks(val at: List<Pair<Double, Double>>, /** 속이 빈 왼쪽 위 표식을 알아봄 */ val turned: Boolean)
    private class Blob(val n: Int, val x: Double, val y: Double, val w: Int, val h: Int) { val fill = n.toDouble() / (w * h) }

    /** 작게 줄인 회색 사진에서 검은 표식 네 개 찾기 */
    fun marks(g: Plane): Marks? {
        val w = g.w; val h = g.h; val hist = IntArray(256); for (i in 0 until w * h) hist[g.at(i)]++
        var acc = 0; var p90 = 255; for (v in 0..255) { acc += hist[v]; if (acc >= w * h * .9) { p90 = v; break } }
        val thr = max(40.0, p90 * .62); val seen = BooleanArray(w * h); val q = IntArray(w * h); val l = ArrayList<Blob>()
        for (s in 0 until w * h) {
            if (seen[s] || g.at(s) >= thr) continue
            var a = 0; var b = 0; q[b++] = s; seen[s] = true; var sx = 0.0; var sy = 0.0; var x0 = w; var x1 = 0; var y0 = h; var y1 = 0
            while (a < b) {
                val i = q[a++]; val x = i % w; val y = i / w; sx += x; sy += y; x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y)
                fun go(j: Int) { if (!seen[j] && g.at(j) < thr) { seen[j] = true; q[b++] = j } }
                if (x > 0) go(i - 1); if (x < w - 1) go(i + 1); if (y > 0) go(i - w); if (y < h - 1) go(i + w)
            }
            l += Blob(b, sx / b, sy / b, x1 - x0 + 1, y1 - y0 + 1)
        }
        val c = l.filter { it.w >= 8 && it.h >= 8 && it.w.toDouble() / it.h > .55 && it.w.toDouble() / it.h < 1.8 && it.fill > .5 && it.n < w * h * .04 }.sortedByDescending { it.n }.take(10)
        var best: List<Blob>? = null; var big = 0.0
        for (i in c.indices) for (j in i + 1 until c.size) for (k in j + 1 until c.size) for (m in k + 1 until c.size) {
            val s = listOf(c[i], c[j], c[k], c[m]); if (s.maxOf { it.n }.toDouble() / s.minOf { it.n } > 3) continue
            val mx = s.sumOf { it.x } / 4; val my = s.sumOf { it.y } / 4; val o = s.sortedBy { atan2(it.y - my, it.x - mx) }
            var area = 0.0; var convex = true
            for (t in 0 until 4) { val p = o[t]; val r = o[(t + 1) % 4]; val z = o[(t + 2) % 4]; area += p.x * r.y - r.x * p.y; if ((r.x - p.x) * (z.y - r.y) - (r.y - p.y) * (z.x - r.x) <= 0) convex = false }
            area /= 2; val ratio = sqrt(abs(area)) / sqrt(s.maxOf { it.n }.toDouble()); if (!convex || ratio < 4 || ratio > 20) continue
            val e = (0 until 4).map { t -> hypot(o[t].x - o[(t + 1) % 4].x, o[t].y - o[(t + 1) % 4].y) }
            if (min(e[0], e[2]) / max(e[0], e[2]) < .7 || min(e[1], e[3]) / max(e[1], e[3]) < .7 || (e[0] + e[2]) / (e[1] + e[3]) !in .6..1.67) continue
            if (area > big) { big = area; best = o }
        }
        val o = best ?: return null; val ri = o.indices.minBy { o[it].fill }; val pts = o.map { it.x to it.y }
        if (o[ri].fill > o.filterIndexed { i, _ -> i != ri }.minOf { it.fill } - .08) return Marks(pts, false)
        return Marks(pts.drop(ri) + pts.take(ri), true)
    }

    private fun box(f: Flat, pts: List<Pair<Double, Double>>, pad: Int, pic: Pic): IntArray {
        val u = pts.map { f.u(it.first, it.second) }; val v = pts.map { f.v(it.first, it.second) }
        return intArrayOf(max(0, floor(u.min()).toInt() - pad), max(0, floor(v.min()).toInt() - pad), min(pic.w, ceil(u.max()).toInt() + pad), min(pic.h, ceil(v.max()).toInt() + pad))
    }
    private fun corners(x: Double, y: Double, w: Double, h: Double) = listOf(x to y, x + w to y, x + w to y + h, x to y + h)

    /** 편 자리에 시트 아래 눈금자 줄이 있는 비율. 표식을 잘못 짚으면 낮음 */
    fun ruler(pic: Pic, f: Flat): Double {
        val xs = generateSequence(AX + 1) { it + .5 }.takeWhile { it <= AX + SIDE - 1 }.toList(); val ys = doubleArrayOf(144.8, 145.4, 146.6, 146.9, 147.1, 147.4)
        val all = xs.flatMap { x -> ys.map { x to it } }
        if (all.any { (x, y) -> f.u(x, y).let { !(it >= 1 && it < pic.w - 1) } || f.v(x, y).let { !(it >= 1 && it < pic.h - 1) } }) return 0.0
        val (x0, y0, x1, y1) = box(f, all, 1, pic).toList(); val w = x1 - x0; val h = y1 - y0; val d = pic.read(x0, y0, w, h)
        fun l(x: Double, y: Double) = luma(d[(Math.round(f.v(x, y)).toInt() - y0).coerceIn(0, h - 1) * w + (Math.round(f.u(x, y)).toInt() - x0).coerceIn(0, w - 1)])
        return xs.count { x -> min(min(l(x, 146.6), l(x, 146.9)), min(l(x, 147.1), l(x, 147.4))) < max(l(x, 144.8), l(x, 145.4)) * .85 }.toDouble() / xs.size
    }

    /** 반듯하게 편 분석 칸 (가장자리 2mm 더). [k] = 1mm에 몇 픽셀 */
    class Area(val n: Int, val k: Double, val rgb: IntArray, val blue: Plane) { val circle = Circle(n / 2.0, n / 2.0, R_IN * k) }
    fun area(pic: Pic, f: Flat, pxPerMm: Double): Area? {
        val k = pxPerMm.coerceIn(4.0, 22.0); val mx = AX - 2; val my = AY - 2; val span = SIDE + 4; val n = Math.round(span * k).toInt()
        val (x0, y0, x1, y1) = box(f, corners(mx, my, span, span), 2, pic).toList(); val sw = x1 - x0; val sh = y1 - y0; if (sw < 20 || sh < 20) return null
        val d = pic.read(x0, y0, sw, sh); val rgb = IntArray(n * n); val b = ByteArray(n * n)
        for (j in 0 until n) for (i in 0 until n) {
            val x = mx + (i + .5) / k; val y = my + (j + .5) / k; val u = f.u(x, y) - x0 - .5; val v = f.v(x, y) - y0 - .5
            val ux = floor(u).toInt().coerceIn(0, sw - 2); val vy = floor(v).toInt().coerceIn(0, sh - 2); val fx = (u - ux).coerceIn(0.0, 1.0); val fy = (v - vy).coerceIn(0.0, 1.0)
            val a = vy * sw + ux; val p = d[a]; val q = d[a + 1]; val r = d[a + sw]; val s = d[a + sw + 1]
            fun mix(ch: (Int) -> Int) = Math.rint((ch(p) * (1 - fx) + ch(q) * fx) * (1 - fy) + (ch(r) * (1 - fx) + ch(s) * fx) * fy).toInt()
            val bl = mix(::blue); rgb[j * n + i] = (255 shl 24) or (mix(::red) shl 16) or (mix(::green) shl 8) or bl; b[j * n + i] = bl.toByte()
        }
        return Area(n, k, rgb, Plane(n, n, b))
    }

    // ---------- 인쇄 크기 ----------
    private class Patch(val w: Int, val h: Int, val l: FloatArray, val s: FloatArray)
    private fun patch(pic: Pic, f: Flat, x: Double, y: Double, wmm: Double, hmm: Double, res: Int): Patch? {
        val c = corners(x, y, wmm, hmm); if (c.any { (a, b) -> f.u(a, b).let { it < 0 || it > pic.w } || f.v(a, b).let { it < 0 || it > pic.h } }) return null
        val (x0, y0, x1, y1) = box(f, c, 1, pic).toList(); val sw = x1 - x0; val sh = y1 - y0; if (sw < 4 || sh < 4) return null
        val d = pic.read(x0, y0, sw, sh); val w = Math.round(wmm * res).toInt(); val h = Math.round(hmm * res).toInt(); val l = FloatArray(w * h); val s = FloatArray(w * h)
        for (j in 0 until h) for (i in 0 until w) {
            val a = x + (i + .5) / res; val b = y + (j + .5) / res
            val p = d[Math.round(f.v(a, b) - y0).toInt().coerceIn(0, sh - 1) * sw + Math.round(f.u(a, b) - x0).toInt().coerceIn(0, sw - 1)]
            val hi = maxOf(red(p), green(p), blue(p)); val lo = minOf(red(p), green(p), blue(p)); l[j * w + i] = luma(p).toFloat(); s[j * w + i] = if (hi > 0) (hi - lo).toFloat() / hi else 0f
        }
        return Patch(w, h, l, s)
    }
    data class Print(val scale: Double, val by: List<String>) { val card get() = "카드" in by }

    /** 카드(없으면 동전)로 잰 인쇄 크기. 못 찾으면 null */
    fun printScale(pic: Pic, f: Flat): Print? {
        val r = 4
        patch(pic, f, CX - 6, CY - 4, CW + 12, CH + 8, r)?.let { p ->
            val ls = p.l.sortedArray(); val paper = ls[(ls.size * .95).toInt()]; fun m0(i: Int) = abs(p.l[i] - paper) > 28 || p.s[i] > .2f
            val inner = p.l.indices.filter(::m0).map { p.l[it] }.sorted(); val half = abs((if (inner.isEmpty()) paper else inner[inner.size / 2]) - paper) / 2
            val m: (Int) -> Boolean = if (half > 14) ({ abs(p.l[it] - paper) > half || p.s[it] > .3f }) else ::m0
            val col = IntArray(p.w); val row = IntArray(p.h); for (j in 0 until p.h) for (i in 0 until p.w) if (m(j * p.w + i)) { col[i]++; row[j]++ }
            fun run(a: IntArray, n: Int): Double { var best = 0; var cur = 0; for (v in a) if (v.toDouble() / n > .3) { cur++; best = max(best, cur) } else cur = 0; return best.toDouble() / r }
            val wm = run(col, p.h); val hm = run(row, p.w)
            if (wm > 78 && wm < 94 && hm > 49 && hm < 60 && abs(wm / hm / (CW / CH) - 1) < .04) return Print((CW / wm + CH / hm) / 2, listOf("카드"))
        }
        val res = 6; val px = 126.0; val py = 156.0; val p = patch(pic, f, px, py, 80.0, 82.0, res) ?: return null; val w = p.w; val h = p.h
        val ls = p.l.sortedArray(); val paper = ls[(ls.size * .6).toInt()]; var m = BooleanArray(w * h)
        for (y in 1 until h - 1) for (x in 1 until w - 1) { val i = y * w + x; m[i] = abs(p.l[i] - paper) > 18 || p.s[i] > .12f || maxOf(maxOf(abs(p.l[i] - p.l[i - 1]), abs(p.l[i] - p.l[i + 1])), maxOf(abs(p.l[i] - p.l[i - w]), abs(p.l[i] - p.l[i + w]))) > 8 }
        fun morph(s: BooleanArray, grow: Boolean) = BooleanArray(w * h).also { o -> for (y in 1 until h - 1) for (x in 1 until w - 1) { val i = y * w + x; o[i] = if (grow) s[i] || s[i - 1] || s[i + 1] || s[i - w] || s[i + w] else s[i] && s[i - 1] && s[i + 1] && s[i - w] && s[i + w] } }
        m = morph(morph(morph(morph(m, true), true), false), false)
        val lab = IntArray(w * h) { -1 }; val q = IntArray(w * h); var id = 0; val found = LinkedHashMap<String, Double>()
        for (s in 0 until w * h) {
            if (!m[s] || lab[s] >= 0) continue
            var a = 0; var b = 0; q[b++] = s; lab[s] = id; var sx = 0.0; var sy = 0.0; var x0 = w; var x1 = 0; var y0 = h; var y1 = 0
            while (a < b) {
                val i = q[a++]; val x = i % w; val y = i / w; sx += x; sy += y; x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y)
                fun go(j: Int) { if (m[j] && lab[j] < 0) { lab[j] = id; q[b++] = j } }
                if (x > 0) go(i - 1); if (x < w - 1) go(i + 1); if (y > 0) go(i - w); if (y < h - 1) go(i + w)
            }
            val me = id++; val bw = (x1 - x0 + 1.0) / res; val bh = (y1 - y0 + 1.0) / res
            if (bw < 19 || bw > 31 || bh < 19 || bh > 31 || abs(bw / bh - 1) > .1 || b.toDouble() / ((x1 - x0 + 1) * (y1 - y0 + 1)) < .65) continue
            val cx = sx / b; val cy = sy / b
            val rs = DoubleArray(72) { k -> var rr = 0; val t = k / 72.0 * 2 * PI; for (d in 1 until 20 * res) { val x = Math.round(cx + d * cos(t)).toInt(); val y = Math.round(cy + d * sin(t)).toInt(); if (x < 0 || y < 0 || x >= w || y >= h) break; if (lab[y * w + x] == me) rr = d }; rr + .5 }.sortedArray()
            val coin = COINS.minBy { hypot(it.x - px - cx / res, it.y - py - cy / res) }; val est = coin.d / (2 * rs[18] / res)
            if (est > .85 && est < 1.15 && coin.name !in found) found[coin.name] = est
        }
        return if (found.isEmpty()) null else Print(found.values.average(), found.keys.toList())
    }
}
