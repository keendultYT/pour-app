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

/** 입자 분석 움직이는 안내 (시안 mock/grind-guide). 그림 자리는 380×292, 시트는 실제 종이의 mm */
internal enum class Scene(val ms: Int, val title: String, val text: String) {
    PRINT(3600, "시트를 인쇄해요", "A4에 실제 크기(100%)로 뽑아요. 한 장이면 계속 써요."),
    CARD(4600, "카드를 놓고 한 번 찍어요", "교통카드를 뒷면이 보이게 카드 자리에 놓고 시트 전체를 찍어요. 처음 한 번만 해요."),
    SPREAD(4600, "가루를 얇게 펴요", "네모 안에 조금만 덜고, 톡톡 털어 서로 떨어지게 펴요."),
    SHOOT(3800, "위에서 똑바로 찍어요", "검은 표식 네 개가 화면에 꽉 차게 맞춰요. 플래시는 끄고 1~2배로 찍어요."),
    RESULT(4200, "크기가 바로 나와요", "가루를 하나씩 세어 가운데 크기와 고른 정도를 보여 줘요."),
    PICK(5200, "붙은 가루는 빼요", "결과에서 원을 누르면 크게 보여요. 붙어 있는 가루를 누르면 계산에서 빠져요.");
    companion object { val again = listOf(SPREAD, SHOOT, RESULT, PICK) }
}
private const val REST = 1300f
private const val W = 380f
private const val H = 292f

/** 한 바퀴 돌고 멈춤. 누르면 멈추고 잇기, 옆으로 밀거나 아래 줄을 누르면 넘기기. 애니메이션을 끈 폰은 멈춘 그림 */
@Composable
internal fun GrindGuide(scenes: List<Scene>, modifier: Modifier = Modifier) {
    var i by rememberSaveable(scenes.size) { mutableIntStateOf(0) }; var run by rememberSaveable(scenes.size) { mutableStateOf(true) }; var end by rememberSaveable(scenes.size) { mutableStateOf(false) }
    val t = rememberSaveable(scenes.size) { mutableFloatStateOf(0f) }; var still by remember { mutableStateOf(false) }
    val s = scenes[i.coerceIn(scenes.indices)]
    fun go(n: Int) { i = n.coerceIn(scenes.indices); t.floatValue = 0f; run = true; end = false }
    LaunchedEffect(i, run, scenes.size) {
        still = coroutineContext[MotionDurationScale]?.scaleFactor == 0f
        if (still || !run) return@LaunchedEffect
        var last = 0L; val all = s.ms + REST
        while (t.floatValue < all) withFrameMillis { now -> if (last != 0L) t.floatValue += (now - last).coerceAtMost(60); last = now }
        if (i < scenes.lastIndex) go(i + 1) else { run = false; end = true }
    }
    val c = pour; val tm = rememberTextMeasurer(); val label = MaterialTheme.typography.titleSmall; val desk = lerpDesk(c.bg, c.txt)
    Column(modifier.fillMaxWidth()) {
        // 폭에서 높이가 정해짐: 넓은 화면에서는 그림이 460dp까지만 커지고 위아래가 잘리지 않음
        Box(Modifier.widthIn(max = 460.dp).fillMaxWidth().aspectRatio(W / H).clip(RoundedCornerShape(16.dp)).background(desk), Alignment.Center) {
            Canvas(Modifier.fillMaxSize()
                .pointerInput(scenes.size) { var d = 0f; detectHorizontalDragGestures({ d = 0f }, { if (abs(d) > 40.dp.toPx()) go(i + if (d < 0) 1 else -1) }) { p, x -> p.consume(); d += x } }
                .clickable(onClickLabel = if (run) "멈추기" else "이어 보기", role = Role.Button) { if (!end && !still) run = !run }
                .semantics { contentDescription = "안내 그림, ${s.title}" }) {
                val k = minOf(size.width / W, size.height / H)
                withTransform({ translate((size.width - W * k) / 2, (size.height - H * k) / 2); scale(k, k, Offset.Zero) }) { Stage(this, tm, label, c).draw(s, if (still) 1f else (t.floatValue / s.ms).coerceIn(0f, 1f)) }
            }
            if (end) Surface({ go(0) }, Modifier.align(Alignment.BottomEnd).padding(10.dp).heightIn(min = 44.dp), shape = RoundedCornerShape(12.dp), color = c.card, contentColor = c.txt, border = BorderStroke(1.dp, c.line)) {
                Box(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), Alignment.Center) { Text("다시 보기", style = MaterialTheme.typography.titleSmall) }
            }
        }
        Row(Modifier.widthIn(max = 460.dp).fillMaxWidth(), Arrangement.spacedBy(5.dp)) {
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
    }
}
/** 줄이 낱말 가운데에서 바뀌지 않게 글자 사이를 이음 (화면에만, 읽어 주는 글은 원래대로) */
private fun whole(s: String) = s.split(' ').joinToString(" ") { it.toList().joinToString("\u2060") }
private fun lerpDesk(a: Color, b: Color) = androidx.compose.ui.graphics.lerp(a, b, .08f)

private class Dot(val x: Float, val y: Float, val r: Float, val u: Float, val v: Float)
private val DOTS: List<Dot> = run {
    var sd = 7L; fun rnd(): Float { sd = sd * 16807 % 2147483647; return sd / 2147483647f }
    val l = ArrayList<Dot>()
    while (l.size < 150) { val a = rnd() * 6.283f; val d = sqrt(rnd()) * 43; val x = cos(a) * d; val y = sin(a) * d; val r = .7f + rnd() * 1.25f; if (l.all { hypot(it.x - x, it.y - y) > it.r + r + .5f }) l += Dot(x, y, r, rnd(), rnd()) }
    l
}
private val LUMP = listOf(Triple(119f, 78.4f, 2.3f), Triple(122.6f, 77.6f, 1.9f), Triple(121.4f, 81.2f, 2f))
private fun ease(x: Float) = x.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun at(p: Float, a: Float, b: Float) = ease((p - a) / (b - a))
private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

private class Stage(val d: DrawScope, val tm: TextMeasurer, val st: TextStyle, val c: com.keendult.pour.test.ui.PourColors) {
    val paper = Color(0xFFFBFAF7); val ink = Color(0xFF15120E); val ground = Color(0xFF3A2618); val dark = Color(0xFF14171C); val out = Color(0xFFFF8A1F); val hot = Color(0xFFC2530A)

    private fun box(x: Float, y: Float, w: Float, h: Float, f: Color, r: Float = 0f, a: Float = 1f) = d.drawRoundRect(f, Offset(x, y), Size(w, h), CornerRadius(r), alpha = a)
    private fun word(s: String, x: Float, mid: Float, size: Float, col: Color, weight: FontWeight = FontWeight.SemiBold, a: Float = 1f, side: Float = .5f) {
        val m = tm.measure(s, st.copy(fontSize = size.sp, lineHeight = (size * 1.2f).sp, fontWeight = weight, fontFeatureSettings = TNUM), density = Density(1f, 1f), layoutDirection = LayoutDirection.Ltr, maxLines = 1, softWrap = false)
        d.drawText(m, col, Offset(x - m.size.width * side, mid - m.size.height / 2f), a)
    }
    private fun chip(x: Float, y: Float, s: String, a: Float) { if (a <= 0) return; val w = s.length * 12.4f + 20; box(x - w / 2, y - 17, w, 34f, dark, 10f, a); word(s, x, y, 14f, Color.White, a = a) }
    private fun cam(k: Float, cx: Float, cy: Float, rot: Float = 0f, f: () -> Unit) = d.withTransform({ translate(190f, 146f); rotate(rot, Offset.Zero); scale(k, k, Offset.Zero); translate(-cx, -cy) }) { f() }
    private fun sheet() {
        box(0f, 0f, 210f, 240f, paper); for ((x, y) in listOf(45f to 25f, 165f to 25f, 165f to 145f, 45f to 145f)) box(x - 7, y - 7, 14f, 14f, ink); box(42f, 22f, 6f, 6f, paper)
        d.drawRect(ink, Offset(55f, 35f), Size(100f, 100f), style = Stroke(1f)); box(30f, 165f, 86f, 54f, Color(0xFFFFD9B5), 4f)
        d.drawRoundRect(Color(0xFF6B6660), Offset(30f, 165f), Size(86f, 54f), CornerRadius(4f), Stroke(.9f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 3f))))
    }
    private fun finder(w: Float, h: Float, a: Float, col: Color) {
        val l = 22f; val x0 = 190 - w / 2; val x1 = 190 + w / 2; val y0 = 146 - h / 2; val y1 = 146 + h / 2
        val p = Path().apply { moveTo(x0, y0 + l); lineTo(x0, y0); lineTo(x0 + l, y0); moveTo(x1 - l, y0); lineTo(x1, y0); lineTo(x1, y0 + l); moveTo(x1, y1 - l); lineTo(x1, y1); lineTo(x1 - l, y1); moveTo(x0 + l, y1); lineTo(x0, y1); lineTo(x0, y1 - l) }
        d.drawPath(p, col, a, Stroke(4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    private fun flash(a: Float) { if (a > 0) box(0f, 0f, W, H, Color.White, a = a.coerceAtMost(1f)) }
    private fun dot(x: Float, y: Float, r: Float, col: Color = ground, a: Float = 1f) = d.drawCircle(col, r, Offset(x, y), a)

    fun draw(s: Scene, p: Float) = d.clipRect(0f, 0f, W, H) { when (s) {
        Scene.PRINT -> {
            clipRect(0f, 58f, W, H) { withTransform({ translate(88f, 58 + mix(-232f, 8f, at(p, .08f, .66f)) * .97f); scale(.97f, .97f, Offset.Zero) }) { sheet() } }
            box(58f, 18f, 264f, 44f, Color(0xFF2A3038), 12f); box(78f, 54f, 224f, 6f, Color(0xFF0C0F13), 3f); dot(298f, 36f, 5f, if (p < .68f && (p * 14).toInt() % 2 == 1) out else Color(0xFF8D97A3)); chip(190f, 148f, "100%", at(p, .7f, .8f))
        }
        Scene.CARD -> {
            val a = at(p, .06f, .36f); val q = at(p, .42f, .62f)
            cam(1.09f, 105f, 120f) { sheet(); withTransform({ translate(mix(250f, 30f, a), mix(110f, 165f, a)); rotate(mix(24f, 0f, a), Offset(43f, 27f)) }) { box(0f, 0f, 86f, 54f, Color(0xFF46505C), 4f); box(0f, 8f, 86f, 11f, dark); box(8f, 27f, 44f, 7f, Color(0xFFE8EAED)); box(8f, 41f, 26f, 3f, Color(0xFF8D97A3)) } }
            finder(mix(350f, 236f, q), mix(284f, 270f, q), at(p, .38f, .46f), Color(0xFF0A0C0F)); if (p > .68f && p < .78f) flash(1 - (p - .68f) / .1f); chip(190f, 108f, "등록했어요", at(p, .8f, .87f))
        }
        Scene.SPREAD -> {
            val e = at(p, .3f, .8f); val k = if (p > .3f && p < .8f) sin((p - .3f) * 88) * 3.2f * (1 - at(p, .62f, .8f)) else 0f
            cam(2.06f, 105f, 88f) { withTransform({ translate(k, 0f) }) { sheet(); for (g in DOTS) { val f = ((p - .02f - g.u * .16f) / .12f).coerceIn(0f, 1f); if (f > 0) dot(105 + mix((g.u - .5f) * 21 + g.x * .12f, g.x, e), 85 + mix((g.v - .5f) * 17 + g.y * .12f, g.y, e) - (1 - f * f) * 95, g.r) } } }
        }
        Scene.SHOOT -> {
            val q = at(p, .1f, .56f); cam(mix(1.55f, 1.86f, q), 105f, 85f, mix(-9f, 0f, q)) { sheet(); for (g in DOTS) dot(105 + g.x, 85 + g.y, g.r) }
            finder(276f, 276f, 1f, if (p > .59f) hot else Color(0xFF0A0C0F)); if (p > .68f && p < .8f) flash(1 - (p - .68f) / .12f)
        }
        Scene.RESULT -> {
            val q = at(p, 0f, .34f); val o = at(p, .38f, .52f); val y0 = 39 + 92 * q
            box(0f, 0f, W, H, paper); cam(2.6f, 105f, 85f) { for (g in DOTS) dot(105 + g.x, 85 + g.y, g.r, a = if (85 + g.y < y0) 1f else .28f); if (q < 1) box(50f, y0, 110f, .8f, hot) }
            if (o > 0) {
                box(0f, 0f, W, H, c.card, a = o); word("${(951 * at(p, .46f, .8f)).roundToInt()}", 190f, 60f, 46f, c.txt, a = o); word("가운데 크기(μm)", 190f, 94f, 13f, c.sub, FontWeight.Medium, o)
                val n = at(p, .5f, .86f); val l = (0..(60 * n).toInt()).map { val u = it / 60f; Offset(40 + u * 300, 238 - 118 * exp(-((u - .56f) / .15f).let { v -> v * v }) - 9 * exp(-((u - .9f) / .05f).let { v -> v * v })) }
                if (l.size > 1) { val line = Path().apply { moveTo(l[0].x, l[0].y); l.drop(1).forEach { lineTo(it.x, it.y) } }; val fill = Path().apply { addPath(line); lineTo(l.last().x, 238f); lineTo(40f, 238f); close() }; drawPath(fill, out, .2f); drawPath(line, out, style = Stroke(3f, join = StrokeJoin.Round)) }
                drawLine(c.line, Offset(40f, 238f), Offset(340f, 238f), 1f, alpha = o); word("고운 가루", 40f, 254f, 12f, c.sub, FontWeight.Medium, o, 0f); word("굵은 가루", 340f, 254f, 12f, c.sub, FontWeight.Medium, o, 1f)
            }
        }
        Scene.PICK -> {
            val q = at(p, .24f, .48f); val off = p > .68f; val cut = Path().apply { addOval(Rect(Offset(190f, 146f), mix(124f, 250f, q))) }
            clipPath(cut) { box(0f, 0f, W, H, paper); cam(mix(2.5f, 9.5f, q), mix(105f, 121f, q), mix(85f, 79f, q)) { for (g in DOTS) if (hypot(105 + g.x - 121, 85 + g.y - 79) >= 6.5f) dot(105 + g.x, 85 + g.y, g.r); LUMP.forEach { (x, y, r) -> dot(x, y, r, if (off) out else ground) } } }
            for ((a, b, t) in listOf(Triple(at(p, .06f, .12f), at(p, .22f, .28f), .14f), Triple(at(p, .52f, .6f), at(p, .72f, .78f), .64f))) { dot(190f, 146f, 13f, dark, a * (1 - b) * .38f); val u = (p - t) / .12f; if (u in 0f..1f) drawCircle(hot, mix(10f, 34f, u), Offset(190f, 146f), 1 - u, Stroke(4f)) }
            chip(190f, 250f, "1개 뺐어요", at(p, .76f, .83f))
        }
    } }
}
