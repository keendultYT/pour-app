package com.keendult.pour.test.ui

import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import com.keendult.pour.test.R
import com.keendult.pour.test.data.Cafe
import com.keendult.pour.test.data.artOf
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** 카페 도장. 가운데가 0,0이고 반지름 60 안 (시안: pour-guide mock/cafe-stamp). 둥근 것은 카페, 톱니는 로스터리 */
internal class Ink(val name: String, val place: String, val day: String, val art: String, val roastery: Boolean) { val seed = name.hashCode(); val tilt = (seed and 0xFFFF) % 21 - 10f }
internal fun Cafe.ink(t: Long = last) = Ink(name, where, Calendar.getInstance().run { timeInMillis = t; "%02d.%02d".format(java.util.Locale.US, get(Calendar.MONTH) + 1, get(Calendar.DAY_OF_MONTH)) }, art.ifEmpty { artOf(name) }, roastery)

/** 선으로 그리는 것과 채우는 것. 한 변 48 */
private class Pic(line: String, fill: String = "") { val line = PathParser().parsePathString(line).toPath(); val fill = if (fill.isEmpty()) null else PathParser().parsePathString(fill).toPath() }
private val PICS: Map<String, Pic> by lazy { mapOf(
    "cup" to Pic("M-16 -7H12V4A11 11 0 0 1 1 15H-5A11 11 0 0 1 -16 4ZM12 -4H16A5 5 0 0 1 16 6H11M-9 -20C-5 -17 -12 -15 -8 -12M2 -20C6 -17 -1 -15 3 -12"),
    "drip" to Pic("M-18 -15H18L6 6H-6ZM18 -11H23M-12 11H12M0 14V22M-8 -9L-2 2M8 -9L2 2"),
    "kettle" to Pic("M-10 -8H10L14 16H-14ZM-6 -8V-13H6V-8M-13 9C-22 8 -18 -8 -24 -10M10 -5C22 -8 24 8 13 9"),
    "bean" to Pic("", "M-17 11C-24 0 -8 -18 6 -17C22 -16 22 4 8 13C-2 19 -13 18 -17 11ZM-14 11C-8 2 -2 6 2 0C6 -6 8 -10 13 -12C6 -12 2 -8 -1 -3C-4 2 -11 2 -14 11Z"),
    "drum" to Pic("M-20 -8A12 12 0 0 1 4 -8V0A12 12 0 0 1 -20 0ZM4 -8H17V4H4M-8 12V20M-14 20H16M10 4V20M-8 -9V0M-12 -5H-4M6 -14L9 -21H16"),
    "hill" to Pic("", "M-23 15L-7 -14L3 3L9 -5L23 15ZM8.5 -15A4.5 4.5 0 1 0 17.5 -15A4.5 4.5 0 1 0 8.5 -15Z"),
    "wave" to Pic("M-22 -8Q-16.5 -16 -11 -8T0 -8T11 -8T22 -8M-22 3Q-16.5 -5 -11 3T0 3T11 3T22 3M-22 14Q-16.5 6 -11 14T0 14T11 14T22 14"),
    "moon" to Pic("M13 -13L13 -7M10 -10H16", "M4 -20A20 20 0 1 0 19 8A16 16 0 0 1 4 -20Z"),
    "sun" to Pic("M0 -22V-16M0 16V22M-22 0H-16M16 0H22M-15.5 -15.5L-11.3 -11.3M11.3 11.3L15.5 15.5M-15.5 15.5L-11.3 11.3M11.3 -11.3L15.5 -15.5M-9 0A9 9 0 1 0 9 0A9 9 0 1 0 -9 0Z"),
    "star" to Pic("", "M0 -21L6 -7L21 -6L9.500 4L13 19L0 11L-13 19L-9.500 4L-21 -6L-6 -7Z"),
    "flower" to Pic("M0 -5C-10 -22 10 -22 0 -5M5 0C22 -10 22 10 5 0M0 5C10 22 -10 22 0 5M-5 0C-22 10 -22 -10 -5 0M-4 0A4 4 0 1 0 4 0A4 4 0 1 0 -4 0Z"),
    "tree" to Pic("M0 -21L11 -5H6L15 8H-15L-6 -5H-11ZM0 8V20"),
    "leaf" to Pic("M-16 16C-20 -8 -4 -20 19 -18C20 4 8 18 -16 16ZM-20 20L8 -8M-6 6V-6M-1 1H10"),
    "house" to Pic("M-20 -1L0 -19L20 -1M-14 -5V18H14V-5M-5 18V5H5V18"),
    "clock" to Pic("M-18 0A18 18 0 1 0 18 0A18 18 0 1 0 -18 0ZM0 -10V0L7 6"),
    "book" to Pic("M0 -11C-7 -17 -15 -17 -22 -15V13C-15 11 -7 11 0 17C7 11 15 11 22 13V-15C15 -17 7 -17 0 -11ZM0 -11V17"),
    "cat" to Pic("M-16 -18L-14 -2C-22 14 -8 18 0 18S22 14 14 -2L16 -18L6 -10H-6ZM-7 2V4M7 2V4M-2 9L0 11L2 9M-14 9H-22M14 9H22"),
) }
private val GEAR = Path().apply { for (i in 0..43) { val r = if (i % 2 == 1) 53.5f else 58.5f; val a = i / 44.0 * 2 * PI; val x = (r * sin(a)).toFloat(); val y = (-r * cos(a)).toFloat(); if (i == 0) moveTo(x, y) else lineTo(x, y) }; close() }
private val UP = android.graphics.Path().apply { addArc(-42f, -42f, 42f, 42f, 180f, 180f) }; private val LOW = android.graphics.Path().apply { addArc(-49.5f, -49.5f, 49.5f, 49.5f, 180f, -180f) }

private var bold: Typeface? = null
private fun face(ctx: android.content.Context) = bold ?: Typeface.CustomFallbackBuilder(FontFamily.Builder(Font.Builder(ctx.resources, R.font.pretendard).setFontVariationSettings("'wght' 700").setWeight(700).build()).build()).build().also { bold = it }

/** [rough] = 잉크가 덜 묻은 자국 */
internal fun DrawScope.stamp(k: Ink, col: Color, f: Typeface, rough: Boolean = true, tilt: Float = k.tilt, alpha: Float = 1f) = drawIntoCanvas { q ->
    val n = q.nativeCanvas; val z = n.saveLayerAlpha(-64f, -64f, 64f, 64f, (alpha * 255).toInt().coerceIn(0, 255))
    withTransform({ rotate(tilt, Offset.Zero) }) {
        if (k.roastery) drawPath(GEAR, col, style = Stroke(3f, join = StrokeJoin.Round)) else drawCircle(col, 56.5f, Offset.Zero, style = Stroke(3.5f)); drawCircle(col, 35f, Offset.Zero, style = Stroke(1.5f))
        PICS[k.art]?.let { p -> withTransform({ translate(0f, -5f); scale(.86f, .86f, Offset.Zero) }) { p.fill?.let { drawPath(it, col) }; drawPath(p.line, col, style = Stroke(3f, cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = f; color = col.toArgb(); textAlign = Paint.Align.CENTER }
        /** 활 모양 자리에 들어가게 줄이고, 그래도 길면 … */
        fun arc(s: String, path: android.graphics.Path, room: Float, big: Float, small: Float) { p.textSize = big; p.letterSpacing = .06f; var t = s; val w = p.measureText(t); if (w > room) p.textSize = maxOf(small, big * room / w); if (p.measureText(t) > room) { while (t.length > 1 && p.measureText("$t…") > room) t = t.dropLast(1); t = t.trimEnd() + "…" }; n.drawTextOnPath(t, path, 0f, 0f, p) }
        arc(k.name, UP, 122f, 13f, 8.5f); arc(k.place, LOW, 96f, 9.5f, 7f)
        p.textSize = 9.5f; p.letterSpacing = 0f; n.drawText(k.day, 0f, 27f, p)
    }
    if (rough) { val r = kotlin.random.Random(k.seed); repeat(260) { val a = r.nextFloat() * 2 * PI.toFloat(); val d = 60 * kotlin.math.sqrt(r.nextFloat()); drawCircle(Color.Black, .35f + r.nextFloat() * r.nextFloat() * 1.35f, Offset(d * cos(a), d * sin(a)), .55f + .45f * r.nextFloat(), blendMode = BlendMode.DstOut) } }
    n.restoreToCount(z)
}
internal inline fun DrawScope.middle(crossinline f: DrawScope.() -> Unit) { val z = size.minDimension / 124; withTransform({ translate(size.width / 2, size.height / 2); scale(z, z, Offset.Zero) }) { f() } }
/** 도장 잉크: 밝은 화면은 진한 커피색, 어두운 화면은 밝은 크림색 */
internal fun inkColor(c: PourColors) = brown(c).let { if (c.bg.luminance() < .5f) it.edge else it.coffee }
@Composable internal fun stampFace(): Typeface { val c = LocalContext.current; return remember { face(c) } }
@Composable internal fun StampPic(k: Ink, modifier: Modifier, flat: Boolean = false, col: Color = inkColor(pour)) { val f = stampFace(); Spacer(modifier.drawWithCache { onDrawBehind { middle { stamp(k, col, f, !flat, if (flat) 0f else k.tilt) } } }) }
/** 아직 안 찍은 자리 */
@Composable internal fun StampBlank(modifier: Modifier) { val c = pour; Spacer(modifier.drawWithCache { onDrawBehind { middle {
    drawCircle(c.well, 56f, Offset.Zero); drawCircle(c.sub.copy(alpha = .6f), 56f, Offset.Zero, style = Stroke(2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4.5f))))
    drawLine(c.sub, Offset(-10f, 0f), Offset(10f, 0f), 3f, StrokeCap.Round); drawLine(c.sub, Offset(0f, -10f), Offset(0f, 10f), 3f, StrokeCap.Round)
} } }) }
/** 그림만: 고르는 칸 */
@Composable internal fun ArtPic(k: String, modifier: Modifier, col: Color) = Spacer(modifier.drawWithCache { onDrawBehind { val z = size.minDimension / 52; withTransform({ translate(size.width / 2, size.height / 2); scale(z, z, Offset.Zero) }) { PICS[k]?.let { p -> p.fill?.let { drawPath(it, col) }; drawPath(p.line, col, style = Stroke(3f, cap = StrokeCap.Round, join = StrokeJoin.Round)) } } } })
/** 나무 도장 손잡이. 밑면의 가운데가 0,0 */
internal fun DrawScope.handle(col: Color) {
    val wood = Color(0xFFA86A3A); val edge = Color(0xFF4A2610); val s = Stroke(4f, join = StrokeJoin.Round)
    val top = Path().apply { moveTo(-22f, -190f); arcTo(Rect(-22f, -212f, 22f, -168f), 180f, 180f, false); cubicTo(22f, -166f, 12f, -150f, 14f, -98f); lineTo(38f, -58f); lineTo(-38f, -58f); lineTo(-14f, -98f); cubicTo(-12f, -150f, -22f, -166f, -22f, -190f); close() }
    drawPath(top, wood); drawPath(top, edge, style = s)
    drawPath(Path().apply { moveTo(-10f, -190f); cubicTo(-10f, -164f, -3f, -144f, -5f, -102f) }, Color(0xFFD79A63), style = Stroke(6f, cap = StrokeCap.Round))
    val r = androidx.compose.ui.geometry.CornerRadius(12f); val b = androidx.compose.ui.geometry.Size(172f, 44f); drawRoundRect(Color(0xFF8A5A34), Offset(-86f, -60f), b, r); drawRoundRect(edge, Offset(-86f, -60f), b, r, s)
    val g = androidx.compose.ui.geometry.Size(156f, 16f); val r2 = androidx.compose.ui.geometry.CornerRadius(4f); drawRoundRect(col, Offset(-78f, -16f), g, r2); drawRoundRect(edge, Offset(-78f, -16f), g, r2, s)
}
