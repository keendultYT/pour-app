package com.keendult.pour.test.grind

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * 입자 분석 계산. 웹 grind/grindscope.html의 Core와 같은 순서·같은 식 (GrindTest가 웹 결과와 맞춰 봄).
 * 가루는 갈색이라 파란 채널에서 가장 진함 → [Plane]은 파란 채널 밝기.
 */
class Plane(val w: Int, val h: Int, val b: ByteArray) {
    fun at(i: Int) = b[i].toInt() and 255
    /** 사이 값. 사진 밖은 NaN */
    fun sample(x: Double, y: Double): Double {
        if (x < 0 || y < 0 || x > w - 1 || y > h - 1 || x.isNaN() || y.isNaN()) return Double.NaN
        val x0 = x.toInt(); val y0 = y.toInt(); val x1 = min(w - 1, x0 + 1); val y1 = min(h - 1, y0 + 1); val fx = x - x0; val fy = y - y0
        return (at(y0 * w + x0) * (1 - fx) + at(y0 * w + x1) * fx) * (1 - fy) + (at(y1 * w + x0) * (1 - fx) + at(y1 * w + x1) * fx) * fy
    }
}

data class Circle(val cx: Double, val cy: Double, val r: Double)

private const val MAX_FLAG = 8
/** 입자 하나. [group] = 붙어 있던 덩어리 번호 */
class Grain(val cx: Double, val cy: Double, val area: Double, val dUm: Double, val flags: Int, val pix: IntArray, val group: Int) {
    val n get() = pix.size
    val edge get() = flags and EDGE != 0
    companion object { const val EDGE = 1; const val CLUMP = 2; const val ELONG = 4; const val PALE = MAX_FLAG }
}
class Found(val grains: List<Grain>, val darkPx: Int)

data class GrindStats(val n: Int, val d10: Double, val d50: Double, val d90: Double, val d50a: Double, val span: Double, val fines: Double)

internal fun median(a: DoubleArray): Double { if (a.isEmpty()) return Double.NaN; a.sort(); val m = a.size / 2; return if (a.size % 2 == 1) a[m] else (a[m - 1] + a[m]) / 2 }
internal fun median(a: List<Double>) = median(a.toDoubleArray())

/** 밝은 종이의 고르지 않은 조명 */
class Backdrop(private val cell: Int, private val gw: Int, private val gh: Int, private val grid: FloatArray) {
    fun at(x: Double, y: Double): Double {
        val gx = ((x + .5) / cell - .5).coerceIn(0.0, gw - 1.0); val gy = ((y + .5) / cell - .5).coerceIn(0.0, gh - 1.0)
        val x0 = gx.toInt(); val y0 = gy.toInt(); val x1 = min(gw - 1, x0 + 1); val y1 = min(gh - 1, y0 + 1); val fx = gx - x0; val fy = gy - y0
        return (grid[y0 * gw + x0] * (1 - fx) + grid[y0 * gw + x1] * fx) * (1 - fy) + (grid[y1 * gw + x0] * (1 - fx) + grid[y1 * gw + x1] * fx) * fy
    }

    companion object {
        fun of(p: Plane, c: Circle): Backdrop {
            val (cx, cy, r) = c; val r2 = r * r
            val y0 = max(0, floor(cy - r).toInt()); val y1 = min(p.h - 1, ceil(cy + r).toInt()); val x0 = max(0, floor(cx - r).toInt()); val x1 = min(p.w - 1, ceil(cx + r).toInt())
            val hist = IntArray(256); var tot = 0
            for (y in y0..y1 step 2) for (x in x0..x1 step 2) if ((x - cx) * (x - cx) + (y - cy) * (y - cy) <= r2) { hist[p.at(y * p.w + x)]++; tot++ }
            var acc = 0; var med = 128
            for (v in 0..255) { acc += hist[v]; if (acc >= tot / 2.0) { med = v; break } }
            val cell = max(8, Math.round(r / 22).toInt()); val gw = (p.w + cell - 1) / cell; val gh = (p.h + cell - 1) / cell
            val sum = DoubleArray(gw * gh); val cnt = IntArray(gw * gh); val lim = .8 * med
            for (y in y0..y1) for (x in x0..x1) {
                if ((x - cx) * (x - cx) + (y - cy) * (y - cy) > r2) continue
                val v = p.at(y * p.w + x); if (v >= lim) { val g = y / cell * gw + x / cell; sum[g] += v.toDouble(); cnt[g]++ }
            }
            val need = cell * cell * .15
            var grid = FloatArray(gw * gh) { if (cnt[it] >= need) (sum[it] / cnt[it]).toFloat() else Float.NaN }
            for (pass in 0 until gw + gh) {
                var changed = false; val next = grid.copyOf()
                for (gy in 0 until gh) for (gx in 0 until gw) {
                    val g = gy * gw + gx; if (!grid[g].isNaN()) continue
                    var s = 0.0; var n = 0
                    fun add(i: Int) { if (!grid[i].isNaN()) { s += grid[i]; n++ } }
                    if (gx > 0) add(g - 1); if (gx < gw - 1) add(g + 1); if (gy > 0) add(g - gw); if (gy < gh - 1) add(g + gw)
                    if (n > 0) { next[g] = (s / n).toFloat(); changed = true }
                }
                grid = next; if (!changed) break
            }
            for (g in grid.indices) if (grid[g].isNaN()) grid[g] = med.toFloat()
            repeat(2) {
                val from = grid
                grid = FloatArray(gw * gh) { i ->
                    val gx = i % gw; val gy = i / gw; var s = 0.0; var n = 0
                    for (yy in max(0, gy - 1)..min(gh - 1, gy + 1)) for (xx in max(0, gx - 1)..min(gw - 1, gx + 1)) { s += from[yy * gw + xx]; n++ }
                    (s / n).toFloat()
                }
            }
            return Backdrop(cell, gw, gh, grid)
        }
    }
}

object GrindCore {
    /** 검출 민감도와 붙은 가루 나누는 세기 (웹 기본값) */
    const val T = .65
    const val SPLIT = .5
    private const val MIN_PX = 3
    private val SQ2 = sqrt(2.0)

    // ---------- 입자 찾기 ----------
    fun analyze(p: Plane, c: Circle, bg: Backdrop, mmPerPx: Double): Found {
        val rw = p.w; val (cx, cy, r) = c; val r2 = r * r
        val y0 = max(0, floor(cy - r).toInt()); val y1 = min(p.h - 1, ceil(cy + r).toInt()); val x0 = max(0, floor(cx - r).toInt()); val x1 = min(rw - 1, ceil(cx + r).toInt())
        val mask = ByteArray(rw * p.h); val nh = IntArray(256); var count = 0
        for (y in y0..y1) {
            val d2 = r2 - (y - cy) * (y - cy); if (d2 < 0) continue
            val sp = sqrt(d2)
            for (x in max(x0, ceil(cx - sp).toInt())..min(x1, floor(cx + sp).toInt())) {
                val i = y * rw + x; val b = bg.at(x.toDouble(), y.toDouble()).toFloat().toDouble(); val v = p.at(i)
                if (v < T * b) { mask[i] = 1; count++; nh[min(255, (v / b * 255).toInt())]++ }
            }
        }
        // 가장 어두운 쪽을 기준으로 가장자리 픽셀은 덮은 만큼만 셈
        var acc = 0; var core = .2
        for (v in 0..255) { acc += nh[v]; if (acc >= count * .1) { core = v / 255.0; break } }
        core = core.coerceIn(.05, .5)
        val den = 1 - core; val hRel = .45 - .30 * SPLIT; val edgeR2 = (r - 1.5) * (r - 1.5)
        val out = ArrayList<Grain>(); val buf = IntArray(count); var bl = 0; var total = 0; var group = 0

        fun grain(pix: IntArray, first: Int): Grain {
            var sx = 0.0; var sy = 0.0; var sxx = 0.0; var syy = 0.0; var sxy = 0.0; var area = 0.0; var minN = 1.0; val n = pix.size
            for (q in pix) {
                val y = q / rw; val x = q - y * rw
                sx += x; sy += y; sxx += x.toDouble() * x; syy += y.toDouble() * y; sxy += x.toDouble() * y
                val nv = p.at(q) / bg.at(x.toDouble(), y.toDouble()); if (nv < minN) minN = nv
                area += ((1 - nv) / den).coerceIn(0.0, 1.0)
            }
            val mx = sx / n; val my = sy / n; val vx = sxx / n - mx * mx + 1 / 12.0; val vy = syy / n - my * my + 1 / 12.0; val vxy = sxy / n - mx * my
            val tr = vx + vy; val disc = sqrt(max(0.0, tr * tr / 4 - (vx * vy - vxy * vxy))); val l1 = tr / 2 + disc; val l2 = max(1e-6, tr / 2 - disc)
            var f = first
            if (n >= 40 && (n / (4 * PI * sqrt(l1 * l2)) < .6 || solidity(pix, rw) < .7)) f = f or Grain.CLUMP
            if (sqrt(l1 / l2) > 4 && n >= 15) f = f or Grain.ELONG
            if (minN > T * .85 && n >= 6) f = f or Grain.PALE
            return Grain(mx, my, area, 2 * sqrt(area / PI) * mmPerPx * 1000, f, pix, group)
        }

        for (y in y0..y1) for (x in x0..x1) {
            val i = y * rw + x; if (mask[i] != 1.toByte()) continue
            val start = bl; buf[bl++] = i; mask[i] = 2; var head = start
            while (head < bl) {
                val q = buf[head++]; val py = q / rw; val px = q - py * rw
                for (yy in max(y0, py - 1)..min(y1, py + 1)) for (xx in max(x0, px - 1)..min(x1, px + 1)) { val j = yy * rw + xx; if (mask[j] == 1.toByte()) { mask[j] = 2; buf[bl++] = j } }
            }
            val pix = buf.copyOfRange(start, bl); total += pix.size; group++
            if (pix.size < MIN_PX) continue
            if (pix.any { q -> val dx = q % rw - cx; val dy = q / rw - cy; dx * dx + dy * dy > edgeR2 }) { out += grain(pix, Grain.EDGE); continue }
            for (g in if (pix.size >= 25) split(pix, rw, hRel) else listOf(pix)) if (g.size >= MIN_PX) out += grain(g, 0)
        }
        return Found(out, total)
    }

    /** 볼록 껍질을 얼마나 채우는지. 붙은 덩어리는 낮음 */
    private fun solidity(pix: IntArray, rw: Int): Double {
        val b = Box(pix, rw); val m = BooleanArray(b.w * b.h); for (q in pix) m[b.local(q, rw)] = true
        val pts = ArrayList<IntArray>()
        for (y in 1 until b.h - 1) for (x in 1 until b.w - 1) { val i = y * b.w + x; if (m[i] && !(m[i - 1] && m[i + 1] && m[i - b.w] && m[i + b.w])) { pts += intArrayOf(x, y); pts += intArrayOf(x + 1, y); pts += intArrayOf(x, y + 1); pts += intArrayOf(x + 1, y + 1) } }
        pts.sortWith { p, q -> if (p[0] != q[0]) p[0] - q[0] else p[1] - q[1] }
        fun half(l: List<IntArray>): List<IntArray> {
            val h = ArrayList<IntArray>()
            for (q in l) { while (h.size >= 2 && (h[h.size - 1][0] - h[h.size - 2][0]) * (q[1] - h[h.size - 2][1]) - (h[h.size - 1][1] - h[h.size - 2][1]) * (q[0] - h[h.size - 2][0]) <= 0) h.removeAt(h.size - 1); h += q }
            h.removeAt(h.size - 1); return h
        }
        val h = half(pts) + half(pts.asReversed()); var a = 0.0
        for (i in h.indices) { val q = h[i]; val s = h[(i + 1) % h.size]; a += q[0] * s[1] - s[0] * q[1] }
        a = abs(a) / 2; return if (a > 0) min(1.0, pix.size / a) else 1.0
    }

    private class Box(pix: IntArray, rw: Int) {
        val x0 = pix.minOf { it % rw }; val y0 = pix.minOf { it / rw }; val w = pix.maxOf { it % rw } - x0 + 3; val h = pix.maxOf { it / rw } - y0 + 3
        fun local(q: Int, rw: Int) = (q / rw - y0 + 1) * w + (q % rw - x0 + 1)
    }

    /** 붙은 가루 나누기: 가장자리에서 먼 곳(가운데)부터 채워 가다 두 덩어리가 만나는 목에서 자름 */
    private fun split(pix: IntArray, rw: Int, hRel: Double): List<IntArray> {
        val b = Box(pix, rw); val lw = b.w; val dist = FloatArray(lw * b.h); val inC = BooleanArray(lw * b.h)
        val loc = IntArray(pix.size) { b.local(pix[it], rw) }; for (l in loc) { inC[l] = true; dist[l] = 1e6f }
        for (y in 1 until b.h - 1) for (x in 1 until lw - 1) { val i = y * lw + x; if (inC[i]) dist[i] = minOf(minOf(dist[i].toDouble(), dist[i - 1] + 1.0, dist[i - lw] + 1.0), dist[i - lw - 1] + SQ2, dist[i - lw + 1] + SQ2).toFloat() }
        var top = 0.0
        for (y in b.h - 2 downTo 1) for (x in lw - 2 downTo 1) { val i = y * lw + x; if (inC[i]) { val d = minOf(minOf(dist[i].toDouble(), dist[i + 1] + 1.0, dist[i + lw] + 1.0), dist[i + lw + 1] + SQ2, dist[i + lw - 1] + SQ2); dist[i] = d.toFloat(); if (d > top) top = d } }
        if (top < 3) return listOf(pix)
        val ord = loc.toList().sortedByDescending { dist[it] }; val lab = IntArray(lw * b.h)
        val parent = arrayListOf(0); val peak = arrayListOf(0.0)
        fun find(a0: Int): Int { var a = a0; while (parent[a] != a) { parent[a] = parent[parent[a]]; a = parent[a] }; return a }
        val near = intArrayOf(-lw - 1, -lw, -lw + 1, -1, 1, lw - 1, lw, lw + 1)
        for (q in ord) {
            val dp = dist[q].toDouble(); val roots = ArrayList<Int>()
            for (o in near) if (lab[q + o] > 0) { val s = find(lab[q + o]); if (s !in roots) roots += s }
            if (roots.isEmpty()) { lab[q] = parent.size; parent += parent.size; peak += dp }
            else if (roots.size == 1) lab[q] = roots[0]
            else {
                roots.sortByDescending { peak[it] }; val main = roots[0]; var alone = true
                for (k in 1 until roots.size) { val s = roots[k]; if (peak[s] - dp < max(1.0, hRel * peak[s])) parent[s] = main else alone = false }
                if (alone) lab[q] = main
            }
        }
        for (pass in 0 until 6) {
            var left = 0
            for (q in loc) if (lab[q] == 0) { val o = near.firstOrNull { lab[q + it] > 0 }; if (o != null) lab[q] = lab[q + o] else left++ }
            if (left == 0) break
        }
        val g = LinkedHashMap<Int, ArrayList<Int>>()
        for (k in loc.indices) g.getOrPut(if (lab[loc[k]] > 0) find(lab[loc[k]]) else 0) { ArrayList() } += pix[k]
        return if (g.size <= 1) listOf(pix) else g.values.map { it.toIntArray() }
    }

    // ---------- 통계 ----------
    private fun pct(s: DoubleArray, q: Double, pw: Int): Double {
        val n = s.size; if (n == 0) return Double.NaN
        fun w(x: Double) = if (pw == 3) x * x * x else x * x
        val tot = s.sumOf(::w); var acc = 0.0; var before = Double.NaN
        for (i in 0 until n) {
            val c = (acc + w(s[i]) / 2) / tot
            if (q <= c) return if (i == 0) s[0] else { val f = (q - before) / (c - before); s[i - 1] * (1 - f) + s[i] * f }
            before = c; acc += w(s[i])
        }
        return s[n - 1]
    }

    fun stats(d: DoubleArray, finesUm: Double = 250.0): GrindStats {
        val s = d.sortedArray(); val d10 = pct(s, .1, 3); val d50 = pct(s, .5, 3); val d90 = pct(s, .9, 3); val all = s.sumOf { it * it * it }
        return GrindStats(s.size, d10, d50, d90, pct(s, .5, 2), (d90 - d10) / d50, if (all > 0) s.sumOf { if (it < finesUm) it * it * it else 0.0 } / all * 100 else 0.0)
    }

    /** 크기 칸마다 부피 비율(%). 로그 눈금 [bins]칸 */
    fun histogram(d: DoubleArray, lo: Double, hi: Double, bins: Int): DoubleArray {
        val o = DoubleArray(bins); val a = log10(lo); val b = log10(hi); var tot = 0.0
        for (x in d) if (x >= lo && x < hi) { val k = min(bins - 1, ((log10(x) - a) / (b - a) * bins).toInt()); val w = x.pow(3); o[k] += w; tot += w }
        if (tot > 0) for (i in o.indices) o[i] = o[i] / tot * 100
        return o
    }

    // ---------- DiFluid 코스터 ----------
    private fun fit(xs: DoubleArray, ys: DoubleArray): Circle? {
        val n = xs.size; if (n < 3) return null
        val mx = xs.average(); val my = ys.average(); var uu = 0.0; var uv = 0.0; var vv = 0.0; var uuu = 0.0; var vvv = 0.0; var uvv = 0.0; var vuu = 0.0
        for (i in 0 until n) { val u = xs[i] - mx; val v = ys[i] - my; uu += u * u; uv += u * v; vv += v * v; uuu += u * u * u; vvv += v * v * v; uvv += u * v * v; vuu += v * u * u }
        val det = uu * vv - uv * uv; if (abs(det) < 1e-9) return null
        val r1 = .5 * (uuu + uvv); val r2 = .5 * (vvv + vuu); val uc = (r1 * vv - r2 * uv) / det; val vc = (uu * r2 - uv * r1) / det
        return Circle(uc + mx, vc + my, sqrt(uc * uc + vc * vc + (uu + vv) / n))
    }
    private class Fitted(val c: Circle, val rms: Double)
    private fun robust(xs: List<Double>, ys: List<Double>, times: Int = 5): Fitted? {
        val x = xs.toDoubleArray(); val y = ys.toDoubleArray(); var kx = x; var ky = y; var c = fit(kx, ky) ?: return null
        for (k in 0 until times) {
            val res = DoubleArray(x.size) { hypot(x[it] - c.cx, y[it] - c.cy) - c.r }; val med = median(res.copyOf()); val mad = median(DoubleArray(res.size) { abs(res[it] - med) }) * 1.4826
            val tol = maxOf(3 * mad, .002 * c.r, .6); val keep = x.indices.filter { abs(res[it] - med) <= tol }; if (keep.size < 12) break
            val nx = DoubleArray(keep.size) { x[keep[it]] }; val ny = DoubleArray(keep.size) { y[keep[it]] }
            c = fit(nx, ny) ?: break; kx = nx; ky = ny
        }
        return Fitted(c, sqrt(kx.indices.sumOf { (hypot(kx[it] - c.cx, ky[it] - c.cy) - c.r).pow(2) } / kx.size))
    }

    class Coaster(val c: Circle, val round: Double)
    /** 작게 줄인 사진에서 밝은 원판 찾기 */
    fun findCoaster(p: Plane): Coaster? {
        val w = p.w; val h = p.h; val n = w * h; val hist = IntArray(256); for (i in 0 until n) hist[p.at(i)]++
        val thr = otsu(hist, n); val queue = IntArray(n)
        fun flood(seed: Int, lab: BooleanArray, ok: (Int) -> Boolean): Int {
            var head = 0; var tail = 0; queue[tail++] = seed; lab[seed] = true
            while (head < tail) {
                val q = queue[head++]; val x = q % w; val y = q / w
                if (x > 0 && !lab[q - 1] && ok(q - 1)) { lab[q - 1] = true; queue[tail++] = q - 1 }; if (x < w - 1 && !lab[q + 1] && ok(q + 1)) { lab[q + 1] = true; queue[tail++] = q + 1 }
                if (y > 0 && !lab[q - w] && ok(q - w)) { lab[q - w] = true; queue[tail++] = q - w }; if (y < h - 1 && !lab[q + w] && ok(q + w)) { lab[q + w] = true; queue[tail++] = q + w }
            }
            return tail
        }
        var best: IntArray? = null; val lab = BooleanArray(n)
        for (s in 0 until n) if (!lab[s] && p.at(s) > thr) { val t = flood(s, lab) { p.at(it) > thr }; if (t > (best?.size ?: 0)) best = queue.copyOf(t) }
        if (best == null || best.size < 200) return null
        val blob = BooleanArray(n); for (q in best) blob[q] = true
        val outside = BooleanArray(n)
        for (x in 0 until w) for (q in intArrayOf(x, (h - 1) * w + x)) if (!blob[q] && !outside[q]) flood(q, outside) { !blob[it] }
        for (y in 0 until h) for (q in intArrayOf(y * w, y * w + w - 1)) if (!blob[q] && !outside[q]) flood(q, outside) { !blob[it] }
        val xs = ArrayList<Double>(); val ys = ArrayList<Double>(); var area = 0
        for (q in 0 until n) {
            if (!outside[q]) area++; if (!blob[q]) continue
            val x = q % w; val y = q / w
            if (x > 0 && outside[q - 1] || x < w - 1 && outside[q + 1] || y > 0 && outside[q - w] || y < h - 1 && outside[q + w]) { xs += x + .5; ys += y + .5 }
        }
        // 검은 링으로 가운데를 먼저 잡으면 밝은 바닥이 붙어도 안전
        val seen = BooleanArray(n); var ring: Circle? = null; var ringArea = 0
        for (s in 0 until n) {
            if (blob[s] || outside[s] || seen[s]) continue
            val t = flood(s, seen) { !blob[it] && !outside[it] }; if (t < .002 * n || t <= ringArea) continue
            val st = max(1, t / 4000); val rx = ArrayList<Double>(); val ry = ArrayList<Double>(); for (k in 0 until t step st) { rx += queue[k] % w + .5; ry += queue[k] / w + .5 }
            val c = robust(rx, ry, 2) ?: continue; if (c.c.r < .08 * min(w, h) || c.rms / c.c.r > .06) continue
            val bins = rx.indices.map { floor((atan2(ry[it] - c.c.cy, rx[it] - c.c.cx) + PI) / (2 * PI) * 36).toInt() % 36 }.toSet()
            if (bins.size >= 24) { ring = c.c; ringArea = t }
        }
        ring?.let { fromRing(p, it) }?.let { return it }
        if (xs.size < 30) return null
        val c = robust(xs, ys)?.c ?: return null
        return Coaster(c, area / (PI * c.r * c.r))
    }
    private fun fromRing(p: Plane, ring: Circle): Coaster? {
        val xs = ArrayList<Double>(); val ys = ArrayList<Double>()
        for (k in 0 until 360) {
            val ct = cos(k / 180.0 * PI); val st = sin(k / 180.0 * PI); fun at(r: Double) = p.sample(ring.cx + r * ct, ring.cy + r * st)
            val cv = ArrayList<Double>(); var r = 1.08 * ring.r; while (r <= 1.14 * ring.r) { at(r).let { if (!it.isNaN()) cv += it }; r += .5 }
            if (cv.size < 3) continue
            val thr = .8 * median(cv); var run = 0; r = 1.06 * ring.r
            while (r <= 1.6 * ring.r) { val v = at(r); if (v.isNaN()) break; if (v < thr) { if (++run >= 3) { xs += ring.cx + (r - 1) * ct; ys += ring.cy + (r - 1) * st; break } } else run = 0; r += .5 }
        }
        if (xs.size < 90) return null
        val c = robust(xs, ys)?.c ?: return null; val ratio = c.r / ring.r; if (ratio <= 1.10 || ratio >= 1.25) return null
        var sa = 0.0; var sb = 0.0; var m = 0
        for (i in xs.indices) { val dx = xs[i] - c.cx; val dy = ys[i] - c.cy; val e = hypot(dx, dy) - c.r; if (abs(e) > .12 * c.r) continue; val t = 2 * atan2(dy, dx); sa += e * cos(t); sb += e * sin(t); m++ }
        val amp = if (m > 0) 2 * hypot(sa, sb) / m else 0.0
        return Coaster(c, (c.r - amp) / (c.r + amp))
    }
    private fun otsu(hist: IntArray, total: Int): Int {
        var sum = 0.0; for (i in 0..255) sum += i.toDouble() * hist[i]
        var sb = 0.0; var wb = 0; var best = -1.0; var thr = 128
        for (t in 0..255) { wb += hist[t]; if (wb == 0) continue; val wf = total - wb; if (wf == 0) break; sb += t.toDouble() * hist[t]; val d = sb / wb - (sum - sb) / wf; val v = wb.toDouble() * wf * d * d; if (v > best) { best = v; thr = t } }
        return thr
    }

    class Measured(val circle: Circle, val mmPerPx: Double, val sharp: Boolean, val ring: Boolean)
    /** 원래 크기 사진에서 코스터 테두리와 안쪽 링을 다시 재기. 지름 104mm */
    fun measureCoaster(p: Plane, c0: Circle, mm: Double = COASTER_MM): Measured {
        val xs = ArrayList<Double>(); val ys = ArrayList<Double>(); val r0 = c0.r
        for (k in 0 until 720) {
            val ct = cos(k / 720.0 * 2 * PI); val st = sin(k / 720.0 * 2 * PI); fun at(r: Double) = p.sample(c0.cx + r * ct, c0.cy + r * st)
            fun band(a: Double, b: Double): List<Double> { val l = ArrayList<Double>(); var r = a * r0; while (r <= b * r0) { at(r).let { if (!it.isNaN()) l += it }; r += 1 }; return l }
            val vin = band(.92, .95); val vout = band(1.06, 1.10); if (vin.size < 3 || vout.size < 3) continue
            val bin = median(vin); val bout = median(vout); if (bin - bout < 40) continue
            val mid = (bin + bout) / 2; var pr = .94 * r0; var prev = at(pr); if (prev.isNaN()) continue
            var r = pr + .5
            while (r <= 1.06 * r0) { val v = at(r); if (v.isNaN()) break; if (v < mid && prev >= mid) { val hit = pr + (prev - mid) / (prev - v) * (r - pr); xs += c0.cx + hit * ct; ys += c0.cy + hit * st; break }; prev = v; pr = r; r += .5 }
        }
        val f = if (xs.size < 288) null else robust(xs, ys)?.c?.takeIf { abs(it.r - r0) <= .06 * r0 }
        val c = f ?: c0; val per = mm / (2 * c.r); val ring = innerRing(p, c, per)
        return Measured(ring?.let { Circle(it.cx, it.cy, it.r - 1.2 / per) } ?: Circle(c.cx, c.cy, 40.5 / per), per, f != null, ring != null)
    }
    private fun innerRing(p: Plane, c: Circle, per: Double): Circle? {
        val vals = ArrayList<Double>()
        for (k in 0 until 360 step 2) { val th = k / 360.0 * 2 * PI; var r = 20 / per; while (r <= 30 / per) { p.sample(c.cx + r * cos(th), c.cy + r * sin(th)).let { if (!it.isNaN()) vals += it }; r += 6 } }
        val dark = .45 * median(vals); val xs = ArrayList<Double>(); val ys = ArrayList<Double>()
        for (k in 0 until 360) {
            val ct = cos(k / 360.0 * 2 * PI); val st = sin(k / 360.0 * 2 * PI); var run = 0; var r = 33 / per
            while (r <= 46 / per) { val v = p.sample(c.cx + r * ct, c.cy + r * st); if (v < dark) { if (++run >= 3) { xs += c.cx + (r - 1) * ct; ys += c.cy + (r - 1) * st; break } } else run = 0; r += .5 }
        }
        if (xs.size < 120) return null
        val rc = xs.indices.map { hypot(xs[it] - c.cx, ys[it] - c.cy) }; val rm = median(rc); val k = xs.indices.filter { abs(rc[it] - rm) < 1.5 / per }; if (k.size < 100) return null
        return robust(k.map { xs[it] }, k.map { ys[it] })?.c?.takeIf { it.r * per in 38.0..46.0 }
    }
    const val COASTER_MM = 104.0
}
