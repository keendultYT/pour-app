package com.keendult.pour.test.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keendult.pour.test.data.*
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
/** 움직이는 안내 재생기와 그림 도구 (시안 mock/grind-guide · mock/guides) */
private const val REST = 1300f
private const val W = 380f
private const val H = 292f

/** 한 바퀴 돌고 멈춤. 누르면 멈추고 잇기, 옆으로 밀거나 아래 줄을 누르면 넘기기. 애니메이션을 끈 폰은 멈춘 그림 */
@Composable
internal fun MovingGuide(scenes: List<Step>, modifier: Modifier = Modifier, /** 그림 아래 버튼들. 끝까지 봤는지와 다음 장면으로 넘기는 일 */ foot: (@Composable (Boolean, () -> Unit) -> Unit)? = null) {
    // 눕힌 폰처럼 낮은 화면에서는 그림이 높이의 절반을 넘지 않게
    val most = with(LocalDensity.current) { (LocalWindowInfo.current.containerSize.height * .5f * W / H).toDp() }.coerceIn(200.dp, 640.dp)
    var i by rememberSaveable(scenes.size) { mutableIntStateOf(0) }; var run by rememberSaveable(scenes.size) { mutableStateOf(true) }; var end by rememberSaveable(scenes.size) { mutableStateOf(false) }
    val t = rememberSaveable(scenes.size) { mutableFloatStateOf(0f) }; var still by remember { mutableStateOf(false) }; var seen by rememberSaveable(scenes.size) { mutableStateOf(false) }
    val s = scenes[i.coerceIn(scenes.indices)]
    fun go(n: Int) { i = n.coerceIn(scenes.indices); t.floatValue = 0f; run = true; end = false }
    LaunchedEffect(i, run, scenes.size) {
        still = coroutineContext[MotionDurationScale]?.scaleFactor == 0f
        if (still) { if (i == scenes.lastIndex) seen = true; return@LaunchedEffect }
        if (!run) return@LaunchedEffect
        var last = 0L; val all = s.ms + REST
        while (t.floatValue < all) withFrameMillis { now -> if (last != 0L) t.floatValue += (now - last).coerceAtMost(60); last = now }
        if (i < scenes.lastIndex) go(i + 1) else { run = false; end = true; seen = true }
    }
    val c = pour; val tm = rememberTextMeasurer(32); val label = MaterialTheme.typography.titleSmall; val desk = lerpDesk(c.bg, c.txt)
    Column(modifier.fillMaxWidth()) {
        // 폭에서 높이가 정해짐: 넓은 화면에서는 그림이 640dp까지만 커지고 위아래가 잘리지 않음
        Box(Modifier.widthIn(max = most).fillMaxWidth().aspectRatio(W / H).clip(RoundedCornerShape(16.dp)).background(desk), Alignment.Center) {
            Canvas(Modifier.fillMaxSize()
                .pointerInput(scenes.size) { var d = 0f; detectHorizontalDragGestures({ d = 0f }, { if (abs(d) > 40.dp.toPx()) go(i + if (d < 0) 1 else -1) }) { p, x -> p.consume(); d += x } }
                .clickable(onClickLabel = if (run) "멈추기" else "이어 보기", role = Role.Button) { if (!end && !still) run = !run }
                .semantics { contentDescription = "안내 그림, ${s.title}" }) {
                val k = minOf(size.width / W, size.height / H)
                withTransform({ translate((size.width - W * k) / 2, (size.height - H * k) / 2); scale(k, k, Offset.Zero) }) { val p = if (still) 1f else (t.floatValue / s.ms).coerceIn(0f, 1f); clipRect(0f, 0f, W, H) { s.paint(Art(this, tm, label, c), p) } }
            }
            if (end) PressBox({ go(0) }, Modifier.align(Alignment.BottomEnd).padding(10.dp).heightIn(min = 44.dp), shape = RoundedCornerShape(12.dp), color = c.card, contentColor = c.txt, border = BorderStroke(1.dp, c.line)) {
                Box(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), Alignment.Center) { Text("다시 보기", style = MaterialTheme.typography.titleSmall) }
            }
        }
        Row(Modifier.widthIn(max = most).fillMaxWidth(), Arrangement.spacedBy(5.dp)) {
            scenes.forEachIndexed { n, x ->
                Box(Modifier.weight(1f).height(44.dp).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, role = Role.Button) { go(n) }.semantics { contentDescription = "${n + 1}번째 장면, ${x.title}"; if (n == i) stateDescription = "지금 장면" }, Alignment.Center) {
                    Canvas(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))) {
                        drawRect(c.line); val w = if (n < i) 1f else if (n > i) 0f else if (still) 1f else (t.floatValue / (x.ms + REST)).coerceIn(0f, 1f)
                        drawRect(if (n == i) c.acc else c.txt, size = Size(size.width * w, size.height))
                    }
                }
            }
        }
        // 글 자리는 두 줄 몫을 늘 비워 둠: 장면이 넘어가도 아래 줄이 움직이지 않게
        Text(s.title, color = c.txt, style = MaterialTheme.typography.titleLarge)
        Text(remember(s) { whole(s.text) }, Modifier.widthIn(max = 460.dp).padding(top = 3.dp, bottom = 8.dp).clearAndSetSemantics { text = AnnotatedString(s.text) }, color = c.t2, style = MaterialTheme.typography.bodyMedium, minLines = 2)
        foot?.invoke(seen) { if (i < scenes.lastIndex) go(i + 1) else { t.floatValue = s.ms + REST; run = false; end = !still; seen = true } }
    }
}
/** 줄이 낱말 가운데에서 바뀌지 않게 글자 사이를 이음 (화면에만, 읽어 주는 글은 원래대로) */
internal fun whole(s: String) = s.split(' ').joinToString(" ") { it.toList().joinToString("\u2060") }
private fun lerpDesk(a: Color, b: Color) = androidx.compose.ui.graphics.lerp(a, b, .08f)

/** 안내 한 장면. [paint]의 p는 0(시작)~1(다 됨) */
internal interface Step { val ms: Int; val title: String; val text: String; fun paint(a: Art, p: Float) }

internal fun ease(x: Float) = x.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
internal fun at(p: Float, a: Float, b: Float) = ease((p - a) / (b - a))
internal fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
internal val INK = Color(0xFF15120E); internal val PAPER = Color(0xFFFBFAF7); internal val PLATE = Color(0xFF14171C); internal val ORANGE = Color(0xFFFF8A1F)

/** 그림 도구. 자리는 모두 380×292 안의 값. [o] = 지금 묶음의 진하기 */
internal class Art(val d: DrawScope, private val tm: TextMeasurer, private val st: TextStyle, val c: PourColors) {
    private var o = 1f
    val dark = c.bg.luminance() < .5f
    fun fade(a: Float, f: () -> Unit) { if (a <= 0f) return; val b = o; o *= a.coerceAtMost(1f); f(); o = b }
    fun move(x: Float, y: Float, rot: Float = 0f, px: Float = 0f, py: Float = 0f, k: Float = 1f, f: () -> Unit) = d.withTransform({ translate(x, y); if (rot != 0f) rotate(rot, Offset(px, py)); if (k != 1f) scale(k, k, Offset.Zero) }) { f() }
    fun cam(k: Float, cx: Float, cy: Float, rot: Float = 0f, f: () -> Unit) = d.withTransform({ translate(190f, 146f); rotate(rot, Offset.Zero); scale(k, k, Offset.Zero); translate(-cx, -cy) }) { f() }
    fun box(x: Float, y: Float, w: Float, h: Float, f: Color, r: Float = 0f, a: Float = 1f, line: Color? = null, lw: Float = 1f) {
        d.drawRoundRect(f, Offset(x, y), Size(w, h), CornerRadius(r), alpha = a * o); if (line != null) d.drawRoundRect(line, Offset(x, y), Size(w, h), CornerRadius(r), Stroke(lw), a * o)
    }
    fun dot(x: Float, y: Float, r: Float, col: Color, a: Float = 1f) = d.drawCircle(col, r, Offset(x, y), a * o)
    fun ring(x: Float, y: Float, r: Float, col: Color, w: Float, a: Float = 1f) = d.drawCircle(col, r, Offset(x, y), a * o, Stroke(w))
    fun line(x: Float, y: Float, x2: Float, y2: Float, col: Color, w: Float) = d.drawLine(col, Offset(x, y), Offset(x2, y2), w, StrokeCap.Round, alpha = o)
    fun fill(col: Color, a: Float = 1f, f: Path.() -> Unit) = d.drawPath(Path().apply(f), col, a * o)
    fun path(p: Path, col: Color) = d.drawPath(p, col, o)
    fun edge(col: Color, w: Float, f: Path.() -> Unit) = d.drawPath(Path().apply(f), col, o, Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
    /** [y] = 글자 밑줄, [side] 0 왼쪽 · .5 가운데 · 1 오른쪽 맞춤 */
    fun text(s: String, x: Float, y: Float, size: Float, col: Color, side: Float = .5f, weight: FontWeight = FontWeight.SemiBold) {
        val m = tm.measure(s, st.copy(fontSize = size.sp, lineHeight = (size * 1.2f).sp, fontWeight = weight, fontFeatureSettings = TNUM), density = Density(1f, 1f), layoutDirection = LayoutDirection.Ltr, maxLines = 1, softWrap = false)
        d.drawText(m, col, Offset(x - m.size.width * side, y - m.firstBaseline), o)
    }
    fun chip(x: Float, y: Float, s: String, a: Float) = fade(a) { val w = s.sumOf { (if (it == ' ') 4.0 else if (it.code < 128) 8.0 else 12.6) }.toFloat() + 22; box(x - w / 2, y - 17, w, 34f, PLATE, 10f); text(s, x, y + 5, 14f, Color.White) }
    fun flash(a: Float) { if (a > 0) box(0f, 0f, W, H, Color.White, a = a.coerceAtMost(1f)) }
    /** 손가락으로 누르는 자리 */
    fun tap(p: Float, t: Float, x: Float, y: Float) { dot(x, y, 13f, PLATE, at(p, t - .09f, t - .02f) * (1 - at(p, t + .09f, t + .15f)) * .42f); val u = (p - t) / .12f; if (u in 0f..1f) ring(x, y, mix(10f, 32f, u), c.acc, 4f, 1 - u) }
}

/** 안내 다시 보기. 그림 크기만큼만 자리를 차지해 줄의 끝 선에 맞고, 눌리는 곳은 48 */
@Composable
fun HelpButton(label: String, onClick: () -> Unit) = Box(Modifier.size(22.dp), Alignment.Center) {
    Box(Modifier.requiredSize(48.dp).clip(CircleShape).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick), Alignment.Center) { Glyph(Ico.help, label, 22.dp, pour.sub) }
}

/** 안내 창과 설정의 '사용 안내' 목록 */
@Composable
fun GuidePanels(vm: com.keendult.pour.test.ShelfViewModel) {
    BottomPanel(vm.guides, { vm.guides = false }) {
        PanelTitle("사용 안내"); Spacer(Modifier.height(8.dp))
        com.keendult.pour.test.Guide.entries.forEachIndexed { i, g -> if (i > 0) androidx.compose.material3.HorizontalDivider(color = pour.line); LinkRow(g.title, g.sub) { vm.guides = false; vm.showGuide(g) } }
    }
    val kept = remember { arrayOfNulls<com.keendult.pour.test.Guide>(1) }; vm.guide?.let { kept[0] = it }   // 닫히는 동안 그대로
    BottomPanel(vm.guide != null, vm::closeGuide) {
        val g = kept[0] ?: return@BottomPanel
        PanelTitle(g.title); Spacer(Modifier.height(18.dp))
        key(g) { MovingGuide(when (g) { com.keendult.pour.test.Guide.SCALE -> ScaleStep.entries; com.keendult.pour.test.Guide.FOLLOW -> FollowStep.entries; com.keendult.pour.test.Guide.BOOK -> BookStep.entries; com.keendult.pour.test.Guide.DUAL -> DualStep.entries; com.keendult.pour.test.Guide.PORTION -> PortionStep.entries; com.keendult.pour.test.Guide.CUP -> CupStep.entries; com.keendult.pour.test.Guide.PRINT -> PrintStep.entries; com.keendult.pour.test.Guide.GRIND -> Scene.entries }) }
        if (vm.guideNext == null) LineButton("닫기", vm::closeGuide, Modifier.fillMaxWidth().padding(top = 6.dp))
        else MainButton(when (g) { com.keendult.pour.test.Guide.DUAL -> "컵 저울 고르기"; com.keendult.pour.test.Guide.CUP -> "커핑 시작하기"; com.keendult.pour.test.Guide.PRINT -> "프린터 고르기"; else -> "소분 시작하기" }, vm::guideGo, Modifier.fillMaxWidth().padding(top = 6.dp))
    }
}
