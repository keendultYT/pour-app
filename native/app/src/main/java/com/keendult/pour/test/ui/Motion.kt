package com.keendult.pour.test.ui

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.keendult.pour.test.Capped
import com.keendult.pour.test.Cue
import com.keendult.pour.test.ScaleUi
import com.keendult.pour.test.Sounds
import com.keendult.pour.test.scale.Phase
import com.keendult.pour.test.scale.Sample
import com.keendult.pour.test.scale.Skill
import com.keendult.pour.test.scale.weightAt
import com.keendult.pour.test.tight
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

// ---------- 장면 시계 (시안: pour-guide mock/motion) ----------
internal fun clamp(v: Float) = v.coerceIn(0f, 1f)
internal fun easeOut(v: Float) = 1 - (1 - v) * (1 - v) * (1 - v)
internal fun easeIo(v: Float) = if (v < .5f) 4 * v * v * v else 1 - (2 - 2 * v).let { it * it * it } / 2
/** 시각 [t]가 [a]~[b]의 어디쯤인지 */
internal fun part01(t: Float, a: Float, b: Float, f: (Float) -> Float = ::easeIo) = f(clamp((t - a) / (b - a)))
/** 살짝 넘쳤다가 돌아오는 튀어나옴 */
internal fun popUp(v: Float): Float { val x = clamp(v) - 1; return if (v >= 1) 1f else 1 + 2.2f * x * x * x + 1.2f * x * x }

/** 0초에서 [len]초까지 가는 시계. 폰에서 애니메이션을 끄면 바로 끝으로 감 (Compose가 폰 설정을 따름) */
class Reel(val len: Float, internal val clock: Animatable<Float, AnimationVector1D>) {
    val t get() = clock.value
    val done get() = clock.value >= len
    suspend fun skip() { clock.snapTo(len) }
}

/** [key]마다 한 번만. 폰을 돌리거나 접어도 다시 하지 않음 */
@Composable
internal fun rememberScene(key: String, len: Float, on: Boolean = true, vararg cues: Pair<Float, Cue>): Reel {
    var seen by rememberSaveable(key) { mutableStateOf(!on) }
    val s = remember(key) { Reel(len, Animatable(if (seen) len else 0f)) }
    LaunchedEffect(key) {
        if (seen) { s.skip(); return@LaunchedEffect }; seen = true; var i = 0
        s.clock.animateTo(len, tween((len * 1000).toInt(), easing = LinearEasing)) {
            // 한 번에 끝으로 건너뛰었으면 마지막 소리만
            val from = i; while (i < cues.size && value >= cues[i].first) i++
            if (i - from > 1) (cues.slice(from until i).lastOrNull { it.second.main } ?: cues[i - 1]).let { Sounds.play(it.second) } else if (i > from) Sounds.play(cues[from].second)
        }
    }
    return s
}

/** 아래에서 떠오르며 나타남 */
internal fun Modifier.rise(s: Reel?, a: Float, b: Float, by: Float = 26f): Modifier = if (s == null) this else graphicsLayer { val k = part01(s.t, a, b, ::easeOut); alpha = k; translationY = (1 - k) * by.dp.toPx() }

/** 원 안의 점 [n]개 가운데 [i]번째의 자리 */
internal fun onRing(i: Float, n: Int, r: Float, c: Offset): Offset { val a = i / n * 2 * PI - PI / 2; return c + Offset((r * cos(a)).toFloat(), (r * sin(a)).toFloat()) }
internal fun mix(a: Offset, b: Offset, t: Float) = Offset(mix(a.x, b.x, t), mix(a.y, b.y, t))

/** 글자를 그림에: [x]는 가운데, [y]는 밑줄, [px]는 글자 크기 (모두 픽셀) */
internal fun DrawScope.word(tm: TextMeasurer, s: String, x: Float, y: Float, px: Float, col: Color, w: FontWeight = FontWeight.SemiBold, side: Float = .5f, alpha: Float = 1f) {
    val l = tm.measure(s, TextStyle(fontFamily = Pretendard, fontSize = px.toSp(), fontWeight = w, fontFeatureSettings = TNUM), density = this)
    drawText(l, col, Offset(x - l.size.width * side, y - l.firstBaseline), alpha = alpha)
}

// ---------- 준비 → 붓기 ----------
/** 준비 화면의 마지막 숫자와 고리. 붓기 화면의 원이 이어받아 0으로 내림 */
class Carry { var weight = 0f; var turn = 0f; var at = 0L; fun take() = (weight to turn).takeIf { SystemClock.uptimeMillis() - at < 1500 && weight >= .1f } }
internal val LocalCarry = staticCompositionLocalOf { Carry() }

// ---------- 붓는 동안의 소리 ----------
/** 푸어마다 여덟 번 높아지는 음 · 맞춤과 넘침 · 다음 푸어 3초 전 */
@Composable
fun BrewSounds(ui: ScaleUi?) {
    val hit = ui?.hit; var last by remember { mutableIntStateOf(hit?.id ?: 0) }
    LaunchedEffect(hit?.id) { val h = hit; if (h != null && h.id != last) Sounds.play(if (h.over) Cue.OVER else if (h.streak >= 3) Cue.COMBO else Cue.HIT); last = h?.id ?: 0 }
    val ph = ui?.guide?.phase; val was = remember { arrayOfNulls<Phase>(1).also { it[0] = ph } }
    LaunchedEffect(ph) { if (ph == Phase.READY && was[0] != Phase.READY && was[0] != null) Sounds.play(Cue.TARE); was[0] = ph }
    val n = if (ui?.running == true) ui.count else 0; val before = remember { intArrayOf(0) }
    LaunchedEffect(n) { if (n in 1..3) Sounds.play(Cue.TICK) else if (n == 0 && before[0] == 1 && ui?.running == true) Sounds.play(Cue.GO); before[0] = n }
    val k = if (ph == Phase.POUR) floor(ui.guide.ring * 8).toInt() else -1; val top = remember { intArrayOf(-1) }
    LaunchedEffect(k) { if (k in 1..7 && top[0] in 0 until k) Sounds.drop(k - 4); top[0] = k }
}

// ---------- 끝 → 결과 ----------
/** 원이 마지막으로 있던 자리 */
class Flight { var dial: Rect? = null; var at = 0L; fun take() = dial?.takeIf { SystemClock.uptimeMillis() - at < 1500 }.also { dial = null } }
internal val LocalFlight = staticCompositionLocalOf { Flight() }
/** 원의 숫자와 점이 내려앉을 자리 (창 기준) */
class Landing(val dial: Rect, val weight: String, val time: String) {
    val cells = mutableStateListOf<Rect?>(null, null)
    /** 그래프 칸 · 가로 끝(초) · 세로 끝(g) · 그린 곡선 */
    var plot by mutableStateOf<Rect?>(null); var tTo = 1f; var wTo = 1f; var line: List<Sample> = emptyList()
}
/** 결과 화면의 그래프와 숫자가 읽는 시계 */
internal val LocalLanding = compositionLocalOf<Pair<Reel, Landing?>?> { null }

/** 원의 점 72개가 그래프의 선으로, 숫자가 요약 칸으로 옮겨 감 */
@Composable
internal fun FinishFlight(s: Reel, l: Landing) {
    if (s.done) return
    val c = pour; val tm = rememberTextMeasurer(); var o by remember { mutableStateOf(Offset.Zero) }
    Canvas(Modifier.fillMaxSize().clearAndSetSemantics { }.onGloballyPositioned { o = it.positionInWindow() }) {
        val q = s.t; val d = l.dial.translate(-o.x, -o.y); val k = d.width / 300; val e = 1 - part01(q, 0f, .25f)
        if (e > 0) { drawCircle(c.ring, 149 * k, d.center, e); drawCircle(c.disc, 122 * k, d.center, e) }
        val p = l.plot?.translate(-o.x, -o.y); val end = l.line.lastOrNull()?.t ?: 0.0; val gone = 1 - part01(q, .72f, .95f)
        if (p != null && end > 0 && gone > 0) for (i in 0 until 72) {
            val u = part01(q, .06f + i * .0035f, .55f + i * .0035f); val t = i / 71.0 * end
            val to = Offset(p.left + (t / l.tTo).toFloat() * p.width, p.bottom - (weightAt(l.line, t) / l.wTo).toFloat() * p.height)
            drawCircle(lerp(c.dotOn, c.water, u), mix((if (i % 6 == 0) 2.6f else 1.7f) * k, 2.dp.toPx(), u), mix(onRing(i.toFloat(), 72, 137 * k, d.center), to, u), gone)
        }
        val m = part01(q, .05f, .65f)
        if (m < 1) listOf(Triple(l.time, Offset(.315f, .69f), .105f), Triple(l.weight, Offset(.5f, .475f), .215f)).forEachIndexed { i, (v, at, z) ->
            val b = l.cells[i]?.translate(-o.x, -o.y) ?: return@forEachIndexed
            val y1 = b.top + b.height * .72f; word(tm, v, mix(d.left + at.x * d.width, b.center.x, m), mix(d.top + at.y * d.height, y1, m), mix(z * d.width, 16.dp.toPx() * fontScale, m), lerp(c.dialText, c.txt, m))
        }
    }
}

// ---------- 결과의 실력 칸 ----------
/** 이번 추출로 바뀐 실력. [parts] = 점수의 항목과 점수, 같은 레시피 지난번과의 차이(없으면 null) */
class Growth(val before: Skill, val after: Skill, val parts: List<Triple<String, Int, Int?>>)

@Composable
internal fun SkillCard(g: Growth, s: Reel?, modifier: Modifier = Modifier) {
    val k = g.after; val c = pour
    Surface(modifier.fillMaxWidth().clearAndSetSemantics {
        contentDescription = "실력 ${k.name}, ${k.word}. " + g.parts.joinToString(", ") { (n, v, d) -> "$n ${v}점" + (d?.let { if (it > 0) " 지난번보다 $it 올랐어요" else if (it < 0) " 지난번보다 ${-it} 내렸어요" else "" } ?: "") }
    }, RoundedCornerShape(16.dp), c.card, c.txt, border = BorderStroke(1.dp, c.line)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                Text("실력", Modifier.alignByBaseline(), style = MaterialTheme.typography.titleSmall); Text(k.name, Modifier.alignByBaseline().weight(1f), style = MaterialTheme.typography.titleMedium)
                Text(k.word, Modifier.alignByBaseline(), color = c.acc, style = MaterialTheme.typography.titleSmall)
            }
            val from = if (g.before.level == k.level && g.before.score != null) g.before.part else 0f
            val spot = LocalBarSpot.current
            Canvas(Modifier.fillMaxWidth().height(8.dp).onGloballyPositioned { spot.at = it.boundsInWindow(); spot.time = SystemClock.uptimeMillis() }) {
                val r = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()); drawRoundRect(c.line, cornerRadius = r)
                val v = mix(from, k.part, s?.let { part01(it.t, 1.5f, 2.1f) } ?: 1f); drawRoundRect(c.btn, size = size.copy(width = (size.width * v).coerceAtLeast(8.dp.toPx())), cornerRadius = r)
            }
            Capped(tight(300)) { Row(Modifier.fillMaxWidth()) { g.parts.forEachIndexed { i, (n, v, d) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    val u by remember(s) { derivedStateOf { s?.let { clamp((it.t - .8f) / .8f * 1.6f - i * .2f) } ?: 1f } }
                    Text(n, color = c.sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, softWrap = false)
                    Text("${(v * u).roundToInt()}", style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TNUM))
                    Text(when { d == null -> " "; d > 0 -> "+$d"; d < 0 -> "−${-d}"; else -> "그대로" }, Modifier.graphicsLayer { alpha = clamp(u * 3 - 2) }, color = if (d != null && d > 0) c.green else c.sub, style = MaterialTheme.typography.labelMedium)
                }
            } } }
        }
    }
}
