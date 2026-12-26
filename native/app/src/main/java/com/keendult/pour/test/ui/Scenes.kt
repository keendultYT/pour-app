package com.keendult.pour.test.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.keendult.pour.test.Cue
import com.keendult.pour.test.TriedViewModel
import com.keendult.pour.test.Won
import com.keendult.pour.test.data.Feat
import com.keendult.pour.test.scale.Skill
import com.keendult.pour.test.scale.weightAt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// 레벨업 · 지난주 1위 · 완주: 화면을 덮는 장면 셋 (시안: pour-guide mock/motion)

/** 그림의 자리. [k] = 시안 1칸이 몇 픽셀인지 · [tx] = 글의 가운데 */
private class Frame(val wide: Boolean, val k: Float, val cx: Float, val cy: Float, val tx: Float, val ty: Float, /** 넓을 때 단추의 자리 */ val foot: Float = 0f, /** 축하 글자의 위쪽 */ val hy: Float = 0f)

/** 세로로 길면 그림 아래에 글, 넓으면 그림 옆에 글. 접힌 폴드면 접힌 줄 양쪽에 그림과 글. [ring] = 그림 반높이 · [text] = 글의 높이 (시안 칸) */
@Composable
private fun BoxWithConstraintsScope.frame(ring: Float, words: Float, gap: Float, half: Float, /** 축하 글자 자리: 세로면 그림 위, 넓으면 글 위 */ head: Float = 0f): Frame {
    val den = LocalDensity.current; val w = with(den) { maxWidth.toPx() }; val h = with(den) { maxHeight.toPx() }; val dp = den.density
    val bend = LocalHinge.current; val btn = (if (den.fontScale > 1.2f) 72 else 52) * dp; val top = if (head > 0) CHEER + 22 else 0f; val text = words + top
    if (bend != null && !bend.book) {   // 접어 세움: 위 면에 그림, 아래 면에 글
        val k = min(min(w / (half * 2 + 28), (h / 2 - 20 * dp) / (ring * 2)), min((h / 2 - btn - 50 * dp) / text, 1.4f * dp)); return Frame(false, k, w / 2, h / 4, w / 2, h / 2 + 22 * dp + (top + 16) * k, hy = h / 2 + 20 * dp)
    }
    if (bend != null || w > h * 1.15f) { val x = if (bend != null) .25f else .28f; val k = min(min(w / 880, (h - btn - 44 * dp) / text), min((h - 24 * dp) / (ring * 2 + 20), 1.4f * dp)); val y = (h - text * k - btn - 24 * dp) / 2; return Frame(true, k, w * x, h / 2, w * (1 - x), y + (top + 16) * k, y + text * k + 24 * dp, y) }
    val all = head + ring * 2 + gap + words; val room = h - btn - 44 * dp; val k = min(min(w / (half * 2 + 28), room / (all + 16)), 1.4f * dp); val y = (room - all * k) / 2
    return Frame(false, k, w / 2, y + (head + ring) * k, w / 2, y + (head + ring * 2 + gap + 16) * k, hy = y)
}
/** 축하 글자의 높이 (시안 칸) */
private const val CHEER = 78f
private fun DrawScope.cheer(s: String, f: Frame, c: PourColors, t: Float) { val z = CHEER * f.k / bloomHeight(s); bloom(s, f.tx - bloomWidth(s) * z / 2, f.hy, z, c.txt, c.btn, c.bg, t) }

/** 한 줄. [fit]보다 길면 줄임 */
private fun DrawScope.say(tm: TextMeasurer, s: String, x: Float, y: Float, px: Float, col: Color, w: FontWeight = FontWeight.SemiBold, side: Float = .5f, alpha: Float = 1f, fit: Float = size.width * .92f) {
    if (alpha <= .01f) return
    var z = px * if (px < 20.dp.toPx()) fontScale.coerceIn(1f, 1.15f) else 1f
    fun lay() = tm.measure(s, TextStyle(fontFamily = Pretendard, fontSize = (z / density / fontScale).let { androidx.compose.ui.unit.TextUnit(it, androidx.compose.ui.unit.TextUnitType.Sp) }, fontWeight = w, fontFeatureSettings = TNUM), density = this, maxLines = 1, softWrap = false)
    var l = lay(); if (l.size.width > fit) { z *= fit / l.size.width; l = lay() }
    drawText(l, col, Offset(x - l.size.width * side, y - l.firstBaseline), alpha = alpha)
}
private fun DrawScope.rings(c: Offset, r: Float, u: Float, k: Float, lates: List<Float>, far: Float, col: Color, col2: Color = col) { if (u > 0 && u < 1) lates.forEachIndexed { i, e -> val v = clamp((u - e) / (1 - e)); if (v > 0) drawCircle(if (i == 1) col2 else col, r + easeOut(v) * far * k, c, (1 - v) * .8f, Stroke(mix(9f, .5f, v) * k)) } }

/** 화면을 덮는 판. 누르면 끝으로 건너뜀 */
@Composable
private fun Board(s: Reel, says: String, onBack: () -> Unit, skip: Float = s.len, content: @Composable BoxWithConstraintsScope.() -> Unit) {
    BackHandler(onBack = onBack); val go = rememberCoroutineScope()
    Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, onClickLabel = "건너뛰기") { if (s.t < skip) go.launch { s.skip() } }.semantics { contentDescription = says; liveRegion = LiveRegionMode.Polite }.windowInsetsPadding(WindowInsets.safeDrawing)) { BoxWithConstraints(Modifier.fillMaxSize(), content = content) }
}
/** 때가 되면 떠오르는 단추 줄 */
@Composable
private fun BoxWithConstraintsScope.Foot(f: Frame, s: Reel, a: Float, b: Float, max: Float = 420f, content: @Composable RowScope.() -> Unit) {
    val on by remember(s) { derivedStateOf { s.t > a } }; if (!on) return
    val den = LocalDensity.current; val w = minOf(max.dp, (if (f.wide) maxWidth * .5f else maxWidth) - 32.dp)
    with(den) { Row((if (f.wide) Modifier.offset(f.tx.toDp() - w / 2, f.foot.toDp()) else Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp)).width(w).rise(s, a, b, 16f), Arrangement.spacedBy(10.dp), content = content) }
}

// ---------- 레벨업 ----------
/** 실력 막대가 있던 자리 (창 기준) */
internal class BarSpot { var at: Rect? = null; var time = 0L }
internal val LocalBarSpot = staticCompositionLocalOf { BarSpot() }

@Composable
fun LevelUp(n: Int, score: Int, close: String, onClose: () -> Unit) {
    val c = pour; val pc = plantColors(c); val tm = rememberTextMeasurer()
    val s = rememberScene("up $n", 3.2f, true, .35f to Cue.UP); val spot = LocalBarSpot.current
    val bar = remember { spot.at?.takeIf { android.os.SystemClock.uptimeMillis() - spot.time < 60_000 } }; var o by remember { mutableStateOf(Offset.Zero) }
    val next = if (n < Skill.NAMES.lastIndex) "다음은 ${Skill.NAMES[n + 1]}" else "마지막 단계"
    Canvas(Modifier.fillMaxSize()) { drawRect(c.bg, alpha = part01(s.t, 0f, .35f)) }
    Board(s, "한 단계 올랐어요. ${Skill.NAMES[n]}, 실력 ${score}점, $next", onClose) {
        val f = frame(188f, 206f, 0f, 190f, 62f)
        Canvas(Modifier.fillMaxSize().onGloballyPositioned { o = it.positionInWindow() }) {
            val t = s.t + .55f; val k = f.k; val rr = 142 * k; val m = Offset(f.cx, f.cy); val g = clamp((t - 1.75f) / 1.6f); val bu = clamp((t - 1.65f) / .9f)
            rings(m, rr, bu, k, listOf(0f, .2f), 46f, c.acc)
            if (bu > 0 && bu < 1) for (i in 0 until 24) drawCircle(listOf(c.acc, c.green, c.amber)[i % 3], (1 - bu) * (3 + i % 3) * k, onRing(i + .5f, 24, rr + easeOut(bu) * (30 + i * 37 % 46) * k, m))
            val d = part01(t, 1.15f, 1.6f); drawCircle(c.disc, rr - 15 * k, m, d); drawCircle(c.dialLine, rr - 15 * k, m, d, Stroke(1.dp.toPx()))
            val b = bar?.translate(-o.x, -o.y)
            for (i in 0 until 72) { val u = part01(t, .9f + i * .004f, 1.35f + i * .004f); val from = if (b == null) Offset(m.x + (i - 36) * 4 * k, size.height * .7f) else Offset(b.left + b.width * i / 71, b.center.y); drawCircle(c.acc, mix(3.6f, if (i % 6 == 0) 3f else 2f, u) * k, mix(from, onRing(i.toFloat(), 72, rr, m), u), clamp((t - .55f) * 6)) }
            translate(m.x, m.y) { scale(k, Offset.Zero) { if (g > 0) plant(n, g, pc, c.sub) else plant(n - 1, 1f, pc, c.sub, part01(t, 1.3f, 1.6f)) } }
            cheer("LEVEL UP", f, c, t - 1.65f)
            val a = part01(t, 2.5f, 2.9f, ::easeOut); val r = part01(t, 2.9f, 3.3f, ::easeOut); val y = f.ty + (1 - a) * 16 * k; val fit = if (f.wide) size.width * .5f else size.width * .9f
            say(tm, "한 단계 올랐어요", f.tx, y, 16 * k, c.acc, alpha = a, fit = fit); say(tm, Skill.NAMES[n], f.tx, y + 44 * k, 40 * k, c.txt, FontWeight.Bold, alpha = a); say(tm, "실력 ${score}점 · $next", f.tx, y + 74 * k, 15 * k, c.sub, FontWeight.Medium, alpha = a, fit = fit)
            if (r > 0) {
                val ry = f.ty + 134 * k + (1 - r) * 16 * k; val sw = 60 * k; val x0 = f.tx - 2.5f * sw
                drawLine(c.line, Offset(x0, ry), Offset(x0 + 5 * sw, ry), 2 * k, alpha = r); drawLine(c.acc, Offset(x0, ry), Offset(x0 + n * sw, ry), 2 * k, alpha = r)
                Skill.NAMES.forEachIndexed { i, name ->
                    val q = Offset(x0 + i * sw, ry); drawCircle(if (i <= n) c.disc else c.bg, 24 * k, q); drawCircle(if (i == n) c.acc else c.line, 24 * k, q, r, Stroke((if (i == n) 2f else 1f) * k))
                    if (i <= n) translate(q.x, q.y + (if (i < 4) 2 else 0) * k) { scale(.2f * k, Offset.Zero) { plant(i, 1f, pc, c.sub, r) } } else drawCircle(c.dotOff, 3 * k, q, r)
                    say(tm, name, q.x, ry + 42 * k, 12.5f * k, if (i == n) c.acc else c.txt, alpha = r)
                }
            }
        }
        Foot(f, s, 2.6f, 3f) { MainButton(close, onClose, Modifier.weight(1f)) }
    }
}

// ---------- 콩 열 알 = 한 잔 ----------
@Composable
fun CupScene(st: com.keendult.pour.test.data.CupStory, close: String, onClose: () -> Unit) {
    val c = pour; val pc = plantColors(c); val tm = rememberTextMeasurer(); val name = com.keendult.pour.test.data.cupName(st.no); val s = rememberScene("cup ${st.no}", 3.2f, true, .1f to Cue.ROW, 1.2f to Cue.WIN)
    val l1 = "목표를 ${if (st.no == 1) "열 번" else "${st.no * 10}번"} 이뤘어요"; val l2 = st.part?.let { "그동안 $it 가장 많이 좋아졌어요" }.orEmpty(); val h = com.keendult.pour.test.data.times(st.half)
    Canvas(Modifier.fillMaxSize()) { drawRect(c.bg, alpha = part01(s.t, 0f, .3f)) }
    Board(s, "콩 열 알을 모았어요. $name. $l1. $l2" + if (st.half > 0) ". 처음 $h ${st.first}점, 요즘 $h ${st.now}점" else "", onClose) {
        val f = frame(140f, if (st.half > 0) 196f else 116f, 20f, 130f)
        Canvas(Modifier.fillMaxSize()) {
            val t = s.t; val k = f.k
            val full = part01(t, .75f, 1.5f)
            translate(f.cx, f.cy) { scale(k * 1.15f, Offset.Zero) { mug(full, t, pc, c.txt, c.card, c.sub, part01(t, 1.6f, 2.4f)); BEANS.forEachIndexed { i, (x, y, r) -> val u = (t - .1f - i * .05f) / .5f; if (u in 0f..1f) coffeeBean(pc, x * 1.7f, mix(-150f, 30f, u * u) + y * .1f, r + u * 90, .4f, 1f, .4f, 1 - part01(u, .85f, 1f)) } } }
            rings(Offset(f.cx, f.cy), 100 * k, clamp((t - 1.3f) / .9f), k, listOf(0f, .2f), 46f, c.acc)
            val a = part01(t, 1.5f, 1.9f, ::easeOut); val y = f.ty + (1 - a) * 16 * k; val fit = if (f.wide) size.width * .46f else size.width * .9f
            say(tm, "콩 열 알을 모았어요", f.tx, y, 16 * k, c.acc, alpha = a, fit = fit); say(tm, name, f.tx, y + 42 * k, 34 * k, c.txt, FontWeight.Bold, alpha = a, fit = fit)
            say(tm, l1, f.tx, y + 72 * k, 15 * k, c.sub, FontWeight.Medium, alpha = a, fit = fit); if (l2.isNotEmpty()) say(tm, l2, f.tx, y + 94 * k, 15 * k, c.sub, FontWeight.Medium, alpha = a, fit = fit)
            val b = part01(t, 2f, 2.4f, ::easeOut)
            if (st.half > 0 && b > 0) {
                val top = f.ty + 114 * k + (1 - b) * 16 * k; val w = min(300 * k, fit); val o = Offset(f.tx - w / 2, top); val r = CornerRadius(16 * k)
                drawRoundRect(c.card, o, Size(w, 66 * k), r, alpha = b); drawRoundRect(c.line, o, Size(w, 66 * k), r, Stroke(1.dp.toPx()), alpha = b)
                for ((i, q) in listOf("처음 $h" to st.first, "요즘 $h" to st.now).withIndex()) { val x = f.tx + (i * 2 - 1) * w / 4; say(tm, q.first, x, top + 25 * k, 13 * k, c.sub, FontWeight.Medium, alpha = b, fit = w * .45f); say(tm, "${q.second}점", x, top + 51 * k, 22 * k, if (i == 1) c.acc else c.txt, FontWeight.Bold, alpha = b) }
            }
        }
        Foot(f, s, 2.3f, 2.7f) { MainButton(close, onClose, Modifier.weight(1f)) }
    }
}

// ---------- 새 산지 ----------
/** 커피 줄기가 내려와 나라 모양을 채움. [ls] = 처음 만난 산지, [no] = 연 산지의 수. [onPut]은 나라 그림의 자리(창 기준)를 줌 */
@Composable
fun LandScene(ls: List<String>, no: Int, onClose: () -> Unit, onPut: (Rect) -> Unit) {
    val c = pour; val b = brown(c); val tm = rememberTextMeasurer(); val s = rememberScene("land $ls", 3.4f, true, .7f to Cue.FILL, 2.35f to Cue.WIN); val l = LANDS[ls[0]] ?: return; var o by remember { mutableStateOf(Offset.Zero) }
    val name = com.keendult.pour.test.data.eul(ls.take(3).joinToString(", ") { com.keendult.pour.test.data.placeLabel(it) }); val l1 = "$name 처음 만났어요"; val l2 = if (ls.size == 1) "도감에 ${no}번째로 열렸어요" else "도감에 새 산지 ${ls.size}곳이 열렸어요"
    Canvas(Modifier.fillMaxSize()) { drawRect(c.bg, alpha = part01(s.t, 0f, .3f)) }
    Board(s, "새 산지. $l1. $l2", onClose) {
        val f = frame(130f, 96f, 14f, 130f); val z = 2.6f * f.k
        Canvas(Modifier.fillMaxSize().onGloballyPositioned { o = it.positionInWindow() }) {
            val t = s.t; val k = f.k; val fill = com.keendult.pour.test.data.fillOf(1) * part01(t, .85f, 2.1f); val sky = -(f.cy + o.y) / z + 50   // 화면 맨 위
            val low = l.y1 + 2 - (l.y1 + 2 - l.y0) * fill + 2; val a = mix(sky, low, clamp((t - .35f) / .45f).let { it * it }); val cut = mix(sky, low, part01(t, 1.95f, 2.35f)); val w = part01(t, .1f, .5f)
            translate(f.cx - 50 * z, f.cy - 50 * z) { scale(z, Offset.Zero) {
                if (a > cut) drawRect(b.coffee, Offset(l.sx - 1.35f, cut), Size(2.7f, (min(a, l.sy + 1.5f) - cut).coerceAtLeast(0f)))
                if (w >= 1f) land(l, b, fill, t / 1.6f % 1f, 1.2f, if (a > cut) cut..a else null) else locked(l, c, true, 1f)
            } }
            rings(Offset(f.cx, f.cy), 96 * k, clamp((t - 2.35f) / .9f), k, listOf(0f, .2f), 40f, c.acc)
            val u = part01(t, 2.3f, 2.7f, ::easeOut); val y = f.ty + (1 - u) * 16 * k; val fit = if (f.wide) size.width * .46f else size.width * .9f
            say(tm, "새 산지", f.tx, y, 16 * k, c.acc, alpha = u, fit = fit); say(tm, l1, f.tx, y + 38 * k, 26 * k, c.txt, FontWeight.Bold, alpha = u, fit = fit); say(tm, l2, f.tx, y + 66 * k, 15 * k, c.sub, FontWeight.Medium, alpha = u, fit = fit)
        }
        Foot(f, s, 2.6f, 3f) { LineButton("닫기", onClose, Modifier.weight(1f)); MainButton("도감에 넣기", { onPut(Rect(o.x + f.cx - 50 * z, o.y + f.cy - 50 * z, o.x + f.cx + 50 * z, o.y + f.cy + 50 * z)) }, Modifier.weight(1f)) }
    }
}

// ---------- 카페 도장 ----------
/** 나무 도장이 내려와 종이에 쾅. [onPut]은 도장의 자리(창 기준)를 줌 */
@Composable
fun StampScene(w: com.keendult.pour.test.Stamped, onClose: () -> Unit, onBean: (String) -> Unit, onPut: (Rect) -> Unit) {
    val c = pour; val a = w.cafe; val tm = rememberTextMeasurer(); val hit = .78f; val s = rememberScene("stamp ${a.id} ${a.last}", 2.4f, true, hit to Cue.HIT); val face = stampFace(); val ink = remember(a) { a.ink() }; val col = inkColor(c); var o by remember { mutableStateOf(Offset.Zero) }
    val hap = androidx.compose.ui.platform.LocalHapticFeedback.current; val on by remember(s) { derivedStateOf { s.t >= hit } }; LaunchedEffect(on) { if (on) hap.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress) }
    val l0 = if (!w.first) "다시 다녀왔어요" else if (a.roastery) "새 로스터리" else "새 카페"; val l1 = if (w.first || a.visits.size == 1) a.name else "${a.name}, ${a.visits.size}번째"
    val l2 = if (w.opened) "${a.region} 지역이 처음 열렸어요" else if (!w.first) "도장이 새 날짜로 바뀌었어요" else if (a.region.isEmpty()) "도장판에 새 도장이 생겼어요" else "${a.region}에서 모은 ${w.count}번째 도장이에요"
    Canvas(Modifier.fillMaxSize()) { drawRect(c.bg, alpha = part01(s.t, 0f, .25f)) }
    Board(s, "$l0. $l1. $l2", onClose) {
        val f = frame(134f, 96f, 18f, 140f); val z = 1.85f * f.k
        Canvas(Modifier.fillMaxSize().onGloballyPositioned { o = it.positionInWindow() }) {
            val t = s.t; val k = f.k; val u = part01(t, .05f, .35f); val push = if (t < hit) 0f else (1 - clamp((t - hit) / .32f)).let { it * it * sin((t - hit) * 34f) }
            translate(f.cx, f.cy + push * 9 * k) { val r = 128 * k
                drawRoundRect(c.card, Offset(-r, -r), Size(r * 2, r * 2), CornerRadius(18 * k), alpha = u); drawRoundRect(c.line, Offset(-r, -r), Size(r * 2, r * 2), CornerRadius(18 * k), Stroke(1.dp.toPx()), u)
                if (t < hit) drawCircle(c.sub, 58 * z, Offset.Zero, .35f * u, Stroke(1.5f * k, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6 * k, 5 * k)))) else scale(z, Offset.Zero) { stamp(ink, col, face) }
                // 내려왔다가(빠르게) 잠깐 눌러 붙고, 비스듬히 들려 올라감
                val top = -(f.cy + o.y) / k - 40; val y = if (t < hit) mix(top, 34f, clamp((t - .15f) / (hit - .15f)).let { it * it * it }) else mix(34f, top, clamp((t - hit - .22f) / .5f).let { it * it })
                if (t < hit + .72f) scale(k * 1.15f, Offset.Zero) { translate(0f, y / 1.15f) { rotate(ink.tilt * .6f - 9 * clamp((t - hit - .2f) / .3f), Offset.Zero) { handle(c.btn) } } }
            }
            rings(Offset(f.cx, f.cy), 100 * k, clamp((t - hit) / .7f), k, listOf(0f), 46f, c.acc)
            val v = part01(t, 1.35f, 1.7f, ::easeOut); val y = f.ty + (1 - v) * 16 * k; val fit = if (f.wide) size.width * .46f else size.width * .9f
            say(tm, l0, f.tx, y, 16 * k, c.acc, alpha = v, fit = fit); say(tm, l1, f.tx, y + 38 * k, 26 * k, c.txt, FontWeight.Bold, alpha = v, fit = fit); say(tm, l2, f.tx, y + 66 * k, 15 * k, c.sub, FontWeight.Medium, alpha = v, fit = fit)
        }
        Foot(f, s, 1.6f, 2f) { val b = w.beans.firstOrNull(); if (b != null) LineButton("산 원두 등록", { onBean(b) }, Modifier.weight(1f)) else LineButton("닫기", onClose, Modifier.weight(1f)); MainButton("도장판에 넣기", { onPut(Rect(o.x + f.cx - 62 * z, o.y + f.cy - 62 * z, o.x + f.cx + 62 * z, o.y + f.cy + 62 * z)) }, Modifier.weight(1f)) }
    }
}

// ---------- 지난주 1위 ----------
@Composable
fun WinnerScene(w: Won, onBrag: () -> Unit, onAgain: () -> Unit, onClose: () -> Unit) {
    val c = pour; val pc = plantColors(c); val tm = rememberTextMeasurer(); val den = LocalDensity.current
    val base = if (w.of > 1) 0f else 1.8f; fun at(v: Float) = v - base
    val s = if (w.of > 1) rememberScene("won ${w.entry.id}", 6.4f, true, .25f to Cue.ROW, 2.48f to Cue.FILL, 4.5f to Cue.WIN) else rememberScene("won ${w.entry.id}", at(6.4f), true, at(2.48f) to Cue.FILL, at(4.5f) to Cue.WIN)
    val line = w.entry.samples; val end = line.lastOrNull()?.t ?: 0.0; val top = line.maxOfOrNull { it.w }?.takeIf { it > 0 } ?: 1.0
    val pours = remember(w) { try { w.entry.record().pours } catch (_: Exception) { emptyList() } }
    val said = if (w.of > 1) "${w.of}명 가운데 가장 높은 점수였어요" else "지난주에 이 레시피를 내린 유일한 사람이에요"
    Box(Modifier.fillMaxSize().background(c.bg))
    Board(s, "지난주 챌린지 1위, ${w.recipe}, ${w.entry.who}, ${w.entry.score}점. $said", onClose) {
        val f = frame(176f, 270f, 0f, 190f, 66f)
        Canvas(Modifier.fillMaxSize()) {
            val t = s.t + base; val dp = 1.dp.toPx(); val k = f.k; val rr = 142 * k; val m = Offset(f.cx, f.cy)
            // 순위: 아래에서 위로, 마지막에 나
            val rows = w.ranks.drop(1); val z = min(min(size.width / 412, size.height / (190f + 62 * rows.size)), 1.3f * dp); val lw = 384 * z; val lx = (size.width - lw) / 2; val ly = (size.height - (150 + 62 * rows.size) * z) / 2 + 24 * z; val go = 1 - part01(t, 1.75f, 2.1f)
            if (go > 0 && w.of > 1) {
                val h = go * part01(t, 0f, .25f); say(tm, "지난주 챌린지", size.width / 2, ly - 6 * z, 16 * z, c.acc, alpha = h); say(tm, w.recipe, size.width / 2, ly + 28 * z, 24 * z, c.txt, FontWeight.Bold, alpha = h)
                rows.forEachIndexed { i, e -> val u = part01(t, .25f + (rows.size - 1 - i) * .2f, .55f + (rows.size - 1 - i) * .2f, ::easeOut); val y = ly + (164 + i * 62 + (1 - u) * 26) * z
                    say(tm, "${i + 2}", lx + 14 * z, y, 18 * z, c.txt, FontWeight.Bold, 0f, u * go); say(tm, e.who, lx + 46 * z, y, 16 * z, c.txt, side = 0f, alpha = u * go, fit = 250 * z); say(tm, "${e.score}점", lx + lw - 14 * z, y, 18 * z, c.txt, FontWeight.Bold, 1f, u * go); drawLine(c.line, Offset(lx, y + 24 * z), Offset(lx + lw, y + 24 * z), dp, alpha = u * go) }
                val u = part01(t, 1.2f, 1.5f, ::easeOut); val v = clamp(u * 2) * go
                if (v > 0) scale(mix(1.25f, 1f, u), Offset(size.width / 2, ly + 86 * z)) {
                    val o = Offset(lx, ly + 52 * z); val q = Size(lw, 68 * z); drawRoundRect(c.card, o, q, CornerRadius(16 * z), alpha = v); drawRoundRect(c.acc, o, q, CornerRadius(16 * z), Stroke(2 * z), v)
                    say(tm, "1", lx + 18 * z, ly + 93 * z, 22 * z, c.acc, FontWeight.Bold, 0f, v); say(tm, w.entry.who, lx + 46 * z, ly + 84 * z, 17 * z, c.txt, FontWeight.Bold, 0f, v, 240 * z); say(tm, "나", lx + 46 * z, ly + 106 * z, 13 * z, c.acc, side = 0f, alpha = v); say(tm, "${w.entry.score}점", lx + lw - 18 * z, ly + 94 * z, 22 * z, c.acc, FontWeight.Bold, 1f, v)
                }
            }
            val fill = clamp((t - 2.45f) / 2); val now = fill * end; val got = if (end > 0) (weightAt(line, now) / top).toFloat().coerceIn(0f, 1f) else fill
            val run = if (fill > 0 && fill < 1 && end > 0) clamp(((weightAt(line, now + 1) - weightAt(line, now - 1)) / 4).toFloat()) else 0f; val bu = clamp(t - 4.5f); val a = part01(t, 1.95f, 2.35f)
            if (t > 1.8f) {
                drawCircle(c.ring, rr + 7 * k, m, a); drawCircle(c.disc, rr - 15 * k, m, a); drawCircle(c.dialLine, rr - 15 * k, m, a, Stroke(dp)); rings(m, rr, bu, k, listOf(0f, .15f, .3f), 58f, c.acc, c.amber)
                for (i in 0 until 72) { val u = part01(t, 1.8f + i * .004f, 2.25f + i * .004f); val on = clamp(got * 72 - i); val hit = if (bu > 0 && bu < 1) sin(PI * clamp((bu - i / 72f * .5f) / .5f)).toFloat() else 0f; drawCircle(if (on > .5f || u < .98f) c.acc else c.dotOff, ((if (i % 6 == 0) 3f else 2f) + hit * 2.4f) * k, mix(Offset(lx + lw * i / 71, ly + 86 * z), onRing(i.toFloat(), 72, rr, m), u)) }
                val pop = (1 + sin(PI * clamp((t - 4.5f) / .4f)).toFloat() * .09f) * mix(.8f, 1f, a)
                translate(m.x, m.y + 2 * k) { scale(k * pop, Offset.Zero) { trophy(got, run, t, pc, c.acc, c.disc, a); val q = part01(t, 4.8f, 5.4f, ::easeOut); steam(c.sub, listOf(-22f, 0f, 22f), { -72f - it % 2 * 6 }, q, .55f) } }
            }
            val b = part01(t, 2.2f, 2.5f, ::easeOut); val e = part01(t, 4.5f, 4.85f, ::easeOut); val fit = if (f.wide) size.width * .5f else size.width * .9f
            if (b > 0) {
                val no = pours.count { (it.first ?: 1e9) <= now }; say(tm, if (fill > 0 && no > 0) "${no}번째 푸어" else "1위를 한 추출이에요", f.tx, f.ty, 16 * k, c.sub, alpha = b * (1 - part01(t, 4.4f, 4.6f))); say(tm, "지난주 챌린지 1위", f.tx, f.ty + (1 - e) * 14 * k, 17 * k, c.acc, alpha = e)
                scale(1 + sin(PI * clamp((t - 4.5f) / .35f)).toFloat() * .12f, Offset(f.tx, f.ty + 44 * k)) { say(tm, "${((w.entry.score ?: 0) * got).roundToInt()}점", f.tx, f.ty + 60 * k, 56 * k, c.txt, FontWeight.Bold, alpha = b) }
                say(tm, w.entry.who, f.tx, f.ty + (92 + (1 - e) * 14) * k, 16 * k, c.txt, alpha = e, fit = fit); say(tm, said, f.tx, f.ty + (115 + (1 - e) * 14) * k, 14 * k, c.sub, FontWeight.Medium, alpha = e, fit = fit)
                if (end > 0) {
                    val gw = 340 * k; val gx = f.tx - gw / 2; val gy = f.ty + 138 * k; val gh = 94 * k; fun p(v: Double) = Offset(gx + (v / end).toFloat() * gw, gy + gh * (1 - (weightAt(line, v) / top).toFloat()))
                    fun curve(to: Double) = Path().apply { val n = 120; for (i in 0..n) { val q = p(to * i / n); if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) } }
                    drawLine(c.line, Offset(gx, gy + gh), Offset(gx + gw, gy + gh), dp, alpha = b); drawPath(curve(end), c.line, b, Stroke(3 * k, join = StrokeJoin.Round)); if (fill > 0) drawPath(curve(now), c.water, b, Stroke(3.4f * k, cap = StrokeCap.Round, join = StrokeJoin.Round)); if (fill > 0 && fill < 1) drawCircle(c.acc, 6 * k, p(now))
                    say(tm, "0:00", gx, gy + gh + 19 * k, 12 * k, c.sub, FontWeight.Medium, 0f, b); say(tm, "${com.keendult.pour.test.data.clock(end)} · ${top.roundToInt()}g", gx + gw, gy + gh + 19 * k, 12 * k, c.sub, FontWeight.Medium, 1f, b)
                }
            }
            cheer("NO.1", f, c, t - 4.5f)
            confetti(m, clamp((t - 4.5f) / 1.8f), min(size.width, 700 * dp), listOf(c.btn, c.green, c.water, c.amber), k)
        }
        Foot(f, s, at(5f), at(5.4f)) { LineButton("자랑하기", onBrag, Modifier.weight(1f)); MainButton("이번 주도 도전", onAgain, Modifier.weight(1f)) }
    }
}

// ---------- 해본 것 ----------
private val FEAT = mapOf(
    Feat.RECIPE to "M6 5h12l-4 8h-4zM12 13v3M7 20h10", Feat.BOOK to "M12 6v14M12 6C9 4 6 4 3 5v14c3-1 6-1 9 1 3-2 6-2 9-1V5c-3-1-6-1-9 1", Feat.TASTE to "M12 4l2.4 5 5.6.7-4.1 3.8 1.1 5.5-5-2.8-5 2.8 1.1-5.5L4 9.7l5.6-.7z",
    Feat.BEAN to "M8 18C3 13 6 5 12 4c7-1 9 6 5 12-3 4-7 4-9 2zM15 5c-1 6-7 6-7 13", Feat.WATER to "M12 3c4 5 6 8 6 11a6 6 0 0 1-12 0c0-3 2-6 6-11", Feat.PORTION to "M5 8h14l-1 12H6zM8 8V4h8v4M9 13h6",
    Feat.GRIND to "M5 8a3 3 0 1 0 6 0a3 3 0 1 0-6 0M15 9a2 2 0 1 0 4 0a2 2 0 1 0-4 0M12 17a3 3 0 1 0 6 0a3 3 0 1 0-6 0M6 16a1 1 0 1 0 2 0a1 1 0 1 0-2 0", Feat.NOTES to "M4 12V4h8l8 8-8 8zM8 8h.01", Feat.COMPARE to "M4 18c6 0 5-11 16-12M4 12c6 0 8 6 16 5",
    Feat.MINE to "M4 20l1-5L16 4l4 4L9 19zM14 6l4 4", Feat.PEOPLE to "M6 8a3 3 0 1 0 6 0a3 3 0 1 0-6 0M3 19c0-4 3-6 6-6s6 2 6 6M16 5a3 3 0 0 1 0 6M18 14c2 1 3 3 3 5", Feat.CUPPING to "M4 9h12v5a5 5 0 0 1-5 5H9a5 5 0 0 1-5-5zM16 10h2a2 2 0 0 1 0 5h-2M8 3v3M12 3v3",
).mapValues { PathParser().parsePathString(it.value).toPath() }
/** 24칸짜리 선 그림을 [m] 가운데에 */
private fun DrawScope.icon(f: Feat, m: Offset, z: Float, col: Color, a: Float = 1f, k: Float = 1f) { if (a > .01f && k > 0) translate(m.x - 12 * z, m.y - 12 * z) { scale(z, Offset.Zero) { drawPath(if (k < 1) trim(FEAT.getValue(f), k) else FEAT.getValue(f), col, a, Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)) } } }

/** 처음 해본 것 알림. 하던 일을 막지 않고 위에 잠깐 뜸 */
@Composable
fun FirstNote(f: Feat, n: Int, next: Feat?, modifier: Modifier, /** 아래에서 떠오름 */ low: Boolean = false, onNext: () -> Unit, onDone: () -> Unit) {
    val c = pour; val all = Feat.entries.size; val s = rememberScene("first $f", 1.3f, true, .38f to Cue.FIRST)
    LaunchedEffect(f) { delay(6000); onDone() }
    PressBox(onNext, modifier.widthIn(max = 420.dp).fillMaxWidth().rise(s, 0f, .22f, if (low) 34f else -34f).semantics { liveRegion = LiveRegionMode.Polite }, shape = RoundedCornerShape(18.dp), color = c.card, contentColor = c.txt, border = BorderStroke(1.dp, c.line), shadowElevation = 6.dp) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Canvas(Modifier.size(46.dp)) {
                    val q = s.t; val dp = 1.dp.toPx(); val dr = part01(q, .1f, .55f); val bu = clamp((q - .5f) / .5f); val r = 22 * dp
                    if (bu > 0 && bu < 1) { drawCircle(c.acc, r + easeOut(bu) * 14 * dp, center, (1 - bu) * .8f, Stroke(mix(4f, .3f, bu) * dp)); for (i in 0 until 8) drawCircle(if (i % 2 == 1) c.acc else c.amber, (1 - bu) * 2.6f * dp, onRing(i + .3f, 8, r + (2 + easeOut(bu) * 16) * dp, center)) }
                    scale(1 + sin(PI * clamp((q - .5f) / .3f)).toFloat() * .16f) { drawCircle(c.line, r, style = Stroke(2 * dp)); drawArc(c.acc, -90f, 360 * dr, false, center - Offset(r, r), Size(r * 2, r * 2), style = Stroke(2.6f * dp, cap = StrokeCap.Round)); icon(f, center, dp, c.dotOff); icon(f, center, dp, c.acc, k = dr) }
                }
                Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                    Text(f.did, style = MaterialTheme.typography.titleMedium)
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Canvas(Modifier.weight(1f, false).width(180.dp).height(5.dp)) { val g = 4.dp.toPx(); val w = (size.width - g * (all - 1)) / all; for (i in 0 until all) drawRoundRect(if (i < n - 1 || i == n - 1 && s.t > .5f) c.acc else c.line, Offset(i * (w + g), 0f), Size(w, size.height), CornerRadius(size.height / 2)) }
                        Text("${all}개 중 $n", Modifier.padding(start = 8.dp), color = c.sub, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }
            }
            Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(1.dp).background(c.line))
            Row(Modifier.fillMaxWidth().padding(top = 10.dp).rise(s, .52f, .8f, -8f), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Canvas(Modifier.padding(horizontal = 11.dp).size(24.dp)) { icon(next ?: f, center, 1.dp.toPx(), c.txt) }
                Text(if (next == null) "완주 카드 보기" else "다음은 ${next.title} 어때요?", Modifier.weight(1f), color = c.acc, style = MaterialTheme.typography.titleSmall); Glyph(Ico.next, null, 18.dp, c.acc)
            }
        }
    }
}

/** 열두 가지 중 무엇을 해봤고 다음에 무엇을 해볼지 */
@Composable
fun TriedScreen(vm: TriedViewModel, onGo: (Feat) -> Unit) {
    if (!vm.page) return
    BackHandler { vm.page = false }
    val c = pour; val all = Feat.entries; val s = rememberScene("tried", .8f); val tm = rememberTextMeasurer()
    val wheel = @Composable { m: Modifier -> Canvas(m.aspectRatio(1f).semantics { contentDescription = "${all.size}개 중 ${vm.done.size}개를 해봤어요" }) {
        val k = size.width / 348; val r = 146 * k; drawCircle(c.line, r, style = Stroke(2 * k)); say(tm, "${vm.done.size}", center.x, center.y + 12 * k, 64 * k, c.txt, FontWeight.Bold); say(tm, "${all.size}개 중", center.x, center.y + 40 * k, 14 * k, c.sub)
        all.forEachIndexed { i, f -> val q = onRing(i + 1f, 12, r, center); val u = part01(s.t, i * .04f, .3f + i * .04f, ::easeOut); val on = f in vm.done; drawCircle(c.card, 24 * k * u, q); drawCircle(if (on) c.acc else c.line, 24 * k * u, q, style = Stroke(2 * k)); icon(f, q, .95f * k * u, if (on) c.acc else c.sub) }
    } }
    val list = @Composable { Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        if (vm.left.isEmpty()) { Text("12개를 모두 해봤어요", style = MaterialTheme.typography.titleMedium, color = c.txt); MainButton("완주 카드 보기", vm::openCard, Modifier.fillMaxWidth()) }
        else {
            Text("다음에 해볼 것", color = c.txt, style = MaterialTheme.typography.titleSmall)
            vm.left.forEach { f -> PressBox({ onGo(f) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = c.card, contentColor = c.txt, border = BorderStroke(1.dp, c.line)) { Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Canvas(Modifier.size(28.dp)) { icon(f, center, size.width / 24, c.txt) }; Column(Modifier.weight(1f)) { Text(f.title, style = MaterialTheme.typography.titleMedium); Text(f.about, color = c.sub, style = MaterialTheme.typography.bodySmall) }; Glyph(Ico.next, null, 18.dp, c.sub) } } }
            Text("다 해보면 완주 카드가 나와요", Modifier.padding(vertical = 6.dp), color = c.acc, style = MaterialTheme.typography.titleSmall)
        }
        if (vm.done.isNotEmpty() && vm.left.isNotEmpty()) { Text("해본 것", Modifier.padding(top = 4.dp), color = c.txt, style = MaterialTheme.typography.titleSmall); Text(all.filter { it in vm.done }.joinToString(" · ") { it.title }, color = c.t2, style = MaterialTheme.typography.bodyMedium) }
    } }
    Cover {
        Box(Modifier.padding(horizontal = EDGE)) { StageHead("해본 것", "", { vm.page = false }, true) }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val high = maxHeight
            if (maxWidth >= 640.dp && maxWidth > maxHeight * .9f) Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), Arrangement.spacedBy(32.dp), Alignment.CenterVertically) { Box(Modifier.weight(.8f), Alignment.Center) { wheel(Modifier.widthIn(max = minOf(high - 24.dp, 440.dp))) }; Column(Modifier.weight(1f).fillMaxHeight().scrolls().padding(vertical = 12.dp), Arrangement.Center) { list() } }
            else Column(Modifier.fillMaxSize().scrolls().padding(horizontal = 16.dp).padding(bottom = 20.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) { wheel(Modifier.widthIn(max = 348.dp).fillMaxWidth()); Box(Modifier.widthIn(max = 640.dp)) { list() } }
        }
    }
}

// ---------- 완주 카드 ----------
private val CREAM = Color(0xFFF6EEE2); private val CREAM2 = Color(0xFFDCC9B0); private val CARD_BROWN = Color(0xFF3B2215); private val CARD_EDGE = Color(0xFFFF8A1F)
/** 카드: 가로 340, 세로 470칸. 왼쪽 위가 (0, 0). [t] = 장면의 시각 */
private fun DrawScope.card(tm: TextMeasurer, k: Float, pc: PlantColors, who: String, day: String, t: Float) {
    val w = 340 * k; val h = 470 * k; val r = CornerRadius(26 * k); val cx = w / 2
    val edge = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, w, h, r)) }; drawPath(edge, CARD_BROWN)
    clipPath(edge) {
        for (q in listOf(60, 104, 148, 192, 236, 280)) drawCircle(Color.White, q * k, Offset(cx, 96 * k), .05f, Stroke(1.5f * k))
        translate(cx, 88 * k) { scale(.88f * k, Offset.Zero) { coffeeBean(pc, -24f, 0f, -14f, .95f, 1f, .4f); coffeeBean(pc, 24f, 4f, 16f, .95f, 1f, .4f) } }
        say(tm, "$APP 완주", cx, 170 * k, 30 * k, CREAM, FontWeight.Bold, fit = w * .9f); say(tm, "12개를 모두 해봤어요", cx, 197 * k, 14.5f * k, CREAM2, FontWeight.Medium, fit = w * .9f)
        Feat.entries.forEachIndexed { i, f -> val u = part01(t, 3.3f + i * .05f, 3.6f + i * .05f, ::easeOut); val cw = (w - 24 * k) / 4; val q = Offset(12 * k + cw * (i % 4 + .5f), (240 + i / 4 * 58) * k); icon(f, q, 1.05f * mix(1.6f, 1f, u) * k, Color(0xFFFFA552), u); say(tm, f.title, q.x, q.y + 27 * k, 11.5f * k, CREAM, alpha = u, fit = cw * .96f) }
        drawLine(Color.White, Offset(24 * k, h - 62 * k), Offset(w - 24 * k, h - 62 * k), 1.2f * k, alpha = .16f); say(tm, who, 24 * k, h - 27 * k, 15 * k, CREAM, side = 0f, fit = 190 * k); say(tm, day, w - 24 * k, h - 27 * k, 14 * k, CREAM2, FontWeight.Medium, 1f, fit = 100 * k)
        val s = clamp((t - 4.1f) / .9f); if (s > 0 && s < 1) translate(-80 * k + s * (w + 280 * k), 0f) { drawPath(Path().apply { moveTo(0f, 0f); lineTo(70 * k, 0f); lineTo(-50 * k, h); lineTo(-120 * k, h); close() }, Color.White, .16f) }
    }
    drawPath(edge, CARD_EDGE, style = Stroke(2 * k))
}
/** 보낼 그림 */
private fun cardPicture(tm: TextMeasurer, pc: PlantColors, who: String, day: String): Bitmap {
    val b = ImageBitmap(1080, 1470); CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(b), Size(1080f, 1470f)) { drawRect(Color(0xFF26150C)); translate(30f, 30f) { card(tm, 3f, pc, who, day, 9f) } }
    return b.asAndroidBitmap()
}

@Composable
fun FinishScene(vm: TriedViewModel, /** 이름#숫자. 없으면 빈 글자 */ who: String, onSend: (Bitmap) -> Unit) {
    if (!vm.card) return
    val c = pour; val pc = plantColors(c); val tm = rememberTextMeasurer(); val den = LocalDensity.current; val feats = Feat.entries
    val day = remember(vm.done) { java.text.SimpleDateFormat("yyyy. M. d.", java.util.Locale.KOREAN).format(java.util.Date(vm.done.values.maxOrNull() ?: System.currentTimeMillis())) }; val name = who.ifEmpty { APP }; val last = remember { vm.done.entries.sortedBy { it.key }.sortedBy { it.value }.lastOrNull()?.key ?: Feat.CUPPING }
    val s = rememberScene("finish", 5.8f, true, .6f to Cue.FIRST, 1.1f to Cue.LAP, 2.95f to Cue.ALL)
    Box(Modifier.fillMaxSize().background(c.bg))
    val dm = vm.hunt
    Board(s, "$APP 완주. 12개를 모두 해봤어요. $name, $day" + if (dm) ". 첫 완주자를 찾고 있어요. 이 카드를 인스타 DM으로 보내 주세요. @keen_dult" else "", vm::closeCard) {
        val f = frame(235f, if (dm) 124f else 60f, 30f, 176f, 92f)
        Canvas(Modifier.fillMaxSize()) {
            val t = s.t; val k = f.k; val m = Offset(f.cx, f.cy - if (f.wide) 0f else 30 * k); val rr = 146 * k; val hit = clamp((t - .5f) / .4f); val lap = clamp((t - 1.05f) / 1.25f); val mg = part01(t, 2.45f, 3.05f); val cd = part01(t, 2.9f, 3.45f, ::easeOut); val e = 1 - part01(t, 2.3f, 2.55f)
            val fit = if (f.wide) size.width * .5f else size.width * .9f
            if (e > 0) { drawCircle(c.line, rr, m, e, Stroke(2 * k)); say(tm, if (hit > .3f) "12" else "11", m.x, m.y + 12 * k, 64 * k, c.txt, FontWeight.Bold, alpha = e); say(tm, "12개 중 해본 것", m.x, m.y + 42 * k, 14 * k, c.sub, alpha = e); val y = if (f.wide) f.cy else m.y + rr + 76 * k; say(tm, if (hit > .3f) "마지막, ${last.title}까지 해봤어요" else "하나 남았어요", f.tx, y, 22 * k, c.txt, FontWeight.Bold, alpha = e, fit = fit); say(tm, "앱을 처음부터 끝까지 다 써 봤어요", f.tx, y + 28 * k, 15 * k, c.sub, FontWeight.Medium, alpha = e * clamp(hit * 2 - 1), fit = fit) }
            if (lap > 0 && e > 0) { drawArc(c.acc, -90f, 360 * lap, false, m - Offset(rr, rr), Size(rr * 2, rr * 2), if (lap < 1) 1f else e, Stroke(4 * k)); if (lap < 1) drawCircle(c.acc, 9 * k, onRing(lap * 72, 72, rr, m)) }
            if (mg < 1) (feats - last + last).forEachIndexed { i, x -> val q = onRing(i + 1 + mg * 4.6f, 12, rr * (1 - mg), m); val on = i < 11 || hit > .3f; val near = if (i == 11 && t < 1) sin(PI * hit).toFloat() else sin(PI * clamp((lap * 12.6f - i - .4f) / 1.6f)).toFloat(); val z = (1 + near * .32f) * (1 - mg * .5f) * k; val a = 1 - clamp(mg * 3 - 2); drawCircle(c.card, 24 * z, q, a); drawCircle(if (on) c.acc else c.line, 24 * z, q, a, Stroke(2 * k)); icon(x, q, .95f * z, if (on) c.acc else c.dotOff, a) }
            val w = 340 * k; val h = 470 * k; val o = Offset(f.cx - w / 2, f.cy - h / 2); val bu = clamp((t - 2.95f) / 1.1f)
            if (bu > 0 && bu < 1) for (g in listOf(0f, .2f)) { val u = clamp((bu - g) / (1 - g)); if (u > 0) { val x = easeOut(u) * 34 * k; drawRoundRect(c.acc, o - Offset(x, x), Size(w + x * 2, h + x * 2), CornerRadius(26 * k + x), Stroke(mix(8f, .5f, u) * k), (1 - u) * .8f) } }
            if (cd > 0) { val z = mix(.6f, 1f, cd); scale(abs(cos((1 - cd) * PI * 1.5)).toFloat().coerceAtLeast(.01f) * z, z, Offset(f.cx, f.cy)) { translate(o.x, o.y) { card(tm, k, pc, name, day, t) } } }
            cheer("ALL CLEAR", f, c, t - 3.2f)
            val rain = clamp((t - 3.05f) / 2.6f)
            if (rain > 0 && rain < 1) clipRect { for (i in 0 until 26) { val late = (i * 37 % 26) / 26f * .45f; val u = clamp((rain - late) / .55f); if (u > 0 && u < 1) coffeeBean(pc, size.width * ((i * 0.618f) % 1f), mix(-30 * k, size.height + 30 * k, u * u * .4f + u * .6f), i * 53 + u * 260, (.2f + i % 4 * .05f) * k, 1f, .3f, clamp((1 - u) * 4)) } }
            val a = part01(t, 4.5f, 4.9f, ::easeOut); val y = f.ty + (1 - a) * 16 * k
            if (dm) { say(tm, "첫 완주자를 찾고 있어요", f.tx, y, 20 * k, c.txt, FontWeight.Bold, alpha = a, fit = fit); say(tm, "이 카드를 인스타 DM으로 보내 주세요", f.tx, y + 27 * k, 14.5f * k, c.sub, FontWeight.Medium, alpha = a, fit = fit); val q = Offset(f.tx - 120 * k, y + 44 * k); drawRoundRect(c.card, q, Size(240 * k, 50 * k), CornerRadius(12 * k), alpha = a); drawRoundRect(c.acc, q, Size(240 * k, 50 * k), CornerRadius(12 * k), Stroke(1.2f * k), a); say(tm, "@keen_dult", f.tx, y + 75 * k, 18 * k, c.acc, FontWeight.Bold, alpha = a) }
            else { say(tm, "완주를 축하해요", f.tx, y, 22 * k, c.txt, FontWeight.Bold, alpha = a, fit = fit); say(tm, "카드는 '해본 것'에서 언제든 다시 볼 수 있어요", f.tx, y + 29 * k, 14.5f * k, c.sub, FontWeight.Medium, alpha = a, fit = fit) }
        }
        Foot(f, s, 4.8f, 5.2f) { LineButton("닫기", vm::closeCard, Modifier.weight(.36f)); MainButton("카드 그림 보내기", { onSend(cardPicture(tm, pc, name, day)) }, Modifier.weight(.64f)) }
    }
}
