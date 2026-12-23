package com.keendult.pour.test.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.keendult.pour.test.FeedbackViewModel
import com.keendult.pour.test.FeedbackViewModel.Step
import com.keendult.pour.test.Looks

/** 의견 보내기 · 앱이 꺼진 뒤 묻는 창 */
@Composable
fun FeedbackPanel(vm: FeedbackViewModel) {
    val conf = LocalConfiguration.current
    SideEffect { vm.screen("${conf.screenWidthDp} × ${conf.screenHeightDp} · 글씨 ${Looks.SIZES.firstOrNull { it.first == Looks.text }?.second ?: Looks.text}") }
    val kept = remember { arrayOf(Step.FORM) }; vm.step?.let { kept[0] = it }   // 닫히는 동안 그대로
    BottomPanel(vm.step != null, vm::close, outside = false, onBack = { if (vm.step == Step.PREVIEW) vm.back() else vm.close() }) {
        when (kept[0]) {
            Step.FORM -> TellForm(vm)
            Step.CRASH -> {
                PanelTitle("앱이 갑자기 꺼졌어요")
                Small("지난번에 앱이 꺼졌어요. 꺼진 기록을 보내 주시면 까닭을 찾는 데 써요. 폰에 저장된 추출 기록은 보내지 않아요.", 8)
                TellLabel("무엇을 하고 있었나요?", true); WriteBox(vm, "예: 추출하다가 기록을 눌렀어요")
                LineButton("보낼 내용 전부 보기", vm::showAll, Modifier.fillMaxWidth().padding(top = 10.dp))
                Problem(vm)
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(8.dp)) { LineButton("안 보내기", vm::close, Modifier.weight(1f), enabled = !vm.busy); MainButton(if (vm.busy) "보내는 중" else "보내기", vm::send, Modifier.weight(1f), !vm.busy) }
            }
            Step.PREVIEW -> {
                PanelTitle("보낼 내용")
                Text(remember { vm.preview() }, Modifier.padding(top = 12.dp).fillMaxWidth().background(pour.well, RoundedCornerShape(12.dp)).padding(12.dp), color = pour.txt, style = MaterialTheme.typography.bodySmall)
                LineButton("돌아가기", vm::back, Modifier.fillMaxWidth().padding(top = 12.dp))
            }
            Step.SENT, Step.KEPT -> {
                val ok = kept[0] == Step.SENT
                PanelTitle("의견 보내기")
                Text(if (ok) "잘 받았어요" else "지금은 보내지 못했어요", Modifier.padding(top = 12.dp), color = pour.txt, style = MaterialTheme.typography.titleLarge)
                Small(if (ok) "접수 번호 ${vm.number}번이에요. 알려 주셔서 고마워요." else "적은 내용은 이 폰에 저장했어요. 인터넷이 연결되고 앱이 열려 있으면 저절로 보내요.", 4)
                LineButton("닫기", vm::close, Modifier.fillMaxWidth().padding(top = 16.dp))
            }
        }
    }
}

@Composable
private fun TellForm(vm: FeedbackViewModel) {
    PanelTitle("의견 보내기")
    Box(Modifier.padding(top = 14.dp)) { Options(FeedbackViewModel.KINDS, vm.kind, vm::pickKind) }
    TellLabel("어디에서요?"); Chips(FeedbackViewModel.PLACES.map { it to it }, vm.place, vm::pickPlace)
    TellLabel("내용"); WriteBox(vm, FeedbackViewModel.HINTS.getValue(vm.kind))
    TellLabel("답장 받을 곳", true); Field("", vm.reply, { vm.reply = it }, hint = "인스타그램 아이디나 이메일", max = 100)
    HorizontalDivider(Modifier.padding(top = 16.dp), color = pour.line)
    Surface({ vm.details = !vm.details }, Modifier.semantics { stateDescription = if (vm.details) "펼침" else "접힘" }, color = pour.card, contentColor = pour.txt) {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("같이 보내는 정보", style = MaterialTheme.typography.titleSmall)
                Small(listOfNotNull("폰 기종", "앱 버전", "저울 이름", if (vm.withLog) "앱 사용 로그" else null, if (vm.aboutScale && vm.withSignal) "저울 신호와 주변 블루투스 이름" else null).joinToString(", "))
            }
            Box(Modifier.rotate(if (vm.details) 180f else 0f)) { Glyph(Ico.down, null, tint = pour.sub) }
        }
    }
    if (vm.details) {
        vm.info().forEach { (k, v) -> Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), Arrangement.spacedBy(14.dp)) { Text(k, color = pour.sub, style = MaterialTheme.typography.bodySmall); Text(v, Modifier.weight(1f), color = pour.txt, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End) } }
        Toggle("앱 사용 로그", "연 화면과 저울 연결, 오류를 시간순으로 적은 거예요", vm.withLog) { vm.withLog = it }
        if (vm.aboutScale) Toggle("저울 신호", "저울이 보낸 최근 신호와 주변 블루투스 기기 이름이에요", vm.withSignal) { vm.withSignal = it }
        Small("추출 기록, 원두, 닉네임은 보내지 않아요.", 6)
        LineButton("보낼 내용 전부 보기", vm::showAll, Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 14.dp))
    }
    HorizontalDivider(color = pour.line)
    Problem(vm)
    MainButton(if (vm.busy) "보내는 중" else "보내기", vm::send, Modifier.fillMaxWidth().padding(top = 14.dp), vm.text.isNotBlank() && !vm.busy)
}

@Composable
private fun Problem(vm: FeedbackViewModel) { if (vm.error.isNotEmpty()) Text(vm.error, Modifier.padding(top = 12.dp), color = pour.acc, style = MaterialTheme.typography.bodyMedium) }

@Composable
private fun Small(s: String, top: Int = 0) = Text(s, Modifier.padding(top = top.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall)

@Composable
private fun TellLabel(s: String, free: Boolean = false) = Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
    Text(s, Modifier.weight(1f), color = pour.txt, style = MaterialTheme.typography.titleSmall); if (free) Small("선택")
}

@Composable
private fun Toggle(t: String, sub: String, on: Boolean, f: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = f).heightIn(min = 56.dp).padding(vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Text(t, color = pour.txt, style = MaterialTheme.typography.titleSmall); Small(sub) }
    Knob(on)
}

/** 여러 줄 적는 칸 */
@Composable
private fun WriteBox(vm: FeedbackViewModel, hint: String) = Box(Modifier.fillMaxWidth().background(pour.well, RoundedCornerShape(12.dp)).border(1.dp, pour.line, RoundedCornerShape(12.dp)).heightIn(min = 92.dp).padding(14.dp)) {
    if (vm.text.isEmpty()) Text(hint, color = pour.ghost, style = MaterialTheme.typography.bodyLarge)
    BasicTextField(vm.text, { vm.text = it.take(2000) }, Modifier.fillMaxWidth().heightIn(min = 64.dp).semantics { contentDescription = "내용 적기" }, textStyle = MaterialTheme.typography.bodyLarge.copy(color = pour.txt), cursorBrush = SolidColor(pour.acc), maxLines = 8)
}
