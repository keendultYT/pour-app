package com.keendult.pour.test.ui

import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.animation.animateContentSize
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** 창의 뒤로가기. 열릴 때 새로 등록해야 나중에 열린 화면보다 먼저 받음 (켜고 끄기만 하면 처음 등록한 순서대로라 뒤 화면이 받음) */
@Composable
fun TopBack(open: Boolean, onBack: () -> Unit) { if (open) BackHandler(onBack = onBack) }

/** 창 제목. 밀어 올렸을 때 위에 남는 줄에 씀 */
internal class PanelBar { var title by mutableStateOf("") }
internal val LocalPanelBar = compositionLocalOf<PanelBar?> { null }

/** 떠오르는 창. 폰은 아래에서, 태블릿과 펼친 폴드는 화면 가운데에. 닫기 버튼은 늘 오른쪽 위, 높이는 뒤 화면이 보일 만큼만. [onDismiss]가 null이면 바깥을 눌러도 안 닫힘(결과를 잃지 않게) */
@Composable
internal fun BottomPanel(open: Boolean, onDismiss: (() -> Unit)?, outside: Boolean = true, /** 폰 뒤로가기가 닫기와 다를 때 */ onBack: (() -> Unit)? = null, /** 닫기 옆 물음표 */ help: (() -> Unit)? = null, /** 닫을 때 빨려 들어가는 창 */ genie: Genie? = null, /** 누른 버튼의 자리(창 기준): 있으면 거기서 커지며 나오고 그리로 들어감 */ from: androidx.compose.ui.geometry.Rect? = null, content: @Composable ColumnScope.() -> Unit) {
    TopBack(open) { (onBack ?: onDismiss)?.invoke() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val most = maxHeight - (maxHeight * .14f).coerceIn(40.dp, 124.dp); val spot = panelSpot(most)
        AnimatedVisibility(open, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = .5f))
                    .clickable(remember0(), indication = null) { if (outside) onDismiss?.invoke() },
            )
        }
        AnimatedVisibility(
            open, Modifier.align(spot.align),
            enter = if (from != null) fadeIn(androidx.compose.animation.core.tween(120)) else slideInVertically(spring(dampingRatio = .85f, stiffness = 380f)) { if (spot.mid) it / 10 else it } + fadeIn(),
            exit = if (genie?.on == true) androidx.compose.animation.ExitTransition.None else if (from != null) fadeOut(androidx.compose.animation.core.tween(130, 110)) else slideOutVertically(spring(stiffness = 500f)) { if (spot.mid) it / 10 else it } + fadeOut(),
        ) {
            val grow = transition.animateFloat({ if (targetState == androidx.compose.animation.EnterExitState.Visible) spring(dampingRatio = .82f, stiffness = 340f) else androidx.compose.animation.core.tween(240, easing = androidx.compose.animation.core.FastOutLinearInEasing) }, label = "grow") { if (it == androidx.compose.animation.EnterExitState.Visible) 1f else 0f }
            var box by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
            Surface(
                Modifier.windowInsetsPadding(WindowInsets.safeDrawing).imePadding().padding(12.dp).widthIn(max = spot.width).fillMaxWidth().heightIn(max = spot.height).then(if (genie != null) genie.mark(Modifier) else Modifier).then(if (from == null) Modifier else Modifier.onGloballyPositioned { box = it.boundsInWindow() }.graphicsLayer {
                    val k = grow.value; val b = box; scaleX = .3f + .7f * k; scaleY = .06f + .94f * k
                    if (b != null && b.width > 0 && b.height > 0) transformOrigin = androidx.compose.ui.graphics.TransformOrigin((from.center.x - b.left) / b.width, (from.center.y - b.top) / b.height)
                }).animateContentSize(spring(stiffness = 500f))
                    .clickable(remember0(), indication = null) {},
                shape = RoundedCornerShape(20.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(1.dp, pour.line),
            ) {
                Box {
                    val st = rememberScrollState(); val bar = remember { PanelBar() }
                    CompositionLocalProvider(LocalPanelBar provides bar) { Column(Modifier.scrolls(st).padding(20.dp), content = content) }
                    // 밀어 올리면 제목 줄이 위에 남음: 내용이 닫기 버튼 밑으로 겹치지 않게
                    val up by remember { derivedStateOf { st.value > 0 } }; val k by animateFloatAsState(if (up) 1f else 0f, label = "bar")
                    if ((onDismiss != null || help != null) && k > 0f) Box(Modifier.fillMaxWidth().height(60.dp).graphicsLayer { alpha = k }.background(pour.card).clearAndSetSemantics { }, Alignment.CenterStart) {
                        Text(bar.title, Modifier.padding(start = 20.dp, end = if (help != null) 108.dp else 60.dp), color = pour.txt, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(1.dp).background(pour.line))
                    }
                    if (help != null) Surface(help, Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 58.dp).size(40.dp), shape = CircleShape, color = pour.card, contentColor = pour.sub, border = BorderStroke(1.dp, pour.line)) {
                        Box(contentAlignment = Alignment.Center) { Glyph(Ico.help, "안내 보기", 22.dp) }
                    }
                    if (onDismiss != null) CloseButton(onDismiss, Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 10.dp))
                }
            }
        }
    }
}

/** 떠오르는 창의 닫기. 어느 창이든 같은 모양, 같은 자리 */
@Composable
internal fun CloseButton(f: () -> Unit, modifier: Modifier = Modifier) = PressBox(f, modifier.size(40.dp), shape = CircleShape, color = pour.card, contentColor = pour.txt, border = BorderStroke(1.dp, pour.line)) {
    Box(contentAlignment = Alignment.Center) { Glyph(Ico.close, "창 닫기", 18.dp) }
}

@Composable
private fun remember0() = androidx.compose.runtime.remember { MutableInteractionSource() }

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun MainButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val src = remember0(); val s = rememberTouch(src); val shape = RoundedCornerShape(12.dp)
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalRippleConfiguration provides null) { Button(
        onClick, modifier.heightIn(min = 48.dp).touched(s, shape), enabled = enabled, shape = shape, interactionSource = src,
        colors = ButtonDefaults.buttonColors(s.main(), pour.btnInk, pour.line, pour.sub),
    ) { Text(label, style = MaterialTheme.typography.labelLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center) } }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun LineButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = pour.txt, enabled: Boolean = true) {
    val src = remember0(); val s = rememberTouch(src); val shape = RoundedCornerShape(12.dp)
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalRippleConfiguration provides null) { OutlinedButton(
        onClick, modifier.heightIn(min = 48.dp).touched(s, shape), enabled = enabled, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp), shape = shape, border = s.edge(BorderStroke(1.dp, pour.line)), interactionSource = src,
        colors = ButtonDefaults.outlinedButtonColors(containerColor = s.fill(Color.Transparent), contentColor = color, disabledContentColor = pour.sub),
    ) { Text(label, style = MaterialTheme.typography.labelLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center) } }
}

/** 누르면 살짝 눌리는 느낌 */
@Composable
fun Modifier.pressScale(src: MutableInteractionSource): Modifier {
    val down by src.collectIsPressedAsState()
    val k by animateFloatAsState(if (down) .92f else 1f, spring(dampingRatio = .5f, stiffness = 600f), label = "press")
    return scale(k)
}
