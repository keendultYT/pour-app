package com.keendult.pour.test.ui

import android.animation.ValueAnimator
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.keendult.pour.test.scale.Link
import com.keendult.pour.test.scale.ScaleState
import kotlin.math.PI
import kotlin.math.sin

/** 저울 칩. 연결 전, 연결 중, 연결됨, 두 대 사이는 글자가 겹쳐 바뀌면서 폭이 따라감. [call] = 연결 전에 저울 그림이 통통 튀어 눈에 띄게 (저울 화면만) */
@Composable
fun ScaleChip(s: ScaleState, onClick: () -> Unit, modifier: Modifier = Modifier, call: Boolean = false) {
    val c = pour; val on = s.link == Link.ON
    val edge by animateColorAsState(if (on) c.line else c.acc, tween(320), label = "edge")
    val kind = if (!on) s.link.name else if (s.mug?.link == Link.ON) "DUAL" else "ON"
    PressBox(onClick, modifier.heightIn(min = 32.dp), shape = CircleShape, color = c.card, border = BorderStroke(1.dp, edge)) {
        AnimatedContent(
            s, contentKey = { if (it.link != Link.ON) it.link.name else if (it.mug?.link == Link.ON) "DUAL" else "ON" }, contentAlignment = Alignment.Center, label = "chip",
            transitionSpec = { (fadeIn(tween(220, 110)) + scaleIn(tween(260, 90), .9f)) togetherWith fadeOut(tween(130)) using SizeTransform(false) { _, _ -> spring(dampingRatio = .8f, stiffness = 320f) } },
        ) { x ->
            // 나가는 쪽은 마지막 모습 그대로 두고, 들어온 쪽은 배터리처럼 늦게 오는 것도 폭을 부드럽게
            val now = if (kind == (if (x.link != Link.ON) x.link.name else if (x.mug?.link == Link.ON) "DUAL" else "ON")) s else x; val m = now.mug
            if (now.link == Link.ON && m != null && m.link == Link.ON) Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), Arrangement.spacedBy(1.dp, Alignment.CenterVertically)) { // 듀얼: 아래 저울(초록) · 컵 저울(노랑)
                for ((y, dot) in listOf(m to c.amber, now to c.green)) Row(Modifier, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Dot(dot); ScaleName(y, c.t2, MaterialTheme.typography.labelMedium) }
            }
            else if (now.link == Link.ON) Row(Modifier.animateContentSize(spring(dampingRatio = .9f, stiffness = 320f)).padding(horizontal = 12.dp, vertical = 5.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { Dot(c.green); ScaleName(now, c.t2, MaterialTheme.typography.labelLarge) }
            else if (now.link == Link.CONNECTING) Row(Modifier.padding(horizontal = 12.dp, vertical = 5.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(14.dp), c.acc, 2.dp); Label1("연결 중") }
            else Calling(call)
        }
    }
}

@Composable
private fun Label1(s: String, modifier: Modifier = Modifier) = Text(s, modifier, color = pour.acc, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)

/** 연결된 점. 새로 붙으면 톡 튀어나옴 */
@Composable
private fun Dot(col: Color) {
    val k = remember { Animatable(0f) }; LaunchedEffect(Unit) { k.animateTo(1f, spring(dampingRatio = .45f, stiffness = 380f)) }
    Box(Modifier.size(8.dp).graphicsLayer { scaleX = k.value; scaleY = k.value }.background(col, CircleShape))
}

private const val LOOP = 3600
private const val LOOPS = 3

private fun ease(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }

/** 한 바퀴(0~1) 안에서: 두 번 튀고(.06~.38), 글자로 바뀌어(.38~.48) 끝까지 글자 */
internal class Hop(p: Float) {
    /** 뜬 높이 (1 = 6dp) */ val up: Float; val sx: Float; val sy: Float; val turn: Float
    val icon = ease(0f, .05f, p) * (1 - ease(.38f, .44f, p)); val text = 1 - ease(0f, .04f, p) * (1 - ease(.40f, .48f, p))
    init {
        val i = if (p < .22f) 0 else 1; val q = ((p - .06f - .16f * i) / .16f).coerceIn(0f, 1f); val a = ((q - .2f) / .6f).coerceIn(0f, 1f); val air = 4 * a * (1 - a)
        val sq = if (q < .2f) ease(0f, .2f, q) else if (q > .8f) 1 - ease(.8f, 1f, q) else maxOf(1 - ease(0f, .2f, a), ease(.85f, 1f, a))
        up = air * if (i == 0) 1f else .58f; sx = 1 + .13f * sq - .05f * air; sy = 1 - .17f * sq + .07f * air
        val t = ((p - .08f) / .3f).coerceIn(0f, 1f); turn = -70 * sin(t * 2.5f * PI.toFloat()).let { it * (1 - t) }
    }
}

/** 저울 그림이 통통 튀다가 '저울 연결'로. 세 번 하고 글자로 멈춤. 폰에서 애니메이션을 끄면 글자만 */
@Composable
private fun Calling(call: Boolean) = Box(Modifier.widthIn(min = 88.dp).padding(horizontal = 12.dp, vertical = 5.dp), Alignment.Center) {
    val t = remember { Animatable(1f) }
    LaunchedEffect(call) { if (call && ValueAnimator.areAnimatorsEnabled()) { t.snapTo(0f); t.animateTo(LOOPS.toFloat(), tween(LOOP * LOOPS, easing = LinearEasing)) } }
    val hop by remember { derivedStateOf { Hop(if (t.value >= LOOPS) 1f else t.value % 1f) } }
    Label1("저울 연결", Modifier.graphicsLayer { alpha = hop.text }.drawWithContent { scale(.85f + .15f * hop.text) { this@drawWithContent.drawContent() } })
    if (call) Box(Modifier.matchParentSize(), Alignment.Center) {
        Box(Modifier.requiredSize(20.dp).graphicsLayer { alpha = hop.icon; translationY = -hop.up * 6.dp.toPx(); scaleX = hop.sx; scaleY = hop.sy; transformOrigin = TransformOrigin(.5f, .85f); clip = false }) {
            Glyph(Ico.scaleBody, null, 20.dp, pour.acc)
            Box(Modifier.graphicsLayer { rotationZ = hop.turn; transformOrigin = TransformOrigin(.5f, 16.5f / 24) }) { Glyph(Ico.needle, null, 20.dp, pour.acc) }
        }
    }
}
