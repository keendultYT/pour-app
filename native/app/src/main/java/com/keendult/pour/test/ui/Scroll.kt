package com.keendult.pour.test.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 지금 스크롤 안내가 떠 있는지 (자동 시험에서 봄) */
val HintKey = SemanticsPropertyKey<Boolean>("ScrollHint")

/** 세로로 미는 칸은 모두 이걸 씀. 아래에 내용이 더 있으면 안내가 뜸 */
@Composable
fun Modifier.scrolls(st: ScrollState = rememberScrollState(), stay: Boolean = true): Modifier = scrollHint(st, stay) { st.maxValue < Int.MAX_VALUE && st.maxValue - st.value > 16.dp.toPx() }.verticalScroll(st)

/** 카드 목록. 한 번 밀고 나면 아는 것이니 맨 위에 있을 때만 안내하고, 카드 글자를 가리지 않게 까딱인 뒤 사라짐 */
@Composable
fun HintList(modifier: Modifier = Modifier, contentPadding: PaddingValues = PaddingValues(0.dp), verticalArrangement: Arrangement.Vertical = Arrangement.Top, content: LazyListScope.() -> Unit) {
    val st = rememberLazyListState()
    LazyColumn(modifier.scrollHint(st, stay = false) { st.canScrollForward && st.firstVisibleItemIndex == 0 && st.firstVisibleItemScrollOffset < 8.dp.toPx() }, st, contentPadding, verticalArrangement = verticalArrangement, content = content)
}

/** 아래 가운데에 뜨는 화살표. 나올 때 세 번 까딱이고 멈춤. 미는 동안과 끝까지 내렸을 때는 없음. 누르면 한 화면 내려감 */
@Composable
fun Modifier.scrollHint(st: ScrollableState, /** false = 까딱이고 나면 사라짐 (붓는 중 읽는 좁은 칸) */ stay: Boolean = true, /** 바뀌면 다시 안내 */ key: Any? = null, more: Density.() -> Boolean): Modifier {
    val c = pour; val den = androidx.compose.ui.platform.LocalDensity.current; val scope = rememberCoroutineScope(); val ask by rememberUpdatedState(more)
    val keys = WindowInsets.ime
    val on by remember(st, den, keys) { derivedStateOf { !st.isScrollInProgress && keys.getBottom(den) == 0 && den.ask() } }
    val show = remember { Animatable(0f) }; val bob = remember { Animatable(0f) }
    LaunchedEffect(on, key) {
        if (!on) { show.animateTo(0f, tween(120)); return@LaunchedEffect }
        delay(400); bob.snapTo(0f); show.animateTo(1f, tween(220))
        repeat(3) { bob.animateTo(1f, tween(380, easing = FastOutSlowInEasing)); bob.animateTo(0f, tween(420, easing = FastOutSlowInEasing)) }
        if (!stay) show.animateTo(0f, tween(220))
    }
    return semantics { this[HintKey] = on }
        .pointerInput(st) {
            awaitEachGesture {
                val d = awaitFirstDown(false, PointerEventPass.Initial); val r = 24.dp.toPx()
                if (show.value < .5f || (d.position - Offset(size.width / 2f, size.height - 26.dp.toPx())).getDistance() > r) return@awaitEachGesture
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == d.id } ?: break
                    if ((e.position - d.position).getDistance() > viewConfiguration.touchSlop) break
                    if (!e.pressed) { e.consume(); val by = size.height * .8f; scope.launch { st.animateScrollBy(by, tween(420)) }; break }
                }
            }
        }
        .drawWithContent {
            drawContent()
            val k = show.value; if (k <= 0f) return@drawWithContent
            val r = 18.dp.toPx() * (.7f + .3f * k); val o = Offset(size.width / 2, size.height - 26.dp.toPx() + 6.dp.toPx() * bob.value)
            drawCircle(c.card, r, o, k); drawCircle(c.acc, r, o, k, Stroke(1.5.dp.toPx()))
            val a = 5.dp.toPx()
            drawPath(Path().apply { moveTo(o.x - a, o.y - a / 2); lineTo(o.x, o.y + a / 2); lineTo(o.x + a, o.y - a / 2) }, c.acc, k, Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
}

/** 옆으로 미는 줄. 오른쪽에 더 있으면 끝이 흐려지고 꺾쇠가 보임. 꺾쇠를 누르면 넘어감 */
@Composable
fun Modifier.slides(st: ScrollState = rememberScrollState()): Modifier {
    val c = pour; val scope = rememberCoroutineScope()
    val more by remember(st) { derivedStateOf { st.maxValue < Int.MAX_VALUE && st.maxValue - st.value > 4 } }
    val k by androidx.compose.animation.core.animateFloatAsState(if (more) 1f else 0f, tween(180), label = "more")
    return pointerInput(st) {
        awaitEachGesture {
            val d = awaitFirstDown(false, PointerEventPass.Initial); if (!more || d.position.x < size.width - 36.dp.toPx()) return@awaitEachGesture
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == d.id } ?: break
                if ((e.position - d.position).getDistance() > viewConfiguration.touchSlop) break
                if (!e.pressed) { e.consume(); val by = size.width * .7f; scope.launch { st.animateScrollBy(by, tween(320)) }; break }
            }
        }
    }.drawWithContent {
        drawContent(); if (k <= 0f) return@drawWithContent
        val a = 4.5.dp.toPx(); val x = size.width - 14.dp.toPx(); val y = 19.dp.toPx().coerceAtMost(size.height / 2)
        drawPath(Path().apply { moveTo(x - a / 2, y - a); lineTo(x + a / 2, y); lineTo(x - a / 2, y + a) }, c.t2, k, Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent(); if (k > 0f) { val w = 56.dp.toPx(); drawRect(Brush.horizontalGradient(0f to Color.Black, .55f to Color.Black.copy(alpha = 1 - k), 1f to Color.Black.copy(alpha = 1 - k), startX = size.width - w, endX = size.width), blendMode = BlendMode.DstIn) }
    }.horizontalScroll(st)
}

/** 아래로 이어지는 글이 칸 끝에서 반 토막으로 잘려 보이지 않게 흐려짐 */
fun Modifier.melts(more: () -> Boolean): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent(); if (more()) drawRect(Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, startY = size.height - 44.dp.toPx(), endY = size.height), blendMode = BlendMode.DstIn)
}

/**
 * 누르면 아래로 펼치는 칸은 모두 이걸 씀. 펼친 내용이 화면 밖이면 보일 만큼만 밀어 올리고, 이미 다 보이면 그대로 둠.
 * 내용이 화면보다 길면 [head]가 맨 위에 오게 해서 무엇을 펼쳤는지 늘 보임.
 */
@Composable
fun Unfold(open: Boolean, modifier: Modifier = Modifier, head: @Composable ColumnScope.() -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val show = remember { BringIntoViewRequester() }; var size by remember { mutableStateOf(IntSize.Zero) }; var was by remember { mutableStateOf(open) }
    val den = LocalDensity.current; val panel = LocalPanelBar.current != null // 떠오르는 창은 밀어 올리면 위에 제목 줄이 남음
    LaunchedEffect(open) {
        val go = open && !was; was = open
        if (go) { withFrameNanos { }; with(den) { show.bringIntoView(Rect(0f, if (panel) -60.dp.toPx() else 0f, size.width.toFloat(), size.height + 12.dp.toPx())) } }
    }
    Column(modifier.fillMaxWidth().bringIntoViewRequester(show).onSizeChanged { size = it }) {
        head()
        AnimatedVisibility(open, enter = fadeIn(tween(260)), exit = fadeOut(tween(120)) + shrinkVertically(tween(220))) { Column(Modifier.fillMaxWidth(), content = content) }
    }
}
