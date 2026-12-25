package com.keendult.pour.test.ui

import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.keendult.pour.test.BLE_PERMS
import com.keendult.pour.test.Sheet
import com.keendult.pour.test.ShelfViewModel
import com.keendult.pour.test.NARROW
import com.keendult.pour.test.data.Mm
import com.keendult.pour.test.label.Desk
import com.keendult.pour.test.label.Model

/** 라벨 인쇄: 프린터 고르기 → 확인 → 뽑기. 시안 mock/label-print-app.html */
@Composable
fun PrintPanel(vm: ShelfViewModel, l: Sheet.Tag) {
    val d = vm.desk; val ctx = LocalContext.current; val n = vm.specs(l).size
    if (n == 0) { PanelTitle("인쇄"); Note("기록이 지워졌어요."); return }
    var no by remember { mutableStateOf("") }   // 권한이나 블루투스가 꺼져 있는 까닭
    fun allowed() = BLE_PERMS.all { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED }
    val turnOn = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { if (it.resultCode == Activity.RESULT_OK || d.radioOn) { no = ""; d.open() } else no = "블루투스를 켜야 프린터를 찾을 수 있어요" }
    fun begin() { if (d.radioOn) { no = ""; d.open() } else try { turnOn.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) } catch (_: android.content.ActivityNotFoundException) { no = "폰 설정에서 블루투스를 켜 주세요" } }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { if (allowed()) begin() else no = "프린터를 찾으려면 근처 기기 권한이 필요해요. 폰 설정에서 켤 수 있어요" }
    fun enter() { if (allowed()) begin() else ask.launch(BLE_PERMS) }
    LaunchedEffect(Unit) { enter() }
    DisposableEffect(Unit) { onDispose { if ((ctx as? Activity)?.isChangingConfigurations != true) d.close() } }
    val back = { vm.sheet = l }

    if (no.isNotEmpty()) { PanelTitle("인쇄"); Note(no); Two("돌아가기", back, "다시 해 보기", ::enter); return }
    when (d.at) {
        Desk.At.PICK -> {
            PanelTitle("프린터 고르기"); Note("프린터를 켜고 가까이 두세요")
            Column(Modifier.padding(top = 8.dp)) { d.near.forEach { x -> Line(x.name, "", "연결") { d.connect(x) } } }
            if (d.near.isEmpty()) Text(d.trouble.ifEmpty { "찾는 중이에요" }, Modifier.fillMaxWidth().padding(vertical = 22.dp), color = pour.txt, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            Label("쓸 수 있는 님봇"); Names(false); Label("베타"); Names(true)
            LineButton("돌아가기", back, Modifier.fillMaxWidth().padding(top = 18.dp))
        }
        Desk.At.READY -> {
            PanelTitle("인쇄"); val p = d.printer
            Line(d.name, if (p != null) listOfNotNull("연결됨", p.battery?.let { "배터리 $it%" }).joinToString(" · ") else if (d.linking) "연결하는 중" else "연결 안 됨", "바꾸기", Modifier.padding(top = 6.dp)) { d.pick() }
            if (p == null) {
                if (d.linking) Note("프린터를 켜고 가까이 두세요.") else Notice("연결하지 못했어요", d.trouble.removePrefix("연결하지 못했어요. "))
                if (d.linking) LineButton("돌아가기", back, Modifier.fillMaxWidth().padding(top = 18.dp)) else Two("돌아가기", back, "다시 연결") { d.mine?.let(d::connect) ?: d.pick() }
                return
            }
            val m = p.model ?: return
            if (d.narrow) {
                val now = vm.printSize(l); Preview(vm, l, now)
                if (now != l.size) Note("${m.label}에 맞춰 작은 라벨로 바꿨어요.")
                if (now in NARROW) { Label("끼운 라벨 (mm)"); Options(NARROW.map { it to "$it" }, now, { if (l.size.h <= 15) vm.resize(l, it) else d.label(it.h) }) } else Setting("라벨", "끼운 라벨이 이 크기인지 봐 주세요") { Text("${now}mm", color = pour.txt, style = MaterialTheme.typography.titleSmall) }
                if (l is Sheet.Label && vm.packs(l).first().k != "g") { Label("QR"); Options(listOf(true to "넣기", false to "빼기"), "q" in vm.items(l), { if (it != "q" in vm.items(l)) vm.item(l, "q") }) }
            } else Setting("라벨", "끼운 라벨이 이 크기인지 봐 주세요") { Text("${l.size}mm", color = pour.txt, style = MaterialTheme.typography.titleSmall) }
            Setting("진하기", "흐리면 올리고, 번지면 내려요") { Stepper("${d.dark}", "진하기", { d.darker(-1) }, { d.darker(1) }, Modifier.width(140.dp)) }
            if (!d.narrow) Preview(vm, l, l.size)
            if (m != Model.B21_C2B) Note("${m.label}에서는 아직 시험 중이에요. 한 장만 먼저 뽑아 보세요.")
            Two("돌아가기", back, "${n}장 인쇄") { vm.printLabels(l) }
        }
        Desk.At.RUN -> {
            PanelTitle("인쇄 중"); Text("${d.done}/${d.total}장", Modifier.fillMaxWidth().padding(top = 14.dp), color = pour.txt, style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
            Box(Modifier.fillMaxWidth().padding(top = 12.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(pour.line)) { Box(Modifier.fillMaxWidth(d.done / d.total.coerceAtLeast(1).toFloat()).height(10.dp).background(pour.btn, RoundedCornerShape(5.dp))) }
            Note("뽑는 동안 프린터를 가까이 두세요. 창을 닫아도 끝까지 뽑아요.")
            LineButton("멈추기", d::stop, Modifier.fillMaxWidth().padding(top = 18.dp))
        }
        Desk.At.STOP -> {
            val left = d.total - d.done
            PanelTitle("인쇄가 멈췄어요"); Notice(d.why, "${d.done}장은 뽑았고 ${left}장이 남았어요. 프린터를 살펴본 뒤 이어서 뽑아 주세요.")
            Two("그만하기", back, "남은 ${left}장 이어서", d::rest)
        }
        Desk.At.DONE -> {
            PanelTitle("다 뽑았어요"); Text("${d.name} · ${d.total}장", Modifier.padding(top = 8.dp), color = pour.txt, style = MaterialTheme.typography.bodyLarge)
            if (l is Sheet.Label && d.total > 1) Note("소분마다 번호가 달라요. 번호를 보고 붙여 주세요.")
            Two("한 번 더", { d.open() }, "닫기") { vm.sheet = null }
        }
    }
}

@Composable
private fun Two(a: String, onA: () -> Unit, b: String, onB: () -> Unit) = Row(Modifier.padding(top = 18.dp), Arrangement.spacedBy(10.dp)) { LineButton(a, onA, Modifier.weight(1f)); MainButton(b, onB, Modifier.weight(1.6f)) }

@Composable
private fun Names(beta: Boolean) = Text(Model.entries.filter { it.beta == beta }.joinToString(" · ") { it.label }, color = pour.txt, style = MaterialTheme.typography.bodyMedium)

@Composable
private fun Line(title: String, sub: String, act: String, modifier: Modifier = Modifier, onClick: () -> Unit) = Column(modifier) {
    PressBox(onClick, Modifier.fillMaxWidth(), color = Color.Transparent, contentColor = pour.txt) {
        Row(Modifier.heightIn(min = 60.dp).padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleSmall); if (sub.isNotEmpty()) Text(sub, color = pour.sub, style = MaterialTheme.typography.bodyMedium) }
            Text(act, color = pour.acc, style = MaterialTheme.typography.labelLarge)
        }
    }
    HorizontalDivider(color = pour.line)
}

@Composable
private fun Setting(title: String, sub: String, side: @Composable () -> Unit) = Column {
    Row(Modifier.heightIn(min = 60.dp).padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, color = pour.txt, style = MaterialTheme.typography.titleSmall); Text(sub, color = pour.sub, style = MaterialTheme.typography.bodyMedium) }
        side()
    }
    HorizontalDivider(color = pour.line)
}

@Composable
private fun Notice(title: String, body: String) = Column(Modifier.fillMaxWidth().padding(top = 12.dp).border(1.5.dp, pour.acc, RoundedCornerShape(12.dp)).padding(14.dp)) {
    Text(title, color = pour.acc, style = MaterialTheme.typography.titleSmall)
    if (body.isNotEmpty() && body != title) Text(body, Modifier.padding(top = 2.dp), color = pour.txt, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun Preview(vm: ShelfViewModel, l: Sheet.Tag, size: Mm) {
    val x = vm.specs(l, size).firstOrNull() ?: return; var pic by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(x) { pic = vm.paint(x) }
    Box(Modifier.fillMaxWidth().padding(top = 12.dp).background(pour.well, RoundedCornerShape(12.dp)).padding(14.dp), Alignment.Center) {
        val m = Modifier.fillMaxWidth().widthIn(max = if (size.slim) 320.dp else (size.w * 208f / size.h).coerceIn(90f, 220f).dp).aspectRatio(size.w.toFloat() / size.h)
        pic?.let { Image(it.asImageBitmap(), "뽑을 라벨 미리보기", m) } ?: Box(m.background(Color.White))
    }
}
