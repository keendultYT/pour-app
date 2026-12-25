package com.keendult.pour.test.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.min

// 더블블룸 로고 글자: 물결치는 낱말을 두 번 겹쳐 씀 (시안: pour-guide mock/logo-wavy)
const val APP = "더블블룸"

/** 앱 안의 로고. 작은 자리라 한 색 */
@Composable
fun BloomMark(h: Dp, modifier: Modifier = Modifier, color: Color = pour.txt, bg: Color = pour.bg) = Canvas(modifier.size(h * (bloomWidth("BLOOM") / bloomHeight("BLOOM")), h).semantics { contentDescription = APP }) { bloom("BLOOM", 0f, 0f, size.height / bloomHeight("BLOOM"), color, color, bg) }

/** 앱을 처음 열 때 잠깐. 누르면 바로 넘어가고, 폰에서 애니메이션을 끄면 안 나옴 */
@Composable
fun Opening(onDone: () -> Unit) {
    val c = pour; val s = rememberScene("open", 1.6f)
    LaunchedEffect(s.done) { if (s.done) onDone() }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1 - part01(s.t, 1.38f, 1.6f) }.background(c.bg).clickable(remember { MutableInteractionSource() }, null, onClick = onDone).clearAndSetSemantics {}) {
        Canvas(Modifier.fillMaxSize()) { val w = bloomWidth("BLOOM"); val h = bloomHeight("BLOOM"); val z = min(min(size.width * .72f, 340.dp.toPx()) / w, size.height * .5f / h); bloom("BLOOM", center.x - w * z / 2, center.y - h * z / 2, z, c.txt, c.btn, c.bg, s.t + .02f) }
    }
}
