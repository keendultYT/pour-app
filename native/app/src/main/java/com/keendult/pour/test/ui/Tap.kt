package com.keendult.pour.test.ui

import kotlinx.coroutines.flow.first
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.gestures.detectTapGestures
import android.animation.ValueAnimator
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// 누름 · 포커스 · 마우스 올림 (시안: pour-guide mock/states). 바뀌는 데 150ms
internal const val TOUCH_MS = 150
private fun <T> soft() = tween<T>(TOUCH_MS, easing = FastOutSlowInEasing)

/** 지금 손이 닿아 있는지. 톡 쳐도 보이게 누른 모습을 적어도 [TOUCH_MS]만큼 지킴 */
@Stable
internal class Touch { var down by mutableStateOf(false); var over by mutableStateOf(false); var focus by mutableStateOf(false) }
@Composable
internal fun rememberTouch(src: InteractionSource): Touch {
    val s = remember(src) { Touch() }
    LaunchedEffect(src) {
        var up: Job? = null; var n = 0; var m = 0; var f = 0
        src.interactions.collect { when (it) {
            is PressInteraction.Press -> { up?.cancel(); n++; s.down = true }
            is PressInteraction.Release -> { n--; up = launch { delay(TOUCH_MS.toLong()); if (n <= 0) s.down = false } }
            is PressInteraction.Cancel -> { n--; if (n <= 0) s.down = false }   // 밀어서 넘기는 중이었음
            is HoverInteraction.Enter -> s.over = ++m > 0
            is HoverInteraction.Exit -> s.over = --m > 0
            is FocusInteraction.Focus -> s.focus = ++f > 0
            is FocusInteraction.Unfocus -> s.focus = --f > 0
        } }
    }
    return s
}

/** 누르면 살짝 작아짐 (작은 것 .96, 큰 카드 .98). 글쇠로 옮겨 다닐 때는 둘레에 주황 줄. 자리는 안 밀림 */
@Composable
internal fun Modifier.touched(s: Touch, shape: Shape, shrink: Boolean = true): Modifier {
    val moves = remember { ValueAnimator.areAnimatorsEnabled() }; val k by animateFloatAsState(if (s.down && shrink && moves) 1f else 0f, soft(), label = "press"); val acc = pour.acc
    return graphicsLayer { val z = 1 - k * if (size.height > 60.dp.toPx()) .02f else .04f; scaleX = z; scaleY = z }.drawBehind {
        if (s.focus) { val g = 3.dp.toPx(); translate(-g, -g) { drawOutline(shape.createOutline(Size(size.width + g * 2, size.height + g * 2), layoutDirection, this), acc, style = Stroke(2.dp.toPx())) } }
    }
}
/** 주 버튼의 주황 */
@Composable
internal fun Touch.main(): Color { val c by animateColorAsState(if (down) Color(0xFFE8740A) else if (over) Color(0xFFF57F12) else pour.btn, soft(), label = "main"); return c }
@Composable
internal fun Touch.fill(c: Color): Color {
    val clear = c.alpha == 0f; val x by animateColorAsState(if (down) pour.btn.copy(alpha = .1f).let { if (clear) it else it.compositeOver(c) } else if (over) pour.txt.copy(alpha = .04f).let { if (clear) it else it.compositeOver(c) } else c, soft(), label = "fill"); return x
}
@Composable
internal fun Touch.edge(b: BorderStroke?): BorderStroke? {
    if (b == null) return null
    val own = (b.brush as? androidx.compose.ui.graphics.SolidColor)?.value ?: return b
    val c by animateColorAsState(if (down) pour.acc else if (over && own == pour.line) pour.ghost else own, soft(), label = "edge"); val w by animateDpAsState(if (down && b.width < 1.5.dp) 1.5.dp else b.width, soft(), label = "width"); return BorderStroke(w, c)
}

/** 누를 수 있는 판: 카드 · 칩 · 줄. 못 누르는 카드는 그냥 Surface를 써서 반응이 없음 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PressBox(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shape: Shape = RectangleShape, color: Color = pour.card, contentColor: Color = pour.txt,
    border: BorderStroke? = null, shadowElevation: Dp = 0.dp, content: @Composable () -> Unit,
) {
    val src = remember { MutableInteractionSource() }; val s = rememberTouch(src); val old = LocalRippleConfiguration.current
    CompositionLocalProvider(LocalRippleConfiguration provides null) {
        Surface(onClick, modifier.touched(s, shape, shrink = color.alpha > 0f || border != null), enabled, shape, s.fill(color), contentColor, shadowElevation = shadowElevation, border = s.edge(border), interactionSource = src) { CompositionLocalProvider(LocalRippleConfiguration provides old, content) }
    }
}

/** 적는 칸 하나의 누르기. 칸 안 어디를 눌러도(이름 글자, 단위, 여백) 자판이 뜨고, 적다가 화면을 돌려도 이어서 적음 */
internal class Pen(val row: Modifier, val field: Modifier)
@Composable
internal fun rememberPen(): Pen {
    val at = remember { androidx.compose.ui.focus.FocusRequester() }; val keys = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current; val win = androidx.compose.ui.platform.LocalWindowInfo.current; val life = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var on by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }; val was = remember { on }
    androidx.compose.runtime.LaunchedEffect(Unit) { if (was) {   // 자리는 바로 되찾고, 자판은 창이 앞에 나온 뒤에 띄움
        at.requestFocus(); kotlinx.coroutines.withTimeoutOrNull(1500) { androidx.compose.runtime.snapshotFlow { win.isWindowFocused }.first { it } }; keys?.show()
    } }
    return Pen(Modifier.pointerInput(at) { detectTapGestures { at.requestFocus(); keys?.show() } }, Modifier.focusRequester(at).onFocusChanged { if (it.isFocused || life.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) on = it.isFocused })   // 돌리느라 화면이 닫히며 놓친 것은 안 셈
}

/** 글자 적는 곳. 이름을 눌러 들어오거나 화면을 돌린 뒤에도 커서가 적던 글자 맨 뒤에 섬 */
@Composable
internal fun PenText(value: String, onChange: (String) -> Unit, modifier: Modifier, textStyle: androidx.compose.ui.text.TextStyle, singleLine: Boolean = false, maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE, keyboardOptions: androidx.compose.foundation.text.KeyboardOptions = androidx.compose.foundation.text.KeyboardOptions.Default, visualTransformation: androidx.compose.ui.text.input.VisualTransformation = androidx.compose.ui.text.input.VisualTransformation.None) {
    var st by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(value, androidx.compose.ui.text.TextRange(value.length))) }
    val now = if (st.text == value) st else st.copy(value, if (st.selection.end == st.text.length) androidx.compose.ui.text.TextRange(value.length) else st.selection)
    androidx.compose.foundation.text.BasicTextField(now, { n -> val new = n.text != now.text; st = n; if (new) onChange(n.text) }, modifier, textStyle = textStyle, singleLine = singleLine, maxLines = maxLines,
        cursorBrush = androidx.compose.ui.graphics.SolidColor(pour.acc), keyboardOptions = keyboardOptions, visualTransformation = visualTransformation)
}

/** 적는 칸의 바탕과 테두리. 쓰는 중이면 테두리가 주황으로 두꺼워짐 */
@Composable
internal fun Modifier.entry(): Modifier {
    var on by remember { mutableStateOf(false) }; val src = remember { MutableInteractionSource() }; val over by src.collectIsHoveredAsState(); val shape = RoundedCornerShape(12.dp)
    val c by animateColorAsState(if (on) pour.acc else if (over) pour.ghost else pour.line, soft(), label = "entry"); val w by animateDpAsState(if (on) 2.dp else 1.dp, soft(), label = "entryW")
    return onFocusChanged { on = it.hasFocus }.hoverable(src).background(pour.well, shape).border(w, c, shape)
}
