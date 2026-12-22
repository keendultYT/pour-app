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
import androidx.compose.ui.unit.dp
import com.keendult.pour.test.data.Record
import com.keendult.pour.test.data.clock
import com.keendult.pour.test.data.g
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun day(ms: Long): String = SimpleDateFormat("M월 d일 (E) a h:mm", Locale.KOREAN).format(Date(ms))

@Composable
fun RecordList(list: List<Record>, selected: String?, onOpen: (String) -> Unit, modifier: Modifier = Modifier) = Column(modifier.fillMaxSize().background(pour.bg)) {
    Text("기록", Modifier.padding(start = 20.dp, top = 16.dp, bottom = 8.dp), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = pour.txt)
    if (list.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
            Text("아직 기록이 없어요.\n저울 화면에서 내리고 저장하면 여기에 모여요.", color = pour.sub, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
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
                        Text("${r.water.g()}g · ${clock(r.seconds)}", style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TNUM))
                        Text(day(r.date) + (r.dose?.let { " · 원두 ${it.g()}g" } ?: ""), color = pour.sub, style = MaterialTheme.typography.bodySmall)
                    }
                    Spark(r.samples, Modifier.size(72.dp, 36.dp))
                }
            }
        }
    }
}

@Composable
fun RecordDetail(r: Record?, showBack: Boolean, onBack: () -> Unit, onDelete: (String) -> Unit, modifier: Modifier = Modifier) {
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
        Stats(r.seconds, r.water, r.dose)
        CurveCard(r.samples, Modifier.fillMaxWidth().heightIn(min = 260.dp, max = 420.dp))
        LineButton("기록 지우기", { ask = true }, Modifier.fillMaxWidth(), pour.red)
    }
    if (ask) AlertDialog(
        { ask = false }, containerColor = pour.card, title = { Text("이 기록을 지울까요?") }, text = { Text("지우면 되돌릴 수 없어요.") },
        confirmButton = { TextButton({ ask = false; onDelete(r.id) }) { Text("지우기", color = pour.red) } },
        dismissButton = { TextButton({ ask = false }) { Text("취소", color = pour.t2) } },
    )
}

@Composable
fun Empty(s: String) = Box(Modifier.fillMaxSize().background(pour.bg).padding(24.dp), Alignment.Center) {
    Text(s, color = pour.sub, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
}
