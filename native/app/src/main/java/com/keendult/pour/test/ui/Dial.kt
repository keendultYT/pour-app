package com.keendult.pour.test.ui

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import com.keendult.pour.test.scale.Phase
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.drawText
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.keendult.pour.test.ScaleUi
import com.keendult.pour.test.data.g
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

private const val N = 72

fun clock2(t: Double): String = t.toInt().coerceAtLeast(0).let { "%02d:%02d".format(it / 60, it % 60) }
fun shown(w: Double): String = (if (abs(w) < 0.05) 0.0 else w).g()

/** 원형 계기판: 바깥 점 72개(1분에 한 바퀴), 안은 숫자와 이름. 글자는 원 크기에 맞춰 커지고 폰 글자 크기 설정에 깨지지 않음 */
@Composable
fun Dial(ui: ScaleUi, time: () -> Double, modifier: Modifier = Modifier) {
    val c = pour
    val now by rememberUpdatedState(time)
    var t by remember { mutableDoubleStateOf(ui.seconds) }
    LaunchedEffect(ui.running) { while (ui.running) withFrameNanos { t = now() } }
    if (!ui.running) t = ui.seconds

    val guide = ui.guide
    // 준비 화면의 숫자와 고리를 이어받아 0으로 내림
    val carry = LocalCarry.current; val old = remember { if (guide?.phase == Phase.READY) carry.take() else null }
    val fall = remember { Animatable(if (old == null) 1f else 0f) }; LaunchedEffect(Unit) { fall.animateTo(1f, tween(500, easing = LinearEasing)) }
    val drop = if (old == null || guide?.phase != Phase.READY) 0f else 1 - easeIo(fall.value)
    // 푸어를 맞히면 물결이 번지고 점이 차례로 부풂
    val hit = ui.hit; val seen = remember { intArrayOf(hit?.id ?: 0) }; val wave = remember { Animatable(1f) }
    LaunchedEffect(hit?.id) { if (hit != null && hit.id != seen[0]) { seen[0] = hit.id; if (!hit.over) { wave.snapTo(0f); wave.animateTo(1f, tween(900, easing = LinearEasing)) } } else seen[0] = hit?.id ?: 0 }
    val combo = (hit?.streak ?: 0) >= 3; val flight = LocalFlight.current
    val room = LocalShotRoom.current; val shot = ui.shot; val keptShot = remember { arrayOfNulls<com.keendult.pour.test.ShotUi>(1) }; if (shot != null) keptShot[0] = shot
    val ring by animateFloatAsState((shot?.let { (it.bar / 12).coerceIn(0.0, 1.0) } ?: guide?.ring ?: 0.0).toFloat(), spring(stiffness = 300f), label = "ring")
    BoxWithConstraints(
        modifier.aspectRatio(1f).onGloballyPositioned { if (ui.recipe != null) { flight.dial = it.boundsInWindow(); flight.at = SystemClock.uptimeMillis() } }.clearAndSetSemantics {
            testTag = "dial"; contentDescription = if (shot != null) "압력 ${shot.bar.g()}바, 시간 ${clock2(shot.seconds)}" + (shot.weight?.let { ", 커피 ${shown(it)}그램" } ?: "") else "무게 ${shown(ui.weight)}그램, 시간 ${clock2(ui.seconds)}, 유량 초당 ${max(0.0, ui.flow).g()}그램" + (guide?.let { ", ${it.lab} ${it.sub}" } ?: "") + (ui.dual?.let { ", 커피액 ${shown(it.cup)}그램" } ?: "")
        },
        contentAlignment = Alignment.Center,
    ) {
        val d = maxWidth
        if (ui.recipe != null) SideEffect { flight.at = SystemClock.uptimeMillis() }
        Canvas(Modifier.fillMaxSize()) {
            val k = size.width / 300f; val q = wave.value * .9f; val big = if (combo) 2.6f else 1.3f
            val o = center
            drawCircle(c.ring, 149 * k)
            val turn = if (shot != null) ring.toDouble() else guide?.let { if (it.phase == Phase.READY) (old?.second ?: 0f) * drop.toDouble() else ring.toDouble() } ?: if (ui.idle) 0.0 else t % 60 / 60
            val lit = floor(turn * N).toInt()
            for (i in 0 until N) {
                val a = i.toDouble() / N * 2 * PI - PI / 2
                val p = o + Offset((137 * k * cos(a)).toFloat(), (137 * k * sin(a)).toFloat())
                val up = if (q < .75f) sin(PI * clamp((q / .7f - i / 72f * .45f) / .45f)).toFloat() else 0f
                val r = ((if (i % 6 == 0) 2.6f else 1.7f) + big * up) * k
                drawCircle(c.dotOff, r, p)
                val on = if (i < lit) 1f else if (i == lit && (guide != null || shot != null || !ui.idle)) (turn * N - lit).toFloat() else 0f
                if (on > 0.02f) drawCircle(c.dotOn, r, p, alpha = on)
                if (up > .02f) drawCircle(c.acc, r, p, alpha = up)
            }
            if (q < .9f) for (late in if (combo) listOf(0f, .18f) else listOf(0f)) { val u = clamp((q - late) / .7f); if (u > 0 && u < 1) drawCircle(c.acc, mix(137f, if (combo) 163f else 157f, easeOut(u)) * k, alpha = (1 - u) * if (combo) .8f else .55f, style = Stroke(mix(if (combo) 9f else 4f, .5f, u) * k)) }
            if (turn > 0.003) {
                val a = turn * 2 * PI - PI / 2
                drawCircle(if (guide?.over == true) c.red else c.acc, 6.5f * k, o + Offset((137 * k * cos(a)).toFloat(), (137 * k * sin(a)).toFloat()))
            }
            drawCircle(c.disc, 122 * k)
            if (!room.value) shot?.let { shotLines(it, c, k) }
            drawCircle(c.dialLine, 122 * k, style = Stroke(k))
        }
        val dual = ui.dual
        val num = c.dialText
        if (dual != null) {
            // 시간 · 컵 저울(노랑) · 드리퍼 저울(파랑). 유량은 왼쪽 칸, 무게는 오른쪽 칸에 소수점 줄을 맞춤
            if (ui.count > 0) Spot("${ui.count}", d, .5f, .335f, .1f, c.acc, FontWeight.SemiBold) else Spot(clock2(ui.seconds), d, .5f, .335f, .1f, num, FontWeight.SemiBold)
            DUAL_ROWS.forEachIndexed { i, y ->
                val col = if (i == 0) c.amber else c.water
                Spot(max(0.0, if (i == 0) dual.flow else ui.flow).g(), d, DUAL_FLOW, y, .1f, col, FontWeight.SemiBold, Side.RIGHT)
                Spot(shown(if (i == 0) dual.cup else ui.weight), d, DUAL_WEIGHT, y, .13f, col, FontWeight.SemiBold, Side.RIGHT)
                Spot("유량(g/s)", d, DUAL_FLOW, y + .055f, .048f, c.dialText2, side = Side.RIGHT)
                Spot(if (i == 0) "커피액(g)" else if (guide?.unit == "더한 물(g)") guide.unit else "부은 물(g)", d, DUAL_WEIGHT, y + .055f, .048f, c.dialText2, side = Side.RIGHT)
            }
            Rule(d, .19f, .568f, .81f, .568f)
        } else androidx.compose.animation.AnimatedContent(shot != null, Modifier.fillMaxSize(), {
            // 무게와 압력이 바뀔 때 숫자가 살짝 커지며 갈아탐
            (androidx.compose.animation.fadeIn(tween(300, 90)) + androidx.compose.animation.scaleIn(spring(dampingRatio = .7f, stiffness = 320f), .86f)) togetherWith (androidx.compose.animation.fadeOut(tween(180)) + androidx.compose.animation.scaleOut(tween(180), .92f))
        }, label = "mode") { press -> Box(Modifier.fillMaxSize()) { if (press) keptShot[0]?.let { s ->
            Spot(s.bar.g(), d, .5f, .475f, .215f, num, FontWeight.SemiBold, halo = c.disc); Spot("압력(bar)", d, .5f, .545f, .052f, c.dialText2, halo = c.disc)
            val x = if (s.weight != null) .315f else .5f; Spot(clock2(if (s.running) t else s.seconds), d, x, .69f, .105f, num, FontWeight.SemiBold, halo = c.disc); Spot("시간", d, x, .755f, .05f, c.dialText2, halo = c.disc)
            if (s.weight != null) { Spot(shown(s.weight), d, .68f, .69f, .105f, num, FontWeight.SemiBold, halo = c.disc); Spot("커피(g)", d, .68f, .755f, .05f, c.dialText2, halo = c.disc) }
        } else {
            if (guide != null) Spot(guide.lab, d, .5f, .275f, .05f, c.dialText2, FontWeight.SemiBold)
            Box(Modifier.fillMaxSize().graphicsLayer { val z = 1 + sin(PI * clamp(wave.value * .9f / .35f)).toFloat() * if (combo) .1f else .045f; scaleX = z; scaleY = z; transformOrigin = TransformOrigin(.5f, .42f) }) {
                Spot(if (ui.count > 0) "${ui.count}" else shown(if (drop > 0) old!!.first * drop.toDouble() else ui.weight), d, .5f, .475f, .215f, if (ui.count > 0) c.acc else if (guide?.over == true) c.red else num, FontWeight.SemiBold)
            }
            Spot(if (ui.count > 0) "초 뒤에 부어요" else guide?.unit ?: "무게(g)", d, .5f, .545f, .052f, c.dialText2)
            Spot(clock2(ui.seconds), d, .315f, .69f, .105f, num, FontWeight.SemiBold)
            Spot("시간", d, .315f, .755f, .05f, c.dialText2)
            Rule(d, .5f, .61f, .5f, .755f)
            Spot(max(0.0, ui.flow).g(), d, .68f, .69f, .105f, num, FontWeight.SemiBold)
            Spot("유량(g/s)", d, .68f, .755f, .05f, c.dialText2)
        } } }
    }
}

// 원 안 자리는 모두 원 지름에 대한 비율. 원이 커지거나 작아지면 글자·간격이 통째로 같이 커짐 (DESIGN.md 앱 화면 규칙)
private val DUAL_ROWS = listOf(.475f, .68f)
private const val DUAL_FLOW = .37f
private const val DUAL_WEIGHT = .81f

private enum class Side { CENTER, RIGHT }

/** 글자 하나를 원 안 (x, y)에. [x]는 글자 가운데 또는 오른쪽 끝, [y]는 글자 밑줄, [size]는 글자 크기. 모두 지름 [d]의 비율 */
@Composable
private fun Spot(s: String, d: Dp, x: Float, y: Float, size: Float, color: Color, w: FontWeight = FontWeight.Medium, side: Side = Side.CENTER, /** 뒤의 선과 떨어져 보이게 두르는 색 */ halo: Color? = null) = Box(
    Modifier.fillMaxSize().layout { m, c ->
        val t = m.measure(Constraints())
        layout(c.maxWidth, c.maxHeight) {
            val left = x * c.maxWidth - if (side == Side.RIGHT) t.width.toFloat() else t.width / 2f
            t.place(left.roundToInt(), (y * c.maxHeight - t[FirstBaseline]).roundToInt())
        }
    },
) { DialText(s, d * size, color, w, halo, d * .017f) }

@Composable
private fun Rule(d: Dp, x0: Float, y0: Float, x1: Float, y1: Float) { val col = pour.dialLine; Canvas(Modifier.size(d)) { drawLine(col, Offset(x0 * size.width, y0 * size.height), Offset(x1 * size.width, y1 * size.height), size.width / 300f) } }

/** 숫자 하나만 크게 보여 주는 원 (준비·소분) */
@Composable
fun NumberDial(top: String, big: String, unit: String, under: String, turn: Double, alive: Boolean, modifier: Modifier = Modifier, /** 아래에 나란히 놓을 둘 (값, 이름) */ two: List<Pair<String, String>> = emptyList(), /** 읽어 줄 말 */ says: String? = null, /** 목표 칸 (0~1). 있으면 점을 채우지 않고 이 칸만 주황 */ band: ClosedFloatingPointRange<Double>? = null) {
    val c = pour
    // 저울 신호 사이를 이어서 따라감 (저울·추출 화면의 원과 같은 빠르기)
    val soft by animateFloatAsState(turn.toFloat(), spring(stiffness = 300f), label = "turn")
    BoxWithConstraints(modifier.aspectRatio(1f).clearAndSetSemantics { testTag = "dial"; contentDescription = says ?: listOf(top, "${big}그램", under).filter { it.isNotEmpty() }.joinToString(", ") }, Alignment.Center) {
        val d = maxWidth
        Canvas(Modifier.fillMaxSize()) {
            val k = size.width / 300f; val now = soft.toDouble(); val lit = floor(now * N).toInt()
            fun at(a: Double) = center + Offset((137 * k * cos(a)).toFloat(), (137 * k * sin(a)).toFloat())
            drawCircle(c.ring, 149 * k)
            for (i in 0 until N) {
                val goal = band != null && i.toDouble() / N in band; val o = at(i.toDouble() / N * 2 * PI - PI / 2); val r = (if (goal) 3.4f else if (i % 6 == 0) 2.6f else 1.7f) * k
                drawCircle(if (goal) c.acc else c.dotOff, r, o)
                // 지나는 점은 지난 만큼만 진하게
                val on = if (band != null) 0f else if (i < lit) 1f else if (i == lit) (now * N - lit).toFloat() else 0f
                if (on > .02f) drawCircle(c.dotOn, r, o, alpha = on)
            }
            if (now > .003) drawCircle(if (band != null) c.dotOn else c.acc, 6.5f * k, at(now * 2 * PI - PI / 2))
            drawCircle(c.disc, 122 * k); drawCircle(c.dialLine, 122 * k, style = Stroke(k))
        }
        if (two.size == 2) {
            Spot(big, d, .5f, .475f, .215f, c.dialText, FontWeight.SemiBold); Spot(unit, d, .5f, .545f, .052f, c.dialText2)
            Rule(d, .5f, .61f, .5f, .755f)
            two.forEachIndexed { i, (v, n) -> val x = if (i == 0) .315f else .68f; Spot(v, d, x, .69f, .105f, c.dialText, FontWeight.SemiBold); Spot(n, d, x, .755f, .05f, c.dialText2) }
        } else Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(d * .012f)) {
            if (top.isNotEmpty()) DialText(top, d * .055f, c.dialText2)
            DialText(big, d * .205f, c.dialText, FontWeight.SemiBold)
            if (unit.isNotEmpty()) DialText(unit, d * .044f, c.dialText2)
            DialText(under, d * .06f, c.acc, FontWeight.SemiBold)
        }
    }
}

@Composable
fun DialText(s: String, size: Dp, color: Color, w: FontWeight = FontWeight.Medium, /** 글자 둘레에 두를 색과 굵기 */ halo: Color? = null, rim: Dp = 0.dp) {
    val lay = remember { arrayOfNulls<androidx.compose.ui.text.TextLayoutResult>(1) }
    val sp = with(LocalDensity.current) { size.toSp() }
    Text(s, if (halo == null) Modifier else Modifier.drawBehind { lay[0]?.let { drawText(it, halo, drawStyle = Stroke(rim.toPx(), join = androidx.compose.ui.graphics.StrokeJoin.Round)) } }, color = color, maxLines = 1, softWrap = false, onTextLayout = { lay[0] = it }, style = TextStyle(fontFamily = Pretendard, fontSize = sp, lineHeight = sp * 1.15f, fontWeight = w, fontFeatureSettings = TNUM))
}
