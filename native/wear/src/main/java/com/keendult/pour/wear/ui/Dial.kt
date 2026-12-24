package com.keendult.pour.wear.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.keendult.pour.wear.Ink
import com.keendult.pour.wear.Kind
import com.keendult.pour.wear.Look
import com.keendult.pour.wear.R
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

internal val Txt = Color(0xFFF2EFE9); internal val Sub = Color(0xFFB9B6B0); internal val Acc = Color(0xFFFF8A1F); internal val Blue = Color(0xFF5B9BFF)
internal val Good = Color(0xFF34D399); internal val Warn = Color(0xFFFBBF24); internal val Disc = Color(0xFF121417); internal val Btn = Color(0xFF262B32); internal val OnAcc = Color(0xFF14171C)
internal val Ink.color get() = when (this) { Ink.MAIN -> Txt; Ink.SUB -> Sub; Ink.ACC -> Acc; Ink.GOOD -> Good; Ink.WARN -> Warn }

@OptIn(ExperimentalTextApi::class)
private fun face(w: Int) = Font(R.font.pretendard, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
internal val Pretendard = FontFamily(face(400), face(500), face(600), face(700))

/** 시계 화면을 300칸으로 보고 그림. 시계가 크든 작든 같은 모양 */
class Pen(private val d: DrawScope, private val m: TextMeasurer) {
    val k = d.size.minDimension / 300
    fun disc(c: Color = Disc) = d.drawCircle(c, 131 * k)
    /** 둘레의 점 72개. [f]만큼 밝고 끝에 주황 점 */
    fun ring(f: Float, lead: Boolean) {
        fun at(a: Double) = Offset(d.center.x + (139 * k * cos(a)).toFloat(), d.center.y + (139 * k * sin(a)).toFloat())
        for (i in 0 until 72) d.drawCircle(if (i < f * 72) Txt else Txt.copy(alpha = .18f), 2.6f * k, at((i * 5 - 90) * PI / 180))
        if (lead) d.drawCircle(Acc, 6.5f * k, at((f * 360 - 90) * PI / 180))
    }
    /** ([x], [y])는 글자 밑줄 자리. 원 밖으로 나갈 만큼 길면 줄여서 넣음 */
    fun text(x: Float, y: Float, size: Float, c: Color, s: String, w: Int = 600, side: Int = 0, small: Pair<String, Float>? = null, room: Float? = null) {
        if (s.isEmpty()) return
        val far = maxOf(abs(y - 150), abs(y - size * .75f - 150)); val fits = (room ?: (2 * sqrt((126 * 126 - far * far).coerceAtLeast(900f)))) * k
        fun lay(z: Float, t: String) = m.measure(t, TextStyle(c, with(d) { (z * k).toSp() }, FontWeight(w), fontFamily = Pretendard, fontFeatureSettings = "tnum"), maxLines = 1, softWrap = false)
        var a = lay(size, s); var b = small?.let { lay(it.second, it.first) }; val gap = if (b == null) 0f else 4 * k
        val all = a.size.width + gap + (b?.size?.width ?: 0)
        if (all > fits) { val z = (fits / all).coerceAtLeast(.6f); a = lay(size * z, s); b = small?.let { lay(it.second * z, it.first) } }
        val wide = a.size.width + gap + (b?.size?.width ?: 0); val left = x * k - when (side) { 0 -> wide / 2; 1 -> wide; else -> 0f }
        d.drawText(a, topLeft = Offset(left, y * k - a.firstBaseline)); b?.let { d.drawText(it, topLeft = Offset(left + a.size.width + gap, y * k - it.firstBaseline)) }
    }
}

/** 원 하나로 된 화면. [say]는 읽어 주는 말 */
@Composable
internal fun Dial(say: String, modifier: Modifier = Modifier, on: @Composable DialScope.() -> Unit = {}, draw: Pen.(DrawScope) -> Unit) = BoxWithConstraints(modifier.fillMaxSize(), Alignment.Center) {
    val m = rememberTextMeasurer(cacheSize = 32); val side = minOf(maxWidth, maxHeight)
    Canvas(Modifier.size(side).semantics { contentDescription = say }) { Pen(this, m).draw(this) }
    Box(Modifier.size(side)) { DialScope(side / 300).on() }
}
class DialScope(val k: Dp) {
    /** 300칸 자리에 놓기 */
    fun Modifier.place(x: Int, y: Int, w: Int, h: Int) = offset(k * x, k * y).size(k * w, k * h)
    fun sp(v: Int) = k * v
}

/** 누르면 살짝 작아졌다 돌아옴 */
@Composable
internal fun Press(onClick: () -> Unit, modifier: Modifier, color: Color, shape: androidx.compose.ui.graphics.Shape = CircleShape, content: @Composable () -> Unit) {
    val src = remember { MutableInteractionSource() }; val down by src.collectIsPressedAsState()
    val z by androidx.compose.animation.core.animateFloatAsState(if (down) .95f else 1f, androidx.compose.animation.core.tween(150), label = "press")
    Box(modifier.scale(z).clip(shape).background(if (down) androidx.compose.ui.graphics.lerp(color, Color.White, .12f) else color).clickable(src, null, role = androidx.compose.ui.semantics.Role.Button, onClick = onClick), Alignment.Center) { content() }
}
@Composable
internal fun Words(s: String, size: TextUnit, c: Color = Txt, w: Int = 600, modifier: Modifier = Modifier, lines: Int = 1, align: TextAlign = TextAlign.Center) =
    BasicText(s, modifier, TextStyle(c, size, FontWeight(w), fontFamily = Pretendard, textAlign = align, fontFeatureSettings = "tnum", lineHeight = size * 1.25f), maxLines = lines, overflow = TextOverflow.Ellipsis)

/** 칸에 맞춘 글자 크기: 시계 글자 크기 설정과 상관없이 단추 안에 들어가게 */
@Composable internal fun Dp.text(): TextUnit = with(androidx.compose.ui.platform.LocalDensity.current) { toSp() }

@Composable
internal fun DialScope.Pill(s: String, x: Int, y: Int, w: Int, h: Int, main: Boolean, onClick: () -> Unit) =
    Press(onClick, Modifier.place(x, y, w, h), if (main) Acc else Btn) { Words(s, sp(22).text(), if (main) OnAcc else Txt) }

/** 추출 화면 한 장 */
internal fun Pen.look(l: Look) {
    val flat = l.kind == Kind.STOP || l.kind == Kind.OVER
    ring(l.ring, l.lead)
    disc(when (l.kind) { Kind.STOP -> Color(0xFF0E3B2C); Kind.OVER -> Color(0xFF43210A); else -> Disc })
    if (l.kind == Kind.COUNT) { text(150f, 184f, 132f, Acc, l.big, 700); text(150f, 232f, 26f, l.ink.color, l.line); return }
    text(150f, 78f, 22f, l.topInk.color, l.top)
    text(150f, 160f, if (l.big == "멈춰요") 56f else 78f, Txt, l.big, if (flat) 700 else 600, small = l.unit.ifEmpty { null }?.let { it to 30f })
    text(150f, 206f, 29f, l.ink.color, l.line); text(150f, 242f, 23f, Sub, l.small)
}
