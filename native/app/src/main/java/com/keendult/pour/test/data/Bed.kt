package com.keendult.pour.test.data

import android.graphics.Bitmap
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** 다 내린 뒤 베드의 모양과, 다음 커피에서 해 볼 것 하나 */
enum class Bed(val key: String, val title: String, val text: String, val todo: String, val how: String) {
    EVEN("even", "고른 베드", "가루가 바닥에 고르게 남았어요.", "이번처럼 한 번 더", "물줄기 높이와 굵기를 똑같이 해 봐요. 이 모양이 이어지는지 볼게요."),
    GAP("gap", "끊긴 베드", "바닥 가루와 벽 가루 사이로 종이가 드러났어요.", "물을 조금 낮게 유지하기", "물이 높이 찼다가 빠르게 빠졌을 수 있어요. 다음엔 한 번에 붓는 양을 줄여 봐요."),
    WALL("wall", "벽에 붙은 베드", "가루가 벽 위쪽까지 많이 붙어 있어요.", "물줄기를 안쪽으로", "벽에 붙은 가루는 물을 덜 만났을 수 있어요. 다음엔 가운데 동전 크기로 부어 봐요."),
    DIP("dip", "가운데가 파인 베드", "가운데가 움푹 들어갔어요.", "주전자를 조금 낮게", "한곳에 세게 부었을 수 있어요. 다음엔 낮은 곳에서 작은 원을 그려 봐요."),
    TILT("tilt", "기울어진 베드", "가루가 한쪽으로 몰렸어요.", "붓기 전에 평평하게", "시작할 때 가루가 기울어 있었을 수 있어요. 다음엔 드리퍼를 톡톡 쳐서 고르게 해 봐요.");
    companion object { fun of(k: String?) = entries.find { it.key == k } }
}
/** 기록에 적어 둔 베드 모양과 사진 이름 (사진은 이 폰에만) */
val Record.bed: Pair<Bed, String>? get() = try { JSONObject(more.ifEmpty { "{}" }).optJSONObject("bed")?.let { o -> Bed.of(o.optString("shape"))?.let { it to o.optString("pic").takeIf { p -> p.matches(Regex("[a-z0-9]{1,24}")) }.orEmpty() } } } catch (_: org.json.JSONException) { null }
/** 같은 레시피로 내린 이전 베드 (최근 3장, 오래된 것부터). 레시피 없이 저울만 쓴 기록끼리는 견주지 않음 */
fun Record.pastBeds(all: List<Record>) = if (name == "저울 추출") emptyList() else all.filter { it.id != id && it.name == name && it.bed != null && it.date < date }.sortedByDescending { it.date }.take(3).reversed()
fun Record.withBed(b: Bed?, pic: String) = with { if (b == null) remove("bed") else put("bed", JSONObject().put("shape", b.key).put("pic", pic)) }

/** 사진에서 본 것. 안내 원 반지름을 1로 본 거리. [clear] = 경계를 믿을 만함, [guess] = 모양이 분명할 때만 */
class BedLook(val floor: FloatArray, val rim: FloatArray, val clear: Boolean, val guess: Bed?, /** 벽에 가루가 붙은 정도 */ val wall: Float, /** 바닥 안쪽에 턱이 보이는 방향의 몫 */ val step: Float)

private const val A = 180
private const val N = 100

/** 정사각 사진 [px](한 변 [w])에 꽉 찬 원 안을 각도와 거리로 펴서 바닥 가루가 끝나는 곳과 가루가 묻은 끝을 찾음 (pour-guide mock/bed-photo/ring.py를 옮긴 것). 가루 한 톨에 속지 않게, 방향마다 따로 찾지 않고 한 바퀴 이어진 선 가운데 안팎이 가장 뚜렷하게 갈리는 것을 고름 */
fun lookBed(px: IntArray, w: Int): BedLook {
    val l = Array(A) { FloatArray(N) }; val b = Array(A) { FloatArray(N) }; val c = w / 2.0; val lin = DoubleArray(256) { val v = it / 255.0; if (v > .04045) ((v + .055) / 1.055).pow(2.4) else v / 12.92 }
    fun f(t: Double) = if (t > .008856) cbrt(t) else 7.787 * t + 16.0 / 116
    val blur = max(1, w / 240)
    for (i in 0 until A) { val t = 2 * PI * i / A; for (j in 0 until N) {
        val r = (j + .5) / N * c; val x = (c + r * cos(t)).toInt(); val y = (c + r * sin(t)).toInt(); var sr = 0; var sg = 0; var sb = 0; var n = 0
        for (dy in -blur..blur) for (dx in -blur..blur) { val q = px[(y + dy).coerceIn(0, w - 1) * w + (x + dx).coerceIn(0, w - 1)]; sr += q shr 16 and 255; sg += q shr 8 and 255; sb += q and 255; n++ }
        val R = lin[sr / n]; val G = lin[sg / n]; val B = lin[sb / n]
        val fx = f((.4124 * R + .3576 * G + .1805 * B) / .9505); val fy = f(.2126 * R + .7152 * G + .0722 * B); val fz = f((.0193 * R + .1192 * G + .9505 * B) / 1.089)
        l[i][j] = (116 * fy - 16).toFloat(); b[i][j] = (200 * (fy - fz)).toFloat()
    } }
    val sl = smooth(l); val sb = smooth(b)
    // 바닥 가루의 끝: 안쪽보다 노래지고 밝아지는 곳
    val up = edge(sb, 6); val lit = edge(sl, 6); val floor = ring(line(Array(A) { i -> FloatArray(N) { up[i][it] + .5f * lit[i][it] } }, 30, 95), 3)
    // 가루가 묻은 끝: 그 바깥에서 갈색이 끝나고 종이가 밝아지는 곳
    val less = edge(sb, 4); val paper = edge(sl, 4); val far = ring(line(Array(A) { i -> FloatArray(N) { if (it < min(N - 1, floor[i].toInt() + 3)) -30f else .6f * paper[i][it] - less[i][it] } }, 33, N), 3)
    val rim = FloatArray(A) { max(far[it], floor[it] + 2) }
    fun near(v: Array<FloatArray>, i: Int) = med(v[i].copyOfRange(max(5, floor[i].toInt() - 22), floor[i].toInt() - 5))
    val base = FloatArray(A) { near(sl, it) }
    val sure = (0 until A).count { i -> val f = floor[i].toInt(); val z = max(f + 2, min(f + 8, rim[i].toInt() + 1)); (f + 1 until min(z, N)).map { sl[i][it] + sb[i][it] }.average() - base[i] - near(sb, i) > 7 } / A.toFloat()
    // 움푹한 턱: 바닥 안쪽보다 어둡고 그 바깥이 다시 밝은 고리. 옆 방향과 이어진 것만
    val ledge = IntArray(A) { -99 }
    for (i in 0 until A) { val z = floor[i].toInt() - 4; if (z - 30 < 12) continue
        val s = FloatArray(N) { j -> var q = 0f; for (k in j - 3..j + 3) q += l[i][k.coerceIn(0, N - 1)]; q / 7 }; var j = 30; for (k in 30 until z) if (s[k] < s[j]) j = k
        if (min(med(s.copyOfRange(8, 25)), (j until z + 4).maxOf { s[it] }) - s[j] > 6) ledge[i] = j }
    val step = (0 until A).count { i -> ledge[i] > 0 && listOf(-4, -3, -2, -1, 1, 2, 3, 4).count { kotlin.math.abs(ledge[(i + it + A) % A] - ledge[i]) <= 5 && ledge[(i + it + A) % A] > 0 } >= 6 } / A.toFloat()
    var on = 0; var all = 0; for (i in 0 until A) for (j in floor[i].toInt() + 4 until rim[i].toInt() - 1) if (j < N) { all++; if (l[i][j] < base[i] + 6) on++ }
    // 안내 원을 조금 비뚤게 맞춰도 같게: 동그란지와 한쪽으로 몰렸는지는 사진 속 원끼리 견줌
    val wall = if (all == 0) 0f else on / all.toFloat(); val f = Round(floor); val e = Round(rim); val lean = hypot(f.x - e.x, f.y - e.y) / e.r
    val clear = sure > .9f && f.rough < .1 && e.rough < .1 && f.r / N in .3..0.93
    val k = when { !clear -> null; lean > .18 -> Bed.TILT; step > .5f -> Bed.DIP; wall < .2f && step < .4f -> Bed.EVEN; else -> null }
    return BedLook(FloatArray(A) { floor[it] / N }, FloatArray(A) { rim[it] / N }, clear, k, wall, step)
}
/** 둘러싼 선에 가장 가까운 원: 가운데, 반지름, 원에서 벗어난 정도 */
private class Round(v: FloatArray) {
    val x: Double; val y: Double; val r: Double; val rough: Double
    init {
        // x² + y² = ax + by + c 를 최소제곱으로
        val m = Array(3) { DoubleArray(4) }; val px = DoubleArray(A) { v[it] * cos(2 * PI * it / A) }; val py = DoubleArray(A) { v[it] * sin(2 * PI * it / A) }
        for (i in 0 until A) { val q = doubleArrayOf(px[i], py[i], 1.0, px[i] * px[i] + py[i] * py[i]); for (a in 0..2) for (b in 0..3) m[a][b] += q[a] * q[b] }
        for (a in 0..2) { val d = m[a][a]; for (b in 0..3) m[a][b] /= d; for (o in 0..2) if (o != a) { val t = m[o][a]; for (b in 0..3) m[o][b] -= t * m[a][b] } }
        x = m[0][3] / 2; y = m[1][3] / 2; val d = DoubleArray(A) { hypot(px[it] - x, py[it] - y) }; r = d.average(); rough = sqrt(d.sumOf { (it - r) * (it - r) } / A) / r
    }
}
/** 이웃 방향과 앞뒤 자리를 고르게 섞어 가루 알갱이를 지움 */
private fun smooth(v: Array<FloatArray>) = Array(A) { i -> FloatArray(N) { j -> var s = 0f; for (a in -2..2) for (k in -1..1) s += v[(i + a + A) % A][(j + k).coerceIn(0, N - 1)]; s / 15 } }
/** 자리마다 바깥 [w]칸과 안쪽 [w]칸의 차이 */
private fun edge(v: Array<FloatArray>, w: Int) = Array(A) { i -> FloatArray(N) { j -> var s = 0f; for (k in 0 until w) s += v[i][min(N - 1, j + k)] - v[i][max(0, j - 1 - k)]; s / w } }
/** 한 바퀴 이어지는 선 가운데 [g]의 합이 가장 큰 것. 옆 방향과는 두 칸까지만 움직임. 세 바퀴를 돌아 가운데 바퀴를 씀 */
private fun line(g: Array<FloatArray>, lo: Int, hi: Int): FloatArray {
    val m = hi - lo; var s = FloatArray(m) { g[0][lo + it] }; val from = Array(3 * A) { ByteArray(m) }
    for (t in 1 until 3 * A) s = FloatArray(m) { j -> var best = -1e9f; for (d in -2..2) if (j - d in 0 until m) { val c = s[j - d] - 1.2f * kotlin.math.abs(d); if (c > best) { best = c; from[t][j] = d.toByte() } }; best + g[t % A][lo + j] }
    var j = 0; for (q in s.indices) if (s[q] > s[j]) j = q; val o = FloatArray(A)
    for (t in 3 * A - 1 downTo 0) { if (t in A until 2 * A) o[t - A] = (lo + j).toFloat(); j -= from[t][j] }
    return o
}
fun lookBed(b: Bitmap): BedLook { val p = IntArray(b.width * b.width); b.getPixels(p, 0, b.width, 0, 0, b.width, b.width); return lookBed(p, b.width) }

private fun part(v: FloatArray, q: Float): Float { val s = v.sortedArray(); val p = q * (s.size - 1); val i = p.toInt(); return s[i] + (s[min(i + 1, s.lastIndex)] - s[i]) * (p - i) }
private fun med(v: FloatArray) = part(v, .5f)
/** 각도 방향으로 둥글게 이어서 가운데값 */
private fun ring(v: FloatArray, k: Int) = FloatArray(v.size) { i -> med(FloatArray(2 * k + 1) { v[(i + it - k + v.size) % v.size] }) }
