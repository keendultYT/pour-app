package com.keendult.pour.test.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.keendult.pour.test.data.Kept
import com.keendult.pour.test.data.clock
import com.keendult.pour.test.data.g
import kotlinx.coroutines.delay

/** 앱이 꺼지기 전에 내리던 것 (시안 mock/start-keep). 고르기 전에는 닫히지 않음. [now] = 지금 저울 값, 연결 전이면 null */
@Composable
fun ResumePanel(left: Kept?, now: () -> Double?, onResume: (Kept) -> Unit, onSave: (Kept) -> Unit, onDrop: () -> Unit) {
    var last by remember { mutableStateOf(left) }; if (left != null) last = left
    BottomPanel(left != null, null) {
        val k = last ?: return@BottomPanel
        var ms by remember { mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(k) { while (true) { ms = System.currentTimeMillis(); delay(250) } }
        val old = k.old(ms)
        PanelTitle("내리던 커피가 있어요")
        Text(k.name, Modifier.padding(top = 8.dp), color = pour.txt, style = MaterialTheme.typography.titleSmall)
        Text(
            whole(if (old) "${day(k.at)}, ${clock(k.t)}에 앱이 꺼졌어요. 시간이 많이 지나서 이어서 내릴 수는 없어요." else "${clock(k.t)}에 앱이 꺼졌어요. 저울에 올려 둔 그대로면 이어서 내릴 수 있어요."),
            color = pour.t2, style = MaterialTheme.typography.bodyMedium,
        )
        val w = now()?.let { it - k.offset }
        Trio(
            if (old) listOf("시간" to clock(k.t), "부은 물" to "${k.poured.g()}g") + (if (k.where.isEmpty()) emptyList() else listOf("단계" to k.where))
            else listOf("꺼졌을 때" to "${k.weight.g()}g", "지금 저울" to (w?.let { "${shown(it)}g" } ?: "찾는 중"), "지금 시간" to clock(k.time(ms))),
        )
        if (!old) MainButton("이어서 내리기", { onResume(k) }, Modifier.fillMaxWidth())
        if (old) MainButton("여기까지만 저장", { onSave(k) }, Modifier.fillMaxWidth()) else LineButton("여기까지만 저장", { onSave(k) }, Modifier.fillMaxWidth().padding(top = 8.dp))
        TextButton(onDrop, Modifier.fillMaxWidth().padding(top = 4.dp)) { Text("버리기", color = pour.t2) }
    }
}

@Composable
private fun Trio(l: List<Pair<String, String>>) = Row(Modifier.fillMaxWidth().padding(vertical = 14.dp).background(pour.well, RoundedCornerShape(12.dp)).padding(vertical = 12.dp)) {
    l.forEach { (k, v) -> Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(k, color = pour.sub, style = MaterialTheme.typography.bodySmall); Text(v, color = pour.txt, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TNUM), maxLines = 1, softWrap = false, textAlign = TextAlign.Center)
    } }
}
