package com.keendult.pour.test.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.keendult.pour.test.data.Cup
import com.keendult.pour.test.data.Tds
import com.keendult.pour.test.data.g
import com.keendult.pour.test.scale.Touch
import com.keendult.pour.test.scale.touchOf
import kotlinx.coroutines.delay

/** 듀얼로 내리는 중 '지금 빼면' 농도 계산 */
val LocalEst = staticCompositionLocalOf<(Cup) -> Tds?> { { null } }

fun nowText(c: Cup, e: Tds) = "지금 빼면 · ${e.tds.f2()}% TDS · ${(e.measured ?: e.ey).g()}% 수율"

/** 어느 저울이 컵 밑인지 손으로 눌러 확인. [read] = 아래, 컵의 무게 */
@Composable
fun ColumnScope.CupCheck(read: () -> Pair<Double, Double>, onSwap: () -> Unit, onClose: () -> Unit) {
    val base = remember { read() }
    var d by remember { mutableStateOf(0.0 to 0.0) }
    var seen by remember { mutableStateOf(Touch.NONE) }
    LaunchedEffect(Unit) {
        while (true) {
            val r = read(); d = r.first - base.first to r.second - base.second
            val t = touchOf(d.first, d.second); if (t != Touch.NONE && seen != Touch.RIGHT && seen != Touch.SWAPPED) seen = t
            delay(100)
        }
    }
    CupCheckView(d, seen, onSwap, onClose)
}

@Composable
fun ColumnScope.CupCheckView(d: Pair<Double, Double>, seen: Touch, onSwap: () -> Unit, onClose: () -> Unit) {
    PanelTitle("컵 저울 확인")
    Note("드리퍼 스탠드나 아래 저울 판(컵 저울 밖)을 손가락으로 살짝 눌러 보세요.")
    Row(Modifier.fillMaxWidth().padding(vertical = 18.dp)) {
        listOf("아래 저울" to d.first, "컵 저울" to d.second).forEach { (n, v) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(n, color = pour.sub, style = MaterialTheme.typography.bodySmall)
                Text("${if (v > .05) "+" else ""}${shown(v)}g", color = pour.txt, style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = TNUM))
            }
        }
    }
    Text(
        when (seen) {
            Touch.NONE -> "누르기를 기다려요"; Touch.RIGHT -> "맞아요 · 아래 저울만 움직였어요"; Touch.SWAPPED -> "컵 저울만 움직였어요 · 반대로 골랐어요"
            Touch.BOTH -> "둘 다 움직였어요 · 컵 저울 말고 스탠드나 아래 저울 판을 눌러 주세요"
        },
        Modifier.fillMaxWidth().padding(bottom = 16.dp), color = when (seen) { Touch.RIGHT -> pour.green; Touch.SWAPPED, Touch.BOTH -> pour.red; else -> pour.sub }, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
    )
    if (seen == Touch.SWAPPED) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { LineButton("그대로 두기", onClose, Modifier.weight(1f)); MainButton("서로 바꾸기", { onSwap(); onClose() }, Modifier.weight(1.4f)) }
    else if (seen == Touch.RIGHT) MainButton("확인", onClose, Modifier.fillMaxWidth())
    else LineButton("건너뛰기", onClose, Modifier.fillMaxWidth())
}
