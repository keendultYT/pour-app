package com.keendult.pour.test.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.width
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.data.clock
import com.keendult.pour.test.data.g
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun amount(r: Record) = "${r.poured.g()}g" + (if (r.seconds > 0) " · ${clock(r.seconds)}" else "") + (if (r.fromBook) " · 책 보기" else "")

fun day(ms: Long): String = SimpleDateFormat("M월 d일 (E) a h:mm", Locale.KOREAN).format(Date(ms))

@Composable
fun RecordList(list: List<Record>, selected: String?, onOpen: (String) -> Unit, onBackup: () -> Unit, modifier: Modifier = Modifier) = Column(modifier.fillMaxSize().background(pour.bg)) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text("기록", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = pour.txt)
        LineButton("백업", onBackup)
    }
    if (list.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
            Text("아직 기록이 없어요.\n저울 화면에서 내리고 저장하면 여기에 모여요.\n지금 쓰던 Pour 기록은 위의 백업에서 가져올 수 있어요.", color = pour.sub, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
        return@Column
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(list, key = { it.id }) { r ->
            val on = r.id == selected
            Surface(
                { onOpen(r.id) }, Modifier.fillMaxWidth().animateItem(), shape = RoundedCornerShape(14.dp), color = pour.card, contentColor = pour.txt,
                border = BorderStroke(if (on) 1.5.dp else 1.dp, if (on) pour.acc else pour.line),
            ) {
                Row(Modifier.padding(14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                        if (r.more.isNotEmpty()) Text(r.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(amount(r), style = if (r.more.isNotEmpty()) MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = TNUM) else MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TNUM))
                        Text(day(r.date) + (r.bean?.let { " · $it" } ?: r.dose?.let { " · 원두 ${it.g()}g" } ?: ""), color = pour.sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (r.samples.size > 2) Spark(r.samples, Modifier.size(72.dp, 36.dp))
                }
            }
        }
    }
}

@Composable
fun RecordDetail(r: Record?, showBack: Boolean, onBack: () -> Unit, onDelete: (String) -> Unit, onBean: (Record) -> Unit = {}, onWater: (Record) -> Unit = {}, modifier: Modifier = Modifier) {
    if (r == null) { Empty("지운 기록이에요"); return }
    var ask by rememberSaveable(r.id) { mutableStateOf(false) }
    Column(modifier.fillMaxSize().background(pour.bg).verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (showBack) IconButton(onBack) { Glyph(Ico.back, "뒤로", tint = pour.txt) }
            Column {
                Text(r.name, style = MaterialTheme.typography.titleLarge, color = pour.txt)
                Text(day(r.date), color = pour.sub, style = MaterialTheme.typography.bodySmall)
            }
        }
        r.score?.let { Score(it) }
        Stats(r.seconds, r.poured, r.dose)
        r.span?.takeIf { r.seconds > 0 }?.let { (a, b) -> EndNote(r.seconds, a, b) }
        r.steps.takeIf { l -> l.any { it.endW != null } }?.let { StepTable(it) }
        if (r.facts.isNotEmpty()) Column(Modifier.fillMaxWidth().background(pour.well, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 6.dp)) {
            r.facts.forEach { (k, v) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), Arrangement.spacedBy(16.dp)) {
                    Text(k, Modifier.width(64.dp), color = pour.sub, style = MaterialTheme.typography.bodyMedium)
                    Text(v, Modifier.weight(1f), color = pour.txt, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        if (r.samples.size > 2) CurveCard(r.samples, Modifier.fillMaxWidth().heightIn(min = 260.dp, max = 420.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LineButton(if (r.bean == null) "원두 고르기" else "원두 바꾸기", { onBean(r) }, Modifier.weight(1f)); LineButton(if (r.waterName == null) "물 고르기" else "물 바꾸기", { onWater(r) }, Modifier.weight(1f))
        }
        LineButton("기록 지우기", { ask = true }, Modifier.fillMaxWidth(), pour.red)
    }
    if (ask) AlertDialog(
        { ask = false }, containerColor = pour.card, title = { Text("이 기록을 지울까요?") }, text = { Text("지우면 되돌릴 수 없어요." + if (r.uses.isNotEmpty()) " 이 추출에 쓴 원두는 남은 양에 다시 더해요." else "") },
        confirmButton = { TextButton({ ask = false; onDelete(r.id) }) { Text("지우기", color = pour.red) } },
        dismissButton = { TextButton({ ask = false }) { Text("취소", color = pour.t2) } },
    )
}

@Composable
fun Empty(s: String) = Box(Modifier.fillMaxSize().background(pour.bg).padding(24.dp), Alignment.Center) {
    Text(s, color = pour.sub, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
}
