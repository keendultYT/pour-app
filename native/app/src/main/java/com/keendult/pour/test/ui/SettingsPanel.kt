package com.keendult.pour.test.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.keendult.pour.test.BuildConfig
import com.keendult.pour.test.Looks

/** 설정: 글씨 크기 · 화면 밝기 · 처음 여는 화면 · 백업 · 버전 */
@Composable
fun SettingsPanel(open: Boolean, bookFirst: Boolean, onBookFirst: (Boolean) -> Unit, onGuides: () -> Unit, onBackup: () -> Unit, onTell: () -> Unit, onAlert: () -> Unit, /** AI 연결: 지금 상태 · 확인할 제안 수 */ link: String = "", offers: Int = 0, /** 워치 연결: 지금 상태 */ watch: String = "", onWatch: () -> Unit = {}, /** 해본 것: 지금 상태 */ tried: String = "", onTried: () -> Unit = {}, onLink: () -> Unit = {}, onOffers: () -> Unit = {}, onClose: () -> Unit) = BottomPanel(open, onClose) {
    val ctx = LocalContext.current
    PanelTitle("설정")
    if (offers > 0) OfferBox(offers, onOffers, Modifier.padding(top = 10.dp))
    Head("글씨 크기", if (offers > 0) 16 else 6)
    val den = LocalDensity.current
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(6.dp)) {
        Looks.SIZES.forEach { (f, name) ->
            Option(Looks.text == f, { Looks.size(ctx, f) }, Modifier.weight(1f).fillMaxHeight()) {
                // 단추 안은 고른 크기와 상관없이 늘 같은 크기라 누르는 동안 움직이지 않음
                Column(Modifier.padding(vertical = 8.dp), Arrangement.spacedBy(4.dp, Alignment.Bottom), Alignment.CenterHorizontally) {
                    fun s(d: Float) = with(den) { d.dp.toSp() }
                    Text("가", style = MaterialTheme.typography.titleMedium.copy(fontSize = s(17 * f), lineHeight = s(21 * f)))
                    Text(name, style = MaterialTheme.typography.titleSmall.copy(fontSize = s(12.5f), lineHeight = s(16f)), maxLines = 1, softWrap = false)
                }
            }
        }
    }
    Text("폰의 글자 크기와 글씨 굵게 설정은 앱에 적용되지 않아요.", Modifier.padding(top = 8.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall)
    Head("화면 밝기")
    Options(listOf("" to "폰 설정대로", "light" to "밝게", "dark" to "어둡게"), Looks.light, { Looks.light(ctx, it) })
    Head("처음 여는 화면")
    Options(listOf(false to "저울", true to "레시피북"), bookFirst, onBookFirst)
    Head("소리")
    Options(com.keendult.pour.test.Sounds.LEVELS, com.keendult.pour.test.Sounds.level, { com.keendult.pour.test.Sounds.set(ctx, it); com.keendult.pour.test.Sounds.play(com.keendult.pour.test.Cue.HIT) })
    Text("폰이 무음이나 진동이면 소리가 나지 않아요.", Modifier.padding(top = 8.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall)
    HorizontalDivider(Modifier.padding(top = 18.dp), color = pour.line)
    AlertRow("챌린지가 끝난 월요일 아침에 한 번 알려요", onAlert)
    HorizontalDivider(color = pour.line)
    BrewNoteRow()
    HorizontalDivider(color = pour.line)
    LinkRow("사용 안내", "움직이는 그림으로 다시 보기", onGuides)
    HorizontalDivider(color = pour.line)
    LinkRow("해본 것", tried, onTried)
    HorizontalDivider(color = pour.line)
    LinkRow("워치 연결", watch, onWatch)
    HorizontalDivider(color = pour.line)
    LinkRow("AI 연결", link, onLink)
    HorizontalDivider(color = pour.line)
    LinkRow("백업", "저장하기와 불러오기", onBackup)
    HorizontalDivider(color = pour.line)
    LinkRow("의견 보내기", "안 되는 것, 불편한 것, 바라는 점", onTell)
    HorizontalDivider(color = pour.line)
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text("버전", color = pour.txt, style = MaterialTheme.typography.titleSmall); Text(BuildConfig.VERSION_NAME, color = pour.sub, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Head(t: String, top: Int = 16) = Text(t, Modifier.padding(top = top.dp, bottom = 8.dp), color = pour.txt, style = MaterialTheme.typography.titleSmall)

@Composable
internal fun LinkRow(t: String, sub: String, f: () -> Unit) = PressBox(f, color = pour.card, contentColor = pour.txt) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(t, style = MaterialTheme.typography.titleSmall); Text(sub, color = pour.sub, style = MaterialTheme.typography.bodySmall) }
        Glyph(Ico.next, null, tint = pour.sub)
    }
}

@Composable
private fun Option(on: Boolean, f: () -> Unit, modifier: Modifier, content: @Composable () -> Unit) = PressBox(
    f, modifier.semantics { selected = on; role = Role.RadioButton }, shape = RoundedCornerShape(12.dp),
    color = if (on) pour.acc.copy(alpha = .1f) else pour.card, contentColor = if (on) pour.acc else pour.txt, border = BorderStroke(if (on) 1.5.dp else 1.dp, if (on) pour.acc else pour.line),
) { Box(contentAlignment = Alignment.Center) { content() } }

/** 정해진 2~4개에서 하나 고르기. 낱말이 칸보다 길면(좁은 폰에서 글씨를 키움) 두 개씩 두 줄로 */
@Composable
internal fun <T> Options(l: List<Pair<T, String>>, now: T?, f: (T) -> Unit, modifier: Modifier = Modifier) {
    val need = 76 + l.sumOf { (_, t) -> 20 + t.split(' ').maxOf { w -> w.sumOf { c -> (if (c.code > 0x2E80) 14 else 9).toInt() } } }
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
        l.chunked(if (l.size > 2 && com.keendult.pour.test.tight(need)) 2 else l.size.coerceAtLeast(1)).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(6.dp)) {
                row.forEach { (k, t) -> Option(k == now, { f(k) }, Modifier.weight(t.length.coerceIn(3, 5).toFloat()).fillMaxHeight().heightIn(min = 48.dp)) { Text(t, Modifier.padding(horizontal = 4.dp, vertical = 8.dp), style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center) } }
            }
        }
    }
}
