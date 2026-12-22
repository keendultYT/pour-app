package com.keendult.pour.test.ui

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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 지금 스크롤 안내가 떠 있는지 (자동 시험에서 봄) */
val HintKey = SemanticsPropertyKey<Boolean>("ScrollHint")

/** 세로로 미는 칸은 모두 이걸 씀. 아래에 내용이 더 있으면 안내가 뜸 */
@Composable
fun Modifier.scrolls(st: ScrollState = rememberScrollState()): Modifier = scrollHint(st) { st.maxValue < Int.MAX_VALUE && st.maxValue - st.value > 16.dp.toPx() }.verticalScroll(st)

/** 카드 목록. 한 번 밀고 나면 아는 것이니 맨 위에 있을 때만 안내함 */
@Composable
fun HintList(modifier: Modifier = Modifier, contentPadding: PaddingValues = PaddingValues(0.dp), verticalArrangement: Arrangement.Vertical = Arrangement.Top, content: LazyListScope.() -> Unit) {
    val st = rememberLazyListState()
    LazyColumn(modifier.scrollHint(st) { st.canScrollForward && st.firstVisibleItemIndex == 0 && st.firstVisibleItemScrollOffset < 8.dp.toPx() }, st, contentPadding, verticalArrangement = verticalArrangement, content = content)
}

/** 아래 가운데에 뜨는 화살표. 나올 때 세 번 까딱이고 멈춤. 미는 동안과 끝까지 내렸을 때는 없음. 누르면 한 화면 내려감 */
@Composable
fun Modifier.scrollHint(st: ScrollableState, /** false = 까딱이고 나면 사라짐 (붓는 중 읽는 좁은 칸) */ stay: Boolean = true, /** 바뀌면 다시 안내 */ key: Any? = null, more: Density.() -> Boolean): Modifier {
    val c = pour; val den = androidx.compose.ui.platform.LocalDensity.current; val scope = rememberCoroutineScope(); val ask by rememberUpdatedState(more)
    val on by remember(st, den) { derivedStateOf { !st.isScrollInProgress && den.ask() } }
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
