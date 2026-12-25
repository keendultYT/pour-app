package com.keendult.pour.test.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.keendult.pour.test.Capped
import com.keendult.pour.test.watch.On
import com.keendult.pour.test.watch.Seen
import com.keendult.pour.test.watch.WatchState

/** 설정 줄에 보일 지금 상태 */
fun WatchState.word() = if (name.isEmpty()) "손목에서 보고 진동으로 멈춰요" else if (on == On.ON) "$name · 연결됨" else name

class WatchActs(val look: () -> Unit, val unlook: () -> Unit, val pick: (Seen) -> Unit, val forget: () -> Unit, val buzz: (Boolean) -> Unit, val tap: (Boolean) -> Unit, val test: () -> Unit)

/** 설정 › 워치 연결 */
@Composable
fun WatchScreen(open: Boolean, s: WatchState, act: WatchActs, onBack: () -> Unit) {
    TopBack(open, onBack); if (!open) return
    DisposableEffect(Unit) { onDispose(act.unlook) }
    Column(Modifier.fillMaxSize().background(pour.bg).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Glyph(Ico.back, "뒤로", tint = pour.txt) }
            Capped { Text("워치 연결", Modifier.padding(start = 4.dp), color = pour.txt, style = MaterialTheme.typography.titleLarge, maxLines = 1) }
        }
        if (s.name.isEmpty()) First(s, act, Modifier.weight(1f)) else Mine(s, act, Modifier.weight(1f))
    }
}

@Composable
private fun Trouble(t: String) { if (t.isNotEmpty()) Text(t, Modifier.fillMaxWidth().background(pour.well, RoundedCornerShape(12.dp)).padding(14.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = pour.txt, style = MaterialTheme.typography.bodyMedium) }

@Composable
private fun First(s: WatchState, act: WatchActs, modifier: Modifier) = Pages(modifier, {
    Plate {
        Todo("1", "워치에서 더블블룸을 열어요", "'폰에 연결'을 누르면 '폰 기다리는 중'이 나와요")
        HorizontalDivider(color = pour.line)
        Todo("2", "워치를 찾아 골라요", "처음 한 번만 하면 돼요")
    }
    if (s.on == On.JOINING) MainButton("연결하는 중", {}, Modifier.fillMaxWidth(), enabled = false)
    else if (s.looking) LineButton("그만 찾기", act.unlook, Modifier.fillMaxWidth()) else MainButton("워치 찾기", act.look, Modifier.fillMaxWidth())
    Trouble(s.trouble)
    if (s.looking && s.found.isEmpty()) Small("워치를 찾는 중이에요", Modifier.padding(horizontal = 2.dp).semantics { liveRegion = LiveRegionMode.Polite })
    if (s.on == On.OFF) s.found.sortedByDescending { it.rssi }.forEach { d ->
        PressBox({ act.pick(d) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(1.5.dp, pour.acc)) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(d.name.ifEmpty { "이름 없는 워치" }, style = MaterialTheme.typography.titleSmall); Small("눌러서 연결") }
                Glyph(Ico.next, null, tint = pour.acc)
            }
        }
    }
}) {
    Title2("연결하면")
    Plate {
        Column(Modifier.padding(vertical = 14.dp), Arrangement.spacedBy(12.dp)) {
            Can("추출이 손목에 보여요", "폰에서 내리는 동안 남은 g과 시간이 나오고, 멈출 때 진동이 울려요")
            Can("내 레시피가 담겨요", "폰 없이 워치를 저울에 연결해 내릴 때 골라요")
            Can("워치 기록이 넘어와요", "워치로만 내린 기록이 폰 기록에 들어와요")
        }
    }
    Small("갤럭시 워치4 이후처럼 Wear OS를 쓰는 워치에서 돼요. 워치에도 더블블룸 앱이 있어야 해요. 애플워치는 안 돼요.", Modifier.padding(horizontal = 2.dp))
}

@Composable
private fun Mine(s: WatchState, act: WatchActs, modifier: Modifier) {
    val on = s.on == On.ON; var sure by remember { mutableStateOf(false) }
    Pages(modifier, {
        Plate {
            Column(Modifier.padding(vertical = 14.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                Text(s.name, style = MaterialTheme.typography.titleMedium)
                Text(if (on) "연결됨" else if (s.on == On.JOINING) "연결하는 중" else "연결 안 됨", Modifier.padding(top = 2.dp), color = if (on) pour.acc else pour.sub, style = MaterialTheme.typography.titleSmall)
                Small(if (on) "폰에서 내리면 워치에 바로 보여요" else "워치에서 더블블룸을 열고 '폰에 연결'을 누르면 저절로 붙어요", Modifier.padding(top = 6.dp))
            }
        }
        Trouble(s.trouble)
        Plate {
            SwitchLine("진동", "멈출 때, 다음 푸어, 끝났을 때", s.buzz, act.buzz)
            HorizontalDivider(color = pour.line)
            SwitchLine("워치에서 누르기", "준비 단계 넘기기와 추출 시작을 워치에서 해요", s.tap, act.tap)
        }
        LineButton("진동 시험해 보기", act.test, Modifier.fillMaxWidth(), enabled = on)
    }) {
        Title2("주고받은 것")
        Plate {
            Column(Modifier.padding(vertical = 14.dp), Arrangement.spacedBy(12.dp)) {
                Can("내 레시피", when (s.recipes) { null -> "워치가 연결되면 저절로 담겨요"; 0 -> "아직 내 레시피가 없어요. 레시피북에서 만들면 저절로 담겨요"; else -> "${s.recipes}개를 워치에 담았어요" })
                Can("워치에서 내린 기록", if (s.at == 0L) "워치가 연결되면 저절로 가져와요" else if (s.got > 0) "${ago(s.at, System.currentTimeMillis())} ${s.got}개를 가져왔어요" else "${ago(s.at, System.currentTimeMillis())} 확인했어요. 새 기록은 없었어요")
            }
        }
        LineButton(if (sure) "한 번 더 누르면 연결을 지워요" else "이 워치 연결 지우기", { if (sure) act.forget() else sure = true }, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Todo(n: String, t: String, sub: String) = Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), Arrangement.spacedBy(14.dp)) {
    Text(n, color = pour.acc, style = MaterialTheme.typography.titleMedium)
    Column(Modifier.weight(1f)) { Text(t, style = MaterialTheme.typography.titleSmall); Small(sub, Modifier.padding(top = 2.dp)) }
}
@Composable
private fun Can(t: String, sub: String) = Column { Text(t, style = MaterialTheme.typography.titleSmall); Small(sub, Modifier.padding(top = 2.dp)) }
@Composable
private fun Small(t: String, modifier: Modifier = Modifier) = Text(t, modifier, color = pour.sub, style = MaterialTheme.typography.bodySmall)
