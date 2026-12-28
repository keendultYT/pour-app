package com.keendult.pour.test.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.keendult.pour.test.data.Counts
import com.keendult.pour.test.data.Incoming

@Composable
fun BackupPanel(
    open: Boolean, busy: Boolean, records: Int, kept: Counts, incoming: Incoming?,
    keepMine: Boolean, onKeep: (Boolean) -> Unit, onPick: () -> Unit, onApply: () -> Unit, onSave: () -> Unit, onClose: () -> Unit,
) = BottomPanel(open, onClose) {
    Row(Modifier.fillMaxWidth().padding(end = 40.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Text(if (incoming != null) "이 백업을 불러올까요?" else "백업", style = MaterialTheme.typography.titleMedium)
        if (busy) CircularProgressIndicator(Modifier.size(18.dp), pour.acc, 2.dp)
    }
    if (incoming != null) {
        val n = incoming.counts
        if (incoming.saved > 0) Note("${day(incoming.saved)}에 저장한 파일이에요.")
        Lines(listOf("기록" to n.records) + n.kept)
        if (incoming.skipped > 0) Note("모양이 다른 기록 ${incoming.skipped}개는 건너뛰어요.")
        if (incoming.clashes.isNotEmpty()) {
            Note("이 앱에서 고친 원두·물 ${incoming.clashes.size}개가 백업의 내용과 달라요: ${incoming.clashes.take(3).joinToString(", ")}${if (incoming.clashes.size > 3) " 외" else ""}")
            Options(listOf(true to "이 앱 것 두기", false to "백업 것으로"), keepMine, onKeep, Modifier.padding(top = 8.dp))
        }
        Note("이 앱에만 있는 것은 지워지지 않아요. 생두와 로스팅 기록, 레시피와 커핑, 입자 분석도 같이 가져와요.")
        Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(10.dp)) {
            LineButton("취소", onClose, Modifier.weight(1f)); MainButton("불러오기", onApply, Modifier.weight(1.6f))
        }
        return@BottomPanel
    }
    Note("지금 쓰는 Pour의 기록 탭에서 '백업 · 복원'을 열고 '백업 파일 저장'을 누른 뒤, 그 파일을 여기서 불러와요.")
    if (records > 0 || kept.kept.isNotEmpty()) Lines(listOf("기록" to records) + kept.kept)
    MainButton("백업 불러오기", onPick, Modifier.fillMaxWidth().padding(top = 16.dp))
    LineButton("백업 파일 저장", onSave, Modifier.fillMaxWidth().padding(top = 8.dp))
    Note("기록은 이 폰에만 있어요. 저장한 파일은 지금 쓰는 Pour에서도 불러올 수 있어요.")
}

@Composable
private fun Lines(l: List<Pair<String, Int>>) = Column(
    Modifier.fillMaxWidth().padding(top = 12.dp).background(pour.well, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 6.dp),
) {
    l.forEach { (k, v) ->
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), Arrangement.SpaceBetween) {
            Text(k, color = pour.t2, style = MaterialTheme.typography.bodyMedium)
            Text("${v}개", style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = TNUM))
        }
    }
}
