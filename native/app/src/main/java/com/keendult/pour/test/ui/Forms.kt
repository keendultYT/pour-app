package com.keendult.pour.test.ui

import kotlinx.coroutines.delay
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Calendar
import java.util.TimeZone

@Composable
fun Note(s: String, modifier: Modifier = Modifier, warn: Boolean = false) =
    Text(s, modifier.padding(top = 8.dp), color = if (warn) pour.red else pour.sub, style = MaterialTheme.typography.bodyMedium)

@Composable
fun Label(s: String, modifier: Modifier = Modifier) = Text(s, modifier.padding(top = 16.dp, bottom = 6.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall)

@Composable
fun PanelTitle(s: String) { val bar = LocalPanelBar.current; androidx.compose.runtime.SideEffect { bar?.title = s }; Text(s, Modifier.padding(end = 40.dp), color = pour.txt, style = MaterialTheme.typography.titleMedium) }

@Composable
fun Chip(label: String, on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) = PressBox(
    onClick, modifier.heightIn(min = 40.dp), shape = CircleShape, color = if (on) pour.acc.copy(alpha = .1f) else pour.card,
    contentColor = if (on) pour.acc else pour.t2, border = BorderStroke(if (on) 1.5.dp else 1.dp, if (on) pour.acc else pour.line),
) { Box(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), Alignment.Center) { Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1) } }

/** 하나 고르기. 자리가 모자라면 다음 줄로 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Chips(items: List<Pair<T, String>>, on: T?, onPick: (T) -> Unit, modifier: Modifier = Modifier) =
    FlowRow(modifier, Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { items.forEach { (k, l) -> Chip(l, k == on, { onPick(k) }) } }

/** 한 줄로 옆으로 미는 거르기 칩 */
@Composable
fun <T> ChipRow(items: List<Pair<T, String>>, on: T, onPick: (T) -> Unit, modifier: Modifier = Modifier) =
    Row(modifier.fillMaxWidth().slides(), Arrangement.spacedBy(8.dp)) { items.forEach { (k, l) -> Chip(l, k == on, { onPick(k) }) } }

@Composable
fun Field(
    label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, hint: String = "", unit: String = "", number: Boolean = false, max: Int = 80, /** 여러 줄 적는 칸의 가장 많은 줄 수 */ lines: Int = 1, /** 채워 달라고 주황 테두리 */ hot: Boolean = false,
) = Column(modifier) {
    if (label.isNotEmpty()) Text(label, Modifier.padding(bottom = 6.dp), color = pour.sub, style = MaterialTheme.typography.bodySmall)
    // 자판이 다 올라오면 글자만이 아니라 칸 전체가 보이게 밀어 줌
    val show = remember { BringIntoViewRequester() }; var size by remember { mutableStateOf(IntSize.Zero) }; var on by remember { mutableStateOf(false) }; val pen = rememberPen(); val den = LocalDensity.current; val keys = WindowInsets.ime.getBottom(den)
    LaunchedEffect(on, keys) { if (on && keys > 0) { delay(80); val m = with(den) { 12.dp.toPx() }; show.bringIntoView(Rect(0f, -m, size.width.toFloat(), size.height + m)) } }
    Row(Modifier.bringIntoViewRequester(show).onSizeChanged { size = it }.onFocusChanged { on = it.hasFocus }.fillMaxWidth().entry().then(if (hot) Modifier.border(1.5.dp, pour.acc, RoundedCornerShape(12.dp)) else Modifier).then(pen.row).padding(horizontal = 14.dp).heightIn(min = 48.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Box(Modifier.weight(1f).padding(vertical = 10.dp)) {
            if (value.isEmpty() && hint.isNotEmpty()) Text(hint, color = pour.ghost, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            PenText(
                value, { v -> val x = if (number) v.filter { it.isDigit() || it == '.' || it == ',' }.take(if (max < 80) max else 7) else v.take(max); onChange(x) },
                Modifier.fillMaxWidth().then(pen.field).semantics { contentDescription = label.ifEmpty { hint } },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = pour.txt), singleLine = lines == 1, maxLines = lines,
                keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions.Default,
            )
        }
        if (unit.isNotEmpty()) Text(unit, color = pour.t2, style = MaterialTheme.typography.bodyMedium)
    }
}
fun String.num() = replace(',', '.').toDoubleOrNull()

/** 눌러서 고르는 칸 */
@Composable
fun PickRow(title: String, sub: String, none: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) = PressBox(
    onClick, modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = pour.well, contentColor = pour.txt,
) {
    Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp).heightIn(min = 36.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = if (none) pour.t2 else pour.txt, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (sub.isNotEmpty()) Text(sub, color = pour.sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Glyph(Ico.next, null, tint = pour.sub)
    }
}

@Composable
fun Stepper(value: String, name: String, onMinus: () -> Unit, onPlus: () -> Unit, modifier: Modifier = Modifier, /** 바탕 위에 바로 놓을 때 */ card: Boolean = false, onTap: (() -> Unit)? = null) = androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
    // 아주 좁으면 가운데 숫자가 잘리지 않게 단추 폭을 줄임
    val b = Modifier.width(if (maxWidth < 96.dp + maxOf(40f, value.length * 10.5f).dp * androidx.compose.ui.platform.LocalDensity.current.fontScale) 36.dp else 48.dp)
    Row(Modifier.fillMaxWidth().background(if (card) pour.card else pour.well, RoundedCornerShape(12.dp)).then(if (card) Modifier.border(1.dp, pour.line, RoundedCornerShape(12.dp)) else Modifier), verticalAlignment = Alignment.CenterVertically) {
    IconButton(onMinus, b) { Glyph(Ico.minus, "$name 줄이기", tint = pour.t2) }
    Box(Modifier.weight(1f), Alignment.Center) {
        val t = @Composable { Text(value, Modifier.padding(vertical = 12.dp), color = pour.txt, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TNUM), maxLines = 1, softWrap = false) }
        if (onTap != null) PressBox(onTap, color = androidx.compose.ui.graphics.Color.Transparent, modifier = Modifier.semantics { contentDescription = "$name $value, 눌러서 적기" }) { Box(Modifier.fillMaxWidth(), Alignment.Center) { t() } } else t()
    }
    IconButton(onPlus, b) { Glyph(Ico.plus, "$name 늘리기", tint = pour.t2) }
    }
}

/** 사실 줄: 이름 · 값 */
@Composable
fun Facts(l: List<Pair<String, String>>, modifier: Modifier = Modifier) = Column(modifier.fillMaxWidth().background(pour.card, RoundedCornerShape(14.dp)).border(1.dp, pour.line, RoundedCornerShape(14.dp)).padding(horizontal = 16.dp, vertical = 8.dp)) {
    l.forEach { (k, v) ->
        Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), Arrangement.spacedBy(16.dp)) {
            Text(k, Modifier.width(88.dp), color = pour.sub, style = MaterialTheme.typography.bodyMedium)
            Text(v, Modifier.weight(1f), color = pour.txt, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun Section(title: String, side: String = "", modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Surface(
    modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = pour.card, contentColor = pour.txt, border = BorderStroke(1.dp, pour.line),
) {
    Column(Modifier.padding(16.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            if (side.isNotEmpty()) Text(side, color = pour.sub, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End)
        }
        content()
    }
}

@Composable
fun NumberDialog(title: String, first: String, unit: String, note: String = "", onDone: (Double?) -> Unit, onClose: () -> Unit) {
    var v by rememberSaveable { mutableStateOf(first) }
    AlertDialog(
        onClose, containerColor = pour.card, title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = { Column { Field("", v, { v = it }, unit = unit, number = true); if (note.isNotEmpty()) Note(note) } },
        confirmButton = { TextButton({ onDone(v.num()); onClose() }) { Text("확인", color = pour.acc) } }, dismissButton = { TextButton(onClose) { Text("취소", color = pour.t2) } },
    )
}

@Composable
fun AskDialog(title: String, text: String, yes: String, onYes: () -> Unit, onClose: () -> Unit) = AlertDialog(
    onClose, containerColor = pour.card, title = { Text(title, style = MaterialTheme.typography.titleMedium) }, text = { Text(text) },
    confirmButton = { TextButton({ onClose(); onYes() }) { Text(yes, color = pour.red) } }, dismissButton = { TextButton(onClose) { Text("취소", color = pour.t2) } },
)

/** 날짜 고르기 (오늘까지). 고르기 창은 세계 표준시 자정으로 주고받아서 폰 시간대로 바꿈 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateDialog(first: Long?, onDone: (Long) -> Unit, onClose: () -> Unit) {
    val utc = TimeZone.getTimeZone("UTC")
    fun move(t: Long, from: TimeZone, to: TimeZone): Long {
        val a = Calendar.getInstance(from).apply { timeInMillis = t }
        return Calendar.getInstance(to).apply { clear(); set(a[Calendar.YEAR], a[Calendar.MONTH], a[Calendar.DAY_OF_MONTH]) }.timeInMillis
    }
    val today = move(System.currentTimeMillis(), TimeZone.getDefault(), utc)
    val st = rememberDatePickerState(
        first?.let { move(it, TimeZone.getDefault(), utc) },
        selectableDates = object : SelectableDates { override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= today },
    )
    val col = DatePickerDefaults.colors(containerColor = pour.card, selectedDayContainerColor = pour.btn, selectedDayContentColor = pour.btnInk, todayDateBorderColor = pour.acc, todayContentColor = pour.acc)
    DatePickerDialog(onClose, colors = col, confirmButton = { TextButton({ st.selectedDateMillis?.let { onDone(move(it, utc, TimeZone.getDefault())) }; onClose() }) { Text("확인", color = pour.acc) } }, dismissButton = { TextButton(onClose) { Text("취소", color = pour.t2) } }) {
        DatePicker(st, colors = col, title = null)
    }
}

/** 켬·끔 스위치 그림 40 × 24. 누르는 자리는 이 그림이 든 줄 전체(높이 48 이상) */
@Composable
internal fun Knob(on: Boolean, /** 글 한 줄 옆에 붙을 때 글씨 높이에 맞춤 */ small: Boolean = false) {
    val p by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f, label = "knob"); val c = pour
    androidx.compose.foundation.Canvas(if (small) Modifier.size(30.dp, 18.dp) else Modifier.size(40.dp, 24.dp)) {
        val u = size.height / 24
        val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2); val w = (if (small) 1.25.dp else 1.5.dp).toPx()
        drawRoundRect(androidx.compose.ui.graphics.lerp(c.well, c.btn, p), cornerRadius = r)
        if (p < 1f) drawRoundRect(c.sub, androidx.compose.ui.geometry.Offset(w / 2, w / 2), androidx.compose.ui.geometry.Size(size.width - w, size.height - w), r, androidx.compose.ui.graphics.drawscope.Stroke(w), alpha = (1 - p) * .55f)
        drawCircle(androidx.compose.ui.graphics.lerp(c.sub, c.btnInk, p), (7 + 1 * p) * u, androidx.compose.ui.geometry.Offset(12 * u + (size.width - 24 * u) * p, size.height / 2))
    }
}
