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
fun Record.withBed(b: Bed?, pic: String) = with { if (b == null) remove("bed") else put("bed", JSONObject().put("shape", b.key).put("pic", pic)) }

/** 사진에서 본 것. 안내 원 반지름을 1로 본 거리. [clear] = 경계를 믿을 만함, [guess] = 모양이 분명할 때만 */
class BedLook(val floor: FloatArray, val rim: FloatArray, val clear: Boolean, val guess: Bed?, /** 바닥과 끝 사이에 가루가 묻은 정도 */ val wall: Float, /** 바닥 안쪽에 턱이 보이는 방향의 몫 */ val step: Float)

private const val A = 180
private const val N = 100

/** 정사각 사진 [px](한 변 [w])에 꽉 찬 원 안을 각도와 거리로 펴서 바닥 가루가 끝나는 곳과 가루가 묻은 끝을 찾음 (pour-guide mock/bed-photo/zone2.py를 옮긴 것) */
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
    // 햇빛과 그림자가 갈리면 방향마다 바탕 밝기가 달라서, 방향별로 (이웃 30도와 함께) 맞춤
    val base = ring(FloatArray(A) { med(l[it].copyOfRange(14, 38)) }, 15); val bb = med(FloatArray(A * 30) { b[it / 30][5 + it % 30] })
    val paper = ring(FloatArray(A) { part(l[it].copyOfRange(75, N), .75f) }, 15)
    val dark = Array(A) { i -> val t = base[i] + (paper[i] - base[i]) * .32f; BooleanArray(N) { l[i][it] < t } }
    val floor = ring(FloatArray(A) { i -> var z = N - 1; for (j in 20 until N) { var k = 0; for (q in j - 2..j + 2) if (q in 0 until N && dark[i][q]) k++; if (k < 3 || b[i][j] > bb + 11 && l[i][j] > base[i] + 7) { z = j; break } }; z.toFloat() }, 6)
    val rim = ring(FloatArray(A) { i -> fun cream(j: Int) = l[i][j] > paper[i] - (paper[i] - base[i]) * .18f || b[i][j] < 7 && l[i][j] > base[i] + (paper[i] - base[i]) * .5f
        var z = N - 1; for (j in floor[i].toInt() until N - 3) if (cream(j) && cream(j + 1) && cream(j + 2)) { z = j; break }; z.toFloat() }, 6)
    // 움푹한 턱: 바닥 안쪽보다 어둡고 그 바깥이 다시 밝은 고리. 옆 방향과 이어진 것만
    val ledge = IntArray(A) { -99 }
    for (i in 0 until A) { val z = floor[i].toInt() - 4; if (z - 30 < 12) continue
        val s = FloatArray(N) { j -> var q = 0f; for (k in j - 3..j + 3) q += l[i][k.coerceIn(0, N - 1)]; q / 7 }; var j = 30; for (k in 30 until z) if (s[k] < s[j]) j = k
        if (min(med(s.copyOfRange(8, 25)), (j until z + 4).maxOf { s[it] }) - s[j] > 6) ledge[i] = j }
    val step = (0 until A).count { i -> ledge[i] > 0 && listOf(-4, -3, -2, -1, 1, 2, 3, 4).count { kotlin.math.abs(ledge[(i + it + A) % A] - ledge[i]) <= 5 && ledge[(i + it + A) % A] > 0 } >= 6 } / A.toFloat()
    var on = 0; var all = 0; for (i in 0 until A) for (j in floor[i].toInt() + 4 until max(floor[i].toInt() + 5, rim[i].toInt())) if (j < N) { all++; if (dark[i][j]) on++ }
    val wall = if (all == 0) 0f else on / all.toFloat(); val m = floor.average(); val sd = sqrt(floor.sumOf { (it - m) * (it - m) } / A) / m
    val off = hypot((0 until A).sumOf { floor[it] * cos(2 * PI * it / A) }, (0 until A).sumOf { floor[it] * sin(2 * PI * it / A) }) / A / m * 2
    val light = med(FloatArray(A) { paper[it] - base[it] }); val clear = sd < .18 && light > 15 && m / N in .3..0.93
    return BedLook(FloatArray(A) { floor[it] / N }, FloatArray(A) { rim[it] / N }, clear, if (clear && sd < .12 && step < .2f && wall < .25f && off < .15) Bed.EVEN else null, wall, step)
}
fun lookBed(b: Bitmap): BedLook { val p = IntArray(b.width * b.width); b.getPixels(p, 0, b.width, 0, 0, b.width, b.width); return lookBed(p, b.width) }

private fun part(v: FloatArray, q: Float): Float { val s = v.sortedArray(); val p = q * (s.size - 1); val i = p.toInt(); return s[i] + (s[min(i + 1, s.lastIndex)] - s[i]) * (p - i) }
private fun med(v: FloatArray) = part(v, .5f)
/** 각도 방향으로 둥글게 이어서 가운데값 */
private fun ring(v: FloatArray, k: Int) = FloatArray(v.size) { i -> med(FloatArray(2 * k + 1) { v[(i + it - k + v.size) % v.size] }) }
